//! Overworld noise router for the 1.6.0 preset, before biome quantization.
use super::noise::ClimateFields;

pub struct Climate(ClimateFields);

impl Climate {
    pub fn new(seed: i64) -> Self {
        Self(ClimateFields::new(seed))
    }

    /// Block coordinates at a quart origin (multiples of four).
    pub fn sample(&self, x: i32, y: i32, z: i32) -> [f32; 6] {
        self.sample64(x, y, z).map(|v| v as f32)
    }

    pub fn sample64(&self, x: i32, y: i32, z: i32) -> [f64; 6] {
        debug_assert_eq!((x | y | z) & 3, 0);
        let [temperature, humidity, continents, mut erosion, ridges] = self.0.get(x, z);
        if continents < -0.8 && erosion >= 0.4 {
            erosion = 0.4 + 1.485 * (erosion - 0.4);
        }
        let folded = -3. * ((ridges.abs() - 2. / 3.).abs() - 1. / 3.);
        let coords = [continents, erosion, ridges, folded].map(|v| v as f32);
        let offset = -0.5037500262260437 + ROOT.evaluate(&coords) as f64;
        let gradient = 1.5 - 3. * ((y as f64 + 64.) / 384.).clamp(0., 1.);
        let depth = gradient + offset;
        [temperature, humidity, continents, erosion, depth, ridges]
    }
}

// Each point stores location, derivative and either a constant or a nested spline.
// Minecraft evaluates the spline in floats, even though the surrounding graph uses doubles.
#[derive(Clone, Copy)]
enum Value {
    Constant(f32),
    Curve(usize),
}
use Value::{Constant, Curve};
type Spline = (usize, &'static [(f32, f32, Value)]);

include!("offset.rs");

impl Value {
    fn evaluate(self, coords: &[f32; 4]) -> f32 {
        let index = match self {
            Constant(value) => return value,
            Curve(index) => index,
        };
        let (axis, points) = CURVES[index];
        let x = coords[axis];
        let i = points.partition_point(|p| p.0 <= x);
        if i == 0 || i == points.len() {
            let (x0, slope, value) = points[i.saturating_sub(1)];
            return value.evaluate(coords) + slope * (x - x0);
        }
        let (x0, d0, a) = points[i - 1];
        let (x1, d1, b) = points[i];
        let width = x1 - x0;
        let t = (x - x0) / width;
        let y0 = a.evaluate(coords);
        let delta = b.evaluate(coords) - y0;
        let p = d0 * width - delta;
        let q = -d1 * width + delta;
        y0 + t * delta + t * (1. - t) * (p + t * (q - p))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matches_java_density_router() {
        // NormalNoise and DensityFunction in 1.21.1. Includes outer oceans,
        // a nested ridge spline and both ends of the clamped depth gradient.
        let cases = [
            (
                0,
                [0, 64, 0],
                [
                    0x3da2680d, 0x3e48632c, 0xbe8f8caf, 0xbee5ea9e, 0xbdfd70a7, 0x3c360813,
                ],
            ),
            (
                0,
                [-7321028, 328, 5039092],
                [
                    0xbea0afe1, 0xbe708753, 0xbf59ec59, 0x3f0f7395, 0xc0203a5c, 0xbda50a16,
                ],
            ),
            (
                -1729,
                [-2972, 380, 1112],
                [
                    0x3d6578f8, 0xbd344ba3, 0x3e854a37, 0x3d9def42, 0xbffff8bc, 0xbe21e815,
                ],
            ),
            (
                987654321,
                [-25024212, 136, 9181676],
                [
                    0x3eb7c94e, 0x3ac59117, 0xbe355542, 0x3f57bc32, 0xbf1882a8, 0xbde2f104,
                ],
            ),
            (
                i64::MIN,
                [-1692, -128, 3664],
                [
                    0xbdae69f5, 0xbe896263, 0x3e723855, 0xbe09ef00, 0x3f730dfa, 0x3d4cb2d7,
                ],
            ),
        ];
        for (seed, [x, y, z], bits) in cases {
            let sample = Climate::new(seed).sample(x, y, z);
            assert_eq!(sample.map(f32::to_bits), bits, "seed {seed} at {x},{y},{z}");
        }
    }
}
