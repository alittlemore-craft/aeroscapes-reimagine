//! Post-placement checks in the 1.6.0 island preset. A missing result for a
//! supported set is a rejection, never a reason to show its original grid.
use super::{Basin, Terrain, airships, discovery, fossils, jigsaw, mineshafts, stops};
use crate::sites::{Legacy, SETS, Site};

pub type Point = [i32; 3];
const TREASURE: &str = "minecraft:buried_treasures";
const DUNGEON: &str = "philipsruins:ancient_dungeon";
const WHALES: &str = "hybrid_aquatic:whale_falls";

pub fn supports(set: &str) -> bool {
    stops::supports(set)
        || airships::supports(set)
        || fossils::supports(set)
        || jigsaw::supports(set)
        || matches!(
            set,
            TREASURE | DUNGEON | WHALES | mineshafts::SET | discovery::SET
        )
}

/// Conservative block distance between the grid marker and a relocated locator.
pub fn margin(set: &str) -> i32 {
    if jigsaw::supports(set) {
        jigsaw::margin(set)
    } else {
        32
    }
}

/// Sets backed by the shared Jigsaw model in this profile.
pub fn uses_jigsaw(set: &str) -> bool {
    jigsaw::supports(set)
}

/// Expose assembly size in the offline Java comparison as well as the locator.
pub fn jigsaw_start(world: &Terrain, site: Site) -> Option<(&'static str, Point, usize)> {
    if !jigsaw::supports(SETS[site.set].id) {
        return None;
    }
    jigsaw::predict(world, site.set, site.x >> 4, site.z >> 4)
}

/// Input is a grid hit from sites::candidates, in block coordinates.
pub fn predict(world: &Terrain, site: Site) -> Option<(&'static str, Point)> {
    let (cx, cz) = (site.x >> 4, site.z >> 4);
    let set = SETS[site.set].id;
    match set {
        discovery::SET => discovery::predict(world, site.set, cx, cz),
        mineshafts::SET => mineshafts::predict(world, cx, cz),
        TREASURE => treasure(world, cx, cz).map(|p| ("minecraft:buried_treasure", p)),
        DUNGEON => dungeon(world, cx, cz).map(|p| (DUNGEON, p)),
        WHALES => whale(world, cx, cz).map(|p| ("hybrid_aquatic:whale_fall", p)),
        _ if fossils::supports(set) => fossils::predict(world, set, cx, cz),
        _ if airships::supports(set) => airships::predict(world, set, cx, cz),
        _ if jigsaw::supports(set) => jigsaw_start(world, site).map(|(id, point, _)| (id, point)),
        _ => stops::predict(world, set, cx, cz),
    }
}

fn floor(raw: &stops::Chunk, x: i32, z: i32) -> Option<i32> {
    raw.blocks(x, z)
        .iter()
        .rposition(|&b| b == 1)
        .map(|i| i as i32 - 128)
}

fn treasure(world: &Terrain, cx: i32, cz: i32) -> Option<Point> {
    let (x, z) = (cx * 16 + 8, cz * 16 + 8);
    let y = floor(&stops::Chunk::new(world, cx, cz), x, z)?;
    if !(-64..=383).contains(&y) {
        return None;
    }
    // The eligibility check uses the unwarped ocean floor. The initial
    // piece is at Y=90 and moves during decoration, which we do not model.
    matches!(
        world.noise_biome(x, y & !3, z),
        "minecraft:beach"
            | "minecraft:snowy_beach"
            | "natures_spirit:tropical_shores"
            | "spawn:rocky_shore"
            | "terralith:gravel_beach"
            | "wetland_whimsy:marsh"
    )
    .then_some([x + 1, 90, z + 1])
}

fn dungeon(world: &Terrain, cx: i32, cz: i32) -> Option<Point> {
    // The pack removes the missing ancient_dungeon_6 entry. Each remaining
    // root has weight one and no child connectors.
    const SIZES: [[i32; 3]; 13] = [
        [7, 6, 7],
        [10, 7, 10],
        [9, 7, 10],
        [9, 7, 8],
        [9, 10, 10],
        [8, 6, 7],
        [8, 7, 9],
        [8, 7, 7],
        [8, 7, 8],
        [8, 6, 7],
        [8, 5, 10],
        [14, 8, 14],
        [7, 5, 7],
    ];
    let mut rng = Legacy::chunk(world.seed, cx, cz);
    let rotation = rng.next_int(4);
    let [w, h, d] = SIZES[rng.next_int(SIZES.len() as i32) as usize];
    let (dx, dz) = match rotation {
        0 => (w - 1, d - 1),
        1 => (1 - d, w - 1),
        2 => (1 - w, 1 - d),
        _ => (d - 1, 1 - w),
    };
    let (x, z) = (cx * 16, cz * 16);
    let [x0, z0, x1, z1] = [x + dx.min(0), z + dz.min(0), x + dx.max(0), z + dz.max(0)];
    let (a, b) = ((x0 + x1) / 2, (z0 + z1) / 2);
    let mut chunks = std::collections::HashMap::new();
    let mut column = |x: i32, z: i32| {
        let key = (x >> 4, z >> 4);
        *chunks
            .entry(key)
            .or_insert_with(|| stops::Chunk::new(world, key.0, key.1))
            .blocks(x, z)
    };
    let y = column(a, b).iter().rposition(|&v| v == 1)? as i32 - 128 - 12;
    if y - 4 < -128
        || y + h > 384
        || !stops::overworld(world.noise_biome(a & !3, (y + 1) & !3, b & !3))
    {
        return None;
    }
    for x in (x0..x1).step_by(4).chain([x1]) {
        for z in (z0..z1).step_by(4).chain([z1]) {
            let blocks = column(x, z);
            if blocks[(y + 127) as usize] != 1 || blocks[(y + 124) as usize] != 1 {
                return None;
            }
        }
    }
    Some([x0 + (x1 - x0 + 1) / 2, y + h / 2, z0 + (z1 - z0 + 1) / 2])
}

fn whale(world: &Terrain, cx: i32, cz: i32) -> Option<Point> {
    // The 1.6.0 registry produces a rotated empty jigsaw template for this
    // pool. Its two-block bounds are a start, not proof of a visible skeleton.
    let turn = Legacy::chunk(world.seed, cx, cz).next_int(4);
    let x = cx * 16 - i32::from(matches!(turn, 0 | 3));
    let z = cz * 16 - i32::from(matches!(turn, 0 | 1));
    let pool = Basin::at(&world.fields, x + 1, z + 1, false)?;
    let mut low = 384;
    let mut high = -128;
    for a in x..=x + 1 {
        for b in z..=z + 1 {
            let p = Basin::at(&world.fields, a, b, false)?;
            if p.key != pool.key || p.r >= 1. || p.level - 12. <= p.top {
                return None;
            }
            let chunk = stops::Chunk::new(world, a >> 4, b >> 4);
            let blocks = chunk.blocks(a, b);
            let mut floor = p.level as i32;
            if blocks[(floor + 128) as usize] != 2 {
                return None;
            }
            while f64::from(floor) > p.top - 2. && blocks[(floor + 128) as usize] == 2 {
                floor -= 1
            }
            if blocks[(floor + 128) as usize] != 1 {
                return None;
            }
            low = low.min(floor);
            high = high.max(floor);
        }
    }
    if high - low > 3 || high + 3 >= pool.level as i32 {
        return None;
    }
    matches!(
        world.noise_biome((x + 1) & !3, (high + 1) & !3, (z + 1) & !3),
        "hybrid_aquatic:cold_trench"
            | "hybrid_aquatic:deep_coral_reef"
            | "hybrid_aquatic:deep_warm_ocean"
            | "hybrid_aquatic:frozen_trench"
            | "hybrid_aquatic:lukewarm_trench"
            | "hybrid_aquatic:trench"
            | "hybrid_aquatic:tropical_deep_coral_reef"
            | "hybrid_aquatic:warm_trench"
            | "minecraft:deep_cold_ocean"
            | "minecraft:deep_frozen_ocean"
            | "minecraft:deep_lukewarm_ocean"
            | "minecraft:deep_ocean"
            | "spawn:deep_warm_ocean"
            | "terralith:deep_warm_ocean"
    )
    .then_some([x + 1, high + 2, z + 1])
}

#[cfg(test)]
mod tests {
    use super::*;

    // Java references are chunk starts before block placement. A structure can
    // be outside the starting chunk, or share a candidate with a rejected set.
    #[test]
    fn starts_match_server_ids_and_locators() {
        for (seed, cx, cz, id, point) in [
            (
                42,
                -23,
                -23,
                "aeroscapes_reimagine:survey_camp",
                [-357, 120, -364],
            ),
            (
                1,
                -48,
                55,
                "aeroscapes_reimagine:rescue_camp",
                [-764, 218, 891],
            ),
            (
                1,
                52,
                11,
                "aeroscapes_reimagine:airborne_derelict",
                [839, 205, 184],
            ),
            (
                42,
                47,
                -39,
                "cr_aero_structures:airballoon",
                [764, 271, -612],
            ),
            (
                42,
                120,
                -130,
                "aeroscapes_reimagine:landing_repair_bay",
                [1929, -8, -2069],
            ),
            (
                42,
                150,
                41,
                "aeroscapes_reimagine:tethered_airship",
                [2404, 186, 652],
            ),
            (
                42,
                243,
                -329,
                "sky_fauna:giant_sky_ray_fossil",
                [3896, 121, -5256],
            ),
            (
                42,
                54,
                128,
                "sky_fauna:giant_whale_fossil",
                [872, 122, 2056],
            ),
            (
                42,
                219,
                -331,
                "sky_fauna:long_necked_flyer_fossil",
                [3512, 120, -5288],
            ),
            (
                42,
                -156,
                -25,
                "minecraft:mineshaft_mesa",
                [-2490, 209, -394],
            ),
            (42, 29, -45, "minecraft:buried_treasure", [473, 90, -711]),
            (42, 24, -29, DUNGEON, [388, 153, -459]),
            (1, 32, -32, "hybrid_aquatic:whale_fall", [512, 120, -511]),
            (1, 26, -29, "hybrid_aquatic:whale_fall", [417, 126, -464]),
            (1, -16, -64, "minecraft:mineshaft", [-249, 160, -1018]),
            (
                -20261122,
                49,
                -64,
                "aeroscapes_reimagine:survey_camp",
                [795, -62, -1020],
            ),
            (-20261122, 63, -57, DUNGEON, [1005, 208, -915]),
            (42, 16, -35, "mvs:cart", [256, 160, -560]),
            (
                42,
                527,
                -600,
                "formationsoverworld:igloo",
                [8439, 215, -9591],
            ),
            (
                42,
                429,
                -993,
                "feur_extension_jungle:tree_stump",
                [6855, 0, -15880],
            ),
            (42, -7, 15, "formationsoverworld:well", [-111, -3, 240]),
            (
                -20261122,
                15,
                -62,
                "formationsoverworld:fountain",
                [256, 197, -986],
            ),
        ] {
            let set = SETS
                .iter()
                .position(|s| supports(s.id) && s.members.iter().any(|m| m.id == id))
                .unwrap();
            assert!(SETS[set].contains(seed, cx, cz));
            let site = Site {
                set,
                x: cx * 16 + 8,
                z: cz * 16 + 8,
            };
            assert_eq!(
                predict(&Terrain::new(seed), site),
                Some((id, point)),
                "{seed} {id}"
            );
        }
    }

    #[test]
    fn desert_rock_rejection_can_leave_an_empty_site_or_retry() {
        let set = SETS.iter().position(|s| s.id == discovery::SET).unwrap();
        let world = Terrain::new(42);
        for (cx, cz, expected) in [
            (
                1003,
                -3241,
                Some(("feur_extension_desert:redrock", [16048, 213, -51856])),
            ),
            (-3568, -3729, None),
            (1337, -3738, None),
            (-706, -3750, Some(("mvs:haystack", [-11296, 124, -60000]))),
            (
                2823,
                -3729,
                Some(("feur_extension_desert:rock", [45168, 106, -59664])),
            ),
        ] {
            assert!(SETS[set].contains(42, cx, cz));
            let site = Site {
                set,
                x: cx * 16 + 8,
                z: cz * 16 + 8,
            };
            assert_eq!(predict(&world, site), expected, "chunk {cx}, {cz}");
        }
    }

    #[test]
    fn rejects_grid_hit_without_support() {
        let set = SETS
            .iter()
            .position(|s| s.id == "aeroscapes_reimagine:island_stops")
            .unwrap();
        assert!(SETS[set].contains(42, -56, -64));
        assert!(
            predict(
                &Terrain::new(42),
                Site {
                    set,
                    x: -888,
                    z: -1016
                }
            )
            .is_none()
        );
    }
}
