//! IslandStopStructure placement after the random-spread and exclusion checks.
use super::{Column, Terrain, coast, corner, lattice, scan};
use crate::sites::{Legacy, SETS};
use std::{cell::OnceCell, collections::HashMap, sync::LazyLock};

const STOPS: &str = "aeroscapes_reimagine:island_stops";
const LANDINGS: &str = "aeroscapes_reimagine:landing_decks";
const RESCUES: &str = "aeroscapes_reimagine:rescue_camps";
const CENTERS: &[(i32, i32)] = &[
    (7, 7),
    (4, 4),
    (11, 4),
    (4, 11),
    (11, 11),
    (7, 4),
    (11, 7),
    (4, 7),
    (7, 11),
];
const DECK_CENTERS: &[(i32, i32)] = &[
    (6, 7),
    (9, 7),
    (7, 6),
    (7, 9),
    (6, 4),
    (9, 4),
    (4, 6),
    (4, 9),
    (6, 11),
    (9, 11),
    (11, 6),
    (11, 9),
];

pub(crate) fn supports(set: &str) -> bool {
    matches!(set, STOPS | LANDINGS | RESCUES)
}

type Point = [i32; 3];

#[derive(PartialEq, Clone, Copy)]
enum Kind {
    Survey,
    Garden,
    Den,
    Rescue,
    Landing,
}

pub(crate) fn predict(
    world: &Terrain,
    set: &str,
    cx: i32,
    cz: i32,
) -> Option<(&'static str, Point)> {
    let lookup = |name| SETS.iter().find(|s| s.id == name);
    if !supports(set) || set == RESCUES && lookup(STOPS)?.contains(world.seed, cx, cz) {
        return None;
    }
    let raw = Chunk::new(world, cx, cz);
    if !CENTERS
        .iter()
        .any(|&(x, z)| raw.blocks(raw.x0 + x, raw.z0 + z)[7..].contains(&1))
    {
        return None;
    }
    let order = lookup(set)?.order(world.seed, cx, cz);
    let mut landings = None;
    for id in order {
        let kind = match id {
            "aeroscapes_reimagine:survey_camp" => Kind::Survey,
            "aeroscapes_reimagine:surviving_garden" => Kind::Garden,
            "aeroscapes_reimagine:fox_den" => Kind::Den,
            "aeroscapes_reimagine:rescue_camp" => Kind::Rescue,
            _ if set == LANDINGS => Kind::Landing,
            _ => continue,
        };
        let point = if kind == Kind::Landing {
            let found = landings.get_or_insert_with(|| raw.search(kind));
            match id {
                "aeroscapes_reimagine:landing_deck" => found.first,
                "aeroscapes_reimagine:landing_water_stop" => found.rainy,
                _ => found.terrace,
            }
        } else {
            raw.search(kind).first
        };
        if let Some(p) = point
            && raw.biome(p).overworld
        {
            return Some((id, p));
        }
    }
    None
}

#[derive(Default)]
struct Matches {
    first: Option<Point>,
    terrace: Option<Point>,
    rainy: Option<Point>,
}

struct Node {
    coast: f64,
    base: [f64; 65],
    detail: OnceCell<[f64; 65]>,
}

// Noise cells span 4x8x4 blocks. Stop searches usually touch only the center
// columns and a fraction of the footprint, even after several failed attempts.
pub(super) struct Chunk<'a> {
    world: &'a Terrain,
    x0: i32,
    z0: i32,
    nodes: [OnceCell<Box<Node>>; 25],
    columns: Vec<OnceCell<Box<[u8; 512]>>>,
    surfaces: Vec<OnceCell<Vec<(Point, &'static Biome)>>>,
}

impl<'a> Chunk<'a> {
    pub(super) fn new(world: &'a Terrain, cx: i32, cz: i32) -> Self {
        Self {
            world,
            x0: cx * 16,
            z0: cz * 16,
            nodes: std::array::from_fn(|_| OnceCell::new()),
            columns: vec![OnceCell::new(); 256],
            surfaces: vec![OnceCell::new(); 256],
        }
    }

    fn inside(&self, [x, _, z]: Point) -> bool {
        (x & !15, z & !15) == (self.x0, self.z0)
    }

    pub(super) fn blocks(&self, x: i32, z: i32) -> &[u8; 512] {
        debug_assert!(self.inside([x, 0, z]));
        let index = ((x & 15) + (z & 15) * 16) as usize;
        self.columns[index].get_or_init(|| {
            let fields = &self.world.fields;
            let node = |a: i32, b: i32| {
                let i = ((a - self.x0) / 4 + 5 * ((b - self.z0) / 4)) as usize;
                self.nodes[i].get_or_init(|| {
                    Box::new(Node {
                        coast: coast(fields.land(a, b)),
                        base: std::array::from_fn(|r| lattice(fields, a, b, r, false)[0]),
                        detail: OnceCell::new(),
                    })
                })
            };
            let column = Column::with_coast(fields, x, z, |a, b| node(a, b).coast);
            let detailed = !column.pools.is_empty() || !column.islands.is_empty();
            let points: [_; 4] = std::array::from_fn(|n| {
                let (a, b) = corner(x, z, n);
                let source = node(a, b);
                let detail = if detailed {
                    source.detail.get_or_init(|| {
                        std::array::from_fn(|r| {
                            fields.detail(f64::from(a), (r as f64) * 8. - 128., f64::from(b))
                        })
                    })
                } else {
                    &[0.; 65]
                };
                (&source.base, detail)
            });
            let mut blocks = [0; 512];
            scan::<4>(
                &column,
                x,
                z,
                |n, row| [points[n].0[row], points[n].1[row]],
                |y, state| blocks[(y + 128) as usize] = state,
            );
            Box::new(blocks)
        })
    }

    fn block(&self, p @ [x, y, z]: Point) -> u8 {
        if !self.inside(p) || !(-128..384).contains(&y) {
            return 0;
        }
        self.blocks(x, z)[(y + 128) as usize]
    }

    fn biome(&self, [x, y, z]: Point) -> &'static Biome {
        biome(self.world.noise_biome(x & !3, y & !3, z & !3))
    }

    fn candidates(&self, dx: i32, dz: i32) -> &[(Point, &'static Biome)] {
        self.surfaces[(dx + 16 * dz) as usize].get_or_init(|| {
            let (x, z) = (self.x0 + dx, self.z0 + dz);
            let blocks = self.blocks(x, z);
            let f = &self.world.fields;
            // The last sky check samples the density function at a single
            // point, bypassing both native interpolation and fluid placement.
            let mut direct = None;
            let mut candidates = Vec::new();
            for y in (-121..=374).rev() {
                let i = (y + 128) as usize;
                if blocks[i] != 1 || blocks[i + 1] != 0 {
                    continue;
                }
                let column = direct.get_or_insert_with(|| {
                    let land = coast(f.land(x, z));
                    Column::with_coast(f, x, z, |_, _| land)
                });
                let (a, b, c) = (f64::from(x), f64::from(y + 4), f64::from(z));
                if column.material(y + 4, f.aero(a, b, c), f.detail(a, b, c), false) == 1 {
                    continue;
                }
                candidates.push(([x, y, z], self.biome([x, y + 1, z])));
            }
            candidates
        })
    }

    fn search(&self, kind: Kind) -> Matches {
        let mut rng = Legacy::chunk(self.world.seed, self.x0 >> 4, self.z0 >> 4);
        let centers = if kind == Kind::Landing {
            DECK_CENTERS
        } else {
            CENTERS
        };
        let first = rng.next_int(centers.len() as i32) as usize;
        let mut found = Matches::default();
        for offset in 0..centers.len() {
            let (dx, dz) = centers[(first + offset) % centers.len()];
            for &(anchor @ [x, y, z], climate) in self.candidates(dx, dz) {
                if !climate.accepts(kind, [x, y + 1, z])
                    || kind == Kind::Garden && self.block([x, y - 1, z]) != 1
                {
                    continue;
                }
                let initial = rng.next_int(4);
                for turn in 0..if kind == Kind::Survey { 1 } else { 4 } {
                    let (fx, fz) =
                        [(0, -1), (1, 0), (0, 1), (-1, 0)][((initial + turn) & 3) as usize];
                    let site = Site {
                        anchor,
                        fx,
                        fz,
                        raw: self,
                    };
                    if !site.fits(kind) {
                        continue;
                    }
                    found.first.get_or_insert(anchor);
                    if kind != Kind::Landing {
                        return found;
                    }
                    if let Some(gutter @ [a, b, c]) = site.gutter() {
                        found.terrace.get_or_insert(anchor);
                        if biome(self.world.biome(a, b, c)).raining(gutter) {
                            found.rainy = Some(anchor);
                            return found;
                        }
                    }
                }
            }
        }
        found
    }
}

struct Site<'a> {
    anchor: Point,
    fx: i32,
    fz: i32,
    raw: &'a Chunk<'a>,
}

impl Site<'_> {
    fn pos(&self, x: i32, y: i32, z: i32) -> Point {
        let [a, b, c] = self.anchor;
        [
            a + z * self.fx + x * self.fz,
            b + y,
            c + z * self.fz - x * self.fx,
        ]
    }

    fn block(&self, x: i32, y: i32, z: i32) -> u8 {
        self.raw.block(self.pos(x, y, z))
    }

    fn supported(&self, x: i32, z: i32, depth: i32) -> bool {
        (0..=depth).map(|d| self.block(x, -d, z)).find(|&v| v != 0) == Some(1)
    }

    fn clear(&self, x: i32, z: i32, bottom: i32, top: i32) -> bool {
        (bottom..=top).all(|y| self.block(x, y, z) == 0)
    }

    fn fits(&self, kind: Kind) -> bool {
        if kind == Kind::Landing {
            return self.deck();
        }
        for x in -2..=2 {
            for z in -2..=2 {
                if !self.supported(x, z, 1)
                    || self.block(x, -2, z) != 1
                    || kind != Kind::Den && !self.clear(x, z, 1, 3)
                {
                    return false;
                }
            }
        }
        match kind {
            Kind::Survey => true,
            Kind::Garden => {
                (-2..=2).all(|v| {
                    [-3, 3]
                        .into_iter()
                        .all(|w| self.block(v, -1, w) == 1 && self.block(w, -1, v) == 1)
                }) && self.clear(0, 3, 1, 2)
                    && self.supported(0, 3, 1)
            }
            Kind::Den => {
                (-1..=1).any(|x| self.block(x, 1, -3) == 1)
                    && self.clear(1, 3, 1, 2)
                    && self.supported(1, 3, 1)
            }
            Kind::Rescue => self.rescue(),
            Kind::Landing => unreachable!(),
        }
    }

    fn rescue(&self) -> bool {
        self.raw.inside(self.pos(-2, 0, -2))
            && self.raw.inside(self.pos(2, 0, 4))
            && (3..=4).all(|z| (-1..=1).all(|x| self.supported(x, z, 1) && self.clear(x, z, 1, 3)))
            && (-2..=0).all(|x| self.clear(x, -2, 4, 9))
            && self.clear(-2, -1, 7, 9)
            && (-1..=2).all(|x| (0..=1).all(|z| self.clear(x, z, 4, 4)))
            && self.raw.inside(self.pos(0, 0, 5))
            && self.supported(0, 5, 1)
            && self.clear(0, 5, 1, 2)
    }

    fn deck(&self) -> bool {
        if !self.raw.inside(self.pos(-4, 0, -6)) || !self.raw.inside(self.pos(4, 0, 9)) {
            return false;
        }
        for x in -4_i32..=4 {
            for z in -5..=9 {
                let post = x.abs() == 4 && (z == -5 || z == -2);
                if post && !self.supported(x, z, 4)
                    || !self.clear(x, z, if z >= 5 { -2 } else { 1 }, 8)
                    || z <= 4 && self.block(x, 0, z) > 1
                {
                    return false;
                }
            }
        }
        (-1..=1).all(|x| self.supported(x, -6, 1) && self.clear(x, -6, 1, 2))
    }

    fn gutter(&self) -> Option<Point> {
        // Unlike the deck posts, the terrace requires a solid footing below
        // the floor itself. A step in the path needs an extra block of air.
        let floor = |x, y, z, head| {
            self.block(x, y, z) <= 1
                && (1..=3).map(|d| self.block(x, y - d, z)).find(|&b| b != 0) == Some(1)
                && self.clear(x, z, y + 1, y + head)
        };
        for rise in [0, -1, 1] {
            for side in [1, -1] {
                if !self.raw.inside(self.pos(side * 8, 0, -6))
                    || !self.raw.inside(self.pos(side * 8, 0, -3))
                {
                    continue;
                }
                let path = (0..5).all(|d| {
                    let step = rise == 1 && d == 2 || rise == -1 && d == 3;
                    floor(
                        side * d,
                        if d < 3 { 0 } else { rise },
                        -6,
                        if step { 3 } else { 2 },
                    )
                });
                if path && (5..=8).all(|x| (-6..=-3).all(|z| floor(x * side, rise, z, 6))) {
                    return Some(self.pos(7 * side, rise + 1, -4));
                }
            }
        }
        None
    }
}

#[derive(Default, Clone, Copy)]
struct Biome {
    temperature: f32,
    precipitation: bool,
    overworld: bool,
    underground: bool,
    ocean: bool,
    beach: bool,
    forest: bool,
}

fn biome(id: &str) -> &'static Biome {
    static BIOMES: LazyLock<HashMap<&str, Biome>> = LazyLock::new(|| {
        include_str!("../../data/island-stops-1.6.0.tsv")
            .lines()
            .skip(1)
            .map(|row| {
                let mut fields = row.split('\t');
                let id = fields.next().unwrap();
                let temperature = fields.next().unwrap().parse().unwrap();
                let tags = fields.next().unwrap();
                (
                    id,
                    Biome {
                        temperature,
                        precipitation: tags.contains('p'),
                        overworld: tags.contains('w'),
                        underground: tags.contains('u'),
                        ocean: tags.contains('o'),
                        beach: tags.contains('b'),
                        forest: tags.contains('f'),
                    },
                )
            })
            .collect()
    });
    static UNKNOWN: LazyLock<Biome> = LazyLock::new(Biome::default);
    BIOMES.get(id).unwrap_or(&UNKNOWN)
}

impl Biome {
    fn accepts(&self, kind: Kind, at: Point) -> bool {
        if !self.overworld || self.underground || self.ocean || self.beach && kind != Kind::Survey {
            return false;
        }
        match kind {
            Kind::Den => self.forest || self.precipitation && self.temperature <= 0.9,
            Kind::Garden => self.raining(at),
            _ => true,
        }
    }

    fn raining(&self, [x, y, z]: Point) -> bool {
        if !self.precipitation {
            return false;
        }
        let cooling = if y > 80 {
            let noise = temperature_noise(x, z);
            (noise + y as f32 - 80.) * 0.05 / 40.
        } else {
            0.
        };
        self.temperature - cooling >= 0.15
    }
}

// Vanilla's two climate probes each use one fixed octave of simplex noise.
fn permutation(seed: i64) -> [i32; 256] {
    let mut rng = Legacy::new(seed);
    // The first six draws supply three unused double-precision offsets.
    for _ in 0..6 {
        rng.next_int(1);
    }
    let mut p = std::array::from_fn(|i| i as i32);
    for i in 0..256 {
        p.swap(i, i + rng.next_int(256 - i as i32) as usize);
    }
    p
}

fn temperature_noise(x: i32, z: i32) -> f32 {
    static PERM: LazyLock<[i32; 256]> = LazyLock::new(|| permutation(1234));
    (simplex(&PERM, f64::from(x as f32 / 8.), f64::from(z as f32 / 8.)) * 8.) as f32
}

pub(super) fn biome_info(x: f64, z: f64) -> f64 {
    static PERM: LazyLock<[i32; 256]> = LazyLock::new(|| permutation(2345));
    simplex(&PERM, x, z)
}

fn simplex(perm: &[i32; 256], x: f64, z: f64) -> f64 {
    let p = |i: i32| perm[(i & 255) as usize];
    let skew = (x + z) * 0.5 * (3_f64.sqrt() - 1.);
    let (a, b) = ((x + skew).floor() as i32, (z + skew).floor() as i32);
    let g = (3. - 3_f64.sqrt()) / 6.;
    let u = f64::from(a + b) * g;
    let (x, z) = (x - (f64::from(a) - u), z - (f64::from(b) - u));
    let value = |i, j| {
        let x = x - f64::from(i) + f64::from(i + j) * g;
        let z = z - f64::from(j) + f64::from(i + j) * g;
        let s = (0.5 - x * x - z * z).max(0.);
        let hash = p(a + i + p(b + j)) % 12;
        let dx = if hash & 1 == 0 { x } else { -x };
        let dz = if hash & 2 == 0 { z } else { -z };
        let gradient = match hash {
            0..=3 => dx + dz,
            4..=7 => dx,
            _ if hash & 1 == 0 => z,
            _ => -z,
        };
        (s * s) * (s * s) * gradient
    };
    let mid = if x > z { value(1, 0) } else { value(0, 1) };
    70. * (value(0, 0) + mid + value(1, 1))
}

pub(super) fn overworld(id: &str) -> bool {
    biome(id).overworld
}
