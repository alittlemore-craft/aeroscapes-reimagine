pub(super) fn mix(mut v: u64) -> u64 {
    v = (v ^ (v >> 30)).wrapping_mul(0xbf58476d1ce4e5b9);
    v = (v ^ (v >> 27)).wrapping_mul(0x94d049bb133111eb);
    v ^ (v >> 31)
}

pub(super) fn unit(x: u64) -> f64 {
    (x >> 11) as f64 / 9007199254740992.0
}

#[derive(Clone, Copy)]
struct Stream(u64, u64);

impl Stream {
    fn world(seed: i64) -> Self {
        let a = seed as u64 ^ 0x6a09e667f3bcc909;
        Self(mix(a), mix(a.wrapping_add(0x9e3779b97f4a7c15)))
    }

    fn next(&mut self) -> u64 {
        let Self(x, y) = *self;
        let shared = x ^ y;
        self.0 = x.rotate_left(49) ^ shared ^ (shared << 21);
        self.1 = shared.rotate_left(28);
        x.wrapping_add(y).rotate_left(17).wrapping_add(x)
    }

    fn fork(&mut self) -> Self {
        Self(self.next(), self.next())
    }

    fn named(self, label: u128) -> Self {
        Self(self.0 ^ (label >> 64) as u64, self.1 ^ label as u64)
    }

    fn below(&mut self, n: u32) -> usize {
        loop {
            let scaled = u64::from(self.next() as u32) * u64::from(n);
            if scaled as u32 >= n.wrapping_neg() % n {
                return (scaled >> 32) as usize;
            }
        }
    }
}

// Big-endian MD5 identifiers, computed once from the literal resource names.
const OFFSET: u128 = 0x080518cf6af253843f3dfb40a54febd5;
const CONTINENTALNESS: u128 = 0x83886c9d0ae3a662afa638a61b42e8ad;
const TEMPERATURE: u128 = 0x5c7e6b29735f0d7ff7d86f1bbc734988;
const VEGETATION: u128 = 0x81bb4d22e8dc168ef1c8b4bea16303cd;
const EROSION: u128 = 0xd02491e6058f6fd84792512c94c17a80;
const RIDGE: u128 = 0xefc8ef4d36102b341beeeb324a0f24ea;
const OCTAVE: [u128; 10] = [
    0x36d326eed40efeb25be9ce18223c636a, // octave_-10
    0x082fe255f8be66314e96119e22dedc81, // octave_-9
    0x0ef68ec68504005e48b6bf93a2789640, // octave_-8
    0xf11268128982754f257a1d670430b0aa, // octave_-7
    0xe51c98ce7d1de6645f9478a733040c45, // octave_-6
    0x6d7b49e7e429850a2e3063c622a24777, // octave_-5
    0xbd90d5377ba1b762c07317d419a7548d, // octave_-4
    0x53d39c6752dac858bcd1c5a80ab65b3e, // octave_-3
    0xb4a24d7a84e7677b023ff9668e89b5c4, // octave_-2
    0xdffa22b534c5f608b9b67517d3665ca9, // octave_-1
];

fn fade(a: f64) -> f64 {
    a * a * a * (a * (a * 6.0 - 15.0) + 10.0)
}
fn lerp(a: f64, b: f64, t: f64) -> f64 {
    a + t * (b - a)
}

fn gradient(h: usize, [x, y, z]: [f64; 3]) -> f64 {
    let a = if h < 8 { x } else { y };
    let b = match h {
        0..=3 => y,
        12 | 14 => x,
        _ => z,
    };
    (if h & 1 == 0 { a } else { -a }) + if h & 2 == 0 { b } else { -b }
}

struct Octave {
    origin: [f64; 3],
    perm: [u8; 256],
}

impl Octave {
    fn new(rng: &mut Stream) -> Self {
        let origin = std::array::from_fn(|_| unit(rng.next()) * 256.);
        let mut perm = std::array::from_fn(|i| i as u8);
        for i in 0..256 {
            perm.swap(i, i + rng.below(256 - i as u32));
        }
        Self { origin, perm }
    }
    fn sample(&self, p: [f64; 3], smear: f64) -> f64 {
        let q: [f64; 3] = std::array::from_fn(|i| p[i] + self.origin[i]);
        let [a, b, c] = q.map(|v| v.floor() as i64 as usize & 255);
        let [x, mut y, z] = q.map(|v| v - v.floor());
        let (u, v, w) = (fade(x), fade(y), fade(z));
        if smear != 0. {
            let shift = if p[1] >= 0. { p[1].min(y) } else { y };
            y -= (shift / smear + 1e-7f32 as f64).floor() * smear;
        }
        let h = |x: usize| self.perm[x & 255] as usize;
        let plane = |dz: usize| {
            let line = |dy: usize| {
                let at = |dx: usize| {
                    let id = h(h(h(a + dx) + b + dy) + c + dz);
                    gradient(id & 15, [x - dx as f64, y - dy as f64, z - dz as f64])
                };
                lerp(at(0), at(1), u)
            };
            lerp(line(0), line(1), v)
        };
        lerp(plane(0), plane(1), w)
    }
}

struct Field {
    scales: Vec<(Octave, Octave, f64, f64, f64)>,
    factor: f64,
}
impl Field {
    fn new(mut rng: Stream, first: usize, amps: &[f64]) -> Self {
        let a = rng.fork();
        let b = rng.fork();
        let mut scales = vec![];
        let mut weight = (1 << (amps.len() - 1)) as f64 / ((1 << amps.len()) - 1) as f64;
        for (i, &amp) in amps.iter().enumerate() {
            if amp != 0. {
                let key = OCTAVE[10 - first + i];
                scales.push((
                    Octave::new(&mut a.named(key)),
                    Octave::new(&mut b.named(key)),
                    1. / (1 << (first - i)) as f64,
                    amp,
                    weight,
                ));
            }
            weight *= 0.5;
        }
        // NormalNoise includes silent octaves between the first and last active one.
        let low = amps.iter().position(|&a| a != 0.).unwrap();
        let high = amps.iter().rposition(|&a| a != 0.).unwrap();
        let factor = (1. / 6.) / (0.1 * (1. + 1. / (high - low + 1) as f64));
        Self { scales, factor }
    }
    fn get(&self, p: [f64; 3]) -> f64 {
        let mut s = 0.;
        let mut t = 0.;
        for (a, b, f, amp, weight) in &self.scales {
            s += amp * a.sample(p.map(|u| u * f), 0.) * weight;
            t += amp * b.sample(p.map(|u| u * 1.0181268882175227 * f), 0.) * weight;
        }
        (s + t) * self.factor
    }
}

struct Land {
    offset: Field,
    cont: Field,
}

impl Land {
    fn new(root: Stream) -> Self {
        Self {
            offset: Field::new(root.named(OFFSET), 3, &[1., 1., 1., 0.]),
            cont: Field::new(
                root.named(CONTINENTALNESS),
                10,
                &[1., 1., 2., 2., 2., 1., 1., 1., 1.],
            ),
        }
    }

    fn shifted(&self, x: i32, z: i32) -> [f64; 3] {
        let (x, z) = ((x >> 2) as f64, (z >> 2) as f64);
        [
            x + 4. * self.offset.get([x, 0., z]),
            0.,
            z + 4. * self.offset.get([z, x, 0.]),
        ]
    }
}

pub(super) struct ClimateFields {
    land: Land,
    temperature: Field,
    vegetation: Field,
    erosion: Field,
    ridge: Field,
}

impl ClimateFields {
    pub fn new(seed: i64) -> Self {
        let root = Stream::world(seed).fork();
        Self {
            land: Land::new(root),
            temperature: Field::new(root.named(TEMPERATURE), 9, &[1.5, 0., 1., 0., 0., 0.]),
            vegetation: Field::new(root.named(VEGETATION), 7, &[1., 1., 0., 0., 0., 0.]),
            erosion: Field::new(root.named(EROSION), 8, &[1., 1., 0., 1., 1.]),
            ridge: Field::new(root.named(RIDGE), 7, &[1., 2., 1., 0., 0., 0.]),
        }
    }

    pub fn get(&self, x: i32, z: i32) -> [f64; 5] {
        let p = self.land.shifted(x, z);
        [
            self.temperature.get(p),
            self.vegetation.get(p),
            self.land.cont.get(p),
            self.erosion.get(p),
            self.ridge.get(p),
        ]
    }
}

pub(super) struct Fields {
    pub layout: u64,
    blend: Vec<Octave>,
    land: Land,
    erosion: Field,
    form: Field,
    powder_snow: Field,
}
impl Fields {
    pub fn new(seed: i64) -> Self {
        let root = Stream::world(seed).fork();
        let mut stream = root.named(0x1ee555222ef96f14e2bedfdbebe43d33);
        let mut fields = Self {
            layout: 0,
            blend: (0..40).map(|_| Octave::new(&mut stream)).collect(),
            land: Land::new(root),
            erosion: Field::new(root.named(0x9cc1ffb2595e44312b07993635f6ef70), 7, &[1., 1.]),
            powder_snow: Field::new(root.named(0x7520c0b89fe4562f62ed8c50c818845d), 6, &[1.; 4]),
            form: Field::new(
                root.named(0x16b1f74bf6c95f2a0a27787b2305a947),
                3,
                &[1., 0.5, 0.25],
            ),
        };
        // The layout uses continentalness at this fixed quart-aligned address.
        fields.layout = fields.land(314156, -161804).to_bits();
        fields
    }
    pub fn powder_snow(&self, x: i32, z: i32) -> f64 {
        self.powder_snow.get([f64::from(x), 0., f64::from(z)])
    }
    pub fn land(&self, x: i32, z: i32) -> f64 {
        self.land.cont.get(self.land.shifted(x, z))
    }
    pub fn detail(&self, x: f64, y: f64, z: f64) -> f64 {
        self.form.get([x, y, z]) * 0.65
    }
    pub fn aero(&self, x: f64, y: f64, z: f64) -> f64 {
        let m = 684.412 * 0.25;
        let n = 684.412 * 0.1875;
        let accumulated = |octaves: &[Octave], sx: f64, sy: f64| {
            let p = [x * m / sx, y * n / sy, z * m / sx];
            let mut f = 1.;
            let mut sum = 0.;
            for o in octaves {
                sum += o.sample(p.map(|v| v * f), n * 4. / sy * f) / f;
                f *= 0.5;
            }
            sum
        };
        let weight = (accumulated(&self.blend[32..], 400., 300.) / 10. + 1.) / 2.;
        let low = || accumulated(&self.blend[0..16], 1., 1.) / 512.;
        let high = || accumulated(&self.blend[16..32], 1., 1.) / 512.;
        let base = if weight <= 0. {
            low()
        } else if weight >= 1. {
            high()
        } else {
            lerp(low(), high(), weight)
        };
        base / 128. + self.erosion.get([x * 0.6, y * 0.001, z * 0.6]).min(0.03)
    }
}
