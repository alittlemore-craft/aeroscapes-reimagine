//! Single-depth jigsaws in the shared surface discoveries set.
use super::{Area, Piece, rotate};
use crate::sites::Legacy;

pub(super) fn predict(area: &Area<'_>, id: &'static str, cx: i32, cz: i32) -> Option<[i32; 3]> {
    let (x, z) = (cx * 16, cz * 16);
    let moogs = id.starts_with("mvs:");
    if moogs && id != "mvs:medium_bamboo_cart" {
        // GenericJigsawStructure checks the chunk middle before choosing a template.
        let top = area.surface(x + 8, z + 8) - 1;
        if top > -128 && area.block(x + 8, top, z + 8) >= 2 {
            return None;
        }
    }

    let mut rng = Legacy::chunk(area.world.seed, cx, cz);
    let rotation = rng.next_int(4);
    let entry = area.draw(id, &mut rng);
    let original = entry.piece([x, 0, z], rotation);
    let [x0, _, z0, x1, _, z1] = original.bounds;
    // Java samples terrain at the truncated midpoint before Moog's recentering.
    // The final locator uses min + span / 2, which differs for even spans.
    let (sx, sz) = ((x0 + x1) / 2, (z0 + z1) / 2);
    let y = area.surface(sx, sz);
    let stub = [sx, y, sz];
    let mut origin = [x, y - entry.delta, z];
    if moogs {
        let [mx, _, mz] = original.locator();
        origin[0] += x - mx;
        origin[2] += z - mz;
    }
    let root = entry.piece(origin, rotation);
    let locator = root.locator();
    let accepted = if let Some(child) = attach(area, &root, &mut rng, moogs) {
        area.accepts(id, stub, &[root, child])
    } else {
        area.accepts(id, stub, &[root])
    };
    accepted.then_some(locator)
}

fn shuffle<T>(items: &mut [T], rng: &mut Legacy) {
    for i in (1..items.len()).rev() {
        items.swap(i, rng.next_int(i as i32 + 1) as usize);
    }
}

fn attach(area: &Area<'_>, root: &Piece, rng: &mut Legacy, moogs: bool) -> Option<Piece> {
    // All five connector-bearing roots have a single upward joint at local Y=0.
    // Moog's has one rollable mob piece per pool. Both rock pools use aligned
    // west-facing connectors, but a mismatched red rock target can require a retry.
    let joint = area.joints(root.template).first()?;
    let [dx, _, dz] = rotate(joint.pos, root.rotation);
    let [x, y, z] = root.origin;
    // Lithostitched 1.8.1 with breaks_seed_parity ranks these unit-weight
    // children by descending nextFloat(). Draw in pool order before sorting.
    let mut choices: Vec<_> = area
        .pool(joint.pool)
        .iter()
        .map(|entry| (std::cmp::Reverse(rng.next(24)), entry))
        .collect();
    choices.sort_by_key(|&(rank, _)| rank);
    for (_, entry) in choices {
        let child = area.joints(entry.template).first()?;
        if child.name != joint.target {
            continue;
        }
        let rotation = if moogs {
            let mut rotations = [0, 1, 2, 3];
            shuffle(&mut rotations, rng);
            rotations[0]
        } else {
            root.rotation
        };
        let [u, _, v] = rotate(child.pos, rotation);
        let mut piece = entry.piece([x + dx - u, y + 1, z + dz - v], rotation);
        if !moogs && piece.bounds[4] >= 384 {
            continue;
        }
        piece.delta = root.delta - 1;
        return Some(piece);
    }
    None
}
