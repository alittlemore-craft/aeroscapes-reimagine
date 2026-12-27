use super::Terrain;

fn surfaces(terrain: &Terrain, x: i32, z: i32) -> Vec<(i32, u8)> {
    terrain
        .column(x, z)
        .into_iter()
        .map(|s| (s.y, s.material))
        .collect()
}

#[test]
fn base_surfaces_match_1_6_0_java_samples() {
    let first = Terrain::new(1);
    assert!(surfaces(&first, -48, 0).is_empty());
    assert_eq!(surfaces(&first, -568, 560), [(-32, 1), (174, 2)]);

    let second = Terrain::new(42);
    assert_eq!(surfaces(&second, -48, 0), [(-21, 1), (66, 1)]);
    assert_eq!(surfaces(&second, -376, -632), [(-17, 3), (41, 1)]);

    let third = Terrain::new(-20261122);
    assert_eq!(surfaces(&third, -336, -608), [(-29, 3), (-20, 1), (66, 1)]);
}

#[test]
fn coast_interpolation_does_not_add_shelves_between_grid_points() {
    // Sampling the near corner alone adds spurious surfaces at Y=49 and 105.
    assert_eq!(surfaces(&Terrain::new(42), -38, 101), [(-48, 1)]);
}

#[test]
fn proximity_at_flight_height_differs_from_column_occupancy() {
    let terrain = Terrain::new(42);
    assert!(surfaces(&terrain, 512, 256).is_empty());
    assert!(terrain.near(512, 64, 256));

    assert_eq!(surfaces(&terrain, -256, -256), [(-31, 1), (215, 1)]);
    assert!(!terrain.near(-256, 64, -256));
}

#[test]
fn biome_lattice_matches_server_at_several_heights() {
    let t = Terrain::new(42);
    for (x, y, z, id) in [
        (-1536, 96, -2560, "hybrid_aquatic:lukewarm_trench"),
        (-1536, 128, -2560, "hybrid_aquatic:deep_coral_reef"),
        (-1536, 160, -2560, "hybrid_aquatic:coral_reef"),
        (-2560, -128, 512, "aeroscapes_reimagine:volcanic_island"),
        (2304, 64, -768, "minecraft:stony_peaks"),
        (-2304, 192, -3840, "minecraft:frozen_peaks"),
        (-512, 0, 2048, "wetland_whimsy:marsh"),
        (3584, 192, -768, "spawn:rocky_shore"),
    ] {
        assert_eq!(t.noise_biome(x, y, z), id, "{x} {y} {z}");
    }
}

#[test]
fn block_biome_uses_warped_cell_and_resets_between_seeds() {
    for (seed, x, y, z, cell, block) in [
        (
            1,
            1792,
            205,
            -3584,
            "minecraft:beach",
            "hybrid_aquatic:red_meadow",
        ),
        (
            42,
            2048,
            -7,
            -3072,
            "galosphere:pink_salt_caves",
            "minecraft:deep_dark",
        ),
        (
            -20261122,
            2816,
            -52,
            -3584,
            "natures_spirit:stratified_desert",
            "natures_spirit:lively_dunes",
        ),
        (1, 2816, 143, -3584, "minecraft:ocean", "minecraft:plains"),
    ] {
        let t = Terrain::new(seed);
        assert_eq!(t.noise_biome(x, y & !3, z), cell);
        assert_eq!(t.biome(x, y, z), block);
    }
}

// IDs decoded from all 32 biome section palettes of each 1.6.0 FULL chunk.
// The digest covers newline-terminated registry IDs in Y/Z/X order.
#[test]
fn saved_chunks_match_through_the_entire_world_height() {
    use ring::digest::{Context, SHA256};
    for (seed, x0, z0, expected) in [
        (
            42,
            -288,
            -352,
            "cd44ca2f9a84b80f1b95a78e703cebf014805767cfe32d2764216435a189de74",
        ),
        (
            1,
            144,
            656,
            "77b6420d2e9a0119a27929e0879c1f3fa06ca3ac6ed303780c41f845e8f2aff6",
        ),
        (
            -20261122,
            -160,
            208,
            "c1d63f1c77c30a285c0c76da5ececb329eb9037f7e3a478b5963100d2fd800ce",
        ),
    ] {
        let world = Terrain::new(seed);
        let mut digest = Context::new(&SHA256);
        for y in (-128..384).step_by(4) {
            for z in (z0..z0 + 16).step_by(4) {
                for x in (x0..x0 + 16).step_by(4) {
                    digest.update(world.noise_biome(x, y, z).as_bytes());
                    digest.update(b"\n");
                }
            }
        }
        let actual = digest
            .finish()
            .as_ref()
            .iter()
            .fold(String::new(), |mut s, b| {
                use std::fmt::Write;
                write!(s, "{b:02x}").unwrap();
                s
            });
        assert_eq!(actual, expected, "seed {seed}");
    }
}

#[test]
fn small_island_anchor_does_not_inherit_the_previous_climate_tie() {
    let world = Terrain::new(1);
    let mut history = super::tree::Search::default();
    world.sample_biome(&mut history, -740, 64, 3552, true);
    assert_eq!(
        world.sample_biome(&mut history, -768, 64, 3584, true),
        "minecraft:dripstone_caves"
    );
    assert_eq!(
        world.noise_biome(-736, 64, 3620),
        "minecraft:dripstone_caves"
    );
}
