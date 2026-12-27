//! Child placement in Lithostitched 1.8.1 with breaks_seed_parity enabled.
use super::{Area, Entry, Joint, Legacy, PROFILE, Piece, Point, Pool, rotate};
use std::{
    cmp::Reverse,
    collections::{BinaryHeap, HashMap},
};

type Bounds = [i32; 6];

pub(super) struct Options<'a> {
    pub(super) center: Point,
    pub(super) distance: i32,
    pub(super) depth: i32,
    pub(super) padding: [i32; 2],
    pub(super) expand: bool,
    pub(super) aliases: &'a HashMap<&'static str, &'static str>,
}

impl Options<'_> {
    fn limits(&self) -> Bounds {
        let [x, y, z] = self.center;
        let d = self.distance;
        [
            x - d,
            (y - d).max(-128 + self.padding[0]),
            z - d,
            x + d,
            (y + d).min(383 - self.padding[1]),
            z + d,
        ]
    }

    fn pool(&self, joint: &Joint) -> Option<&'static Pool> {
        let id = self.aliases.get(joint.pool).copied().unwrap_or(joint.pool);
        PROFILE.pools.get(id)
    }

    // Short pieces can reserve overhead for a pool reached by an inward joint.
    fn expansion(&self, entry: &Entry) -> i32 {
        let template = &PROFILE.templates[entry.template];
        if !self.expand || template.size[1] > 16 {
            return 0;
        }
        let mut extra = 0;
        for joint in &template.joints {
            let (front, _) = orientation(joint, 0);
            if !(0..3).all(|i| (0..template.size[i]).contains(&(joint.pos[i] + front[i]))) {
                continue;
            }
            if let Some(pool) = self.pool(joint) {
                for pool in [Some(pool), PROFILE.pools.get(pool.fallback)]
                    .into_iter()
                    .flatten()
                {
                    for child in &pool.entries {
                        if child.kind != "empty" {
                            extra = extra.max(PROFILE.templates[child.template].size[1]);
                        }
                    }
                }
            }
        }
        extra
    }
}

struct Space {
    bounds: Bounds,
    taken: Vec<Bounds>,
}

impl Space {
    fn fits(&self, b: Bounds) -> bool {
        // Boxes occupy whole blocks. Java deflates the trial box by 0.25,
        // allowing adjacent faces but no shared block.
        (0..3).all(|i| b[i] >= self.bounds[i] && b[i + 3] <= self.bounds[i + 3])
            && !self
                .taken
                .iter()
                .any(|a| (0..3).all(|i| b[i] <= a[i + 3] && a[i] <= b[i + 3]))
    }
}

fn shuffle<T>(rng: &mut Legacy, values: &mut [T]) {
    for i in (1..values.len()).rev() {
        values.swap(i, rng.next_int(i as i32 + 1) as usize);
    }
}

pub(super) fn shuffled_joints(template: &str, rng: &mut Legacy) -> Vec<&'static Joint> {
    let joints = &PROFILE.templates[template].joints;
    if joints
        .windows(2)
        .all(|pair| pair[0].selection == pair[1].selection)
    {
        let mut result: Vec<_> = joints.iter().collect();
        shuffle(rng, &mut result);
        return result;
    }
    // Structure Layout Optimizer 1.0.12 shuffles groups in order of first
    // appearance. Shuffling all joints together consumes extra RNG draws.
    let mut groups: Vec<(i32, Vec<&Joint>)> = Vec::new();
    for joint in joints {
        if let Some((_, group)) = groups.iter_mut().find(|(p, _)| *p == joint.selection) {
            group.push(joint);
        } else {
            groups.push((joint.selection, vec![joint]));
        }
    }
    for (_, group) in &mut groups {
        shuffle(rng, group);
    }
    groups.sort_unstable_by_key(|(p, _)| Reverse(*p));
    groups.into_iter().flat_map(|(_, group)| group).collect()
}

fn ranked<'a>(pool: &'a Pool, rng: &mut Legacy) -> Vec<(f64, &'a Entry)> {
    // One nextFloat per raw slot, including empty entries. The reciprocal
    // is rounded to a Java float before promotion to double for Math.pow.
    let mut choices: Vec<_> = pool
        .entries
        .iter()
        .map(|entry| {
            let draw = f64::from(rng.next(24)) / 16_777_216.0;
            let bias = if entry.priority { 2.0 } else { 0.0 };
            (
                draw.powf(f64::from(1.0_f32 / entry.weight as f32)) + bias,
                entry,
            )
        })
        .collect();
    choices.sort_by(|a, b| b.0.total_cmp(&a.0));
    choices
}

fn direction(name: &str) -> Point {
    match name {
        "up" => [0, 1, 0],
        "down" => [0, -1, 0],
        "north" => [0, 0, -1],
        "south" => [0, 0, 1],
        "west" => [-1, 0, 0],
        "east" => [1, 0, 0],
        _ => unreachable!("invalid connector direction {name}"),
    }
}

fn orientation(joint: &Joint, rotation: i32) -> (Point, Point) {
    let (front, top) = joint.orientation.split_once('_').unwrap();
    (
        rotate(direction(front), rotation),
        rotate(direction(top), rotation),
    )
}

struct Connector<'a> {
    parent: Piece,
    joint: &'a Joint,
    pos: Point,
    next: Point,
    front: Point,
    top: Point,
}

impl<'a> Connector<'a> {
    fn new(parent: Piece, joint: &'a Joint) -> Self {
        let offset = rotate(joint.pos, parent.rotation);
        let pos: Point = std::array::from_fn(|i| parent.origin[i] + offset[i]);
        let (front, top) = orientation(joint, parent.rotation);
        let next = std::array::from_fn(|i| pos[i] + front[i]);
        Self {
            parent,
            joint,
            pos,
            next,
            front,
            top,
        }
    }

    fn internal(&self) -> bool {
        let b = self.parent.bounds;
        (0..3).all(|i| (b[i]..=b[i + 3]).contains(&self.next[i]))
    }

    fn place(
        &self,
        area: &Area<'_>,
        rng: &mut Legacy,
        options: &Options<'_>,
        space: &Space,
        depth: i32,
    ) -> Option<Piece> {
        let mut pool = options.pool(self.joint)?;
        let mut visited: Vec<&Pool> = Vec::new();
        let mut surface = None;
        loop {
            if pool.entries.is_empty() || visited.iter().any(|&seen| std::ptr::eq(seen, pool)) {
                return None;
            }
            // At the depth limit the first draw already uses the fallback.
            // If that draw fails, Lithostitched visits the fallback itself.
            let source = if depth == options.depth && visited.is_empty() {
                PROFILE.pools.get(pool.fallback)?
            } else {
                pool
            };
            if source.entries.is_empty() {
                return None;
            }
            visited.push(pool);
            for (_, entry) in ranked(source, rng) {
                if entry.kind == "empty" {
                    return None;
                }
                let mut rotations = [0, 1, 2, 3];
                shuffle(rng, &mut rotations);
                for rotation in rotations {
                    for child in shuffled_joints(entry.template, rng) {
                        if child.name != self.joint.target {
                            continue;
                        }
                        // FeaturePoolElement's synthetic DOWN_SOUTH is fixed.
                        let facing = if entry.kind == "feature" { 0 } else { rotation };
                        let (front, top) = orientation(child, facing);
                        if self.front != front.map(|v| -v)
                            || (!self.joint.rollable && top != self.top)
                        {
                            continue;
                        }
                        let offset = rotate(child.pos, rotation);
                        let origin = std::array::from_fn(|i| self.next[i] - offset[i]);
                        let mut piece = entry.piece(origin, rotation);
                        let delta = origin[1] - self.parent.bounds[1];
                        if self.parent.projected || entry.projected {
                            let y = *surface
                                .get_or_insert_with(|| area.surface(self.pos[0], self.pos[2]));
                            let shift = y - child.pos[1] - piece.bounds[1];
                            piece.origin[1] += shift;
                            piece.bounds[1] += shift;
                            piece.bounds[4] += shift;
                        }
                        let extra = options.expansion(entry);
                        if extra > 0 {
                            piece.bounds[4] = piece.bounds[4].max(piece.bounds[1] + extra + 1);
                        }
                        if !space.fits(piece.bounds) {
                            continue;
                        }
                        if !entry.projected {
                            piece.delta = self.parent.delta - delta;
                        }
                        piece.parent = Some([self.pos[0], self.pos[2]]);
                        return Some(piece);
                    }
                }
            }
            pool = PROFILE.pools.get(pool.fallback)?;
        }
    }
}

pub(super) fn assemble(
    area: &Area<'_>,
    rng: &mut Legacy,
    root: Piece,
    options: &Options<'_>,
) -> Vec<Piece> {
    let mut pieces = vec![root];
    if options.depth == 0 {
        return pieces;
    }
    let mut spaces = vec![Space {
        bounds: options.limits(),
        taken: vec![root.bounds],
    }];
    // Equal placement priority uses FIFO order. Piece indices increase on insertion.
    let mut queue = BinaryHeap::from([(0, Reverse(0_usize), 0_usize, 0)]);
    while let Some((_, Reverse(index), space, depth)) = queue.pop() {
        let parent = pieces[index];
        let mut interior = None;
        for joint in shuffled_joints(parent.template, rng) {
            let connector = Connector::new(parent, joint);
            let scope = if connector.internal() {
                *interior.get_or_insert_with(|| {
                    spaces.push(Space {
                        bounds: parent.bounds,
                        taken: Vec::new(),
                    });
                    spaces.len() - 1
                })
            } else {
                space
            };
            if let Some(piece) = connector.place(area, rng, options, &spaces[scope], depth) {
                spaces[scope].taken.push(piece.bounds);
                if depth < options.depth {
                    queue.push((joint.placement, Reverse(pieces.len()), scope, depth + 1));
                }
                pieces.push(piece);
            }
        }
    }
    pieces
}
