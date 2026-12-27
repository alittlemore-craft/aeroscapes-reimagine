use ring::digest::{SHA256, digest};

pub(super) fn seed(value: i64) -> i64 {
    let hash = digest(&SHA256, &value.to_le_bytes());
    i64::from_le_bytes(hash.as_ref()[..8].try_into().unwrap())
}

fn step(state: i64, input: i64) -> i64 {
    state
        .wrapping_mul(
            state
                .wrapping_mul(6364136223846793005)
                .wrapping_add(1442695040888963407),
        )
        .wrapping_add(input)
}

pub(super) fn select(seed: i64, block: [i32; 3]) -> [i32; 3] {
    let shifted = block.map(|b| b - 2);
    let mut closest = f64::INFINITY;
    let mut picked = [0; 3];
    for index in 0..8 {
        let bits = [4, 2, 1].map(|mask| i32::from(index & mask != 0));
        let sample = std::array::from_fn(|axis| (shifted[axis] >> 2) + bits[axis]);
        let mut state = sample
            .into_iter()
            .cycle()
            .take(6)
            .fold(seed, |s, value| step(s, i64::from(value)));
        let [x, y, z] = [0, 1, 2].map(|axis| {
            let offset = (((state >> 24) & 1023) as f64 / 1024.0 - 0.5) * 0.9;
            state = step(state, seed);
            ((shifted[axis] & 3) as f64 / 4.0 - bits[axis] as f64) + offset
        });
        let distance = z * z + y * y + x * x;
        if distance < closest {
            closest = distance;
            picked = sample.map(|a| a * 4);
        }
    }
    picked
}
