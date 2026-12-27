//! Geometry needed to recover the island mineshaft's height and generation point.
//! Only inclusive bounding boxes participate in collision checks.
use super::Terrain;
use crate::sites::{Legacy, SETS};

pub(super) const SET: &str = "minecraft:mineshafts";
const MESA: &str = "minecraft:mineshaft_mesa";
const BIOMES: &str = include_str!("../../data/mineshafts-1.6.0.tsv");

#[derive(Clone, Copy, PartialEq, Eq)]
enum Exit {
    North,
    South,
    West,
    East,
}
impl Exit {
    fn opposite(self) -> Self {
        match self {
            North => South,
            South => North,
            West => East,
            East => West,
        }
    }
}
use Exit::*;
const EXITS: [Exit; 4] = [North, South, West, East];

#[derive(Clone, Copy)]
struct Bounds {
    min: [i32; 3],
    max: [i32; 3],
}

impl Bounds {
    fn overlaps(self, b: Self) -> bool {
        (0..3).all(|i| self.min[i] <= b.max[i] && b.min[i] <= self.max[i])
    }
    fn center(self) -> [i32; 3] {
        std::array::from_fn(|i| self.min[i] + (self.max[i] - self.min[i] + 1) / 2)
    }
    fn span(self, d: Exit) -> i32 {
        let axis = if matches!(d, North | South) { 0 } else { 2 };
        self.max[axis] - self.min[axis] + 1
    }
    fn door(self, d: Exit, offset: i32, rise: i32) -> [i32; 3] {
        let [x, y, z] = self.min;
        let [a, _, b] = self.max;
        match d {
            North => [x + offset, y + rise, z - 1],
            South => [x + offset, y + rise, b + 1],
            West => [x - 1, y + rise, z + offset],
            East => [a + 1, y + rise, z + offset],
        }
    }
    fn tunnel([x, y, z]: [i32; 3], dir: Exit, reach: i32, border: i32, drop: i32, up: i32) -> Self {
        let [x0, z0, x1, z1] = match dir {
            North => [x - border, z - reach, x + 2 + border, z],
            South => [x - border, z, x + 2 + border, z + reach],
            West => [x - reach, z - border, x, z + 2 + border],
            East => [x, z - border, x + reach, z + 2 + border],
        };
        Self {
            min: [x0, y - drop, z0],
            max: [x1, y + up, z1],
        }
    }
}

struct Layout {
    rng: Legacy,
    pieces: Vec<Bounds>,
}

impl Layout {
    fn bounds(&self) -> Bounds {
        let mut b = self.pieces[0];
        for piece in &self.pieces[1..] {
            for i in 0..3 {
                b.min[i] = b.min[i].min(piece.min[i]);
                b.max[i] = b.max[i].max(piece.max[i]);
            }
        }
        b
    }

    fn room(&mut self) {
        let room = Bounds {
            min: [0, 50, 0],
            max: [
                7 + self.rng.next_int(6),
                54 + self.rng.next_int(6),
                7 + self.rng.next_int(6),
            ],
        };
        self.pieces.push(room);
        for side in EXITS {
            let span = room.span(side);
            let mut off = 0;
            while off < span {
                off += self.rng.next_int(span);
                if off + 3 > span {
                    break;
                }
                let rise = self.rng.next_int(room.max[1] - 53) + 1;
                self.extend(room.door(side, off, rise), side, 1);
                off += 4;
            }
        }
    }

    fn place(&mut self, bounds: Bounds) -> bool {
        if self.pieces.iter().any(|b| b.overlaps(bounds)) {
            return false;
        }
        self.pieces.push(bounds);
        true
    }

    fn extend(&mut self, pos: [i32; 3], dir: Exit, depth: u8) {
        if depth > 9 || pos[0].abs() > 80 || pos[2].abs() > 80 {
            return;
        }
        // Supplementaries rolls an elevator before choosing a vanilla piece.
        if pos[1] <= 48
            && f64::from(self.rng.next(24)) / 16777216. < 0.035
            && self.lift(pos, dir, depth)
        {
            return;
        }
        match self.rng.next_int(100) {
            80.. => self.crossing(pos, dir, depth),
            70.. => {
                let stairs = Bounds::tunnel(pos, dir, 8, 0, 5, 2);
                if self.place(stairs) {
                    self.extend(stairs.door(dir, 0, 0), dir, depth + 1);
                }
            }
            _ => {
                let sections = self.rng.next_int(3) + 2;
                for n in (1..=sections).rev() {
                    let passage = Bounds::tunnel(pos, dir, n * 5 - 1, 0, 0, 2);
                    if self.place(passage) {
                        self.corridor(passage, dir, depth);
                        break;
                    }
                }
            }
        }
    }

    fn lift(&mut self, pos: [i32; 3], dir: Exit, depth: u8) -> bool {
        let entry = (self.rng.next_int(3) + self.rng.next(1) as i32).min(2);
        let b = Bounds::tunnel(pos, dir, 4, 1, 4 * entry, 12 - 4 * entry);
        if !self.place(b) {
            return false;
        }
        self.rng.next_int(5);
        for floor in 0..3 {
            let bound = 2 + (floor - entry).abs();
            for side in [North, West, East, South] {
                if self.rng.next_int(bound) != 0 && (floor != entry || side != dir.opposite()) {
                    self.extend(b.door(side, 1, 4 * floor), side, depth + 1);
                }
            }
        }
        true
    }

    fn crossing(&mut self, pos: [i32; 3], dir: Exit, depth: u8) {
        let tall = self.rng.next_int(4) == 0;
        let b = Bounds::tunnel(pos, dir, 4, 1, 0, if tall { 6 } else { 2 });
        if !self.place(b) {
            return;
        }
        let back = dir.opposite();
        for d in EXITS {
            if d != back {
                self.extend(b.door(d, 1, 0), d, depth + 1);
            }
        }
        if tall {
            for d in [North, West, East, South] {
                if self.rng.next(1) != 0 {
                    self.extend(b.door(d, 1, 4), d, depth + 1);
                }
            }
        }
    }

    fn corridor(&mut self, b: Bounds, dir: Exit, depth: u8) {
        // Rails suppress the cave spider draw, changing all subsequent branches.
        if self.rng.next_int(3) != 0 {
            self.rng.next_int(23);
        }
        let sides = if matches!(dir, North | South) {
            [West, East]
        } else {
            [North, South]
        };
        let span = b.span(sides[0]);
        let turn = self.rng.next_int(4);
        let rise = self.rng.next_int(3) - 1;
        let (next, offset) = if turn < 2 {
            (dir, 0)
        } else {
            (
                sides[(turn - 2) as usize],
                if matches!(dir, North | West) {
                    0
                } else {
                    span - 4
                },
            )
        };
        self.extend(b.door(next, offset, rise), next, depth + 1);
        if depth < 8 {
            for offset in (3..span - 3).step_by(5) {
                let draw = self.rng.next_int(5);
                if draw < 2 {
                    let side = sides[draw as usize];
                    self.extend(b.door(side, offset, 0), side, depth + 2);
                }
            }
        }
    }
}

pub(crate) fn predict(world: &Terrain, cx: i32, cz: i32) -> Option<(&'static str, [i32; 3])> {
    let (x, z) = (cx * 16 + 2, cz * 16 + 2);
    let surface = |bounds: Bounds| {
        let [a, _, b] = bounds.center();
        world.column(x + a, z + b).last().map_or(-128, |v| v.y)
    };
    let mut layout = Layout {
        rng: Legacy::chunk(world.seed, cx, cz),
        pieces: Vec::new(),
    };
    layout.rng.next(26);
    layout.rng.next(27);
    // IslandMineshaftMixin samples the first assembly's center. Vanilla then
    // appends a second assembly with the same random stream and collision list.
    layout.room();
    let height = surface(layout.bounds());
    layout.room();
    let bounds = layout.bounds();
    let [a, b, c] = layout.pieces[0].center();
    let set = SETS.iter().find(|s| s.id == SET)?;
    for id in set.order(world.seed, cx, cz) {
        let mut random = layout.rng.clone();
        let shift = if id == MESA {
            let sea = height - 8;
            let roof = surface(bounds);
            let target = if roof > sea {
                sea + random.next_int(roof - sea + 1)
            } else {
                sea
            };
            target - bounds.center()[1]
        } else {
            let mut high = bounds.max[1] - bounds.min[1] + height - 30;
            let room = height - 18 - high;
            if room > 0 {
                high += random.next_int(room);
            }
            high - bounds.max[1]
        };
        let y = 50 + shift;
        if !(64..=384).contains(&y) {
            continue;
        }
        let biome = world.noise_biome(x + 6, y & !3, z - 2);
        let Some((_, biomes)) = BIOMES
            .lines()
            .filter_map(|line| line.split_once('\t'))
            .find(|(k, _)| *k == id)
        else {
            continue;
        };
        if biomes.split(',').any(|v| v == biome) {
            return Some((id, [x + a, b + shift, z + c]));
        }
    }
    None
}
