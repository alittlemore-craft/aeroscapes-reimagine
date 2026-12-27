//! Placement for the weighted surface_discoveries set. Every retry uses the
//! same terrain and a fresh structure RNG, separate from the set's RNG.
mod forms;
mod jigsaw;
mod profile;
pub(super) mod support;

use super::{
    Terrain,
    area::{Area, rotate},
};
use crate::sites::{Legacy, SETS};
use profile::{Entry, Joint, PROFILE};

pub(super) const SET: &str = "aeroscapes_reimagine:surface_discoveries";
type Point = [i32; 3];

pub(super) fn predict(
    world: &Terrain,
    set: usize,
    cx: i32,
    cz: i32,
) -> Option<(&'static str, Point)> {
    let area = Area::new(world);
    for id in SETS[set].order(world.seed, cx, cz) {
        // Only this member is vetoed by a nearby rare village candidate.
        if id == "mvs:small_ruin"
            && SETS.iter().any(|s| {
                s.id == "terralith:rare_village"
                    && s.in_bounds(world.seed, [cx - 3, cz - 3, cx + 3, cz + 3])
            })
        {
            continue;
        }
        let placement = if id.starts_with("formationsoverworld:") {
            forms::predict(&area, id, cx, cz)
        } else {
            jigsaw::predict(&area, id, cx, cz)
        };
        if let Some(position) = placement {
            return Some((id, position));
        }
    }
    None
}

impl Area<'_> {
    fn accepts(&self, id: &str, [x, y, z]: Point, pieces: &[Piece]) -> bool {
        pieces
            .iter()
            .all(|p| p.bounds[1] >= -128 && p.bounds[4] < 384)
            && PROFILE.biomes[id]
                .binary_search(&self.biome(x, y, z))
                .is_ok()
            && support::accepts(self, id, pieces)
    }
    fn pool(&self, id: &str) -> &'static [Entry] {
        &PROFILE.pools[id]
    }
    fn draw(&self, id: &str, rng: &mut Legacy) -> &'static Entry {
        let pool = self.pool(id);
        &pool[rng.next_int(pool.len() as i32) as usize]
    }
    fn joints(&self, id: &str) -> &'static [Joint] {
        PROFILE.joints.get(id).map_or(&[], std::slice::from_ref)
    }
}

struct Piece {
    template: &'static str,
    origin: Point,
    rotation: i32,
    projected: bool,
    bounds: [i32; 6],
    delta: i32,
}

impl Entry {
    fn piece(&self, origin: Point, rotation: i32) -> Piece {
        let [x, y, z] = origin;
        let [dx, dy, dz] = rotate(self.size.map(|s| s - 1), rotation);
        Piece {
            template: self.template,
            origin,
            rotation,
            projected: self.projected,
            delta: self.delta,
            bounds: [
                x + dx.min(0),
                y,
                z + dz.min(0),
                x + dx.max(0),
                y + dy,
                z + dz.max(0),
            ],
        }
    }
}
impl Piece {
    fn locator(&self) -> Point {
        let b = self.bounds;
        std::array::from_fn(|i| b[i] + (b[i + 3] - b[i] + 1) / 2)
    }
    fn blocks(&self) -> impl Iterator<Item = (Point, u8)> + '_ {
        PROFILE.shapes[self.template]
            .iter()
            .map(|&[x, y, z, flags]| {
                let offset = rotate([i32::from(x), i32::from(y), i32::from(z)], self.rotation);
                let door = flags >> 2;
                let flags = if door > 0 {
                    let facing = 1 + (door - 1 + self.rotation as u8) % 4;
                    (flags & 3) | (facing << 2)
                } else {
                    flags
                };
                (std::array::from_fn(|i| self.origin[i] + offset[i]), flags)
            })
    }
}
