//! Select both blind candidates and predicted successes for direct Java checks.
//! Never use this enriched sample to estimate natural structure frequency.
use seed_map::{
    sites::{self, SETS},
    terrain::{Terrain, starts},
};
use std::{
    collections::BTreeSet,
    env,
    io::{self, Write},
    sync::atomic::{AtomicUsize, Ordering},
    thread,
};

mod common;

fn main() -> io::Result<()> {
    let mut args = env::args().skip(1);
    let seed = args
        .next()
        .and_then(|s| s.parse::<i64>().ok())
        .ok_or_else(|| io::Error::other("Usage: targets SEED [MAX_ATTEMPTS_PER_SET]"))?;
    let limit = args
        .next()
        .map_or(Some(256), |s| s.parse::<usize>().ok())
        .filter(|&n| (3..=8192).contains(&n))
        .ok_or_else(|| io::Error::other("Expected 3..8192 attempts"))?;
    let selected = common::selection()?;
    let world = Terrain::new(seed);
    let next = AtomicUsize::new(0);
    let keys = thread::scope(|scope| {
        let threads = thread::available_parallelism()
            .map_or(1, usize::from)
            .min(4);
        let jobs: Vec<_> = (0..threads)
            .map(|_| {
                scope.spawn(|| {
                    let mut targets = BTreeSet::new();
                    loop {
                        let index = next.fetch_add(1, Ordering::Relaxed);
                        let Some(set) = SETS.get(index) else { break };
                        if !selected[index] {
                            continue;
                        }
                        let mut enabled = [false; SETS.len()];
                        enabled[index] = true;
                        let mut count = 0;
                        let mut found = false;
                        let mut r = 1024;
                        while r < 262144 && count < limit && (!found || count < 3) {
                            let mut sites = sites::candidates(
                                seed,
                                [-r * 2, -r * 2, r * 2 - 1, r * 2 - 1],
                                &enabled,
                            );
                            sites.retain(|s| !((-r..r).contains(&s.x) && (-r..r).contains(&s.z)));
                            sites.sort_unstable_by_key(|s| s.x.abs().max(s.z.abs()));
                            for site in sites {
                                count += 1;
                                let hit = !found && starts::predict(&world, site).is_some();
                                if count <= 3 || hit {
                                    targets.insert((site.x >> 4, site.z >> 4));
                                }
                                found |= hit;
                                if count >= limit || (found && count >= 3) {
                                    break;
                                }
                            }
                            r *= 2;
                        }
                        eprintln!("{} probes={count} found={found}", set.id);
                    }
                    targets
                })
            })
            .collect();
        jobs.into_iter()
            .flat_map(|h| h.join().unwrap())
            .collect::<BTreeSet<_>>()
    });
    let mut stdout = io::BufWriter::new(io::stdout().lock());
    for (x, z) in keys {
        writeln!(stdout, "{x}\t{z}")?;
    }
    stdout.flush()
}
