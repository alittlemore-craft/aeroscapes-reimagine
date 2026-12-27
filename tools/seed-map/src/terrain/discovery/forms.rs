//! Formations surface placement for simple templates and the depth-zero fountain.
use super::Area;
use crate::sites::Legacy;

pub(super) fn predict(area: &Area<'_>, id: &'static str, cx: i32, cz: i32) -> Option<[i32; 3]> {
    let mut rng = Legacy::chunk(area.world.seed, cx, cz);
    let entry = area.draw(id, &mut rng);
    let x = cx * 16 + rng.next_int(16);
    let z = cz * 16 + rng.next_int(16);
    let rotation = rng.next_int(4);
    let [x0, _, z0, x1, _, z1] = entry.piece([x, 0, z], rotation).bounds;
    let mx = x0 + (x1 - x0 + 1) / 2;
    let mz = z0 + (z1 - z0 + 1) / 2;
    let mut heights = [0; 5];
    for (height, (a, b)) in
        heights
            .iter_mut()
            .zip([(x0, z0), (x0, z1), (x1, z1), (x1, z0), (mx, mz)])
    {
        *height = area.surface(a, b) - 1;
        if *height <= -128 || area.block(a, *height, b) != 1 {
            return None;
        }
    }
    // Java rounds the five occupied heights before testing both deviations.
    let mean = (heights.iter().sum::<i32>() + 2).div_euclid(5);
    let deviations = heights.map(|h| (h - mean).abs());
    if deviations.iter().any(|&d| d > 10) || deviations.iter().sum::<i32>() > 15 {
        return None;
    }
    let grade = mean + 1;
    let origin = [x, grade - entry.delta, z];
    let piece = entry.piece(origin, rotation);
    // PiecedStructure checks the biome at its assembly center, using Java integer division.
    let stub = if id == "formationsoverworld:fountain" {
        [(x0 + x1) / 2, grade, (z0 + z1) / 2]
    } else {
        origin
    };
    let locator = piece.locator();
    area.accepts(id, stub, &[piece]).then_some(locator)
}
