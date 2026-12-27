//! Overworld island overrides. Inputs are block coordinates on the biome lattice.
use super::{Basin, Terrain, analytic};

mod mask;
pub(super) use mask::near;

type Biome = &'static str;

pub(super) fn choose(
    world: &Terrain,
    x: i32,
    y: i32,
    z: i32,
    near_terrain: bool,
    climate: impl Fn(i32, i32, i32) -> [f64; 6],
    mut delegate: impl FnMut(i32, i32, i32) -> Biome,
) -> Biome {
    let height = f64::from(y);
    if let Some(lava) = Basin::at(&world.fields, x, z, true)
        && height >= lava.bottom - 40.
        && height <= lava.top.max(lava.level) + 40.
    {
        return "aeroscapes_reimagine:volcanic_island";
    }

    let basin = Basin::at(&world.fields, x, z, false);
    if let Some(pool) = &basin
        && pool.r < 1.1
        && height >= pool.top - 8.
        && height <= pool.level + 16.
    {
        return marine(pool, x, y, z, climate(x, y, z));
    }

    let layout = world.fields.layout;
    let island = analytic::large(layout, x, z);
    if let Some(mountain) = &island
        && mountain.shape.cap > 0.
        && mountain.peak > 20.
        && height >= mountain.shape.top - 24.
        && height <= mountain.shape.top + 16.
    {
        return if mountain.peak < 48. {
            "minecraft:meadow"
        } else {
            let t = climate(x, y, z)[0];
            if t < -0.15 {
                "minecraft:frozen_peaks"
            } else if t > 0.35 {
                "minecraft:stony_peaks"
            } else {
                "minecraft:jagged_peaks"
            }
        };
    }

    let legacy = analytic::monobiome(layout, x, y, z);
    let (a, b, c) = legacy.unwrap_or((x, y, z));
    let native = delegate(a, b, c);
    if !near_terrain {
        return native;
    }
    if let Some((a, b, c)) = mask::small_surface(world, x, y, z) {
        let (a, b, c) = analytic::monobiome(layout, a, b, c).unwrap_or((a, b, c));
        // SmallIslandClimate isolates its shared surface sample from both
        // neighbors' lookup histories, including the earlier native query.
        return world.delegate(&mut super::tree::Search::default(), a, b, c);
    }
    if legacy.is_some() {
        return native;
    }
    if let Some(land) = island
        && let Some((a, b, c)) = land.shelf
        && height >= land.shape.top - 16.
        && height <= land.shape.top + 12.
        && !basin.is_some_and(|pool| height <= pool.level + 24.)
        && mask::exposed(world, x, y, z)
    {
        let [temperature, humidity, ..] = climate(a, b, c);
        return shelf(native, b, temperature, humidity);
    }
    native
}

fn shelf(native: Biome, y: i32, temperature: f64, humidity: f64) -> Biome {
    let ocean = matches!(
        native,
        "minecraft:ocean"
            | "minecraft:cold_ocean"
            | "minecraft:frozen_ocean"
            | "minecraft:lukewarm_ocean"
            | "minecraft:warm_ocean"
            | "minecraft:deep_ocean"
            | "minecraft:deep_cold_ocean"
            | "minecraft:deep_frozen_ocean"
            | "minecraft:deep_lukewarm_ocean"
            | "terralith:deep_warm_ocean"
            | "spawn:deep_warm_ocean"
            | "spawn:seagrass_meadow"
            | "hybrid_aquatic:seagrass_bed"
            | "hybrid_aquatic:red_meadow"
            | "hybrid_aquatic:coral_reef"
            | "hybrid_aquatic:tropical_deep_coral_reef"
            | "hybrid_aquatic:deep_coral_reef"
            | "hybrid_aquatic:deep_warm_ocean"
    );
    if y >= 112 && temperature >= 0.50 && humidity <= 0.22 {
        if ocean
            || matches!(
                native,
                "minecraft:savanna"
                    | "natures_spirit:arid_savanna"
                    | "natures_spirit:drylands"
                    | "natures_spirit:xeric_plains"
            )
        {
            return "minecraft:desert";
        }
    } else if temperature >= -0.12 && humidity >= 0.35 {
        if ocean
            || matches!(
                native,
                "minecraft:plains" | "minecraft:river" | "minecraft:swamp"
            )
        {
            return "natures_spirit:marsh";
        }
    } else if temperature <= -0.38 {
        if ocean || matches!(native, "minecraft:plains" | "natures_spirit:prairie") {
            return "minecraft:snowy_plains";
        }
    } else if ocean {
        return if humidity >= 0.20 {
            "minecraft:forest"
        } else {
            "minecraft:plains"
        };
    }
    native
}

fn marine(pool: &Basin, x: i32, y: i32, z: i32, climate: [f64; 6]) -> Biome {
    let [t, humidity, continentalness, ..] = climate;
    let (level, floor) = (pool.level, pool.top);
    if floor >= level {
        if t >= 0.2 && humidity >= -0.1 {
            return "spawn:rocky_shore";
        }
    } else {
        if t >= 0.55 && (-1.05..=-0.455).contains(&continentalness) {
            return "spawn:deep_warm_ocean";
        }
        if (0.24..=0.35).contains(&t) && (-0.355..=-0.17).contains(&continentalness) {
            return "spawn:seagrass_meadow";
        }
    }
    let key = pool.key;
    let (x, y, z) = (f64::from(x), f64::from(y), f64::from(z));
    let warped_x = x + 32. * analytic::noise(key, x, z, 173., 101);
    let warped_z = z + 32. * analytic::noise(key, x, z, 173., 102);
    let patch = 0.8 * analytic::noise(key, warped_x, warped_z, 96., 103)
        + 0.2 * analytic::noise(key, warped_x, warped_z, 41., 104);
    let index = [-0.45, -0.15, 0.2, 0.5].partition_point(|&threshold| t >= threshold);
    let depth = level - y;
    if floor >= level - 2. {
        if patch < -0.28 {
            return "hybrid_aquatic:tide_pools";
        }
    } else if t >= 0.5 && floor >= level - 12. && (0.04..0.15).contains(&patch) {
        return "hybrid_aquatic:tropical_river";
    } else if depth >= 48. && floor < level - 55. {
        if patch < -0.28 && y <= floor + 8. {
            return "hybrid_aquatic:sulfuric_caves";
        }
        return [
            "hybrid_aquatic:frozen_trench",
            "hybrid_aquatic:cold_trench",
            "hybrid_aquatic:trench",
            "hybrid_aquatic:lukewarm_trench",
            "hybrid_aquatic:warm_trench",
        ][index];
    } else if t >= 0.2 {
        return if depth >= 24. {
            if t >= 0.5 {
                "hybrid_aquatic:tropical_deep_coral_reef"
            } else {
                "hybrid_aquatic:deep_coral_reef"
            }
        } else if patch < -0.28 {
            "hybrid_aquatic:deep_warm_ocean"
        } else {
            "hybrid_aquatic:coral_reef"
        };
    } else if patch < -0.15 {
        return "hybrid_aquatic:red_meadow";
    } else if patch < 0.04 {
        return "hybrid_aquatic:seagrass_bed";
    }
    if floor >= level {
        if t < -0.15 {
            "minecraft:snowy_beach"
        } else {
            "minecraft:beach"
        }
    } else if level - floor >= 30. {
        [
            "minecraft:deep_frozen_ocean",
            "minecraft:deep_cold_ocean",
            "minecraft:deep_ocean",
            "minecraft:deep_lukewarm_ocean",
            "spawn:deep_warm_ocean",
        ][index]
    } else {
        [
            "minecraft:frozen_ocean",
            "minecraft:cold_ocean",
            "minecraft:ocean",
            "minecraft:lukewarm_ocean",
            "minecraft:warm_ocean",
        ][index]
    }
}
