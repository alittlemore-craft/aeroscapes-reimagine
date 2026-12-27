use crate::terrain::{Surface, VOID};
use crate::tiles::{Atlas, View};
use eframe::egui::{Color32, ColorImage, Pos2, Rect, vec2};

pub const SEA: Color32 = Color32::from_rgb(15, 37, 49);
pub const WATER: Color32 = Color32::from_rgb(59, 172, 231);
pub const LAVA: Color32 = Color32::from_rgb(255, 107, 57);
pub const MARK: Color32 = Color32::from_rgb(255, 190, 75);
pub const PURPLE: Color32 = Color32::from_rgb(192, 151, 255);
pub const LAYERS: [Color32; 4] = [
    Color32::from_rgb(61, 139, 156),
    Color32::from_rgb(123, 218, 168),
    Color32::from_rgb(250, 208, 114),
    Color32::from_rgb(254, 135, 101),
];
pub const LOW: i32 = -128;
pub const HIGH: i32 = 384;
pub const LIMIT: i32 = 29_999_984;

pub fn mix(a: Color32, b: Color32, t: f32) -> Color32 {
    let f = |x: u8, y: u8| (x as f32 + (y as f32 - x as f32) * t) as u8;
    Color32::from_rgb(f(a.r(), b.r()), f(a.g(), b.g()), f(a.b(), b.b()))
}
pub fn elevation(y: i32) -> Color32 {
    let stops = [
        [51, 104, 152],
        [58, 151, 165],
        [71, 179, 157],
        [121, 195, 138],
        [185, 206, 133],
        [223, 201, 139],
        [217, 164, 122],
        [242, 210, 173],
        [255, 244, 220],
    ];
    let t = (y - LOW).clamp(0, 512) as f32 / 64.;
    let i = (t as usize).min(7);
    let c = |[r, g, b]: [u8; 3]| Color32::from_rgb(r, g, b);
    mix(c(stops[i]), c(stops[i + 1]), t - i as f32)
}

pub fn surface_color(s: Surface) -> Color32 {
    match s.material {
        2 => WATER,
        3 => LAVA,
        _ => elevation(s.y),
    }
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub struct Filter {
    pub low: i32,
    pub high: i32,
    pub materials: [bool; 3],
    pub overlap: bool,
    pub layers: bool,
}
impl Default for Filter {
    fn default() -> Self {
        Self {
            low: LOW,
            high: HIGH,
            materials: [true; 3],
            overlap: false,
            layers: false,
        }
    }
}
impl Filter {
    pub fn contains(&self, s: Surface) -> bool {
        self.materials[s.material as usize - 1] && (self.low..=self.high).contains(&s.y)
    }
    pub fn window(&mut self, lo: i32) {
        self.low = lo.clamp(LOW, HIGH - 63);
        self.high = self.low + 63;
    }
    pub fn label(&self, column: &[Surface]) -> String {
        if self.select(column).is_none() {
            return String::new();
        }
        column
            .iter()
            .rev()
            .filter(|&&s| self.contains(s))
            .map(|s| s.y.to_string())
            .collect::<Vec<_>>()
            .join(" / ")
    }
    fn select(&self, s: &[Surface]) -> Option<(Surface, usize)> {
        let mut visible = s.iter().copied().rev().filter(|&v| self.contains(v));
        let first = visible.next()?;
        let n = 1 + visible.count();
        (!self.overlap || n > 1).then_some((first, n))
    }
}

#[derive(Clone, Copy)]
pub struct Camera {
    pub x: f64,
    pub z: f64,
    pub scale: f32,
}
impl Default for Camera {
    fn default() -> Self {
        Self {
            x: 0.,
            z: -246.,
            scale: 0.476,
        }
    }
}
impl Camera {
    pub fn pan(&mut self, x: f64, z: f64) {
        let m = LIMIT as f64;
        self.x = x.clamp(-m, m);
        self.z = z.clamp(-m, m);
    }
    pub fn world(self, rect: Rect, p: Pos2) -> [i32; 2] {
        let d = (p - rect.center()) / self.scale;
        [
            (self.x + d.x as f64).round() as i32,
            (self.z + d.y as f64).round() as i32,
        ]
    }
    pub fn screen(self, rect: Rect, x: i32, z: i32) -> Pos2 {
        rect.center() + vec2((x as f64 - self.x) as f32, (z as f64 - self.z) as f32) * self.scale
    }
    pub fn zoom(&mut self, rect: Rect, at: Pos2, factor: f32) {
        let offset = at - rect.center();
        let old = self.scale;
        self.scale =
            (self.scale * factor).clamp((rect.width().max(rect.height()) / 8192.).max(0.13), 16.);
        let shift = offset * (1. / old - 1. / self.scale);
        self.pan(self.x + shift.x as f64, self.z + shift.y as f64);
    }
    pub fn view(self, rect: Rect, biome: Option<i32>, section_z: i32) -> View {
        let [x0, z0] = self.world(rect, rect.min);
        let [x1, z1] = self.world(rect, rect.max);
        let mut step = 1;
        while self.scale * (step as f32) < 3.5 || (x1 - x0).max(z1 - z0) > step * 370 {
            step *= 2;
        }
        let floor = |a: i32| a.div_euclid(step) * step;
        View {
            bounds: [floor(x0), floor(z0), floor(x1) + step, floor(z1) + step],
            step,
            biome,
            section_z,
        }
    }
}

pub fn biome_name(id: &str) -> &str {
    if id == VOID { "Пустота" } else { id }
}

fn biome_color(id: &str) -> Color32 {
    let palette = [
        PURPLE,
        LAYERS[1],
        LAYERS[2],
        LAYERS[3],
        WATER,
        Color32::from_rgb(245, 150, 204),
        Color32::from_rgb(179, 219, 255),
        Color32::from_rgb(215, 235, 115),
    ];
    let hash = id
        .bytes()
        .fold(0_u32, |h, c| h.wrapping_mul(31).wrapping_add(u32::from(c)));
    palette[(hash as usize) % palette.len()]
}

pub fn raster(atlas: &Atlas, view: View, filter: Filter) -> ColorImage {
    let [x0, z0, x1, z1] = view.bounds;
    let d = view.step;
    let w = ((x1 - x0) / d + 1) as usize;
    let h = ((z1 - z0) / d + 1) as usize;
    let mut image = ColorImage::filled([w, h], SEA);
    let mut north = vec![None; w];
    for row in 0..h {
        let z = z0 + row as i32 * d;
        let mut west = None;
        for (col, up) in north.iter_mut().enumerate() {
            let x = x0 + col as i32 * d;
            let column = atlas.sample(x, z, d);
            let sample = column.and_then(|v| filter.select(v));
            let mut color = match sample {
                None if column.is_none() => {
                    if (col + row) % 6 == 0 {
                        Color32::from_rgb(31, 58, 71)
                    } else {
                        Color32::from_rgb(21, 46, 59)
                    }
                }
                None => SEA,
                Some((_, n)) if filter.layers => LAYERS[n.min(4) - 1],
                Some((s, _)) => {
                    // Hillshade at the current sampling interval, with a rim at silhouettes.
                    let slope = |n: Option<i32>| {
                        n.map_or(0.82, |v| ((s.y - v) as f32 / d as f32).clamp(-1.2, 1.2))
                    };
                    let light = (slope(west) + slope(*up)) * 0.16;
                    let color = surface_color(s);
                    if light > 0. {
                        mix(color, Color32::WHITE, light)
                    } else {
                        mix(color, SEA, -light)
                    }
                }
            };
            west = sample.map(|(s, _)| s.y);
            *up = west;
            if let Some(id) = atlas.biome(x, z, view)
                && id != VOID
            {
                let line = (x / d + z / d).rem_euclid(4) == 0;
                color = mix(color, biome_color(id), if line { 0.92 } else { 0.38 });
            }
            image.pixels[col + row * w] = color;
        }
    }
    image
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn lower_surface_survives_window_and_material_changes() {
        let col = [
            Surface { y: -3, material: 1 },
            Surface { y: 62, material: 2 },
        ];
        let mut f = Filter::default();
        assert_eq!(f.select(&col), Some((col[1], 2)));
        f.materials[1] = false;
        assert_eq!(f.select(&col), Some((col[0], 1)));
        f.materials[1] = true;
        f.window(-48);
        assert_eq!(f.select(&col), Some((col[0], 1)));
        f.overlap = true;
        assert_eq!(f.select(&col), None);
        f.window(384);
        assert_eq!((f.low, f.high), (321, 384));
    }
    #[test]
    fn labels_follow_the_active_filters() {
        let col = [
            Surface { y: -3, material: 1 },
            Surface {
                y: 212,
                material: 1,
            },
        ];
        let mut f = Filter::default();
        assert_eq!(f.label(&col), "212 / -3");
        f.window(-48);
        assert_eq!(f.label(&col), "-3");
        f.overlap = true;
        assert!(f.label(&col).is_empty());
    }
    #[test]
    fn zoom_keeps_point_under_cursor_across_negative_coordinates() {
        let rect = Rect::from_min_size(Pos2::ZERO, vec2(900., 600.));
        let mut cam = Camera::default();
        let at = Pos2::new(193., 198.);
        let before = cam.world(rect, at);
        cam.zoom(rect, at, 1.7);
        assert_eq!(before, cam.world(rect, at));
    }
}
