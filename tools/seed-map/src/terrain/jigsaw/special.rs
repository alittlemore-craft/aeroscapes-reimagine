//! Native Jigsaw wrappers that inspect a projection, template palette or open sky.
use super::{Area, Legacy, PROFILE, Piece, Point};
use crate::terrain::{Basin, Terrain, analytic, coast, discovery::support, original, smooth};
use serde_json::Value;
use std::collections::HashMap;

pub(super) fn accepts(
    area: &Area<'_>,
    id: &str,
    check: &str,
    pieces: &mut [Piece],
    stub: Point,
    rng: &mut Legacy,
    rule: &Value,
) -> bool {
    if pieces.is_empty() {
        return false;
    }
    let [x, y, z] = stub;
    let biome = |height| {
        PROFILE.rules[id]
            .biomes
            .binary_search(&area.biome(x, height, z))
            .is_ok()
    };
    if check == "aerial" {
        // Biome rejection at the first clear floor is final.
        return aerial(area, pieces, rng, rule).is_some_and(|offset| biome(y + offset));
    }
    if !biome(y) {
        return false;
    }
    match check {
        "root_supported" => {
            let height = rule["root_height"].as_i64().unwrap() as i32;
            if y - 1 < -128 || y + height - 2 >= 384 {
                return false;
            }
            let ground = area.floor(x, z).clamp(y - 1, y);
            area.block(x, ground - 1, z) == 1 && area.block(x, ground - 4, z) == 1
        }
        "template_surface" | "template_seabed" => {
            template(area, pieces, rule, check == "template_seabed")
        }
        _ => false,
    }
}

pub(super) fn seabed_floor(area: &Area<'_>, x: i32, z: i32, fallback: i32) -> i32 {
    let Some(pool) = Basin::at(&area.world.fields, x, z, false) else {
        return fallback;
    };
    if pool.r >= 1. || pool.level <= pool.top {
        return fallback;
    }
    let column = area.blocks(x, z);
    let mut i = (pool.level as i32 + 128) as usize;
    if column[i] != 2 {
        return fallback;
    }
    while i > 0 && column[i] == 2 {
        i -= 1;
    }
    if column[i] == 1 {
        i as i32 - 127
    } else {
        fallback
    }
}

fn aerial(area: &Area<'_>, pieces: &mut [Piece], rng: &mut Legacy, rule: &Value) -> Option<i32> {
    let [x0, y0, z0, x1, y1, z1] = pieces.iter().fold(pieces[0].bounds, |mut b, p| {
        for i in 0..3 {
            b[i] = b[i].min(p.bounds[i]);
            b[i + 3] = b[i + 3].max(p.bounds[i + 3]);
        }
        b
    });
    let pad = rule["clearance"].as_i64().unwrap_or(3) as i32;
    let low = rule["min_y"].as_i64().unwrap() as i32;
    let high = (rule["max_y"].as_i64().unwrap() as i32).min(383 - pad - (y1 - y0));
    if high < low {
        return None;
    }
    let first = low + rng.next_int(high - low + 1);
    let floor = [first, high, low, (low + high) / 2]
        .into_iter()
        .find(|&floor| {
            let bottom = floor - pad;
            let top = floor + (y1 - y0) + pad;
            sky_clear(area, [x0 - pad, bottom, z0 - pad, x1 + pad, top, z1 + pad])
        })?;
    let dy = floor - y0;
    for piece in pieces {
        piece.origin[1] += dy;
        piece.bounds[1] += dy;
        piece.bounds[4] += dy;
    }
    Some(dy)
}

fn sky_clear(area: &Area<'_>, [x0, bottom, z0, x1, top, z1]: [i32; 6]) -> bool {
    let fields = &area.world.fields;
    let mut corners = HashMap::new();
    for a in ((x0 & !3)..=x1).step_by(4) {
        for b in ((z0 & !3)..=z1).step_by(4) {
            // Interpolation cannot exceed the largest corner. Above Y 284 the
            // coast multiplier is constant and the retained density decreases
            // with altitude at any nonnegative upper bound on the raw noise.
            let empty = if bottom >= 304 {
                true
            } else if bottom < 284 {
                false
            } else {
                let (mut raw, mut penalty) = (0_f64, 0_f64);
                for x in [a, a + 4] {
                    for z in [b, b + 4] {
                        let (noise, p) = *corners.entry((x, z)).or_insert_with(|| {
                            let maximum = ((bottom & !7)..=304)
                                .step_by(8)
                                .map(|y| fields.aero(x.into(), y.into(), z.into()))
                                .fold(0., f64::max);
                            (maximum, coast(fields.land(x, z)))
                        });
                        raw = raw.max(noise);
                        penalty = penalty.max(p);
                    }
                }
                original(bottom.into(), raw, penalty) < -1e-9
            };
            for x in a.max(x0)..=(a + 3).min(x1) {
                for z in b.max(z0)..=(b + 3).min(z1) {
                    if empty {
                        // Form noise is bounded by 2 * 2 * (4+1+0.25)/7 * 1.25 * 0.65 < 2.5.
                        // Small islands end below 253+9*2.5 and pools below 228+12*2.5.
                        // Large peaks use scale 16, so their maximum upward reach is 40.
                        let large = analytic::shape(fields.layout, x, z, 4);
                        if large.cap <= 0. || large.top + 40. < f64::from(bottom) {
                            continue;
                        }
                    }
                    if area.blocks(x, z)[(bottom + 128) as usize..=(top + 128) as usize]
                        .iter()
                        .any(|&v| v != 0)
                    {
                        return false;
                    }
                }
            }
        }
    }
    true
}

fn template(area: &Area<'_>, pieces: &[Piece], rule: &Value, seabed: bool) -> bool {
    if pieces
        .iter()
        .any(|p| p.kind != "single" || p.bounds[1] < -128 || p.bounds[4] >= 384)
    {
        return false;
    }
    let [x0, _, z0, x1, top, z1] = pieces[0].bounds;
    // Native projection truncates toward zero, including at negative coordinates.
    let (x, z) = ((x0 + x1) / 2, (z0 + z1) / 2);
    let mut projection = match rule["delegate"]["project_start_to_heightmap"].as_str() {
        Some("OCEAN_FLOOR" | "OCEAN_FLOOR_WG") => area.floor(x, z),
        Some("WORLD_SURFACE" | "WORLD_SURFACE_WG" | "MOTION_BLOCKING_NO_LEAVES") => {
            area.surface(x, z)
        }
        _ => return false,
    };
    if seabed {
        projection = seabed_floor(area, x, z, projection);
    }
    let mut bearings = HashMap::new();
    let mut body = HashMap::new();
    let mut surfaces = HashMap::new();
    for piece in pieces {
        for ([x, y, z], flags) in piece.blocks() {
            if flags & 0x60 == 0 {
                continue;
            }
            let floor = if piece.projected {
                let floor = *surfaces
                    .entry((x, z))
                    .or_insert_with(|| area.surface(x, z) - 1);
                if !(-128..384).contains(&(floor + y - piece.origin[1])) {
                    return false;
                }
                floor
            } else {
                y - 1
            };
            // Projection changes the footing height, not the palette's bearing order.
            if flags & 0x40 != 0 {
                if !seabed && y < projection - 4 && !inside_body(area.world, [x, y, z], &mut body) {
                    return false;
                }
                continue;
            }
            if piece.projected || y < projection {
                let bearing = bearings.entry((x, z)).or_insert((y, floor));
                if y < bearing.0 {
                    *bearing = (y, floor);
                }
            }
        }
    }
    // Material 2 can only be produced by an active water basin in the terrain model.
    if seabed && bearings.keys().any(|&(x, z)| area.block(x, top, z) != 2) {
        return false;
    }
    support::connected(area, bearings, false)
}

// Deep palette air is valid inside a cave. Interpolate signed biome density
// before cave carving, not the material or occupancy of the eight corners.
fn inside_body(world: &Terrain, [x, y, z]: Point, cache: &mut HashMap<Point, f64>) -> bool {
    let corners = |n: i32, size: i32| {
        let start = n.div_euclid(size) * size;
        let t = f64::from(n - start) / f64::from(size);
        [(start, 1. - t), (start + size, t)]
    };
    let mut sum = 0.;
    for (x, wx) in corners(x, 4) {
        for (y, wy) in corners(y, 8) {
            for (z, wz) in corners(z, 4) {
                let weight = wx * wy * wz;
                if weight != 0. {
                    let density = cache
                        .entry([x, y, z])
                        .or_insert_with(|| biome_density(world, x, y, z));
                    sum += weight * *density;
                }
            }
        }
    }
    sum > 0.
}

fn biome_density(world: &Terrain, x: i32, y: i32, z: i32) -> f64 {
    let f = &world.fields;
    let [a, b, c] = [x, y, z].map(f64::from);
    let mut retained = -1.;
    if y < 304 {
        let raw = f.aero(a, b, c);
        let penalty = coast(f.land(x, z));
        retained = original(b, raw, penalty);
        if (-64..32).contains(&y) {
            // original() uses the lower ramp here, which suffices for a sign
            // test. Negative values from the upper ramp can win before interpolation.
            let rise = 0.7 * ((b + 64.) / 96.);
            let v = (0.7 * (-0.1865 + rise * (0.1865 + (-20. + (20. + raw * raw * raw)))))
                .clamp(-1., 1.);
            let upper = v / 2. - v * v * v / 24. + penalty * (2.25 * ((b + 64.) / 256.));
            retained = retained.max(upper);
        }
    }
    let islands: [_; 5] = std::array::from_fn(|i| analytic::shape(f.layout, x, z, i as u8));
    let pools = [Basin::at(f, x, z, true), Basin::at(f, x, z, false)];
    let detail = if islands.iter().any(|s| s.cap > 0.) || pools.iter().any(Option::is_some) {
        f.detail(a, b, c)
    } else {
        0.
    };
    let mut added: f64 = -1.;
    for shape in islands {
        if shape.scale == 1. {
            continue;
        }
        let blend = shape.lowland * smooth((b - shape.top + 40.) / 22.);
        added = added.max(
            shape
                .cap
                .min(shape.density(y) + detail * (1. - 0.86 * blend)),
        );
    }
    for pool in pools.into_iter().flatten() {
        let cap = (1.22 - pool.r) * 4.;
        let signed = cap.min(((pool.top - b) / 12.).min((b - pool.bottom) / 12.));
        added = added.max(signed + detail * smooth(cap / 0.4));
    }
    if y < -116 {
        added = added.min((b + 125.) / 12.);
    }
    retained.max(added)
}
