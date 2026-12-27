//! AirborneExpeditionStructure checks deck altitude, the approach to a
//! mooring and each block within the hull's required flight space.
use super::{
    Terrain, VOID,
    stops::{Chunk, overworld},
};
use crate::sites::{Legacy, SETS};
use std::collections::HashMap;

type Point = [i32; 3];
const AERIAL: &str = "cr_aero_structures:cr_aero_structures";
const FLYING: &str = "aeroscapes_reimagine:airborne_expeditions";
const TETHERED: &str = "aeroscapes_reimagine:tethered_airships";

pub(crate) fn supports(set: &str) -> bool {
    matches!(set, FLYING | TETHERED | AERIAL)
}

pub(crate) fn predict(
    world: &Terrain,
    set: &str,
    cx: i32,
    cz: i32,
) -> Option<(&'static str, Point)> {
    if set == AERIAL {
        return aerial(world, cx, cz);
    }
    // The first piece locator is the center of the saved box, not the deck origin.
    let (id, site) = find(world, set, cx, cz)?;
    let (min, max) = site.bounds(piece(id)?, 0);
    Some((
        id,
        std::array::from_fn(|i| min[i] + (max[i] - min[i] + 1) / 2),
    ))
}

// Create Aeronautics vessels use a single, unrotated template. AerialStructure
// moves its lower corner to the first clear floor before checking its biome.
fn aerial(world: &Terrain, cx: i32, cz: i32) -> Option<(&'static str, Point)> {
    let mut sky = Sky {
        world,
        chunks: HashMap::new(),
    };
    let (x, z) = (cx * 16 + 8, cz * 16 + 8);
    let first = 144 + Legacy::chunk(world.seed, cx, cz).next_int(145);
    let members = SETS
        .iter()
        .find(|s| s.id == AERIAL)?
        .order(world.seed, cx, cz);
    for id in members {
        let [width, height, length] = match id {
            "cr_aero_structures:airship" => [27, 19, 12],
            "cr_aero_structures:airballoon" => [9, 17, 9],
            "cr_aero_structures:pillager_airship" => [17, 25, 34],
            "cr_aero_structures:pillager_airballoon" => [10, 20, 17],
            _ => continue,
        };
        for y in [first, 288, 144, 216] {
            let limits = (
                [x - 3, y - 3, z - 3],
                [x + width + 2, y + height + 2, z + length + 2],
            );
            if !sky.clear(limits) {
                continue;
            }
            if aerial_biome(world.noise_biome(x, y & !3, z)) {
                return Some((id, [x + width / 2, y + height / 2, z + length / 2]));
            }
            break;
        }
    }
    None
}

fn aerial_biome(id: &str) -> bool {
    matches!(
        id,
        VOID | "minecraft:badlands"
            | "minecraft:bamboo_jungle"
            | "minecraft:birch_forest"
            | "minecraft:dark_forest"
            | "minecraft:desert"
            | "minecraft:flower_forest"
            | "minecraft:forest"
            | "minecraft:frozen_peaks"
            | "minecraft:grove"
            | "minecraft:jagged_peaks"
            | "minecraft:jungle"
            | "minecraft:mangrove_swamp"
            | "minecraft:meadow"
            | "minecraft:old_growth_pine_taiga"
            | "minecraft:old_growth_spruce_taiga"
            | "minecraft:plains"
            | "minecraft:snowy_plains"
            | "minecraft:snowy_slopes"
            | "minecraft:snowy_taiga"
            | "minecraft:sparse_jungle"
            | "minecraft:stony_peaks"
            | "minecraft:swamp"
            | "minecraft:taiga"
            | "minecraft:windswept_forest"
            | "minecraft:windswept_gravelly_hills"
            | "minecraft:windswept_hills"
    )
}

fn find(world: &Terrain, set: &str, cx: i32, cz: i32) -> Option<(&'static str, Site)> {
    if !supports(set) {
        return None;
    }
    let mut sky = Sky {
        world,
        chunks: HashMap::new(),
    };
    let (x, z) = (cx * 16 + 8, cz * 16 + 8);
    let mut rng = Legacy::chunk(world.seed, cx, cz);
    let facing = rng.next_int(4);
    let members = SETS.iter().find(|s| s.id == set)?.order(world.seed, cx, cz);
    if set == TETHERED {
        let id = *members.first()?;
        for dx in [-4, 0, 4] {
            for dz in [-4, 0, 4] {
                let (x, z) = (x + dx, z + dz);
                let y = sky.floor(x, z);
                let origin = [x, y, z];
                if !(85..=265).contains(&y) || !sky.allowed(origin) {
                    continue;
                }
                for turn in 0..4 {
                    let site = Site {
                        origin,
                        facing: facing + turn,
                    };
                    if sky.ledge(site) && sky.clear(site.bounds([-10, 2, 8, 10, 28, 36], 0)) {
                        return Some((id, site));
                    }
                }
            }
        }
        return None;
    }
    let first = 155 + rng.next_int(100);
    for id in members {
        // Every member starts from the same chunk RNG state. Once a clear
        // height is found, an invalid biome advances to the next member.
        for y in [first, 252, 282] {
            let site = Site {
                origin: [x, y, z],
                facing,
            };
            let flight = match id {
                "aeroscapes_reimagine:airborne_derelict" => {
                    site.bounds([-10, -6, -12, 10, 20, 16], 0)
                }
                "aeroscapes_reimagine:observation_balloon" => {
                    site.bounds([-8, -4, -8, 8, 20, 8], 0)
                }
                _ => site.bounds(piece(id)?, 3),
            };
            if sky.clear(flight) {
                if sky.allowed(site.origin) {
                    return Some((id, site));
                }
                break;
            }
        }
    }
    None
}

// Inclusive min and max in ship coordinates, before rotation.
fn piece(id: &str) -> Option<[i32; 6]> {
    Some(match id.strip_prefix("aeroscapes_reimagine:")? {
        "airborne_derelict" => [-6, -4, -11, 6, 17, 14],
        "observation_balloon" => [-5, -2, -5, 5, 17, 5],
        "tethered_airship" => [-6, 0, -2, 6, 25, 34],
        "cargo_barge" => [-7, -3, -12, 7, 14, 12],
        "cliff_skiff" => [-3, -2, -9, 4, 13, 8],
        "salvage_tug" => [-5, -3, -13, 5, 16, 12],
        "survey_catamaran" => [-6, -2, -11, 6, 14, 11],
        "mail_cutter" => [-4, -2, -14, 3, 15, 11],
        "passenger_ferry" => [-7, -2, -9, 7, 14, 10],
        "weather_ship" => [-5, -3, -5, 5, 21, 8],
        "glasshouse_carrier" => [-7, -3, -10, 7, 14, 11],
        _ => return None,
    })
}

#[derive(Clone, Copy)]
struct Site {
    origin: Point,
    facing: i32,
}

impl Site {
    fn pos(self, x: i32, y: i32, z: i32) -> Point {
        let [a, b, c] = self.origin;
        let (fx, fz) = [(0, -1), (1, 0), (0, 1), (-1, 0)][(self.facing & 3) as usize];
        [a + z * fx + x * fz, b + y, c + z * fz - x * fx]
    }

    fn bounds(self, [x, y, z, u, v, w]: [i32; 6], pad: i32) -> (Point, Point) {
        let a = self.pos(x, y, z);
        let b = self.pos(u, v, w);
        (
            std::array::from_fn(|i| a[i].min(b[i]) - pad),
            std::array::from_fn(|i| a[i].max(b[i]) + pad),
        )
    }
}

struct Sky<'a> {
    world: &'a Terrain,
    chunks: HashMap<(i32, i32), Chunk<'a>>,
}

impl Sky<'_> {
    fn allowed(&self, [x, y, z]: Point) -> bool {
        let id = self.world.noise_biome(x & !3, y & !3, z & !3);
        id == VOID || overworld(id)
    }

    fn blocks(&mut self, x: i32, z: i32) -> &[u8; 512] {
        let (cx, cz) = (x >> 4, z >> 4);
        self.chunks
            .entry((cx, cz))
            .or_insert_with(|| Chunk::new(self.world, cx, cz))
            .blocks(x, z)
    }

    fn floor(&mut self, x: i32, z: i32) -> i32 {
        self.blocks(x, z)
            .iter()
            .rposition(|&v| v == 1)
            .map_or(-129, |i| i as i32 - 128)
    }

    fn clear(&mut self, ([a, b, c], [u, v, w]): (Point, Point)) -> bool {
        if b < -128 || v >= 384 {
            return false;
        }
        (a..=u).all(|x| {
            (c..=w).all(|z| {
                self.blocks(x, z)[(b + 128) as usize..=(v + 128) as usize]
                    .iter()
                    .all(|&block| block == 0)
            })
        })
    }

    fn ledge(&mut self, site: Site) -> bool {
        let y = site.origin[1];
        let mut floor = |x, z| {
            let [a, _, b] = site.pos(x, 0, z);
            self.floor(a, b)
        };
        [-1, 1].into_iter().all(|x| {
            [-2, 1]
                .into_iter()
                .all(|z| (y - 1..=y).contains(&floor(x, z)))
        }) && [-2, 0, 2].into_iter().all(|x| floor(x, 5) <= y - 6)
            && self.clear(site.bounds([-2, 1, -2, 2, 10, 8], 0))
    }
}
