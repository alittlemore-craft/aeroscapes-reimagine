use super::noise::{mix, unit};

const LARGE: u64 = 0x576da367de7;

fn random(v: u64) -> f64 {
    unit(mix(v))
}

fn key(seed: u64, i: i32, j: i32, salt: u64) -> u64 {
    seed ^ (i64::from(i) * 341873128712) as u64 ^ (i64::from(j) * 132897987541) as u64 ^ salt
}

pub fn noise(seed: u64, x: f64, z: f64, scale: f64, salt: u64) -> f64 {
    let (a, b) = (x / scale, z / scale);
    let (i, j) = (a.floor() as i32, b.floor() as i32);
    let (u, v) = (a - f64::from(i), b - f64::from(j));
    let fade = |t: f64| t * t * t * (t * (t * 6. - 15.) + 10.);
    let (wu, wv) = (fade(u), fade(v));
    let gradient = |p: i32, q: i32| {
        let dx = u - f64::from(p);
        let dz = v - f64::from(q);
        let diagonal = std::f64::consts::FRAC_1_SQRT_2;
        match (random(key(seed, i + p, j + q, salt)) * 8.) as u8 {
            0 => dx,
            1 => -dx,
            2 => dz,
            3 => -dz,
            4 => (dx + dz) * diagonal,
            5 => (dx - dz) * diagonal,
            6 => (-dx + dz) * diagonal,
            _ => (-dx - dz) * diagonal,
        }
    };
    let row = |q| gradient(0, q) * (1. - wu) + gradient(1, q) * wu;
    ((row(0) * (1. - wv) + row(1) * wv) * 1.4).clamp(-1., 1.)
}

fn smooth(v: f64) -> f64 {
    let t = v.clamp(0., 1.);
    t * t * (3. - 2. * t)
}

#[derive(Clone, Copy, Debug)]
pub struct Shape {
    pub cap: f64,
    pub top: f64,
    pub bottom: f64,
    pub scale: f64,
    pub lowland: f64,
}

impl Shape {
    const EMPTY: Self = Self {
        cap: -1.,
        top: 0.,
        bottom: 0.,
        scale: 1.,
        lowland: 0.,
    };
    pub fn density(self, y: i32) -> f64 {
        if self.scale == 1. {
            return -1.;
        }
        let y = f64::from(y);
        self.cap
            .min(((self.top - y) / self.scale).min((y - self.bottom) / self.scale))
    }
}

fn small(seed: u64, x: i32, z: i32, layer: u8) -> Option<(Shape, Option<(i32, i32)>)> {
    let (i, j) = (x.div_euclid(256), z.div_euclid(256));
    let cell = key(seed, i, j, u64::from(layer) * 42595009);
    let r = |offset| random(cell.wrapping_add(offset));
    if r(0) >= 0.12 {
        return None;
    }
    let (x, z) = (f64::from(x), f64::from(z));
    let n = |scale, salt| noise(seed, x, z, scale, salt);
    let cx = f64::from(i * 256 + 80) + (r(1) * 96.).floor();
    let cz = f64::from(j * 256 + 80) + (r(2) * 96.).floor();

    let radius = 16. + r(4) * r(4) * 48.;
    let aspect = 0.75 + r(9) * 0.35;
    let dx = (x - cx + 7. * n(23., 11)) / radius;
    let dz = (z - cz + 7. * n(23., 12)) / (radius * aspect);
    let edge = 1. - dx.hypot(dz) + 0.2 * n(11., 13);
    if edge < -0.25 {
        return None;
    }
    let anchor = -72. + f64::from(layer) * 94. + r(3) * 60. - 30.;
    let top = anchor + 9. * n(29., 14) + 4. * n(9., 15);
    let bottom = (top - radius * (0.45 + 0.7 * edge.max(0.).sqrt()) + 7. * n(17., 16)).max(-121.);
    let center = (r(10) < 0.4).then_some((cx as i32 & !3, cz as i32 & !3));
    Some((
        Shape {
            cap: edge * 2.,
            top,
            bottom,
            scale: 9.,
            lowland: 0.,
        },
        center,
    ))
}

pub(super) fn monobiome(seed: u64, x: i32, y: i32, z: i32) -> Option<(i32, i32, i32)> {
    (0..4).find_map(|layer| {
        let (shape, center) = small(seed, x, z, layer)?;
        let (x, z) = center?;
        let y = f64::from(y);
        (shape.cap > -0.2 && y >= shape.bottom - 32. && y <= shape.top + 32.).then_some((x, 256, z))
    })
}

pub(super) struct Large {
    pub superlarge: bool,
    pub shape: Shape,
    pub peak: f64,
    pub shelf: Option<(i32, i32, i32)>,
}

pub(super) fn large(seed: u64, x: i32, z: i32) -> Option<Large> {
    let (i, j) = (x.div_euclid(1536), z.div_euclid(1536));
    let cell = key(seed, i, j, LARGE);
    let r = |offset| random(cell.wrapping_add(offset));
    if r(0) >= 0.153 {
        return None;
    }
    let radius = |k: u64, d| 320. + random(k.wrapping_add(d)) * 192.;
    let (mut rx, mut rz) = (radius(cell, 3), radius(cell, 4));
    let mut kind = 5;
    if rx.max(rz) >= 400. {
        let isolated = (-1..=1).all(|a| {
            (-1..=1).all(|b| {
                let other = key(seed, i + a, j + b, LARGE);
                !(random(other) < 0.153
                    && random(other.wrapping_add(82)) > r(82)
                    && radius(other, 3).max(radius(other, 4)) >= 400.)
            })
        });
        if isolated {
            kind = if r(83) < 0.34 {
                6
            } else if r(83) < 0.67 {
                7
            } else {
                5
            };
        } else {
            let s = 364. / rx.max(rz);
            rx *= s;
            rz *= s;
        }
    }
    let (x, z) = (f64::from(x), f64::from(z));
    let n = |scale, salt| noise(cell, x, z, scale, salt);
    let cx = f64::from(i) * 1536. + 704. + r(1) * 128.;
    let cz = f64::from(j) * 1536. + 704. + r(2) * 128.;
    let anchor = -48. + (r(5) * 4.).floor() * 80.;
    let peak = if r(6) < 0.6 {
        let dx = (x - cx - rx * 0.15) / (rx * 0.7);
        let dz = (z - cz + rz * 0.1) / (rz * 0.75);
        let region = (1. - dx * dx - dz * dz).max(0.);
        let a = 1. - (n(118., 61) * 2.).abs().min(1.);
        let b = 1. - (n(67., 62) * 2.).abs().min(1.);
        (160. + r(7) * 80.).min(354. - anchor) * region * region * (0.25 + 0.55 * a * a + 0.2 * b)
    } else {
        0.
    };

    let mut dx = x - cx + 48. * n(180., 31);
    let mut dz = z - cz + 48. * n(180., 32);
    if kind != 5 && cell & 1 != 0 {
        std::mem::swap(&mut dx, &mut dz);
    }
    let mut closest = 8.0_f64;
    for lobe in 0..5 {
        let t = (lobe as f64 - 2.) * 0.5;
        let ax = t * rx * 0.54;
        let variation = r(40 + lobe) - 0.5;
        let az = rz
            * match kind {
                5 => 0.9 * variation,
                6 => 0.26 * t + 0.22 * variation,
                _ => 0.61 * t * t - 0.29 + 0.16 * variation,
            };
        let width = if kind == 6 { 0.28 } else { 0.36 };
        closest = closest
            .min(((dx - ax) / (rx * 0.43)).hypot((dz - az) / (rz * (width + r(50 + lobe) * 0.16))));
    }
    let horizontal = closest + 0.12 * n(57., 33);
    if horizontal > 1.12 {
        return None;
    }
    let cap = (1. - horizontal) * 3.;
    let lowland = smooth((cap - 0.06) / 0.44) * (1. - smooth((peak - 10.) / 20.));
    let mut top = (anchor
        + 27. * n(210., 71)
        + (14. - 11. * lowland) * n(77., 72)
        + (5. - 4. * lowland) * n(23., 73)
        + peak)
        .min(357.);
    let depth = (72. + r(8) * 20.).min(anchor + 112.);
    let mut bottom = (anchor - depth * (0.45 + 0.55 * (cap / 3.).max(0.).sqrt())
        + 19. * n(97., 74)
        + 8. * n(31., 75))
    .max(-121.);
    if cap < 0.6 {
        let taper = (top - bottom).max(0.) * smooth(1. - cap / 0.6);
        top -= taper * 0.75;
        bottom += taper * 0.25;
    }
    let shelf = if r(6) >= 0.6 && anchor >= 32. && cap >= 0.6 {
        let dx = (x - cx) / (0.78 * rx);
        let dz = (z - cz) / (0.55 * rz);
        (dx * dx + dz * dz + 0.30 * n(146., 101) < 1.).then_some((
            cx.floor() as i32 & !3,
            anchor as i32,
            cz.floor() as i32 & !3,
        ))
    } else {
        None
    };
    Some(Large {
        superlarge: rx.max(rz) >= 400.,
        shape: Shape {
            cap,
            top,
            bottom,
            scale: 16.,
            lowland,
        },
        peak,
        shelf,
    })
}

pub fn shape(seed: u64, x: i32, z: i32, layer: u8) -> Shape {
    match layer {
        0..=3 => small(seed, x, z, layer).map_or(Shape::EMPTY, |(s, _)| s),
        4 => large(seed, x, z).map_or(Shape::EMPTY, |l| l.shape),
        _ => panic!("Unexpected island layer"),
    }
}
