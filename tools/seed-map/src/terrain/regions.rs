// Generation operates on biome cells four blocks wide. Keep arithmetic signed
// so negative coordinates have the same right shifts and remainders as Java.
fn step(state: i64, salt: i64) -> i64 {
    let factor = state
        .wrapping_mul(6_364_136_223_846_793_005)
        .wrapping_add(1_442_695_040_888_963_407);
    state.wrapping_mul(factor).wrapping_add(salt)
}

fn positional(seed: i64, x: i32, z: i32) -> i64 {
    let mix = |s| step(step(s, i64::from(x)), i64::from(z));
    mix(mix(seed))
}

fn layer_seed(seed: i64, salt: i64) -> i64 {
    let mix = |s, n| step(step(step(s, n), n), n);
    mix(seed, mix(salt, salt))
}

fn weighted(random: i64, weights: &[i64]) -> usize {
    let mut roll = random.rem_euclid(weights.iter().sum());
    weights
        .iter()
        .position(|&weight| {
            roll -= weight;
            roll < 0
        })
        .unwrap()
}

// TerraBlender 4.1.0.8. The first zoom is fuzzy. Other zooms prefer a
// unique mode, keeping the third random draw for ties.
fn zoom(seed: i64, x: i32, z: i32, corners: [usize; 4], fuzzy: bool) -> [usize; 4] {
    let [a, b, c, d] = corners;
    let r0 = positional(seed, x & !1, z & !1);
    let r1 = step(r0, seed);
    let choose = |r: i64, lo, hi| if r >> 24 & 1 == 0 { lo } else { hi };
    let center = if !fuzzy && ((a == b && c != d) || (a == c && b != d) || (a == d && b != c)) {
        a
    } else if !fuzzy && ((b == c && a != d) || (b == d && a != c)) {
        b
    } else if !fuzzy && c == d && a != b {
        c
    } else {
        corners[(step(r1, seed) >> 24 & 3) as usize]
    };
    let top = choose(r1, a, b);
    let left = choose(r0, a, c);
    match (x & 1, z & 1) {
        (0, 0) => [a, top, left, center],
        (1, 0) => [top, b, center, choose(positional(seed, x + 1, z), b, d)],
        (0, 1) => [
            left,
            center,
            c,
            choose(step(positional(seed, x, z + 1), seed), c, d),
        ],
        _ => [
            center,
            choose(positional(seed, x + 1, z - 1), b, d),
            choose(step(positional(seed, x - 1, z + 1), seed), c, d),
            d,
        ],
    }
}

// Effective Overworld order in 1.6.0: vanilla, then five Nature’s Spirit regions.
const REGIONS: &[i64] = &[10, 4, 4, 4, 4, 4];
const SLICE_SIZE: u32 = 8;

pub(super) fn region(seed: i64, x: i32, z: i32) -> usize {
    // Only the four enclosing corners can contribute to the next zoom.
    const SALTS: [i64; 7] = [2000, 2001, 2002, 2003, 1001, 1002, 1003];
    let (qx, qz) = (x >> 2, z >> 2);
    let (cx, cz) = (qx >> SALTS.len(), qz >> SALTS.len());
    let world = layer_seed(seed, 1);
    let initial = |x, z| weighted(positional(world, x, z) >> 24, REGIONS);
    let mut corners = [
        initial(cx, cz),
        initial(cx + 1, cz),
        initial(cx, cz + 1),
        initial(cx + 1, cz + 1),
    ];
    for (i, salt) in SALTS.into_iter().enumerate() {
        if corners == [corners[0]; 4] {
            return corners[0];
        }
        let shift = SALTS.len() - 1 - i;
        corners = zoom(
            layer_seed(seed, salt),
            qx >> shift,
            qz >> shift,
            corners,
            i == 0,
        );
    }
    corners[0]
}

// Blueprint uses the dimension's ResourceLocation.hashCode() as a salt.
fn slice_roll(seed: i64, x: i32, z: i32) -> i64 {
    let seed = seed.wrapping_sub(672_727_247);
    let zoom = seed.wrapping_sub(771_160_217);
    // The first two zooms always halve the aligned block coordinates.
    let (mut x, mut z) = (x >> 2, z >> 2);
    for _ in 2..SLICE_SIZE {
        let roll = (positional(zoom, x & !1, z & !1) >> 24) as i32;
        let dx = x & 1;
        let dz = z & 1;
        x = (x >> 1) + (dx & roll);
        z = (z >> 1) + (dz & (roll >> dx));
    }
    positional(seed.wrapping_add(1_791_510_900), x, z) >> 24
}

pub(super) fn replacement(
    seed: i64,
    x: i32,
    z: i32,
    lookup: impl FnOnce() -> &'static str,
) -> Option<&'static str> {
    if slice_roll(seed, x, z).rem_euclid(140) < 100 {
        return None;
    }
    match lookup() {
        "blueprint:original_source_marker" => None,
        biome => Some(biome),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn terrablender_overworld_regions() {
        for (x, z, expected) in [
            (-256, 0, 0),
            (-128, -512, 1),
            (128, -896, 2),
            (128, 256, 3),
            (0, 0, 4),
            (128, 0, 5),
        ] {
            assert_eq!(region(42, x, z), expected, "{x} {z}");
        }
        assert_eq!(region(1, -16, 0), 2);
    }

    #[test]
    fn blueprint_can_override_void_or_fall_back_to_it() {
        let shore = "spawn:rocky_shore";
        assert_eq!(replacement(42, 3584, -1792, || shore), Some(shore));
        assert_eq!(
            replacement(42, 3584, -1792, || "blueprint:original_source_marker"),
            None
        );
        assert_eq!(replacement(42, -3584, -4096, || shore), None);
    }
}
