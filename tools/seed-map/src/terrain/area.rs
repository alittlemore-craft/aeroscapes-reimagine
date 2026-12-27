use super::{Terrain, stops::Chunk, tree};
use std::cell::{Ref, RefCell};
use std::collections::HashMap;

type Point = [i32; 3];

pub(super) struct Area<'a> {
    pub(super) world: &'a Terrain,
    chunks: RefCell<HashMap<(i32, i32), Chunk<'a>>>,
    biomes: RefCell<HashMap<Point, &'static str>>,
}
impl<'a> Area<'a> {
    pub(super) fn new(world: &'a Terrain) -> Self {
        Self {
            world,
            chunks: RefCell::default(),
            biomes: RefCell::default(),
        }
    }

    pub(super) fn blocks(&self, x: i32, z: i32) -> Ref<'_, [u8; 512]> {
        let key = (x >> 4, z >> 4);
        self.chunks
            .borrow_mut()
            .entry(key)
            .or_insert_with(|| Chunk::new(self.world, key.0, key.1));
        Ref::map(self.chunks.borrow(), |chunks| chunks[&key].blocks(x, z))
    }
    pub(super) fn block(&self, x: i32, y: i32, z: i32) -> u8 {
        if !(-128..384).contains(&y) {
            return 0;
        }
        self.blocks(x, z)[(y + 128) as usize]
    }
    pub(super) fn surface(&self, x: i32, z: i32) -> i32 {
        self.blocks(x, z)
            .iter()
            .rposition(|&b| b != 0)
            .map_or(-128, |i| i as i32 - 127)
    }
    pub(super) fn biome(&self, x: i32, y: i32, z: i32) -> &'static str {
        let cell = [x & !3, y & !3, z & !3];
        self.biomes.borrow_mut().entry(cell).or_insert_with(|| {
            // STRUCTURE_STARTS queries the biome source before the section's
            // Y/Z/X fill. Replaying that later traversal changes climate ties.
            self.world.sample_biome(
                &mut tree::Search::default(),
                cell[0],
                cell[1],
                cell[2],
                false,
            )
        })
    }

    pub(super) fn floor(&self, x: i32, z: i32) -> i32 {
        self.blocks(x, z)
            .iter()
            .rposition(|&state| state == 1)
            .map_or(-128, |index| index as i32 - 127)
    }
}

pub(super) fn rotate([x, y, z]: Point, rotation: i32) -> Point {
    match rotation {
        0 => [x, y, z],
        1 => [-z, y, x],
        2 => [-x, y, -z],
        3 => [z, y, -x],
        _ => unreachable!(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn direct_structure_queries_use_the_blueprint_slice_on_a_tie() {
        let world = Terrain::new(1);
        let area = Area::new(&world);
        assert_eq!(area.biome(68, 45, -949), "spawn:seagrass_meadow");
        assert_eq!(area.biome(277, -74, -2219), "minecraft:lukewarm_ocean");
    }
}
