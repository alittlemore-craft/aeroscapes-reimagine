//! The pack validates an assembled start against the unmodified island columns.
//! Coordinates of a relocated piece change together, without rerolling its children.
use super::{Area, PROFILE, Piece, Point};
use crate::sites::SETS;
use crate::terrain::{Basin, analytic};
use std::collections::{HashMap, HashSet, VecDeque};

type Bounds = [i32; 6];
type Cell = [i32; 2];
const MIN_Y: i32 = -128;
const MAX_Y: i32 = 384;
const ARENA: &str = "galosphere:pink_salt_shrine/boss_arenas/boss_arena";

pub(super) fn underground(check: &str) -> bool {
    matches!(
        check,
        "cavern"
            | "cabin_cavern"
            | "enclosed"
            | "enclosed_floor"
            | "core_enclosed"
            | "ruins_enclosed"
            | "buried_complex"
            | "buried_rooms"
            | "buried_arena"
    )
}

pub(super) fn accepts(
    area: &Area<'_>,
    id: &str,
    check: &str,
    pieces: &mut Vec<Piece>,
    stub: Point,
    chunk: Cell,
) -> bool {
    let Some(&root) = pieces.first() else {
        return false;
    };
    let [cx, cz] = chunk;
    if id == "philipsruins:ocean_fortress"
        && SETS.iter().any(|s| {
            s.id == "terralith:rare_village"
                && s.in_bounds(area.world.seed, [cx - 3, cz - 3, cx + 3, cz + 3])
        })
    {
        return false;
    }
    let bounds = pieces.iter().fold(root.bounds, |mut b, p| {
        for i in 0..3 {
            b[i] = b[i].min(p.bounds[i]);
            b[i + 3] = b[i + 3].max(p.bounds[i + 3]);
        }
        b
    });
    let site = Site {
        area,
        id,
        check,
        pieces,
        bounds,
        stub,
        chunk,
    };
    if underground(check) {
        return site.fit_underground().is_some_and(|offset| {
            translate(pieces, offset);
            true
        });
    }
    if !in_height(bounds, 0) {
        return false;
    }
    match check {
        "surface" => supports_root(area, root),
        "surface_root_footprint" => supports_root(area, root) && root_footprint(area, root),
        "surface_footprint" => supports_root(area, root) && footprint(area, pieces, [0; 3]),
        "camp_surface" => {
            supports_root(area, root) && footprint(area, pieces, [0; 3]) && camps(area, pieces)
        }
        "fortified_village" => supports_root(area, root) && village(area, pieces),
        "anchored_complex" => {
            supports_root(area, root) && support(area, &samples(pieces), [0; 3], false)
        }
        "marine_surface" => marine(area, root),
        "wet_ruin" => wet_ruin(area, pieces),
        "level_site" | "grounded_surface" | "anchored_buried" | "discovery_dry_shelter" => {
            let offset = match check {
                "discovery_dry_shelter" => site.fit_shelter(),
                "anchored_buried" => site.fit_buried(),
                _ => site.fit_surface(),
            };
            if let Some(offset) = offset {
                translate(pieces, offset);
                true
            } else {
                false
            }
        }
        "floor" => pieces.iter().all(|p| {
            let floor = if p.kind == "feature" {
                root.bounds[1]
            } else {
                p.bounds[1]
            };
            grid(p.bounds)
                .all(|[x, z]| solid(area, x, floor - 1, z) && solid(area, x, floor - 4, z))
        }),
        _ => false,
    }
}

fn in_height(b: Bounds, dy: i32) -> bool {
    b[1] + dy >= MIN_Y && b[4] + dy < MAX_Y
}

fn solid(area: &Area<'_>, x: i32, y: i32, z: i32) -> bool {
    area.block(x, y, z) == 1
}

fn grade(piece: Piece) -> i32 {
    piece.bounds[1] + piece.delta
}

fn moved(mut b: Bounds, d: Point) -> Bounds {
    for i in 0..3 {
        b[i] += d[i];
        b[i + 3] += d[i];
    }
    b
}

fn translate(pieces: &mut [Piece], d: Point) {
    for p in pieces {
        p.bounds = moved(p.bounds, d);
        p.origin = std::array::from_fn(|i| p.origin[i] + d[i]);
        if let Some([x, z]) = p.parent {
            p.parent = Some([x + d[0], z + d[2]]);
        }
    }
}

fn wide(b: Bounds) -> bool {
    b[3] - b[0] >= 7 && b[5] - b[2] >= 7
}

// The four-block sampling grid always includes the far edge.
fn axis(lo: i32, hi: i32) -> impl Iterator<Item = i32> {
    (lo..hi).step_by(4).chain(std::iter::once(hi))
}
fn grid([a, _, b, c, _, d]: Bounds) -> impl Iterator<Item = Cell> {
    axis(a, c).flat_map(move |x| axis(b, d).map(move |z| [x, z]))
}

fn corners([a, _, b, c, _, d]: Bounds) -> impl Iterator<Item = Cell> {
    [a, a + (c - a) / 2, c]
        .into_iter()
        .flat_map(move |x| [b, b + (d - b) / 2, d].into_iter().map(move |z| [x, z]))
}

fn supports_root(area: &Area<'_>, root: Piece) -> bool {
    let [x, _, z] = root.locator();
    let y = grade(root);
    let floor = area.floor(x, z).clamp(y - 1, y);
    floor < MAX_Y && solid(area, x, floor - 1, z) && solid(area, x, floor - 4, z)
}

fn root_footprint(area: &Area<'_>, root: Piece) -> bool {
    let floor = grade(root);
    let (mut deep, mut total) = (0, 0);
    for [x, z] in grid(root.bounds) {
        if !(1..=8).any(|n| solid(area, x, floor - n, z)) {
            return false;
        }
        total += 1;
        deep += i32::from(solid(area, x, floor - 4, z));
    }
    deep * 10 >= total * 9
}

fn footprint(area: &Area<'_>, pieces: &[Piece], [dx, dy, dz]: Point) -> bool {
    let floor = grade(pieces[0]);
    let (mut all, mut supported) = (0, 0);
    for p in pieces {
        let y = grade(*p);
        if p.kind == "feature" || (y - floor).abs() > 3 || !wide(p.bounds) {
            continue;
        }
        let (mut n, mut ok) = (0, 0);
        for [x, z] in grid(p.bounds) {
            n += 1;
            if (1..=12).any(|depth| solid(area, x + dx, y + dy - depth, z + dz)) {
                ok += 1
            }
        }
        if ok * 3 < n {
            return false;
        }
        all += n;
        supported += ok;
    }
    supported * 5 >= all * 3
}

fn level_site(area: &Area<'_>, [x0, y0, z0, x1, y1, z1]: Bounds) -> bool {
    (x0 - 1..=x1 + 1).all(|x| {
        (z0 - 1..=z1 + 1)
            .all(|z| solid(area, x, y0 - 2, z) && !(y0 + 2..=y1 + 2).any(|y| solid(area, x, y, z)))
    })
}

fn camps(area: &Area<'_>, pieces: &[Piece]) -> bool {
    let base = grade(pieces[0]);
    pieces.iter().filter(|p| p.projected).all(|p| {
        let y = grade(*p);
        (base - y).abs() <= 16
            && grid(p.bounds).all(|[x, z]| {
                let h = area.surface(x, z);
                (h - base).abs() <= 16 && (h - y).abs() <= 16 && solid(area, x, h - 1, z)
            })
    })
}

fn cell_basin(area: &Area<'_>, x: i32, z: i32) -> Option<Basin> {
    // The Java basin lookup applies to the whole cell, even outside its rim.
    Basin::at(
        &area.world.fields,
        (x & !1023) + 512,
        (z & !1023) + 512,
        false,
    )
}

fn wet_ruin(area: &Area<'_>, pieces: &[Piece]) -> bool {
    let (mut wet, mut total) = (0, 0);
    for p in pieces.iter().filter(|p| p.kind != "feature") {
        let [x, _, z] = p.locator();
        let Some(pool) = cell_basin(area, x, z) else {
            return false;
        };
        let y = pool.level as i32;
        if p.bounds[4] > y + 8 {
            return false;
        }
        total += 1;
        wet += i32::from(area.block(x, y - 1, z) == 2);
    }
    total > 0 && wet * 4 >= total * 3
}

fn marine(area: &Area<'_>, root: Piece) -> bool {
    let [x, _, z] = root.locator();
    let Some(pool) = cell_basin(area, x, z) else {
        return false;
    };
    let y = pool.level as i32;
    let floor = grade(root);
    (y - 8..=y + 1).contains(&floor)
        && grid(root.bounds).all(|[a, b]| {
            Basin::at(&area.world.fields, a, b, false)
                .is_some_and(|p| p.key == pool.key && p.r < 1. && p.level > p.top)
                && area.block(a, y, b) == 2
                && area.block(a, floor - 4, b) == 2
                && (y + 1..=root.bounds[4]).all(|h| area.block(a, h, b) == 0)
        })
}

struct Site<'a, 'w> {
    area: &'a Area<'w>,
    id: &'a str,
    check: &'a str,
    pieces: &'a [Piece],
    bounds: Bounds,
    stub: Point,
    chunk: Cell,
}

// Fit order matters: the first accepted translation determines the locator.
const OFFSETS: [Cell; 17] = [
    [0, 0],
    [8, 0],
    [0, 8],
    [-8, 0],
    [0, -8],
    [16, 0],
    [0, 16],
    [-16, 0],
    [0, -16],
    [16, 16],
    [-16, 16],
    [-16, -16],
    [16, -16],
    [32, 0],
    [0, 32],
    [-32, 0],
    [0, -32],
];
fn perimeter(radius: i32) -> impl Iterator<Item = Cell> {
    (-radius..=radius).step_by(8).flat_map(move |dx| {
        (-radius..=radius)
            .step_by(8)
            .filter(move |dz| dx.abs().max(dz.abs()) == radius)
            .map(move |dz| [dx, dz])
    })
}

impl Site<'_, '_> {
    fn fits(&self, [dx, dz]: Cell, halo: i32) -> bool {
        let [x, z] = self.chunk.map(|v| v * 16);
        let [x0, _, z0, x1, _, z1] = self.bounds;
        x0 + dx - halo >= x - 128
            && x1 + dx + halo <= x + 143
            && z0 + dz - halo >= z - 128
            && z1 + dz + halo <= z + 143
    }

    fn valid_biome(&self, [dx, dy, dz]: Point) -> bool {
        let [x, y, z] = self.stub;
        PROFILE.rules[self.id]
            .biomes
            .binary_search(&self.area.biome(x + dx, y + dy, z + dz))
            .is_ok()
    }

    fn surface_target(&self, [dx, dz]: Cell, halo: i32) -> Option<Point> {
        if !self.fits([dx, dz], halo) {
            return None;
        }
        let root = self.pieces[0];
        let [x, _, z] = root.locator();
        let h = self.area.surface(x + dx, z + dz);
        let dy = h - grade(root);
        (dy.abs() <= 12 && in_height(self.bounds, dy) && solid(self.area, x + dx, h - 1, z + dz))
            .then_some([dx, dy, dz])
    }

    fn fit_surface(&self) -> Option<Point> {
        OFFSETS
            .into_iter()
            .filter_map(|offset| self.surface_target(offset, 12))
            .find(|&d| {
                let good = if self.check == "level_site" {
                    level_site(self.area, moved(self.bounds, d))
                } else {
                    footprint(self.area, self.pieces, d)
                };
                good && self.valid_biome(d)
            })
    }

    fn fit_shelter(&self) -> Option<Point> {
        if super::discovery_check(self.area, self.check, self.pieces) {
            return Some([0; 3]);
        }
        let [x, y, z] = self.stub;
        let mut copy = self.pieces.to_vec();
        (8..=24)
            .step_by(8)
            .flat_map(perimeter)
            .find_map(|[dx, dz]| {
                let dy = self.area.surface(x + dx, z + dz) - y;
                let d = [dx, dy, dz];
                if dy.abs() > 8 || !in_height(self.bounds, dy) || !self.valid_biome(d) {
                    return None;
                }
                copy.copy_from_slice(self.pieces);
                translate(&mut copy, d);
                super::discovery_check(self.area, self.check, &copy).then_some(d)
            })
    }

    fn fit_buried(&self) -> Option<Point> {
        let root = self.pieces[0];
        let [x, _, z] = root.locator();
        let mut roof = exterior_roof(self.pieces);
        roof.retain(|p| p[1] < root.bounds[1]);
        if roof.is_empty() {
            return None;
        }
        let sampled = samples(self.pieces);
        (0..=128)
            .step_by(8)
            .flat_map(perimeter)
            .filter_map(|offset| self.surface_target(offset, 0))
            .find(|&d| {
                solid(self.area, x + d[0], grade(root) + d[1] - 4, z + d[2])
                    && support(self.area, &sampled, d, true)
                    && roof_covered(self.area, &roof, d)
                    && self.valid_biome(d)
            })
    }

    fn fit_underground(&self) -> Option<Point> {
        let cavern = matches!(self.check, "cavern" | "cabin_cavern");
        let halo = if cavern {
            12
        } else if self.check == "buried_arena" {
            3
        } else {
            0
        };
        let root = self.pieces[0];
        let [x, _, z] = root.locator();
        let lowest = MIN_Y + 5 - self.bounds[1];
        let highest = MAX_Y - if cavern { 20 } else { 2 } - self.bounds[4];
        let roof = if matches!(
            self.check,
            "buried_complex" | "buried_rooms" | "buried_arena"
        ) {
            exterior_roof(self.pieces)
        } else {
            Vec::new()
        };
        let mut sampled = None;
        let mut floors = None;
        for offset @ [dx, dz] in OFFSETS
            .into_iter()
            .filter(|[x, z]| x.abs() != 8 && z.abs() != 8)
        {
            if !self.fits(offset, halo) {
                continue;
            }
            let (a, b) = (x + dx, z + dz);
            for dy in (lowest..=highest).rev().step_by(4) {
                let floor = root.bounds[1] + dy;
                let d = [dx, dy, dz];
                if !solid(self.area, a, floor - 1, b) || !solid(self.area, a, floor - 4, b) {
                    continue;
                }
                // Most ruin attempts have no exposed slab. Reject those before
                // sampling every room in the underground assembly.
                if self.check == "ruins_enclosed" && !ruins(self.area, self.pieces, d) {
                    continue;
                }
                let points = sampled.get_or_insert_with(|| samples(self.pieces));
                if !support(self.area, points, d, true) || !roof_covered(self.area, &roof, d) {
                    continue;
                }
                let valid = match self.check {
                    "buried_rooms" => {
                        let points = floors.get_or_insert_with(|| exterior_floors(self.pieces));
                        points.iter().all(|&[x, y, z]| {
                            solid(self.area, x + dx, y + dy, z + dz)
                                && solid(self.area, x + dx, y + dy - 3, z + dz)
                        })
                    }
                    "buried_arena" => self
                        .pieces
                        .iter()
                        .filter(|p| p.template == ARENA && p.kind == "single")
                        .all(|p| arena(self.area, moved(p.bounds, d))),
                    "enclosed_floor" => {
                        let [x0, y, z0, x1, _, z1] = moved(root.bounds, d);
                        (x0..=x1).all(|x| (z0..=z1).all(|z| solid(self.area, x, y - 1, z)))
                    }
                    "cavern" | "cabin_cavern" => self.cavern(d),
                    _ => true,
                };
                if valid {
                    return Some(d);
                }
            }
        }
        None
    }

    fn cavern(&self, d: Point) -> bool {
        let cabin = self.check == "cabin_cavern";
        if cabin {
            let [x0, y0, z0, x1, y1, z1] = moved(self.pieces[0].bounds, d);
            for x in x0 - 3..=x1 + 3 {
                for z in z0 - 3..=z1 + 3 {
                    if ![y0 - 1, y1 + 6, y1 + 8]
                        .into_iter()
                        .all(|y| solid(self.area, x, y, z))
                    {
                        return false;
                    }
                }
            }
        }
        let opening = Cavern {
            cabin,
            bounds: moved(self.bounds, d),
            parts: self.pieces.iter().map(|p| moved(p.bounds, d)).collect(),
        };
        let (mut n, mut covered) = (0, 0);
        for p in self.pieces.iter().filter(|p| p.kind != "feature") {
            let [a, _, b] = p.locator();
            let (x, z) = (a + d[0], b + d[2]);
            let roof = opening.interval(x, z).1.ceil() as i32;
            let ok = solid(self.area, x, roof + 2, z) && solid(self.area, x, roof + 6, z);
            if n == 0 && !ok {
                return false;
            }
            n += 1;
            covered += i32::from(ok);
        }
        n > 0 && covered * 5 >= n * 3 && opening.separates_basins(self.area)
    }
}

// A room immediately underneath another replaces the natural support check
// there. Small pieces still count repeated samples at coincident coordinates.
struct Samples {
    bounds: Bounds,
    points: Vec<Cell>,
}
fn exposed(pieces: &[Piece], [x, y, z]: Point) -> bool {
    !pieces.iter().any(|p| {
        let [a, b, c, d, e, f] = p.bounds;
        a <= x && x <= d && b <= y && y <= e && c <= z && z <= f
    })
}
fn samples(pieces: &[Piece]) -> Vec<Samples> {
    pieces
        .iter()
        .filter(|p| p.kind != "feature")
        .map(|p| {
            let points = corners(p.bounds)
                .filter(|&[x, z]| exposed(pieces, [x, p.bounds[1] - 1, z]))
                .collect();
            Samples {
                bounds: p.bounds,
                points,
            }
        })
        .collect()
}
fn support(area: &Area<'_>, samples: &[Samples], [dx, dy, dz]: Point, underground: bool) -> bool {
    let total = samples.iter().map(|p| p.points.len()).sum::<usize>();
    let (mut missed, mut open) = (0, 0);
    for p in samples {
        let mut unsupported = 0;
        for &[x, z] in &p.points {
            let (x, z) = (x + dx, z + dz);
            if !(1..=5).any(|k| solid(area, x, p.bounds[1] + dy - k, z)) {
                unsupported += 1;
                missed += 1;
                if missed * 5 > total * 2
                    || (wide(p.bounds) && unsupported * 3 > p.points.len() * 2)
                {
                    return false;
                }
            }
            if underground && !solid(area, x, p.bounds[4] + dy + 2, z) {
                open += 1;
                if open * 5 > total * 3 {
                    return false;
                }
            }
        }
    }
    total > 0
}

fn exterior_floors(pieces: &[Piece]) -> Vec<Point> {
    pieces
        .iter()
        .filter(|p| wide(p.bounds) && p.bounds[4] - p.bounds[1] >= 4)
        .flat_map(|p| grid(p.bounds).map(move |[x, z]| [x, p.bounds[1] - 1, z]))
        .filter(|&point| exposed(pieces, point))
        .collect()
}

fn exterior_roof(pieces: &[Piece]) -> Vec<Point> {
    let mut roof = HashMap::<Cell, i32>::new();
    for p in pieces.iter().filter(|p| p.kind != "feature") {
        let [x0, _, z0, x1, y, z1] = p.bounds;
        // A single world-aligned grid counts the highest roof in each column.
        for x in (((x0 + 3) & !3)..=x1).step_by(4) {
            for z in (((z0 + 3) & !3)..=z1).step_by(4) {
                let top = roof.entry([x, z]).or_insert(y);
                *top = (*top).max(y);
            }
        }
    }
    roof.into_iter().map(|([x, z], y)| [x, y, z]).collect()
}

fn roof_covered(area: &Area<'_>, roof: &[Point], [dx, dy, dz]: Point) -> bool {
    let mut gaps = 0;
    for &[x, y, z] in roof {
        if !solid(area, x + dx, y + dy + 2, z + dz) || !solid(area, x + dx, y + dy + 6, z + dz) {
            gaps += 1;
            if gaps * 4 > roof.len() {
                return false;
            }
        }
    }
    true
}

fn arena(area: &Area<'_>, [x0, y0, z0, x1, y1, z1]: Bounds) -> bool {
    (1..=3).all(|margin| {
        (x0..=x1).all(|x| {
            (z0..=z1).all(|z| solid(area, x, y0 - margin, z) && solid(area, x, y1 + margin, z))
        }) && (y0..=y1).all(|y| {
            (x0..=x1).all(|x| solid(area, x, y, z0 - margin) && solid(area, x, y, z1 + margin))
                && (z0..=z1)
                    .all(|z| solid(area, x0 - margin, y, z) && solid(area, x1 + margin, y, z))
        })
    })
}

fn ruins(area: &Area<'_>, pieces: &[Piece], d: Point) -> bool {
    for (i, p) in pieces.iter().enumerate().filter(|(_, p)| wide(p.bounds)) {
        let b = moved(p.bounds, d);
        let y = b[1];
        let (mut gaps, mut open) = (0, 0);
        for [x, z] in corners(b) {
            if !solid(area, x, y - 1, z) && !solid(area, x, y - 2, z) {
                gaps += 1;
                if gaps > 1 {
                    return false;
                }
            }
            if !solid(area, x, y + 1, z) && !solid(area, x, y + 2, z) {
                open += 1
            }
        }
        if open < if i == 0 { 3 } else { 1 } {
            return false;
        }
    }
    true
}

struct Cavern {
    cabin: bool,
    bounds: Bounds,
    parts: Vec<Bounds>,
}

impl Cavern {
    fn interval(&self, x: i32, z: i32) -> (f64, f64) {
        let [x0, y0, z0, x1, y1, z1] = self.bounds;
        if self.cabin {
            let dx = (x0 - x).max(x - x1).max(0);
            let dz = (z0 - z).max(z - z1).max(0);
            let distance = f64::from(dx * dx + dz * dz).sqrt();
            return (
                f64::from(y0) - 0.5,
                f64::from(y1) + 4.5 - (distance - 2.).max(0.) * 2.,
            );
        }
        let seed = u64::from(x0 as u32) | (u64::from(z0 as u32) << 32);
        let noise = |s, k| analytic::noise(seed, f64::from(x), f64::from(z), s, k);
        let warp_x = 4. * noise(43., 101);
        let warp_z = 4. * noise(43., 102);
        let rough = 2.5 * noise(39., 103) + 0.75 * noise(13., 104);
        let mut ceiling = -2048.0_f64;
        for &[a, _, b, c, _, d] in &self.parts {
            let (w, h) = (c - a + 1, d - b + 1);
            let dx = (f64::from(x - (a + w / 2)) + warp_x) / (f64::from(w) * 0.5 + 8.);
            let dz = (f64::from(z - (b + h / 2)) + warp_z) / (f64::from(h) * 0.5 + 8.);
            let r = dx * dx + dz * dz;
            if r < 1. {
                ceiling = ceiling
                    .max(f64::from(y0 + 6) + f64::from(y1 - y0 + 2) * (1. - r).sqrt() + rough);
            }
        }
        (f64::from(y0 + 1) + 1.5 * noise(29., 105), ceiling)
    }

    fn separates_basins(&self, area: &Area<'_>) -> bool {
        let [x0, _, z0, x1, _, z1] = self.bounds;
        for x in x0 - 12..=x1 + 12 {
            for z in z0 - 12..=z1 + 12 {
                for lava in [false, true] {
                    let Some(pool) = Basin::at(&area.world.fields, x, z, lava) else {
                        continue;
                    };
                    let (mut low, mut high) = self.interval(x, z);
                    if high <= low {
                        low = f64::INFINITY;
                        high = f64::NEG_INFINITY
                    }
                    for &[a, b, c, d, e, f] in &self.parts {
                        if (a..=d).contains(&x) && (c..=f).contains(&z) {
                            low = low.min(f64::from(b));
                            high = high.max(f64::from(e));
                        }
                    }
                    if high >= low
                        && high + 6. >= pool.top - 12.
                        && low - 6. <= pool.top.max(pool.level)
                    {
                        return false;
                    }
                }
            }
        }
        true
    }
}

fn village(area: &Area<'_>, pieces: &mut Vec<Piece>) -> bool {
    let mut kept = Vec::new();
    let mut ground = HashMap::new();
    let mut houses = 0;
    let base = pieces[0].bounds[1];
    for (i, p) in pieces.iter().enumerate() {
        if p.kind != "single" {
            return false;
        }
        let [x0, y, z0, x1, _, z1] = p.bounds;
        let joint = if i == 0 {
            None
        } else {
            let Some(key) = p.parent else { continue };
            let Some(&height) = ground.get(&key) else {
                continue;
            };
            Some((key, height))
        };
        // Point decorations never contribute a floor or count as a house.
        if x0 == x1 && z0 == z1 {
            if joint.is_some_and(|(_, height)| (0..=12).contains(&(y - height))) {
                kept.push(*p);
            }
            continue;
        }
        if (y - base).abs() > 12 {
            continue;
        }
        let Some(floor) = village_floor(area, p, &ground) else {
            if i == 0 {
                return false;
            }
            continue;
        };
        if let Some((start, height)) = joint {
            if !linked(&floor, start, height, p.projected) {
                continue;
            }
            if !p.projected {
                houses += 1
            }
        }
        ground.extend(floor);
        kept.push(*p);
    }
    *pieces = kept;
    houses >= 2
}

fn village_floor(
    area: &Area<'_>,
    p: &Piece,
    ground: &HashMap<Cell, i32>,
) -> Option<HashMap<Cell, i32>> {
    let mut floor = HashMap::new();
    // VillageTerrain tests original non-air blocks before jigsaw final states.
    for ([x, mut y, z], flags) in p.blocks() {
        if flags & 0x80 == 0 {
            continue;
        }
        let height = y - p.origin[1];
        if height != 0 {
            if !p.projected && height > 3 && solid(area, x, y, z) {
                return None;
            }
            continue;
        }
        if ground.contains_key(&[x, z]) {
            return None;
        }
        if p.projected {
            let top = area.surface(x, z) - 1;
            if (top - y).abs() > 5 || !solid(area, x, top, z) {
                return None;
            }
            y = top;
        } else if !solid(area, x, y - 4, z) {
            return None;
        }
        floor.insert([x, z], y);
    }
    (!floor.is_empty()).then_some(floor)
}

fn linked(floor: &HashMap<Cell, i32>, start: Cell, height: i32, road: bool) -> bool {
    let mut visited = HashSet::new();
    let mut queue = VecDeque::from([(start, height)]);
    while let Some(([x, z], h)) = queue.pop_front() {
        for next in [[x, z - 1], [x + 1, z], [x, z + 1], [x - 1, z]] {
            if let Some(&y) = floor.get(&next)
                && (y - h).abs() <= 1
                && visited.insert(next)
            {
                if !road {
                    return true;
                }
                queue.push_back((next, y));
            }
        }
    }
    visited.len() == floor.len()
}
