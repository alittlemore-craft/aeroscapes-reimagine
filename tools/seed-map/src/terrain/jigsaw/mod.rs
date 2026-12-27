//! Jigsaw starts use one seed stream per attempt. Set retries and pool aliases
//! have their own streams. Template checks operate on the completed assembly.
mod aliases;
mod assembly;
mod piece;
mod profile;
mod special;
mod terrain;
use super::{
    Terrain,
    area::{Area, rotate},
    discovery,
    noise::mix,
    starts::Point,
    tree,
};
use crate::sites::{Legacy, SETS};
use piece::Piece;
use profile::{Entry, Joint, PROFILE, Pool};
use serde_json::Value;
use std::{collections::HashMap, sync::LazyLock};

pub(super) fn supports(set: &str) -> bool {
    profile::INDEX.contains(set)
}

// The start joint may sit at either edge of the template. The first piece's
// center can travel half a span from it, plus any horizontal terrain search.
pub(super) fn margin(set: &str) -> i32 {
    static MARGINS: LazyLock<HashMap<&str, i32>> = LazyLock::new(|| {
        SETS.iter()
            .filter(|s| supports(s.id))
            .map(|s| {
                let size = s
                    .members
                    .iter()
                    .map(|member| {
                        let mut cfg = &PROFILE.rules[member.id].config;
                        let mut extra = 0;
                        while let Some(inner) = cfg.get("delegate") {
                            if let Some(check) = cfg["terrain_check"].as_str() {
                                extra = match check {
                                    "anchored_buried" => 128,
                                    "discovery_dry_shelter" => 24,
                                    "level_site" | "grounded_surface" => 32,
                                    _ if terrain::underground(check) => 32,
                                    _ => 0,
                                };
                            }
                            cfg = inner;
                        }
                        let pool = &PROFILE.pools[cfg["start_pool"].as_str().unwrap()];
                        let span = pool
                            .entries
                            .iter()
                            .map(|entry| {
                                let [x, _, z] = PROFILE.templates[entry.template].size;
                                x.max(z)
                            })
                            .max()
                            .unwrap();
                        (8 + span / 2 + extra).min(136)
                    })
                    .max()
                    .unwrap();
                (s.id, size)
            })
            .collect()
    });
    MARGINS[set]
}

pub(super) fn predict(
    world: &Terrain,
    set: usize,
    cx: i32,
    cz: i32,
) -> Option<(&'static str, Point, usize)> {
    let area = Area::new(world);
    SETS[set]
        .order(world.seed, cx, cz)
        .into_iter()
        .find_map(|id| {
            generate(&area, id, [cx, cz]).map(|pieces| (id, pieces[0].locator(), pieces.len()))
        })
}

fn number(val: &Value) -> i32 {
    val.as_i64().unwrap() as i32
}

fn generate(area: &Area<'_>, id: &str, [cx, cz]: [i32; 2]) -> Option<Vec<Piece>> {
    let seed = area.world.seed;
    let rule = &PROFILE.rules[id];
    let mut config = &rule.config;
    let mut check = "native";
    let mut range = None;
    while let Some(inner) = config.get("delegate") {
        match config["type"].as_str()? {
            "aeroscapes_reimagine:supported" => {
                check = config["terrain_check"].as_str().unwrap_or("floor");
                if let Some(chance) = config["placement_chance"].as_f64() {
                    let chunk = cx as u32 as u64 | ((cz as u32 as u64) << 32);
                    let draw = mix(mix(seed as u64 ^ 0x2c2d225c3bd23100) ^ chunk);
                    if (draw >> 40) as f32 / 16_777_216.0 >= chance as f32 {
                        return None;
                    }
                }
            }
            "lithostitched:delegating" => {
                range = Some(&config["spawn_condition"]["permitted_range"])
            }
            "aeroscapes_reimagine:aerial" => check = "aerial",
            "aeroscapes_reimagine:root_supported" => check = "root_supported",
            ty => panic!("unexpected wrapper {ty}"),
        }
        config = inner;
    }
    let mut rng = Legacy::chunk(seed, cx, cz);
    let start = &config["start_height"];
    let y = if let Some(value) = start.get("absolute") {
        number(value)
    } else {
        let lo = number(&start["min_inclusive"]["absolute"]);
        lo + rng.next_int(number(&start["max_inclusive"]["absolute"]) - lo + 1)
    };
    let start = [cx * 16, y, cz * 16];
    let aliases = aliases::resolve(&config["pool_aliases"], seed, start);
    let rotation = rng.next_int(4);
    let key = config["start_pool"].as_str()?;
    let pool = &PROFILE.pools[aliases.get(key).copied().unwrap_or(key)];
    let mut slot = rng.next_int(pool.entries.iter().map(|v| v.weight).sum());
    let entry = pool.entries.iter().find(|e| {
        slot -= e.weight;
        slot < 0
    })?;
    if entry.kind == "empty" {
        return None;
    }
    let offset = if let Some(name) = config["start_jigsaw_name"].as_str() {
        let joint = assembly::shuffled_joints(entry.template, &mut rng)
            .into_iter()
            .find(|j| j.name == name)?;
        rotate(joint.pos, rotation)
    } else {
        [0; 3]
    };
    let mut root = entry.piece(std::array::from_fn(|i| start[i] - offset[i]), rotation);
    let b = root.bounds;
    // The stub uses Java division toward zero. The locator rounds up from the minimum.
    let x = (b[0] + b[3]) / 2;
    let z = (b[2] + b[5]) / 2;
    let grade = match config["project_start_to_heightmap"].as_str() {
        None => root.origin[1],
        Some(map) => {
            let mut ground = if map == "OCEAN_FLOOR_WG" {
                area.floor(x, z)
            } else {
                area.surface(x, z)
            };
            if check == "template_seabed" {
                ground = special::seabed_floor(area, x, z, ground);
            }
            y + ground
        }
    };
    let dy = grade - b[1] - root.delta;
    root.origin[1] += dy;
    root.bounds[1] += dy;
    root.bounds[4] += dy;
    let pad = &config["dimension_padding"];
    let padding = ["bottom", "top"]
        .map(|side| pad.as_i64().or_else(|| pad[side].as_i64()).unwrap_or(0) as i32);
    if !pad.is_null() && (root.bounds[1] < -128 + padding[0] || root.bounds[4] > 384 - padding[1]) {
        return None;
    }
    let y = grade + offset[1];
    let stub = [x, y, z];
    if range.is_some_and(|v| !(number(&v[0])..=number(&v[1])).contains(&y)) {
        return None;
    }
    if !matches!(check, "template_seabed" | "aerial") {
        let biome = if terrain::underground(check) {
            area.world
                .deferred_biome(&mut tree::Search::default(), x & !3, y & !3, z & !3)
        } else {
            area.biome(x, y, z)
        };
        rule.biomes.binary_search(&biome).ok()?;
    }
    let opts = assembly::Options {
        center: stub,
        distance: number(&config["max_distance_from_center"]),
        depth: number(&config["size"]),
        padding,
        expand: config["use_expansion_hack"].as_bool()?,
        aliases: &aliases,
    };
    let mut pieces = assembly::assemble(area, &mut rng, root, &opts);
    let accepted = match check {
        "native" => true,
        "template_surface" | "template_seabed" | "aerial" | "root_supported" => {
            special::accepts(area, id, check, &mut pieces, stub, &mut rng, &rule.config)
        }
        _ => terrain::accepts(area, id, check, &mut pieces, stub, [cx, cz]),
    };
    accepted.then_some(pieces)
}

fn discovery_check(area: &Area<'_>, check: &str, pieces: &[Piece]) -> bool {
    let root = pieces[0];
    let bounds = pieces.iter().fold(
        [i32::MAX, i32::MAX, i32::MIN, i32::MIN],
        |[x0, z0, x1, z1], piece| {
            let [a, _, b, c, _, d] = piece.bounds;
            [x0.min(a), z0.min(b), x1.max(c), z1.max(d)]
        },
    );
    let columns = pieces.iter().flat_map(|piece| {
        piece.blocks().filter_map(move |(p, flags)| {
            if flags & 0x20 == 0 {
                return None;
            }
            let door = (flags & 31) >> 2;
            let flags = if door == 0 {
                flags & 3
            } else {
                (flags & 3) | ((1 + (door - 1 + piece.rotation as u8) % 4) << 2)
            };
            Some((p, flags, piece.projected, piece.origin[1]))
        })
    });
    discovery::support::accepts_layout(area, check, root.bounds[1] + root.delta, bounds, columns)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn assembled_starts_match_structure_starts_stage() {
        // Check a named origin, nested pool aliases, relocation and the aerial RNG.
        for (seed, key, cx, cz, id, point, count) in [
            (
                -20261122,
                "minecraft:ancient_cities",
                38,
                40,
                "minecraft:ancient_city",
                [608, 89, 652],
                32,
            ),
            (
                42,
                "minecraft:trial_chambers",
                -15,
                -22,
                "minecraft:trial_chambers",
                [-215, 185, -327],
                230,
            ),
            (
                42,
                "minecraft:trial_chambers",
                28,
                38,
                "minecraft:trial_chambers",
                [457, 73, 599],
                264,
            ),
            (
                -20261122,
                "skyvillages:skyvillage",
                14,
                4,
                "skyvillages:skyvillage",
                [231, 313, 57],
                40,
            ),
            (
                1,
                "philipsruins:ocean_fortress_main",
                16,
                -138,
                "philipsruins:ocean_fortress",
                [277, -65, -2219],
                4,
            ),
        ] {
            let index = SETS.iter().position(|s| s.id == key).unwrap();
            assert!(SETS[index].contains(seed, cx, cz));
            assert_eq!(
                predict(&Terrain::new(seed), index, cx, cz),
                Some((id, point, count))
            );
            let margin = margin(key);
            assert!(
                (point[0] - cx * 16 - 8).abs() <= margin
                    && (point[2] - cz * 16 - 8).abs() <= margin
            );
        }
    }

    #[test]
    fn village_counts_only_pieces_connected_to_the_castle() {
        let index = SETS
            .iter()
            .position(|s| s.id == "terralith:rare_village")
            .unwrap();
        assert!(SETS[index].contains(-20261122, 236, 523));
        assert_eq!(
            predict(&Terrain::new(-20261122), index, 236, 523),
            Some(("terralith:fortified_village", [3761, 209, 8381], 38))
        );
    }

    #[test]
    fn fortress_needs_a_valid_site() {
        let index = SETS
            .iter()
            .position(|s| s.id == "philipsruins:ocean_fortress_main")
            .unwrap();
        assert!(SETS[index].contains(1, 5, -58));
        assert_eq!(predict(&Terrain::new(1), index, 5, -58), None);
    }
}
