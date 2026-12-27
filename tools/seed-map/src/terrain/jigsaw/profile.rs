//! Post-load registry data. Keep masks compressed until a terrain rule needs them.
use super::Point;
use flate2::read::GzDecoder;
use serde_json::Value;
use std::{
    collections::{HashMap, HashSet},
    io::{BufRead, BufReader, Read},
    sync::{LazyLock, OnceLock},
};

pub(super) struct Rule {
    pub biomes: Vec<&'static str>,
    pub config: Value,
}

pub(super) struct Entry {
    pub template: &'static str,
    pub weight: i32,
    pub kind: &'static str,
    pub projected: bool,
    pub delta: i32,
    pub priority: bool,
}

pub(super) struct Pool {
    pub fallback: &'static str,
    pub entries: Vec<Entry>,
}

pub(super) struct Joint {
    pub pos: Point,
    pub orientation: &'static str,
    pub rollable: bool,
    pub name: &'static str,
    pub target: &'static str,
    pub pool: &'static str,
    pub selection: i32,
    pub placement: i32,
}

#[derive(Default)]
pub(super) struct Template {
    pub size: Point,
    pub joints: Vec<Joint>,
    rle: &'static str,
    blocks: OnceLock<Vec<u8>>,
}

impl Template {
    pub fn mask(&self) -> &[u8] {
        self.blocks.get_or_init(|| {
            let len = self.size.iter().product::<i32>() as usize;
            let mut mask = Vec::with_capacity(len);
            for run in self.rle.as_bytes().as_chunks::<6>().0 {
                let n = u32::from_str_radix(std::str::from_utf8(run).unwrap(), 16).unwrap();
                mask.resize(mask.len() + (n >> 8) as usize, n as u8);
            }
            assert_eq!(mask.len(), len);
            mask
        })
    }
}

#[derive(Default)]
pub(super) struct Profile {
    pub rules: HashMap<&'static str, Rule>,
    pub pools: HashMap<&'static str, Pool>,
    pub templates: HashMap<&'static str, Template>,
}

const DATA: &[u8] = include_bytes!("../../../data/jigsaw-1.6.0.tsv.gz");

// The filter menu only needs the index at the start of the stream.
// Pool geometry is decoded on a search worker when first requested.
pub(super) static INDEX: LazyLock<HashSet<String>> = LazyLock::new(|| {
    BufReader::new(GzDecoder::new(DATA))
        .lines()
        .map(|s| s.unwrap())
        .map_while(|s| s.strip_prefix("set\t").map(str::to_owned))
        .collect()
});

static RAW: LazyLock<String> = LazyLock::new(|| {
    let mut text = String::new();
    GzDecoder::new(DATA).read_to_string(&mut text).unwrap();
    text
});

pub(super) static PROFILE: LazyLock<Profile> = LazyLock::new(|| {
    let mut data = Profile::default();
    let num = |v: &str| v.parse::<i32>().unwrap();
    for line in RAW.lines() {
        let mut fields = line.split('\t');
        let tag = fields.next().unwrap();
        let key = fields.next().unwrap();
        let mut value = || fields.next().unwrap();
        match tag {
            "set" => {
                assert!(INDEX.contains(key));
            }
            "pool" => {
                data.pools.insert(
                    key,
                    Pool {
                        fallback: value(),
                        entries: vec![],
                    },
                );
            }
            "entry" => data.pools.get_mut(key).unwrap().entries.push(Entry {
                weight: num(value()),
                template: value(),
                kind: value(),
                projected: match value() {
                    "terrain_matching" => true,
                    "rigid" => false,
                    _ => panic!("unknown projection in {key}"),
                },
                delta: num(value()),
                priority: num(value()) != 0,
            }),
            "template" => {
                data.templates.insert(
                    key,
                    Template {
                        size: [num(value()), num(value()), num(value())],
                        ..Default::default()
                    },
                );
            }
            "joint" => data.templates.get_mut(key).unwrap().joints.push(Joint {
                pos: [num(value()), num(value()), num(value())],
                orientation: value(),
                rollable: value() == "rollable",
                name: value(),
                target: value(),
                pool: value(),
                selection: num(value()),
                placement: num(value()),
            }),
            "mask" => data.templates.get_mut(key).unwrap().rle = value(),
            "rule" => {
                let mut biomes: Vec<_> = value().split(',').collect();
                biomes.sort_unstable();
                data.rules.insert(
                    key,
                    Rule {
                        biomes,
                        config: serde_json::from_str(value()).unwrap(),
                    },
                );
            }
            _ => panic!("invalid record {tag}"),
        }
    }
    data
});

#[cfg(test)]
mod tests {
    use super::*;
    use crate::sites::SETS;

    #[test]
    fn exported_graph_covers_the_measured_sets() {
        assert_eq!(INDEX.len(), 82);
        assert_eq!(PROFILE.rules.len(), 179);
        for id in INDEX.iter().map(String::as_str) {
            let set = SETS.iter().find(|set| set.id == id).unwrap();
            for m in set.members {
                let rule = &PROFILE.rules[m.id];
                let mut config = &rule.config;
                assert!(!rule.biomes.is_empty());
                while let Some(delegate) = config.get("delegate") {
                    config = delegate;
                }
                assert_eq!(config["type"], "minecraft:jigsaw");
                let pool = &PROFILE.pools[config["start_pool"].as_str().unwrap()];
                assert!(!pool.entries.is_empty());
            }
        }
        for pool in PROFILE.pools.values() {
            assert!(PROFILE.pools.contains_key(pool.fallback));
            for entry in &pool.entries {
                assert!(entry.weight > 0);
                let template = &PROFILE.templates[entry.template];
                assert_eq!(template.rle.len() % 6, 0);
                assert_eq!(
                    template.mask().len(),
                    template.size.iter().product::<i32>() as usize
                );
                for joint in &template.joints {
                    assert!((0..3).all(|i| (0..template.size[i]).contains(&joint.pos[i])));
                }
            }
        }
    }
}
