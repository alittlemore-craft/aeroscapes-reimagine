//! Spawn resolves one island per fresh world. The search follows square
//! perimeters in chunk space around a point in the 7,000 to 12,000 block band.
use super::{Basin, Terrain, stops::Chunk};
use crate::sites::{DODO_BIOMES, Legacy, SETS};
use std::{cell::Cell, collections::HashMap, f64::consts::TAU};

type Pos = (i32, i32);
type Tile = [(i32, bool); 256];

thread_local! {
    static CACHE: Cell<Option<(i64, Option<Pos>)>> = const { Cell::new(None) };
}

pub(crate) fn find(seed: i64, [x0, z0, x1, z1]: [i32; 4]) -> Option<Pos> {
    let mut rng = Legacy::new(seed.wrapping_add(123456789));
    let angle = rng.next_double() * TAU;
    let radius = 7000. + rng.next_double() * 5000.;
    let ox = (angle.cos() * radius) as i32 >> 4;
    let oz = (angle.sin() * radius) as i32 >> 4;
    if !(x0 - 128..=x1 + 128).contains(&ox) || !(z0 - 128..=z1 + 128).contains(&oz) {
        return None;
    }
    CACHE
        .with(|cache| {
            if let Some((key, found)) = cache.get()
                && key == seed
            {
                return found;
            }
            let found = search(seed, ox, oz);
            cache.set(Some((seed, found)));
            found
        })
        .filter(|(x, z)| (x0..=x1).contains(x) && (z0..=z1).contains(z))
}

fn search(seed: i64, ox: i32, oz: i32) -> Option<Pos> {
    let monuments = SETS
        .iter()
        .find(|s| s.id == "minecraft:ocean_monuments")
        .unwrap();
    let world = Terrain::new(seed);
    let mut tiles = HashMap::new();
    for r in 0i32..=128 {
        for dx in -r..=r {
            let step = if dx.abs() == r { 1 } else { (2 * r) as usize };
            for dz in (-r..=r).step_by(step) {
                let (cx, cz) = (ox + dx, oz + dz);
                if monuments.in_bounds(seed, [cx - 8, cz - 8, cx + 8, cz + 8]) {
                    continue;
                }
                let (x, z) = (cx * 16 + 8, cz * 16 + 8);
                let Some(pool) = Basin::at(&world.fields, x, z, false) else {
                    continue;
                };
                if pool.r >= 1. || pool.top >= pool.level {
                    continue;
                }
                let sea = pool.level as i32;
                // The pack also accepts the underlying ocean family beneath a
                // modded surface biome. All non-frozen deep families qualify.
                let deep = pool.level - pool.top >= 30.
                    && world.climate.sample64(x, sea & !3, z)[0] >= -0.45;
                if !deep && !DODO_BIOMES.contains(&world.noise_biome(x, (sea + 1) & !3, z)) {
                    continue;
                }
                if clear(&world, &mut tiles, x, z, sea) {
                    return Some((cx, cz));
                }
            }
        }
    }
    None
}

// Save only each top block and bed test for overlapping windows.
fn tile(world: &Terrain, left: i32, front: i32) -> Box<Tile> {
    let chunk = Chunk::new(world, left >> 4, front >> 4);
    Box::new(std::array::from_fn(|i| {
        let blocks = chunk.blocks(left + (i % 16) as i32, front + (i / 16) as i32);
        let Some(top) = blocks.iter().rposition(|&b| b != 0) else {
            return (i32::MIN, false);
        };
        let bed = blocks[top] == 2 && blocks[..top].iter().rev().find(|&&b| b != 2) == Some(&1);
        (top as i32 - 128, bed)
    }))
}

fn clear(world: &Terrain, tiles: &mut HashMap<Pos, Box<Tile>>, x: i32, z: i32, sea: i32) -> bool {
    const WATER: i32 = 68;
    const CLEAR: i32 = 108;
    // Reject dry edges before building the dense clearance window.
    for a in [-68, -62, -48, -28, 0, 28, 48, 62, 68] {
        let b = f64::from(WATER * WATER - a * a).sqrt() as i32;
        for dz in [-b, b] {
            if !Basin::at(&world.fields, x + a, z + dz, false)
                .is_some_and(|p| p.r < 1. && p.top < f64::from(sea) && p.level == f64::from(sea))
            {
                return false;
            }
        }
    }
    let distance = |u: i32, v: i32| (u - x) * (u - x) + (v - z) * (v - z);
    for left in ((x - CLEAR) & !15..=x + CLEAR).step_by(16) {
        for front in ((z - CLEAR) & !15..=z + CLEAR).step_by(16) {
            if distance(x.clamp(left, left + 15), z.clamp(front, front + 15)) > CLEAR * CLEAR {
                continue;
            }
            let tile = tiles
                .entry((left, front))
                .or_insert_with(|| tile(world, left, front));
            for dx in 0..16 {
                for dz in 0..16 {
                    let d = distance(left + dx, front + dz);
                    let (top, bed) = tile[(dz * 16 + dx) as usize];
                    if (d <= CLEAR * CLEAR && top > sea)
                        || (d <= WATER * WATER && (top != sea || !bed))
                    {
                        return false;
                    }
                }
            }
        }
    }
    true
}
