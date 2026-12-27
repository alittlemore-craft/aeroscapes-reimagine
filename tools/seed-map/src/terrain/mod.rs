//! Base surfaces for the 1.6.0 island preset. Excludes features, structure
//! adjustments, carvers and pressure aquifers outside the custom basins.
mod airships;
mod analytic;
mod area;
mod climate;
mod discovery;
pub(crate) mod dodo;
mod fossils;
mod habitat;
mod jigsaw;
mod mineshafts;
mod noise;
#[cfg(test)]
mod reference;
mod regions;
pub(crate) mod rings;
pub mod starts;
mod stops;
mod tree;
mod zoom;

use noise::{Fields, mix, unit};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Surface {
    /// First air above this span, including the water or lava surface.
    pub y: i32,
    pub material: u8,
}

pub const VOID: &str = "aeroscapes_reimagine:void";

pub struct Terrain {
    fields: Fields,
    seed: i64,
    climate: climate::Climate,
    zoom_seed: i64,
}

impl Terrain {
    pub fn new(seed: i64) -> Self {
        Self {
            fields: Fields::new(seed),
            seed,
            climate: climate::Climate::new(seed),
            zoom_seed: zoom::seed(seed),
        }
    }

    pub fn column(&self, x: i32, z: i32) -> Vec<Surface> {
        let f = &self.fields;
        let c = Column::new(f, x, z);
        let has_detail = !c.pools.is_empty() || !c.islands.is_empty();
        let sample = |n: usize, row| {
            let (px, pz) = corner(x, z, n);
            lattice(f, px, pz, row, has_detail)
        };
        if (x | z) & 3 == 0 {
            heights::<1>(&c, x, z, sample)
        } else {
            heights::<4>(&c, x, z, sample)
        }
    }

    /// Row-major columns, with X varying fastest. Dense tiles reuse all
    /// 4x8x4 lattice samples, including the far edge needed for interpolation.
    pub fn tile(&self, x0: i32, z0: i32, step: i32, side: i32) -> Vec<Vec<Surface>> {
        let mut columns = Vec::with_capacity((side * side) as usize);
        if step >= 4 {
            for j in 0..side {
                for i in 0..side {
                    columns.push(self.column(x0 + i * step, z0 + j * step));
                }
            }
            return columns;
        }

        let f = &self.fields;
        let (gx, gz) = (x0 & !3, z0 & !3);
        let span = (side - 1) * step;
        let width = ((x0 + span - gx) >> 2) + 2;
        let height = ((z0 + span - gz) >> 2) + 2;
        let mut nodes = Vec::with_capacity((width * height) as usize);
        for j in 0..height {
            for i in 0..width {
                let (x, z) = (gx + 4 * i, gz + 4 * j);
                let samples: [[f64; 2]; 65] = std::array::from_fn(|r| lattice(f, x, z, r, true));
                nodes.push((coast(f.land(x, z)), samples));
            }
        }

        for j in 0..side {
            for i in 0..side {
                let (x, z) = (x0 + i * step, z0 + j * step);
                let at = |a, b| {
                    let index: i32 = ((b - gz) >> 2) * width + ((a - gx) >> 2);
                    &nodes[index as usize]
                };
                let c = Column::with_coast(f, x, z, |a, b| at(a, b).0);
                let points: [_; 4] = std::array::from_fn(|n| {
                    let (a, b) = corner(x, z, n);
                    &at(a, b).1
                });
                columns.push(heights::<4>(&c, x, z, |n, row| points[n][row]));
            }
        }
        columns
    }

    #[cfg(test)]
    fn near(&self, x: i32, y: i32, z: i32) -> bool {
        habitat::near(self, x, y, z)
    }

    fn delegate(&self, search: &mut tree::Search, x: i32, y: i32, z: i32) -> &'static str {
        let region = regions::region(self.seed, x, z);
        search.nearest(region, self.climate.sample(x, y, z))
    }

    fn deferred_biome(&self, search: &mut tree::Search, x: i32, y: i32, z: i32) -> &'static str {
        regions::replacement(self.seed, x, z, || {
            search.nearest(6, self.climate.sample(x, y, z))
        })
        .unwrap_or_else(|| {
            habitat::choose(
                self,
                x,
                y,
                z,
                false,
                |a, b, c| self.climate.sample64(a, b, c),
                |a, b, c| self.delegate(search, a, b, c),
            )
        })
    }

    fn sample_biome(
        &self,
        search: &mut tree::Search,
        x: i32,
        y: i32,
        z: i32,
        ordered: bool,
    ) -> &'static str {
        if let Some(id) = regions::replacement(self.seed, x, z, || {
            search.nearest(6, self.climate.sample(x, y, z))
        }) {
            return id;
        }
        let near = habitat::near(self, x, y, z);
        // Java advances the delegate's tie history even in empty space.
        if !near && !ordered {
            return VOID;
        }
        let biome = habitat::choose(
            self,
            x,
            y,
            z,
            near,
            |a, b, c| self.climate.sample64(a, b, c),
            |a, b, c| self.delegate(search, a, b, c),
        );
        if near { biome } else { VOID }
    }

    fn noise_biome(&self, x: i32, y: i32, z: i32) -> &'static str {
        let mut search = tree::Search::default();
        let id = self.sample_biome(&mut search, x, y, z, false);
        if !search.tied {
            return id;
        }
        // Resolve a tie in Y/Z/X order within the section. A viewport's
        // traversal and worker scheduling must never change a biome ID.
        let mut search = tree::Search::default();
        let (x0, y0, z0) = (x & !15, y & !15, z & !15);
        for dy in (y0..=y).step_by(4) {
            for dz in (z0..z0 + 16).step_by(4) {
                for dx in (x0..x0 + 16).step_by(4) {
                    let current = self.sample_biome(&mut search, dx, dy, dz, true);
                    if (dx, dy, dz) == (x, y, z) {
                        return current;
                    }
                }
            }
        }
        unreachable!()
    }

    /// Block-level biome. Minecraft warps the 4-block lattice before sampling.
    pub fn biome(&self, x: i32, y: i32, z: i32) -> &'static str {
        let [a, b, c] = self.biome_cell(x, y, z);
        self.noise_biome(a, b, c)
    }

    fn biome_cell(&self, x: i32, y: i32, z: i32) -> [i32; 3] {
        let [a, b, c] = zoom::select(self.zoom_seed, [x, y, z]);
        // ChunkAccess clamps the chosen cell after the block-level warp.
        [a, b.clamp(-128, 380), c]
    }

    pub fn biome_tile(&self, origin: [i32; 3], step: i32, side: i32) -> Vec<&'static str> {
        let [x0, y, z0] = origin;
        let mut cells = std::collections::HashMap::new();
        let mut ids = Vec::with_capacity((side * side) as usize);
        for j in 0..side {
            for i in 0..side {
                let (x, z) = (x0 + i * step, z0 + j * step);
                let id = if step >= 4 {
                    self.biome(x, y, z)
                } else {
                    let p @ [a, b, c] = self.biome_cell(x, y, z);
                    *cells.entry(p).or_insert_with(|| self.noise_biome(a, b, c))
                };
                ids.push(id);
            }
        }
        ids
    }
}

fn smooth(t: f64) -> f64 {
    let t = t.clamp(0., 1.);
    t * t * (3. - 2. * t)
}
fn lerp(a: f64, b: f64, t: f64) -> f64 {
    a + t * (b - a)
}

fn coast(c: f64) -> f64 {
    if !(-1.2..-0.11).contains(&c) {
        return 0.;
    }
    let x = c as f32;
    if x < -1.15 {
        return ((x + 1.15) * 0.1) as f64;
    }
    let (a, b, left, right, m0, m1) = if x < -0.8 {
        (-1.15, -0.8, 0., -0.95, 0.1, 1.)
    } else {
        (-0.8, -0.11, -0.95, 0., 1., 0.8)
    };
    let t = (x - a) / (b - a);
    let p = m0 * (b - a) - (right - left);
    let q = (right - left) - m1 * (b - a);
    (left + t * (right - left) + t * (1. - t) * (p + t * (q - p))) as f64
}

// For y < 32 the lower ramp dominates whenever the cubic term
// can make the result positive. Only the sign is used by this fixture.
fn original(y: f64, raw: f64, penalty: f64) -> f64 {
    let rise = if y < 32. {
        ((y + 128.) / 48.).clamp(0., 1.)
    } else {
        1.
    };
    let taper = lerp(1., 0.875, ((y - 216.) / 168.).clamp(0., 1.));
    let v = (0.7 * (-0.1865 + 0.7 * rise * (0.1865 + (-20. + taper * (20. + raw * raw * raw)))))
        .clamp(-1., 1.);
    v / 2. - v * v * v / 24. + penalty * (2.25 * ((y + 64.) / 256.).clamp(0., 1.))
}

struct Basin {
    key: u64,
    r: f64,
    level: f64,
    top: f64,
    bottom: f64,
    material: u8,
}
impl Basin {
    fn at(f: &Fields, x: i32, z: i32, lava: bool) -> Option<Self> {
        let (a, b) = (x.div_euclid(1024), z.div_euclid(1024));
        let k = f.layout
            ^ (a as i64 * 341873128712) as u64
            ^ (b as i64 * 132897987541) as u64
            ^ if lava { 0x7a2d84e103b } else { 0x3b7c92bd981 };
        let v = |n| unit(mix(k.wrapping_add(n)));
        if v(0) >= if lava { 0.22 } else { 0.65 } {
            return None;
        }
        let center = |i, n| {
            i * 1024
                + if lava {
                    384 + (v(n) * 256.) as i32
                } else {
                    448 + (v(n) * 128.) as i32
                }
        };
        let (cx, cz) = (center(a, 1), center(b, 2));
        if !lava && f.land(cx, cz) >= -0.16 {
            return None;
        }
        let noise = |s, t| analytic::noise(k, x as f64, z as f64, s, t);
        let radius = |n| {
            if lava {
                100. + v(n) * 72.
            } else {
                224. + v(n) * 32.
            }
        };
        let dx = ((x - cx) as f64 + 45. * noise(137., 81)) / radius(4);
        let dz = ((z - cz) as f64 + 45. * noise(137., 82)) / radius(5);
        let r = dx.hypot(dz) + 0.26 * noise(97., 83) + 0.08 * noise(29., 84);
        if r >= 1.22 {
            return None;
        }
        let level = if lava {
            -40. + (v(3) * 32.).floor()
        } else {
            144. + (v(3) * 64.).floor()
        };
        let depth = if lava {
            18. + (v(6) * 10.).floor()
        } else {
            64. + (v(6) * 24.).floor()
        };
        let top = if r > 1. {
            level + 12. - (depth + 35.) * ((r - 1.) / 0.22).min(1.)
                + 9. * noise(39., 88) * ((r - 1.) / 0.1).min(1.)
        } else {
            let w = smooth((r - 0.35) / 0.65);
            level - depth
                + (depth + 12.) * w
                + (18. * noise(150., 85) + 9. * noise(56., 86) + 3. * noise(19., 87)) * (1. - w)
        };
        let bottom = (level - depth - 25. - 35. * (1. - r / 1.22).sqrt()
            + 16. * noise(91., 89)
            + 6. * noise(27., 90))
        .max(-121.);
        Some(Self {
            key: k,
            r,
            level,
            top,
            bottom,
            material: if lava { 3 } else { 2 },
        })
    }
    fn surface(&self, y: f64, form: f64, with_liner: bool) -> u8 {
        let cap = (1.22 - self.r) * 4.;
        let signed = cap.min(((self.top - y) / 12.).min((y - self.bottom) / 12.));
        if y > -125. && signed + form * smooth(cap / 0.4) > 0. {
            return 1;
        }
        if self.material == 3 && (y < self.bottom - 4. || y > self.level + 16.) {
            return 0;
        }
        if self.r < 1. && y > self.top && y <= self.level {
            return self.material;
        }
        u8::from(with_liner && self.r < 1.05 && y >= self.top - 12. && y <= self.top)
    }
}

struct Column {
    islands: Vec<analytic::Shape>,
    pools: Vec<Basin>,
    penalty: f64,
}
impl Column {
    fn new(f: &Fields, x: i32, z: i32) -> Self {
        Self::with_coast(f, x, z, |a, b| coast(f.land(a, b)))
    }
    fn with_coast(f: &Fields, x: i32, z: i32, sample: impl Fn(i32, i32) -> f64) -> Self {
        // The coast spline is inside the interpolator. Applying it only at
        // the near corner can create spurious shelves between grid nodes.
        let penalty = if (x | z) & 3 == 0 {
            sample(x, z)
        } else {
            let line = |b| {
                let a = x & !3;
                lerp(sample(a, b), sample(a + 4, b), (x & 3) as f64 / 4.)
            };
            let b = z & !3;
            lerp(line(b), line(b + 4), (z & 3) as f64 / 4.)
        };
        let islands: Vec<_> = (0..5)
            .map(|i| analytic::shape(f.layout, x, z, i))
            .filter(|s| s.cap > 0.)
            .collect();
        let pools: Vec<_> = [true, false]
            .into_iter()
            .filter_map(|lava| Basin::at(f, x, z, lava))
            .collect();

        Self {
            islands,
            pools,
            penalty,
        }
    }
    fn material(&self, i: i32, aero: f64, detail: f64, with_liner: bool) -> u8 {
        let Self {
            islands,
            pools,
            penalty,
        } = self;
        let penalty = *penalty;
        let y = i as f64;
        let mut block = 0;
        if (y < 304. && original(y, aero, penalty) > 0.)
            || (i > -125
                && islands.iter().any(|s| {
                    let blend = s.lowland * smooth((y - s.top + 40.) / 22.);
                    s.density(i) + detail * (1. - 0.86 * blend) > 0.
                }))
        {
            block = 1;
        } else {
            for pool in pools {
                let kind = pool.surface(y, detail, with_liner);
                if kind == 1 {
                    block = 1;
                    break;
                }
                if block == 0 {
                    block = kind;
                }
            }
        }

        block
    }
}

fn corner(x: i32, z: i32, n: usize) -> (i32, i32) {
    (
        (x & !3) + (n as i32 & 1) * 4,
        (z & !3) + (n as i32 >> 1) * 4,
    )
}

fn lattice(f: &Fields, x: i32, z: i32, row: usize, has_detail: bool) -> [f64; 2] {
    let (x, y, z) = (x as f64, (row as i32 * 8 - 128) as f64, z as f64);
    let aero = if y <= 304. { f.aero(x, y, z) } else { 0. };
    let detail = if has_detail { f.detail(x, y, z) } else { 0. };
    [aero, detail]
}

// Aligned samples only need the near corner of each horizontal face.
fn heights<const N: usize>(
    c: &Column,
    x: i32,
    z: i32,
    sample: impl Fn(usize, usize) -> [f64; 2],
) -> Vec<Surface> {
    let mut out = Vec::new();
    let mut last = 0;
    scan::<N>(c, x, z, sample, |y, block| {
        if last != 0 && block == 0 {
            out.push(Surface { y, material: last });
        }
        last = block;
    });
    if last != 0 {
        out.push(Surface {
            y: 384,
            material: last,
        });
    }
    out
}

fn scan<const N: usize>(
    c: &Column,
    x: i32,
    z: i32,
    sample: impl Fn(usize, usize) -> [f64; 2],
    mut visit: impl FnMut(i32, u8),
) {
    let tx = (x & 3) as f64 / 4.;
    let tz = (z & 3) as f64 / 4.;
    let face = |r| -> [[f64; 2]; N] { std::array::from_fn(|n| sample(n, r)) };
    let mut a = face(0);
    for row in 0..64 {
        let b = face(row + 1);
        for step in 0..8 {
            let i = row as i32 * 8 + step - 128;
            let ty = step as f64 / 8.;
            let field = |k: usize| {
                let v = |n: usize| lerp(a[n][k], b[n][k], ty);
                if N == 1 {
                    v(0)
                } else {
                    lerp(lerp(v(0), v(1), tx), lerp(v(2), v(3), tx), tz)
                }
            };
            let block = c.material(i, field(0), field(1), true);
            visit(i, block);
        }
        a = b;
    }
}

#[cfg(test)]
#[test]
fn tile_reuses_noise_without_changing_surfaces() {
    for (seed, x0, z0, step) in [(1, -571, 558, 1), (42, -382, -638, 2), (42, -48, 96, 4)] {
        let world = Terrain::new(seed);
        let side = 6;
        let tile = world.tile(x0, z0, step, side);
        for j in 0..side {
            for i in 0..side {
                let (x, z) = (x0 + i * step, z0 + j * step);
                assert_eq!(
                    tile[(j * side + i) as usize],
                    world.column(x, z),
                    "{seed} {x} {z}"
                );
            }
        }
    }
}
