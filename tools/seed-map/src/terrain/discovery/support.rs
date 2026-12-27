//! Discovery footings and walkable approaches from TemplateStructureSupport.
use super::super::{stops, zoom};
use super::{Area, Piece};
use std::collections::{HashMap, HashSet, VecDeque};

type Point = [i32; 3];
type Bounds = [i32; 4];
const CARDINAL: [(i32, i32); 4] = [(0, -1), (1, 0), (0, 1), (-1, 0)];
const FLOOR: u8 = 1;
const PASS: u8 = 2;
const APPROACH: i32 = 3;

pub(super) fn accepts(area: &Area<'_>, id: &str, pieces: &[Piece]) -> bool {
    let Some(root) = pieces.first() else {
        return false;
    };
    let grade = root.bounds[1] + root.delta;
    let bounds = pieces.iter().fold(
        [i32::MAX, i32::MAX, i32::MIN, i32::MIN],
        |[x0, z0, x1, z1], piece| {
            let [a, _, b, c, _, d] = piece.bounds;
            [x0.min(a), z0.min(b), x1.max(c), z1.max(d)]
        },
    );
    let columns = pieces.iter().flat_map(|piece| {
        piece
            .blocks()
            .map(move |(p, flags)| (p, flags, piece.projected, piece.origin[1]))
    });
    accepts_layout(area, id, grade, bounds, columns)
}

pub(in crate::terrain) fn accepts_layout(
    area: &Area<'_>,
    id: &str,
    grade: i32,
    bounds: Bounds,
    columns: impl Iterator<Item = (Point, u8, bool, i32)>,
) -> bool {
    let snow = id == "formationsoverworld:igloo";
    if snow && !snow_setting(area, grade, bounds) {
        return false;
    }
    let mut layout = Layout {
        area,
        grade,
        bounds,
        blocks: HashMap::new(),
    };
    let mut bearings = HashMap::new();
    for ([x, mut y, z], flags, projected, origin_y) in columns {
        let ground = if projected {
            let surface = area.surface(x, z);
            if (surface - grade).abs() > 2 {
                return false;
            }
            y = surface - 1 + (y - origin_y);
            surface
        } else {
            grade
        };
        if !(-128..384).contains(&y) || y > ground + 1 && area.block(x, y, z) == 1 {
            return false;
        }
        if (y - grade).abs() <= 5 {
            layout.blocks.insert([x, y, z], flags);
        }
        if y <= ground {
            // The lowest placed block wins, even if overlapping pieces
            // use different projections. Equal heights keep the first.
            let floor = if projected { ground - 1 } else { y - 1 };
            let bearing = bearings.entry((x, z)).or_insert((y, floor));
            if y < bearing.0 {
                *bearing = (y, floor);
            }
        }
    }
    connected(area, bearings, true)
        && layout.approach(
            snow || matches!(
                id,
                "formationsoverworld:bamboo_hut" | "discovery_dry_shelter"
            ),
        )
}

// An island column can contain several solid spans. Only spans sharing at
// least one solid Y with a horizontal neighbor are part of the same body.
fn spans(area: &Area<'_>, x: i32, z: i32) -> Vec<(i32, i32)> {
    let blocks = area.blocks(x, z);
    let mut result = Vec::new();
    let mut start = None;
    for (i, &block) in blocks.iter().enumerate() {
        let y = i as i32 - 128;
        if block == 1 {
            start.get_or_insert(y);
        } else if let Some(bottom) = start.take() {
            result.push((bottom, y - 1));
        }
    }
    if let Some(bottom) = start {
        result.push((bottom, 383));
    }
    result
}

pub(in crate::terrain) fn connected(
    area: &Area<'_>,
    bearings: HashMap<(i32, i32), (i32, i32)>,
    strict: bool,
) -> bool {
    let mut targets = HashSet::with_capacity(bearings.len());
    let mut columns = HashMap::new();
    let (mut x0, mut z0, mut x1, mut z1) = (i32::MAX, i32::MAX, i32::MIN, i32::MIN);
    for ((x, z), (_, floor)) in bearings {
        if strict && (0..3).any(|depth| area.block(x, floor - depth, z) != 1) {
            return false;
        }
        let column = columns.entry((x, z)).or_insert_with(|| spans(area, x, z));
        let Some(&(low, high)) = column
            .iter()
            .rev()
            .find(|&&(a, b)| a <= floor && floor - 3 <= b)
        else {
            return false;
        };
        targets.insert((x, z, low, high));
        x0 = x0.min(x - 1);
        z0 = z0.min(z - 1);
        x1 = x1.max(x + 1);
        z1 = z1.max(z + 1);
    }
    let Some(&first) = targets.iter().next() else {
        return false;
    };
    let mut visited = HashSet::from([first]);
    let mut open = VecDeque::from([first]);
    while let Some(current @ (x, z, low, high)) = open.pop_front() {
        targets.remove(&current);
        if targets.is_empty() {
            return true;
        }
        for (dx, dz) in CARDINAL {
            let (a, b) = (x + dx, z + dz);
            if a < x0 || b < z0 || a > x1 || b > z1 {
                continue;
            }
            let column = columns.entry((a, b)).or_insert_with(|| spans(area, a, b));
            for &(bottom, top) in column.iter() {
                if top >= low && bottom <= high && visited.insert((a, b, bottom, top)) {
                    open.push_back((a, b, bottom, top));
                }
            }
        }
    }
    false
}

struct Layout<'a, 'w> {
    area: &'a Area<'w>,
    grade: i32,
    bounds: Bounds,
    blocks: HashMap<Point, u8>,
}

impl Layout<'_, '_> {
    fn material(&self, x: i32, y: i32, z: i32) -> u8 {
        self.blocks
            .get(&[x, y, z])
            .copied()
            .unwrap_or_else(|| match self.area.block(x, y, z) {
                0 => PASS,
                1 => FLOOR,
                _ => 0,
            })
    }

    fn standing(&self, [x, y, z]: Point) -> bool {
        (-128..384).contains(&(y + 1))
            && self.material(x, y - 1, z) & FLOOR != 0
            && self.material(x, y, z) & PASS != 0
            && self.material(x, y + 1, z) & PASS != 0
    }

    fn step(&self, [x, y, z]: Point, dx: i32, dz: i32) -> Option<Point> {
        [y, y + 1, y - 1]
            .into_iter()
            .map(|height| [x + dx, height, z + dz])
            .find(|&p| (p[1] - self.grade).abs() <= 3 && self.standing(p))
    }

    fn reaches_island(&self, start: Point) -> bool {
        let [x0, z0, x1, z1] = self.bounds;
        let mut seen = HashSet::from([start]);
        let mut queue = VecDeque::from([start]);
        while let Some(p @ [x, _, z]) = queue.pop_front() {
            if x <= x0 - APPROACH || z <= z0 - APPROACH || x >= x1 + APPROACH || z >= z1 + APPROACH
            {
                return true;
            }
            for (dx, dz) in CARDINAL {
                if let Some(next) = self.step(p, dx, dz)
                    && seen.insert(next)
                {
                    queue.push_back(next);
                }
            }
        }
        false
    }

    fn approach(&self, sheltered: bool) -> bool {
        let [x0, z0, x1, z1] = self.bounds;
        let mut door = false;
        for (&pos @ [x, y, z], &flags) in &self.blocks {
            let facing = flags >> 2;
            if facing == 0 || (y - self.grade).abs() > 2 {
                continue;
            }
            door = true;
            if !self.standing(pos) {
                continue;
            }
            let (dx, dz) = CARDINAL[(facing - 1) as usize];
            for (a, b) in [(dx, dz), (-dx, -dz)] {
                if (x0..=x1).contains(&(x - a))
                    && (z0..=z1).contains(&(z - b))
                    && self.step(pos, -a, -b).is_some()
                    && self.step(pos, a, b).is_some_and(|p| self.reaches_island(p))
                {
                    return true;
                }
            }
        }
        if door {
            return false;
        }
        if sheltered {
            return self.blocks.keys().any(|&[x, y, z]| {
                let inside = [x, y - 2, z];
                (2..=4).contains(&(y - self.grade))
                    && self.standing(inside)
                    && self.reaches_island(inside)
            });
        }
        let clear = |x, z, dx, dz| {
            (0..APPROACH)
                .try_fold([x, self.grade, z], |p, _| self.step(p, dx, dz))
                .is_some()
        };
        (x0..=x1).any(|x| clear(x, z0, 0, -1) || clear(x, z1, 0, 1))
            || (z0..=z1).any(|z| clear(x0, z, -1, 0) || clear(x1, z, 1, 0))
    }
}

fn permafrost(x: i32, z: i32) -> bool {
    ((x - 7) >> 4..=(x + 7) >> 4).any(|cx| {
        ((z - 7) >> 4..=(z + 7) >> 4).any(|cz| {
            stops::biome_info(f64::from(cx * 16) / 100., f64::from(cz * 16) / 100.) > -0.1
        })
    })
}

fn snow_setting(area: &Area<'_>, grade: i32, [x0, z0, x1, z1]: Bounds) -> bool {
    let xs = [x0 + 1, x0 + (x1 - x0 + 1) / 2, x1 - 1];
    let zs = [z0 + 1, z0 + (z1 - z0 + 1) / 2, z1 - 1];
    let snowy = |x, z| snow_surface(area, grade, x, z);
    let mut rim = 0;
    for x in xs {
        if !zs.iter().all(|&z| snowy(x, z)) {
            return false;
        }
        rim += usize::from(snowy(x, z0 - 4)) + usize::from(snowy(x, z1 + 4));
    }
    for z in zs {
        rim += usize::from(snowy(x0 - 4, z)) + usize::from(snowy(x1 + 4, z));
    }
    rim >= 8
}

fn snow_surface(area: &Area<'_>, grade: i32, x: i32, z: i32) -> bool {
    let y = area.surface(x, z);
    if (y - grade).abs() > 4 || area.block(x, y - 1, z) != 1 {
        return false;
    }
    let biome = |level| {
        let [a, b, c] = zoom::select(area.world.zoom_seed, [x, level, z]);
        area.biome(a, b, c)
    };
    let id = biome(y - 1);
    // All members of the loaded snow_shelter tag have precipitation
    // and a temperature <= 0.1. Only two bypass the permafrost check.
    let stone = matches!(
        id,
        "minecraft:jagged_peaks" | "terralith:snowy_cherry_grove"
    );
    if !stone
        && (!matches!(
            id,
            "minecraft:ice_spikes"
                | "minecraft:snowy_plains"
                | "minecraft:snowy_slopes"
                | "minecraft:grove"
                | "terralith:alpine_grove"
                | "terralith:snowy_maple_forest"
                | "terralith:snowy_shield"
        ) || permafrost(x, z))
    {
        return false;
    }
    if id == "minecraft:snowy_plains" {
        return y >= 128 && biome(y) == id;
    }
    if (stone || id == "minecraft:snowy_slopes")
        && ((area.surface(x - 1, z) - area.surface(x + 1, z)).abs() >= 4
            || (area.surface(x, z - 1) - area.surface(x, z + 1)).abs() >= 4)
    {
        return false;
    }
    stone
        || id == "minecraft:ice_spikes"
        || !(0.35..=0.6).contains(&area.world.fields.powder_snow(x, z))
}
