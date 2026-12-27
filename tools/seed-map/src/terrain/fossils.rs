//! Sky Fauna 0.1.0.alpha.8 fossil placement with the pack's large-island predicate.
use super::{Terrain, analytic, stops};
use crate::sites::Legacy;
use std::collections::HashMap;

const WHALE: &str = "sky_fauna:giant_whale_fossil";
const RAY: &str = "sky_fauna:giant_sky_ray_fossil";
const FLYER: &str = "sky_fauna:long_necked_flyer_fossil";

// The lowest bone of each occupied XZ column, in FossilShape footprint order.
// Three signed bytes per column (local X, Y, Z), whale then ray then flyer.
const BONES: &[u8; (790 + 1028 + 581) * 3] = include_bytes!("../../data/fossils-1.6.0.bin");

pub(crate) fn supports(set: &str) -> bool {
    matches!(set, WHALE | RAY | FLYER)
}

pub(crate) fn predict(
    world: &Terrain,
    set: &str,
    cx: i32,
    cz: i32,
) -> Option<(&'static str, [i32; 3])> {
    let (id, height, footprint) = match set {
        WHALE => (WHALE, 13, &BONES[..790 * 3]),
        RAY => (RAY, 5, &BONES[790 * 3..(790 + 1028) * 3]),
        FLYER => (FLYER, 9, &BONES[(790 + 1028) * 3..]),
        _ => return None,
    };
    let (x, z) = (cx * 16 + 8, cz * 16 + 8);
    let island = analytic::large(world.fields.layout, x, z)?;
    let shape = island.shape;
    if !island.superlarge || shape.cap <= (1.0 - 0.84) * 3.0 {
        return None;
    }
    // OCEAN_FLOOR_WG scans solid blocks only. Global sea level is below build height.
    let mut chunks = HashMap::new();
    let mut surface = |a: i32, b: i32| {
        let key = (a >> 4, b >> 4);
        let raw = chunks
            .entry(key)
            .or_insert_with(|| stops::Chunk::new(world, key.0, key.1));
        raw.blocks(a, b)
            .iter()
            .rposition(|&block| block == 1)
            .map_or(-129, |i| i as i32 - 128)
    };
    let top = surface(x, z);
    let anchor = top + 1;
    if top < -122
        || anchor + height >= 384
        || f64::from(top) <= shape.bottom
        || (f64::from(top) - shape.top).abs() > 18.
    {
        return None;
    }
    let initial = Legacy::chunk(world.seed, cx, cz).next_int(4);
    'turn: for turn in 0..4 {
        let (fx, fz) = [(0, -1), (1, 0), (0, 1), (-1, 0)][((initial + turn) & 3) as usize];
        let mut column = |dx: i32, dz: i32| surface(x + dz * fx - dx * fz, z + dz * fz + dx * fx);
        if id == WHALE
            && [-42, 39, -21, 20]
                .into_iter()
                .any(|d| (column(0, d) - top).abs() > 6)
        {
            continue;
        }
        let mut base = anchor;
        let mut limit = anchor + 6;
        for offset in footprint.as_chunks::<3>().0 {
            let [dx, dy, dz] = offset.map(|b| i32::from(b as i8));
            let y = column(dx, dz);
            if (y - top).abs() > 6 {
                continue 'turn;
            }
            if id != WHALE {
                base = base.max(y + 1 - dy);
                if dy == 0 {
                    limit = limit.min(y + 7);
                }
                if base > limit {
                    continue 'turn;
                }
            }
        }
        if base + height >= 384 {
            continue;
        }
        // The structure tests the generation stub at the origin. The locator
        // is the center of the bounding box, which extends six blocks below it.
        let biome = world.noise_biome(x, base & !3, z);
        let locator = [x, base - 6 + (height + 7) / 2, z];
        return stops::overworld(biome).then_some((id, locator));
    }
    None
}
