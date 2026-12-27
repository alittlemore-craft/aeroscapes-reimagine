//! Overworld structure-set placement before terrain, biome and piece checks.

#[derive(Clone, Copy)]
pub struct Member {
    pub id: &'static str,
    pub weight: i32,
}

pub struct Set {
    pub id: &'static str,
    pub name: &'static str,
    pub members: &'static [Member],
    placement: Placement,
}

#[derive(Clone, Copy)]
enum Placement {
    Grid(Grid),
    Strongholds,
    Dodo,
}

#[derive(Clone, Copy)]
enum Frequency {
    Default,
    Legacy1,
    Legacy2,
    Legacy3,
}

#[derive(Clone, Copy)]
struct Grid {
    spacing: i32,
    separation: i32,
    salt: i32,
    triangular: bool,
    frequency: f32,
    method: Frequency,
    exclusions: &'static [(Placement, i32)],
}

const fn grid(spacing: i32, separation: i32, salt: i32) -> Grid {
    Grid {
        spacing,
        separation,
        salt,
        triangular: false,
        frequency: 1.0,
        method: Frequency::Default,
        exclusions: &[],
    }
}

include!("sites_profile.rs");

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Site {
    pub set: usize,
    pub x: i32,
    pub z: i32,
}

#[derive(Clone)]
pub(crate) struct Legacy(u64);

impl Legacy {
    pub(crate) fn new(seed: i64) -> Self {
        Self((seed as u64) ^ 25214903917)
    }

    fn region(seed: i64, i: i32, j: i32, salt: i32) -> Self {
        Self::new(
            seed.wrapping_add(i64::from(i) * 341873128712)
                .wrapping_add(i64::from(j) * 132897987541)
                .wrapping_add(i64::from(salt)),
        )
    }

    pub(crate) fn chunk(seed: i64, cx: i32, cz: i32) -> Self {
        let mut rng = Self::new(seed);
        let x = rng.next_long().wrapping_mul(i64::from(cx));
        let z = rng.next_long().wrapping_mul(i64::from(cz));
        Self::new(seed ^ x ^ z)
    }

    pub(crate) fn next(&mut self, bits: u32) -> u32 {
        self.0 = self.0.wrapping_mul(25214903917).wrapping_add(11) & ((1 << 48) - 1);
        (self.0 >> (48 - bits)) as u32
    }

    pub(crate) fn next_long(&mut self) -> i64 {
        // Java adds a sign-extended low word, which can borrow from the high word.
        (i64::from(self.next(32)) << 32).wrapping_add(i64::from(self.next(32) as i32))
    }

    pub(crate) fn next_double(&mut self) -> f64 {
        let bits = (u64::from(self.next(26)) << 27) + u64::from(self.next(27));
        (bits as f64) / ((1u64 << 53) as f64)
    }

    pub(crate) fn next_int(&mut self, n: i32) -> i32 {
        let bound = n as u32;
        if bound.is_power_of_two() {
            return ((u64::from(bound) * u64::from(self.next(31))) >> 31) as i32;
        }
        // Java nextInt rejects the incomplete tail of the 31-bit range.
        loop {
            let draw = self.next(31);
            let value = draw % bound;
            if draw - value + bound <= 1 << 31 {
                return value as i32;
            }
        }
    }
}

impl Grid {
    fn passes_frequency(&self, seed: i64, x: i32, z: i32) -> bool {
        if self.frequency >= 1.0 {
            return true;
        }
        let mut rng = match self.method {
            // Vanilla's default reducer passes salt, chunk X, chunk Z in that order.
            Frequency::Default => Legacy::region(seed, self.salt, x, z),
            Frequency::Legacy1 => {
                let coarse = (x >> 4) ^ ((z >> 4) << 4);
                let mut rng = Legacy::new(seed ^ i64::from(coarse));
                rng.next(32);
                return rng.next_int((1.0 / self.frequency) as i32) == 0;
            }
            Frequency::Legacy2 => Legacy::region(seed, x, z, 10387320),
            Frequency::Legacy3 => {
                return Legacy::chunk(seed, x, z).next_double() < f64::from(self.frequency);
            }
        };
        (rng.next(24) as f32) / 16777216.0 < self.frequency
    }

    fn allows(&self, seed: i64, x: i32, z: i32) -> bool {
        self.passes_frequency(seed, x, z)
            && self
                .exclusions
                .iter()
                .all(|(other, r)| !other.any(seed, [x - r, z - r, x + r, z + r]))
    }

    fn chunks(&self, seed: i64, bounds: [i32; 4]) -> impl Iterator<Item = (i32, i32)> {
        let [x0, z0, x1, z1] = bounds;
        let step = self.spacing;
        let bound = step - self.separation;
        (z0.div_euclid(step)..=z1.div_euclid(step)).flat_map(move |j| {
            (x0.div_euclid(step)..=x1.div_euclid(step)).filter_map(move |i| {
                let mut rng = Legacy::region(seed, i, j, self.salt);
                let mut offset = || {
                    if bound == 1 {
                        0
                    } else if self.triangular {
                        (rng.next_int(bound) + rng.next_int(bound)) / 2
                    } else {
                        rng.next_int(bound)
                    }
                };
                let x = i * step + offset();
                let z = j * step + offset();
                ((x0..=x1).contains(&x) && (z0..=z1).contains(&z) && self.allows(seed, x, z))
                    .then_some((x, z))
            })
        })
    }
}

impl Placement {
    fn any(&self, seed: i64, rect: [i32; 4]) -> bool {
        match self {
            Self::Grid(grid) => grid.chunks(seed, rect).next().is_some(),
            Self::Strongholds => !crate::terrain::rings::strongholds(seed, rect).is_empty(),
            Self::Dodo => crate::terrain::dodo::find(seed, rect).is_some(),
        }
    }
}

impl Set {
    pub(crate) fn in_bounds(&self, seed: i64, rect: [i32; 4]) -> bool {
        self.placement.any(seed, rect)
    }

    pub fn contains(&self, seed: i64, cx: i32, cz: i32) -> bool {
        self.in_bounds(seed, [cx, cz, cx, cz])
    }

    /// Structure IDs in the order tried if each previous attempt fails.
    pub fn order(&self, seed: i64, cx: i32, cz: i32) -> Vec<&'static str> {
        if let [only] = self.members {
            return vec![only.id];
        }
        let mut pending = self.members.to_vec();
        let mut total = pending.iter().map(|m| m.weight).sum();
        let mut rng = Legacy::chunk(seed, cx, cz);
        let mut order = Vec::with_capacity(pending.len());
        while total > 0 {
            let mut ticket = rng.next_int(total);
            let index = pending
                .iter()
                .position(|m| {
                    ticket -= m.weight;
                    ticket < 0
                })
                .unwrap();
            let selected = pending.remove(index);
            total -= selected.weight;
            order.push(selected.id);
        }
        order
    }
}

/// Chunk centers inside an inclusive block viewport [min_x, min_z, max_x, max_z].
/// Exclusions apply even when the neighboring set is hidden or outside the view.
pub fn candidates(seed: i64, bounds: [i32; 4], enabled: &[bool]) -> Vec<Site> {
    let [min_x, min_z, max_x, max_z] = bounds;
    let first = |p: i32| p.div_euclid(16) + i32::from(p.rem_euclid(16) > 8);
    let last = |p: i32| p.div_euclid(16) - i32::from(p.rem_euclid(16) < 8);
    let rect = [first(min_x), first(min_z), last(max_x), last(max_z)];
    let mut result = Vec::new();
    for (set, (entry, &visible)) in SETS.iter().zip(enabled).enumerate() {
        if !visible {
            continue;
        }
        let add = |(x, z)| Site {
            set,
            x: x * 16 + 8,
            z: z * 16 + 8,
        };
        match entry.placement {
            Placement::Grid(grid) => result.extend(grid.chunks(seed, rect).map(add)),
            Placement::Strongholds => result.extend(
                crate::terrain::rings::strongholds(seed, rect)
                    .into_iter()
                    .map(add),
            ),
            Placement::Dodo => result.extend(crate::terrain::dodo::find(seed, rect).map(add)),
        }
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;

    fn only(id: &str) -> Vec<bool> {
        SETS.iter().map(|s| s.id == id).collect()
    }

    #[test]
    fn saved_start_chunks_are_candidates() {
        // 1.6.0 server worlds, including starts in partially generated chunks.
        for (seed, id, cx, cz) in [
            (42, "aeroscapes_reimagine:island_stops", -15, -16),
            (42, "aeroscapes_reimagine:island_dwelling", -10, -22),
            (42, "aeroscapes_reimagine:surface_landmarks", -23, -18),
            (1, "aeroscapes_reimagine:surface_discoveries", -5, -5),
            (1, "skyvillages:skyvillage", 0, 9),
            (42, "minecraft:trial_chambers", -15, -22),
            (42, "minecraft:buried_treasures", 0, 12),
            (1, "philipsruins:ancient_dungeon", -5, -6),
            (42, "philipsruins:lost_soul_city", 8, 9),
            (1, "terralith:underground", 23, 39),
            (42, "nova_structures:deepslate_camp", -11, 16),
        ] {
            let (x, z) = (cx * 16 + 8, cz * 16 + 8);
            let found = candidates(seed, [x, z, x, z], &only(id));
            assert_eq!(found.len(), 1, "{id}");
            assert_eq!((found[0].x, found[0].z), (x, z));
            assert_eq!(SETS[found[0].set].id, id);
        }
    }

    #[test]
    fn deck_counts_match_server_exclusions_even_with_stops_hidden() {
        let decks = only("aeroscapes_reimagine:landing_decks");
        for (seed, local, wide) in [(1, 122, 3536), (42, 124, 3543)] {
            for (span, count) in [(960, local), (5120, wide)] {
                let area = [-span, -span, span - 1, span - 1];
                assert_eq!(candidates(seed, area, &decks).len(), count);
            }
        }
    }

    #[test]
    fn coincident_sets_and_fractional_chunks() {
        let enabled = [true; SETS.len()];
        let hits = candidates(42, [136, 152, 136, 152], &enabled);
        for id in [
            "aeroscapes_reimagine:island_stops",
            "philipsruins:lost_soul_city",
        ] {
            assert!(hits.iter().any(|hit| SETS[hit.set].id == id));
        }
        assert!(candidates(42, [137, 144, 143, 159], &enabled).is_empty());
        assert!(candidates(42, [136, 152, 136, 152], &[]).is_empty());
    }

    #[test]
    fn matches_overworld_structure_chunks() {
        // All isStructureChunk successes from each 1.6.0 server, as sorted
        // "set<TAB>chunk_x<TAB>chunk_z<LF>" records, including shared chunks.
        use ring::digest::{SHA256, digest};
        for (seed, count, expected) in [
            (
                1,
                3586,
                "abfea254a5a2b3ce7b4f77874694a2b9d4dc07a9836d6a847bfb7c4bb9b4027e",
            ),
            (
                42,
                3593,
                "2c2812a1efab4d1c866463199fb1a3de209c4fde6139ba6e4edc09310af42cb7",
            ),
            (
                -20261122,
                3588,
                "e674ef218c6b5a8cbe26762cabf0d170b6350e6a283fca3dc62cb79068f64004",
            ),
        ] {
            let hits = candidates(seed, [-1024, -1024, 1023, 1023], &[true; SETS.len()]);
            assert_eq!(hits.len(), count, "seed {seed}");
            let mut records = hits
                .iter()
                .map(|hit| {
                    let entry = &SETS[hit.set];
                    let (x, z) = (hit.x >> 4, hit.z >> 4);
                    assert!(entry.contains(seed, x, z));
                    format!("{}\t{x}\t{z}\n", entry.id)
                })
                .collect::<Vec<_>>();
            records.sort_unstable();
            let actual = digest(&SHA256, records.concat().as_bytes());
            for (i, &byte) in actual.as_ref().iter().enumerate() {
                assert_eq!(
                    byte,
                    u8::from_str_radix(&expected[2 * i..2 * i + 2], 16).unwrap(),
                    "seed {seed}"
                );
            }
        }
    }

    #[test]
    fn landing_order_matches_worldgen_random_retries() {
        let decks = SETS
            .iter()
            .find(|s| s.id == "aeroscapes_reimagine:landing_decks")
            .unwrap();
        for (seed, indices) in [
            (1, [4, 10, 1, 9, 5, 6, 2, 8, 3, 7, 0]),
            (42, [9, 1, 3, 8, 10, 5, 6, 4, 7, 2, 0]),
            (-20261122, [9, 6, 0, 3, 7, 4, 1, 2, 10, 5, 8]),
            (i64::MAX, [6, 5, 8, 7, 10, 2, 3, 0, 4, 9, 1]),
        ] {
            assert_eq!(
                decks.order(seed, -31, 10),
                indices.map(|i: usize| decks.members[i].id),
                "seed {seed}"
            );
        }
    }

    #[test]
    fn preferred_biome_search_can_move_strongholds_into_a_single_chunk_view() {
        let enabled = only("minecraft:strongholds");
        for (seed, cx, cz) in [(1, -7, -118), (1, 89, 909), (-20261122, -117, 64)] {
            let (x, z) = (cx * 16 + 8, cz * 16 + 8);
            let hits = candidates(seed, [x, z, x, z], &enabled);
            assert_eq!(hits.len(), 1);
            assert_eq!((hits[0].x, hits[0].z), (x, z));
            assert!(candidates(seed, [x - 1, z - 1, x - 1, z - 1], &enabled).is_empty());
        }
    }

    #[test]
    fn dodo_matches_new_world_positions() {
        let enabled = only("spawn:dodo_island");
        for (seed, x, z) in [
            (1, -7640, -8744),
            (42, -6632, -9720),
            (-20261122, 3528, -6600),
        ] {
            let hits = candidates(seed, [-16000, -16000, 16000, 16000], &enabled);
            assert_eq!(hits.len(), 1, "seed {seed}");
            assert_eq!((hits[0].x, hits[0].z), (x, z), "seed {seed}");
            assert_eq!(candidates(seed, [x, z, x, z], &enabled), hits);
        }
    }
}
