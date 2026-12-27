//! The stronghold search uses quart climate at Y=0 with the terrain mask
//! deferred. Only resolve rings within the 112-block search radius of a query.
use super::{Terrain, tree};
use crate::sites::{Legacy, STRONGHOLD_BIOMES, STRONGHOLD_RINGS};
use std::cell::RefCell;
use std::f64::consts::TAU;

struct Position {
    x: i32,
    z: i32,
    rng_seed: i64,
    found: Option<(i32, i32)>,
}

struct Rings {
    seed: i64,
    terrain: Option<Terrain>,
    positions: Vec<Position>,
}

impl Rings {
    fn new(seed: i64) -> Self {
        let mut rng = Legacy::new(seed);
        let mut angle = rng.next_double() * TAU;
        let mut ring = 0;
        let (distance, mut spread, count) = STRONGHOLD_RINGS;
        let mut offset = 0;
        let mut positions = Vec::with_capacity(count as usize);
        for i in 0..count {
            let radius = f64::from(distance * (4 + ring * 6))
                + (rng.next_double() - 0.5) * f64::from(distance) * 2.5;
            positions.push(Position {
                x: (angle.cos() * radius).round() as i32,
                z: (angle.sin() * radius).round() as i32,
                rng_seed: rng.next_long(),
                found: None,
            });
            angle += TAU / f64::from(spread);
            offset += 1;
            if offset == spread {
                ring += 1;
                offset = 0;
                spread = (spread + 2 * spread / (ring + 1)).min(count - i);
                angle += rng.next_double() * TAU;
            }
        }
        Self {
            seed,
            terrain: None,
            positions,
        }
    }
}

fn resolve(world: &Terrain, cx: i32, cz: i32, seed: i64) -> (i32, i32) {
    // Keep one climate search history throughout the Java Z/X traversal.
    let mut search = tree::Search::default();
    let mut rng = Legacy::new(seed);
    let mut pos = (cx, cz);
    let mut total = 0;
    let ox = cx * 16 + 8;
    let oz = cz * 16 + 8;
    for z in (oz - 112..=oz + 112).step_by(4) {
        for x in (ox - 112..=ox + 112).step_by(4) {
            let biome = world.deferred_biome(&mut search, x, 0, z);
            if STRONGHOLD_BIOMES.binary_search(&biome).is_ok() {
                total += 1;
                if total == 1 || rng.next_int(total) == 0 {
                    pos = (x >> 4, z >> 4);
                }
            }
        }
    }
    pos
}

thread_local! {
    static CACHE:RefCell<Option<Rings>>=const {RefCell::new(None)};
}
pub(crate) fn strongholds(seed: i64, [x0, z0, x1, z1]: [i32; 4]) -> Vec<(i32, i32)> {
    CACHE.with_borrow_mut(|cache| {
        if cache.as_ref().is_none_or(|v| v.seed != seed) {
            *cache = Some(Rings::new(seed));
        }
        let rings = cache.as_mut().unwrap();
        let mut result = Vec::new();
        for p in &mut rings.positions {
            if !(x0 - 7..=x1 + 7).contains(&p.x) || !(z0 - 7..=z1 + 7).contains(&p.z) {
                continue;
            }
            let (x, z) = *p.found.get_or_insert_with(|| {
                let world = rings.terrain.get_or_insert_with(|| Terrain::new(seed));
                resolve(world, p.x, p.z, p.rng_seed)
            });
            if (x0..=x1).contains(&x) && (z0..=z1).contains(&z) {
                result.push((x, z));
            }
        }
        result
    })
}
