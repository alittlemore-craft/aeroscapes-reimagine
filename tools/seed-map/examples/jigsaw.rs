//! Score the exported Jigsaw sets against Java, writing one TSV row per
//! candidate to stdout and per-set totals to stderr. SET accepts comma-separated
//! IDs. TARGET_ONLY=1 restricts the comparison to explicitly surveyed chunks.
use seed_map::{
    sites::{self, SETS, Site},
    survey::Survey,
    terrain::{Terrain, starts},
};
use std::{
    collections::{BTreeMap, BTreeSet},
    env,
    io::{self, Write},
    path::Path,
    process::ExitCode,
};

type Start = (&'static str, [i32; 3], usize);

#[derive(Clone, Copy)]
struct Sample {
    java_grid: bool,
    rust_grid: bool,
    java: Option<Start>,
    source: &'static str,
}

type Samples = BTreeMap<(i32, i32), Sample>;

mod common;

fn collect(
    sets: &mut [Samples],
    survey: &Survey,
    enabled: &[bool],
    sites: impl IntoIterator<Item = Site>,
) -> io::Result<()> {
    let mut rust = BTreeSet::new();
    for site in sites {
        if !rust.insert((site.x >> 4, site.z >> 4, site.set)) {
            return Err(io::Error::other(format!(
                "Duplicate Rust candidate {site:?}"
            )));
        }
    }
    let mut starts = BTreeMap::new();
    for point in &survey.points {
        let [x, z] = point.chunk;
        if enabled[point.set]
            && starts
                .insert((x, z, point.set), (point.id, point.position, point.pieces))
                .is_some()
        {
            return Err(io::Error::other(format!("Duplicate Java start {point:?}")));
        }
    }
    let source = if survey.radius == 0 {
        "target"
    } else {
        "square"
    };
    // Take the union so a missing candidate cannot look like a valid rejection.
    for &key in rust.union(&survey.grids) {
        let (x, z, set) = key;
        if !enabled[set] {
            continue;
        }
        let sample = Sample {
            java_grid: survey.grids.contains(&key),
            rust_grid: rust.contains(&key),
            java: starts.get(&key).copied(),
            source,
        };
        let previous = sets[set].entry((x, z)).or_insert(sample);
        if (previous.java_grid, previous.rust_grid, previous.java)
            != (sample.java_grid, sample.rust_grid, sample.java)
        {
            return Err(io::Error::other(format!(
                "Conflicting samples for {} {} {x} {z}",
                survey.seed, SETS[set].id
            )));
        }
        if previous.source != source {
            previous.source = "both";
        }
    }
    Ok(())
}

#[derive(Default)]
struct Counts {
    candidates: usize,
    java: usize,
    rust: usize,
    grid_missed: usize,
    grid_extra: usize,
    exact: usize,
    rejected: usize,
    missed: usize,
    extra: usize,
    wrong_id: usize,
    wrong_locator: usize,
    wrong_size: usize,
}

impl Counts {
    fn score(&mut self, sample: Sample, rust: Option<Start>) -> &'static str {
        self.candidates += usize::from(sample.java_grid);
        self.java += usize::from(sample.java.is_some());
        self.rust += usize::from(rust.is_some());
        if sample.java_grid && !sample.rust_grid {
            self.grid_missed += 1;
        } else if !sample.java_grid && sample.rust_grid {
            self.grid_extra += 1;
        }
        match (sample.java, rust) {
            (None, None) if !sample.rust_grid => "grid_missed",
            (None, None) if !sample.java_grid => "grid_extra",
            (None, None) => {
                self.rejected += 1;
                "rejected"
            }
            (Some(_), None) => {
                self.missed += 1;
                "missed"
            }
            (None, Some(_)) => {
                self.extra += 1;
                "extra"
            }
            (Some((id, pos, n)), Some((other_id, other_pos, m))) => {
                self.wrong_size += usize::from(n != m);
                self.wrong_id += usize::from(id != other_id);
                self.wrong_locator += usize::from(pos != other_pos);
                match (id != other_id, pos != other_pos) {
                    (true, true) => "wrong_id_and_locator",
                    (true, false) => "wrong_id",
                    (false, true) => "wrong_locator",
                    (false, false) if n != m => "wrong_size",
                    (false, false) => {
                        self.exact += 1;
                        "exact"
                    }
                }
            }
        }
    }
}

fn write_start(out: &mut impl Write, start: Option<Start>) -> io::Result<()> {
    if let Some((id, [x, y, z], _)) = start {
        write!(out, "\t{id}\t{x}\t{y}\t{z}")
    } else {
        write!(out, "\t\t\t\t")
    }
}

fn main() -> io::Result<ExitCode> {
    let enabled = common::selection()?;
    let target_only = env::var("TARGET_ONLY").is_ok_and(|v| v == "1" || v == "true");
    let mut seeds = BTreeMap::new();
    for input in env::args_os().skip(1) {
        let path = Path::new(&input);
        let survey = Survey::read(path)?;
        let seed = survey.seed;
        let sets = seeds
            .entry(seed)
            .or_insert_with(|| vec![Samples::new(); SETS.len()]);
        if !target_only {
            let r = survey.radius * 16;
            let square = sites::candidates(seed, [-r, -r, r - 1, r - 1], &enabled);
            collect(sets, &survey, &enabled, square)?;
        }
        if path.join("extra-summary.txt").try_exists()? {
            let (extra, targets) = survey.targets(path)?;
            let candidates = targets.into_iter().flat_map(|[cx, cz]| {
                let (x, z) = (cx * 16 + 8, cz * 16 + 8);
                sites::candidates(seed, [x, z, x, z], &enabled)
            });
            collect(sets, &extra, &enabled, candidates)?;
        }
    }
    if seeds.is_empty() {
        eprintln!("Usage: cargo run --release --locked --example jigsaw -- SURVEY_DIR ...");
        return Ok(ExitCode::FAILURE);
    }
    let mut out = io::BufWriter::new(io::stdout().lock());
    writeln!(
        out,
        "seed\tset\tcx\tcz\tsample\tjava_grid\trust_grid\tjava_id\tjava_x\tjava_y\tjava_z\trust_id\trust_x\trust_y\trust_z\tjava_pieces\trust_pieces\tresult"
    )?;
    let mut pass = true;
    let mut rows = 0;
    for (seed, sets) in seeds {
        let world = Terrain::new(seed);
        for (set, samples) in sets.into_iter().enumerate().filter(|(i, _)| enabled[*i]) {
            let id = SETS[set].id;
            let mut counts = Counts::default();
            rows += samples.len();
            for ((cx, cz), sample) in samples {
                let site = Site {
                    set,
                    x: cx * 16 + 8,
                    z: cz * 16 + 8,
                };
                let rust = if sample.rust_grid {
                    starts::jigsaw_start(&world, site)
                } else {
                    None
                };
                let result = counts.score(sample, rust);
                pass &= matches!(result, "exact" | "rejected");
                write!(
                    out,
                    "{seed}\t{id}\t{cx}\t{cz}\t{}\t{}\t{}",
                    sample.source,
                    u8::from(sample.java_grid),
                    u8::from(sample.rust_grid)
                )?;
                write_start(&mut out, sample.java)?;
                write_start(&mut out, rust)?;
                writeln!(
                    out,
                    "\t{}\t{}\t{result}",
                    sample.java.map_or(0, |v| v.2),
                    rust.map_or(0, |v| v.2)
                )?;
            }
            out.flush()?;
            let c = counts;
            eprintln!(
                "seed={seed} set={id} candidates={} java={} rust={} exact={} rejected={} missed={} extra={} wrong_id={} wrong_locator={} wrong_size={} grid_missed={} grid_extra={}",
                c.candidates,
                c.java,
                c.rust,
                c.exact,
                c.rejected,
                c.missed,
                c.extra,
                c.wrong_id,
                c.wrong_locator,
                c.wrong_size,
                c.grid_missed,
                c.grid_extra
            );
        }
    }
    if rows == 0 {
        eprintln!("No candidates in the selected surveys");
        pass = false;
    }
    Ok(if pass {
        ExitCode::SUCCESS
    } else {
        ExitCode::FAILURE
    })
}
