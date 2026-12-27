//! Shared, immutable climate search trees. Ranges are stored in game units,
//! including the squared offset penalty on the seventh axis.
use std::sync::LazyLock;

const PROFILE: &[u8] = include_bytes!("../../data/overworld-1.6.0.bin");

struct Node {
    bounds: [[i16; 2]; 7],
    biome: &'static str,
    end: usize,
}

impl Node {
    fn distance(&self, point: &[i32; 7]) -> i64 {
        self.bounds
            .iter()
            .zip(point)
            .map(|(&[lo, hi], &x)| {
                let delta = i64::from((i32::from(lo) - x).max(x - i32::from(hi)).max(0));
                delta * delta
            })
            .sum()
    }
}

fn read_node(
    nodes: &mut Vec<Node>,
    data: &mut std::slice::Iter<'static, u8>,
    names: &[&'static str],
    values: &[i16],
) -> usize {
    let idx = nodes.len();
    let code = usize::from(*data.next().unwrap());
    let mut node = Node {
        bounds: [[i16::MAX, i16::MIN]; 7],
        biome: "",
        end: idx + 1,
    };
    if code >= 7 {
        let mut next = || values[usize::from(*data.next().unwrap())];
        node.biome = names[code - 7];
        for range in &mut node.bounds[..6] {
            *range = [next(), next()];
        }
        node.bounds[6] = [next(); 2];
        nodes.push(node);
    } else {
        nodes.push(node);
        for _ in 0..code {
            let child = read_node(nodes, data, names, values);
            let bounds = nodes[child].bounds;
            for (dest, [lo, hi]) in nodes[idx].bounds.iter_mut().zip(bounds) {
                dest[0] = dest[0].min(lo);
                dest[1] = dest[1].max(hi);
            }
        }
        nodes[idx].end = nodes.len();
    }
    idx
}

static FOREST: LazyLock<[Vec<Node>; 7]> = LazyLock::new(|| {
    let split = PROFILE.iter().position(|&c| c == 0).unwrap();
    let names: Vec<_> = std::str::from_utf8(&PROFILE[..split])
        .unwrap()
        .lines()
        .collect();
    let count = usize::from(PROFILE[split + 1]);
    let (encoded, forest) = PROFILE[split + 2..].split_at(count * 2);
    let values: Vec<_> = encoded
        .as_chunks::<2>()
        .0
        .iter()
        .copied()
        .map(i16::from_le_bytes)
        .collect();
    let mut data = forest.iter();
    let trees = std::array::from_fn(|_| {
        let mut nodes = Vec::new();
        read_node(&mut nodes, &mut data, &names, &values);
        nodes
    });
    assert_eq!(data.len(), 0);
    trees
});

// Biolith keeps two distinct previous winners per region. Blueprint's slice
// retains just its closest leaf. Equal distances keep the existing winner.
#[derive(Default)]
pub(super) struct Search {
    last: [[usize; 2]; 7],
    pub tied: bool,
}

impl Search {
    pub(super) fn nearest(&mut self, index: usize, climate: [f32; 6]) -> &'static str {
        let mut point = [0; 7];
        point[..6].copy_from_slice(&climate.map(|v| (v * 10_000.) as i32));
        let tree = &FOREST[index];
        let [mut first, mut second] = self.last[index].map(|n| {
            if n == 0 {
                (i64::MAX, 0)
            } else {
                (tree[n].distance(&point), n)
            }
        });
        if second.0 < first.0 {
            std::mem::swap(&mut first, &mut second);
        }
        let mut i = 1;
        while i < tree.len() {
            let node = &tree[i];
            let distance = node.distance(&point);
            if distance >= second.0 {
                i = node.end;
                continue;
            }
            if !node.biome.is_empty() {
                let distinct = node.biome != tree[first.1].biome;
                if distance < first.0 {
                    if distinct {
                        second = first;
                    }
                    first = (distance, i);
                } else if distinct {
                    second = (distance, i);
                }
            }
            i += 1;
        }
        self.last[index] = [first.1, if index == 6 { 0 } else { second.1 }];
        self.tied |= first.0 == second.0;
        let leaf = &tree[first.1];
        let [lo, hi] = leaf.bounds[2].map(i32::from);
        match leaf.biome {
            "minecraft:mushroom_fields" if point[0] <= 0 => "minecraft:deep_dark",
            "minecraft:beach" if point[0] >= 2000 => "spawn:rocky_shore",
            "minecraft:warm_ocean" if point[0] >= 5500 && (-10500..=-4550).contains(&point[2]) => {
                "spawn:deep_warm_ocean"
            }
            // The pack changes Wetland Whimsy's continentalness deviation to zero.
            "minecraft:swamp" if point[2] <= (lo + hi) / 2 => "wetland_whimsy:marsh",
            biome => biome,
        }
    }
}
