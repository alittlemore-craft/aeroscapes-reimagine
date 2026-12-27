//! 4 x 8 x 4 terrain lattice used by both the void mask and island footprints.
use super::super::{Column, Terrain, noise::mix};
use std::{cell::RefCell, collections::HashSet};

type Node = (i32, i32, i32);
struct Samples {
    x: i32,
    z: i32,
    column: Column,
    known: u64,
    filled: u64,
}

#[derive(Default)]
struct Mask {
    seed: i64,
    columns: Vec<Option<Samples>>,
    anchors: Vec<Option<(Node, Option<Node>)>>,
}

thread_local! {
    static MASK: RefCell<Mask> = RefCell::new(Mask::default());
}

fn with_mask<R>(world: &Terrain, f: impl FnOnce(&mut Mask) -> R) -> R {
    MASK.with_borrow_mut(|mask| {
        if mask.seed != world.seed || mask.columns.is_empty() {
            mask.seed = world.seed;
            mask.columns.clear();
            mask.columns.resize_with(16384, || None);
            mask.anchors.clear();
            mask.anchors.resize(32768, None);
        }
        f(mask)
    })
}

pub(crate) fn near(world: &Terrain, x: i32, y: i32, z: i32) -> bool {
    with_mask(world, |mask| {
        let (x, y, z) = (x >> 2, y >> 3, z >> 2);
        for dx in [0, -1, 1, -2, 2] {
            for dz in [0, -1, 1, -2, 2] {
                for dy in -1..=2 {
                    if mask.occupied(world, (x + dx, y + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        false
    })
}

pub(super) fn exposed(world: &Terrain, x: i32, y: i32, z: i32) -> bool {
    with_mask(world, |mask| {
        let (x, y, z) = (x >> 2, y >> 3, z >> 2);
        mask.surface(world, (x, y, z)).is_some_and(|top| {
            mask.occupied(world, (x, top - 1, z))
                && !mask.occupied(world, (x, top + 1, z))
                && !mask.occupied(world, (x, top + 2, z))
        })
    })
}

pub(super) fn small_surface(world: &Terrain, x: i32, y: i32, z: i32) -> Option<Node> {
    with_mask(world, |mask| {
        let (x, y, z) = (x >> 2, y >> 3, z >> 2);
        // An empty column inherits a footprint only if all its closest neighbors agree.
        for radius in 0_i32..=2 {
            let mut anchor = None;
            for dx in -radius..=radius {
                for dz in -radius..=radius {
                    if dx.abs().max(dz.abs()) != radius {
                        continue;
                    }
                    let (a, c) = (x + dx, z + dz);
                    let Some(b) = mask.surface(world, (a, y, c)) else {
                        continue;
                    };
                    if mask.occupied(world, (a, b + 1, c)) {
                        return None;
                    }
                    let next = mask.anchor(world, (a, b, c))?;
                    if anchor.is_some_and(|previous| previous != next) {
                        return None;
                    }
                    anchor = Some(next);
                }
            }
            if let Some((a, b, c)) = anchor {
                return Some((a * 4, b * 8, c * 4));
            }
        }
        None
    })
}

// Minecraft BlockPos ordering breaks ties between equally high center candidates.
fn packed((x, y, z): Node) -> i64 {
    (i64::from(x) << 38) | ((i64::from(z) & 0x3ff_ffff) << 12) | (i64::from(y) & 0xfff)
}

impl Mask {
    fn occupied(&mut self, world: &Terrain, (a, b, c): Node) -> bool {
        if !(-16..48).contains(&b) {
            return false;
        }
        // A prime row stride keeps neighboring columns in different slots.
        let index = a.wrapping_add(c.wrapping_mul(137)) as usize & (self.columns.len() - 1);
        let entry = &mut self.columns[index];
        if entry.as_ref().is_some_and(|v| v.x != a || v.z != c) {
            *entry = None;
        }
        let (x, y, z) = (a * 4, b * 8, c * 4);
        let fields = &world.fields;
        let sample = entry.get_or_insert_with(|| Samples {
            x: a,
            z: c,
            column: Column::new(fields, x, z),
            known: 0,
            filled: 0,
        });
        let bit = 1_u64 << (b + 16);
        if sample.known & bit == 0 {
            let (px, py, pz) = (f64::from(x), f64::from(y), f64::from(z));
            let column = &sample.column;
            let aero = if y < 304 { fields.aero(px, py, pz) } else { 0. };
            let detail = if column.pools.is_empty() && column.islands.is_empty() {
                0.
            } else {
                fields.detail(px, py, pz)
            };
            if column.material(y, aero, detail, false) > 0 {
                sample.filled |= bit;
            }
            sample.known |= bit;
        }
        sample.filled & bit != 0
    }

    fn surface(&mut self, world: &Terrain, (x, y, z): Node) -> Option<i32> {
        (y - 1..=y + 1)
            .rev()
            .find(|&b| self.occupied(world, (x, b, z)))
    }

    fn anchor(&mut self, world: &Terrain, start: Node) -> Option<Node> {
        let slots = self.anchors.len();
        let index = |node| mix(packed(node) as u64) as usize & (slots - 1);
        if let Some((cached, anchor)) = self.anchors[index(start)]
            && cached == start
        {
            return anchor;
        }
        let mut component = HashSet::from([start]);
        let mut pending = vec![start];
        let (mut min_x, mut max_x, mut min_z, mut max_z) = (start.0, start.0, start.2, start.2);
        let result = loop {
            let Some(node @ (x, y, z)) = pending.pop() else {
                break component.iter().copied().min_by_key(|&(a, b, c)| {
                    let dx = 2 * a - (min_x + max_x);
                    let dz = 2 * c - (min_z + max_z);
                    (dx * dx + dz * dz, -b, packed((a, b, c)))
                });
            };
            if let Some((cached, anchor)) = self.anchors[index(node)]
                && cached == node
            {
                break anchor;
            }
            min_x = min_x.min(x);
            max_x = max_x.max(x);
            min_z = min_z.min(z);
            max_z = max_z.max(z);
            if (max_x - min_x).max(max_z - min_z) >= 16 || component.len() > 2048 {
                break None;
            }
            for neighbor in [
                (x, y - 1, z),
                (x, y + 1, z),
                (x, y, z - 1),
                (x, y, z + 1),
                (x - 1, y, z),
                (x + 1, y, z),
            ] {
                if !component.contains(&neighbor) && self.occupied(world, neighbor) {
                    component.insert(neighbor);
                    pending.push(neighbor);
                }
            }
        };
        for node in component {
            self.anchors[index(node)] = Some((node, result));
        }
        result
    }
}
