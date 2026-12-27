use super::{Legacy, Point};
use serde_json::Value;
use std::collections::HashMap;

type Aliases = HashMap<&'static str, &'static str>;

pub(super) fn resolve(bindings: &'static Value, seed: i64, position: Point) -> Aliases {
    let mut aliases = HashMap::new();
    if let Some(bindings) = bindings.as_array() {
        // PoolAliasLookup forks a fresh positional RNG before heightmap projection.
        // Mth.getSeed performs the X multiplication as a Java int, Z as a long.
        let [x, y, z] = position;
        let key =
            i64::from(x.wrapping_mul(3_129_871)) ^ (i64::from(z) * 116_129_781) ^ i64::from(y);
        let hash = key
            .wrapping_mul(key)
            .wrapping_mul(42_317_861)
            .wrapping_add(key.wrapping_mul(11))
            >> 16;
        let mut rng = Legacy::new(Legacy::new(seed).next_long() ^ hash);
        apply(bindings, &mut rng, &mut aliases);
    }
    aliases
}

fn apply(bindings: &'static [Value], rng: &mut Legacy, aliases: &mut Aliases) {
    for binding in bindings {
        let target = match binding["type"].as_str().unwrap() {
            "minecraft:direct" => Some(&binding["target"]),
            "minecraft:random" => choose(&binding["targets"], rng),
            "minecraft:random_group" => {
                if let Some(group) = choose(&binding["groups"], rng) {
                    apply(group.as_array().unwrap(), rng, aliases);
                }
                continue;
            }
            kind => unreachable!("unsupported pool alias type {kind}"),
        };
        if let Some(target) = target {
            // Lithostitched keeps the last binding when an alias occurs twice.
            aliases.insert(binding["alias"].as_str().unwrap(), target.as_str().unwrap());
        }
    }
}

fn choose(entries: &'static Value, rng: &mut Legacy) -> Option<&'static Value> {
    let entries = entries.as_array().unwrap();
    let weight = |entry: &Value| entry["weight"].as_i64().unwrap() as i32;
    let total = entries.iter().map(weight).sum();
    if total == 0 {
        return None;
    }
    let mut draw = rng.next_int(total);
    for entry in entries {
        draw -= weight(entry);
        if draw < 0 {
            return Some(&entry["data"]);
        }
    }
    unreachable!()
}
