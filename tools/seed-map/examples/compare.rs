//! Compare independent predictions against all sampled Java starts.
//! Survey data is used for scoring only. It never enters the Rust predictor.
use seed_map::{
    sites::{self, SETS, Site},
    survey::Survey,
    terrain::{Terrain, starts},
};
use std::{
    collections::{BTreeMap, BTreeSet},
    env,
    path::Path,
    process::ExitCode,
};

fn compare(reference: &Survey, world: &Terrain, sites: impl IntoIterator<Item = Site>) -> bool {
    let seed = reference.seed;
    let mut grids = BTreeSet::new();
    let mut predicted = BTreeMap::new();
    let mut eligible = 0;
    let mut actual = BTreeMap::new();
    for p in &reference.points {
        if starts::supports(SETS[p.set].id) {
            assert!(
                actual
                    .insert((p.set, p.chunk), (p.id, p.position))
                    .is_none()
            );
        }
    }
    for site in sites {
        let Site { x, z, set } = site;
        let chunk = [x >> 4, z >> 4];
        assert!(grids.insert((chunk[0], chunk[1], set)));
        if !starts::supports(SETS[set].id) {
            continue;
        }
        eligible += 1;
        if let Some((id, position)) = starts::predict(world, site) {
            assert!(predicted.insert((set, chunk), (id, position)).is_none());
        }
    }
    let mut pass = true;
    for &(x, z, i) in grids.symmetric_difference(&reference.grids) {
        let error = if grids.contains(&(x, z, i)) {
            "extra"
        } else {
            "missing"
        };
        eprintln!("{seed} {error} candidate {x} {z} {}", SETS[i].id);
        pass = false;
    }
    for key in actual
        .keys()
        .chain(predicted.keys())
        .collect::<BTreeSet<_>>()
    {
        if actual.get(key) != predicted.get(key) {
            eprintln!(
                "{seed} {key:?} Java {:?}, Rust {:?}",
                actual.get(key),
                predicted.get(key)
            );
            pass = false;
        }
    }
    for (i, set) in SETS
        .iter()
        .enumerate()
        .filter(|(_, s)| starts::supports(s.id))
    {
        let candidates = reference.grids.iter().filter(|g| g.2 == i).count();
        if candidates == 0 {
            continue;
        }
        let expected = actual.keys().filter(|k| k.0 == i).count();
        let exact = actual
            .iter()
            .filter(|(k, v)| k.0 == i && predicted.get(k) == Some(v))
            .count();
        let rejected = reference
            .grids
            .iter()
            .filter(|&&(x, z, j)| {
                let k = (j, [x, z]);
                j == i
                    && grids.contains(&(x, z, j))
                    && !actual.contains_key(&k)
                    && !predicted.contains_key(&k)
            })
            .count();
        println!(
            "seed={seed} set={} candidates={candidates} starts={exact}/{expected} rejected={rejected}/{}",
            set.id,
            candidates - expected
        );
    }
    let matched = actual
        .iter()
        .filter(|(k, v)| predicted.get(k) == Some(v))
        .count();
    println!(
        "seed={seed} radius={} grids={}/{} eligible={eligible} matched={matched} predicted={} expected={} all={}",
        reference.radius,
        grids.intersection(&reference.grids).count(),
        reference.grids.len(),
        predicted.len(),
        actual.len(),
        reference.points.len()
    );
    pass
}

fn rings(path: &Path, seed: i64) -> std::io::Result<bool> {
    let file = path.join("rings.tsv");
    if !file.try_exists()? {
        return Ok(true);
    }
    let mut expected = BTreeSet::new();
    for line in std::fs::read_to_string(file)?.lines().skip(1) {
        let mut fields = line.split('\t');
        let error = || std::io::Error::new(std::io::ErrorKind::InvalidData, "Invalid rings.tsv");
        let mut next = || fields.next().ok_or_else(error);
        if next()?.parse::<i64>().ok() != Some(seed) {
            return Err(error());
        }
        let x = next()?.parse::<i32>().map_err(|_| error())?;
        let z = next()?.parse::<i32>().map_err(|_| error())?;
        if next()? != "minecraft:strongholds" || !expected.insert((x, z)) {
            return Err(error());
        }
    }
    let flags: Vec<_> = SETS
        .iter()
        .map(|s| s.id == "minecraft:strongholds")
        .collect();
    let actual: BTreeSet<_> = sites::candidates(seed, [-30000, -30000, 30000, 30000], &flags)
        .into_iter()
        .map(|s| (s.x >> 4, s.z >> 4))
        .collect();
    println!(
        "seed={seed} rings={}/{}",
        expected.intersection(&actual).count(),
        expected.len()
    );
    Ok(actual == expected)
}

fn main() -> std::io::Result<ExitCode> {
    let mut inputs = env::args_os().skip(1).peekable();
    if inputs.peek().is_none() {
        eprintln!("Usage: cargo run --release --locked --example compare -- SURVEY_DIR ...");
        return Ok(ExitCode::FAILURE);
    }
    let mut pass = true;
    for path in inputs {
        let path = Path::new(&path);
        let reference = Survey::read(path)?;
        let seed = reference.seed;
        pass &= rings(path, seed)?;
        let world = Terrain::new(seed);
        let r = reference.radius * 16;
        let visible = [true; SETS.len()];
        pass &= compare(
            &reference,
            &world,
            sites::candidates(seed, [-r, -r, r - 1, r - 1], &visible),
        );
        if path.join("extra-summary.txt").try_exists()? {
            let (extra, targets) = reference.targets(path)?;
            println!("targeted_chunks={}", targets.len());
            let selected = targets.into_iter().flat_map(|[cx, cz]| {
                let (x, z) = (cx * 16 + 8, cz * 16 + 8);
                sites::candidates(seed, [x, z, x, z], &visible)
            });
            pass &= compare(&extra, &world, selected);
        }
    }
    Ok(if pass {
        ExitCode::SUCCESS
    } else {
        ExitCode::FAILURE
    })
}
