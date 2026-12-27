use super::{Entry, PROFILE, Point, rotate};

#[derive(Clone, Copy)]
pub(super) struct Piece {
    pub template: &'static str,
    pub origin: Point,
    pub rotation: i32,
    pub projected: bool,
    pub bounds: [i32; 6],
    pub delta: i32,
    pub kind: &'static str,
    pub parent: Option<[i32; 2]>,
}

impl Entry {
    pub fn piece(&self, origin: Point, rotation: i32) -> Piece {
        let size = PROFILE.templates[self.template].size;
        let end = rotate(size.map(|s| s - 1), rotation);
        let bounds = std::array::from_fn(|i| {
            let k = i % 3;
            origin[k] + if i < 3 { end[k].min(0) } else { end[k].max(0) }
        });
        Piece {
            template: self.template,
            origin,
            rotation,
            projected: self.projected,
            bounds,
            delta: self.delta,
            kind: self.kind,
            parent: None,
        }
    }
}

impl Piece {
    pub fn locator(&self) -> Point {
        let b = self.bounds;
        std::array::from_fn(|i| b[i] + (b[i + 3] - b[i] + 1) / 2)
    }
    pub fn blocks(&self) -> impl Iterator<Item = (Point, u8)> + '_ {
        let template = &PROFILE.templates[self.template];
        let [sx, _, sz] = template.size;
        template
            .mask()
            .iter()
            .enumerate()
            .filter_map(move |(i, &flags)| {
                if flags == 0 {
                    return None;
                }
                let i = i as i32;
                let off = rotate([i % sx, i / sx / sz, i / sx % sz], self.rotation);
                Some((std::array::from_fn(|j| self.origin[j] + off[j]), flags))
            })
    }
}
