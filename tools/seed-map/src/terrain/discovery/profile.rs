use super::Point;
use std::{collections::HashMap, sync::LazyLock};

pub(super) struct Entry {
    pub template: &'static str,
    pub size: Point,
    pub delta: i32,
    pub projected: bool,
}

pub(super) struct Joint {
    pub pos: Point,
    pub name: &'static str,
    pub target: &'static str,
    pub pool: &'static str,
}

#[derive(Default)]
pub(super) struct Profile {
    pub biomes: HashMap<&'static str, Vec<&'static str>>,
    pub pools: HashMap<&'static str, Vec<Entry>>,
    pub shapes: HashMap<&'static str, Vec<[u8; 4]>>,
    pub joints: HashMap<&'static str, Joint>,
}

// Data exported from the initialized server. Duplicate pool rows carry weight.
// Shape bytes are unsigned X/Y/Z and flags for standing, passage and doors.
pub(super) static PROFILE: LazyLock<Profile> = LazyLock::new(|| {
    let mut profile = Profile::default();
    for line in include_str!("../../../data/discoveries-1.6.0.tsv").lines() {
        let fields: Vec<_> = line.split('\t').collect();
        let key = fields[1];
        let int = |i: usize| fields[i].parse::<i32>().unwrap();
        match fields[0] {
            "biomes" => {
                profile.biomes.insert(key, fields[2].split(',').collect());
            }
            "entry" => profile.pools.entry(key).or_default().push(Entry {
                template: fields[2],
                size: [int(3), int(4), int(5)],
                delta: int(6),
                projected: fields[7].parse().unwrap(),
            }),
            "joint" => {
                profile.joints.insert(
                    key,
                    Joint {
                        pos: [int(2), 0, int(3)],
                        name: fields[4],
                        target: fields[5],
                        pool: fields[6],
                    },
                );
            }
            "shape" => {
                let hex = if fields[2] == "-" { "" } else { fields[2] };
                assert_eq!(hex.len() % 8, 0);
                let blocks = (0..hex.len())
                    .step_by(8)
                    .map(|i| {
                        u32::from_str_radix(&hex[i..i + 8], 16)
                            .unwrap()
                            .to_be_bytes()
                    })
                    .collect();
                profile.shapes.insert(key, blocks);
            }
            _ => panic!("Unknown discovery profile row"),
        }
    }
    profile
});
