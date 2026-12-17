package dev.aeroscapes.worldgen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces.MineShaftCorridor;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces.MineShaftCrossing;

public final class MineshaftFloor {
  private MineshaftFloor() {}

  public static void finish(
      WorldGenLevel level, BoundingBox bounds, PiecesContainer pieces, Block planks) {
    var floor = new HashSet<BlockPos>();
    for (var piece : pieces.pieces()) {
      if (!(piece instanceof MineShaftCorridor || piece instanceof MineShaftCrossing)) continue;
      var box = piece.getBoundingBox();
      if (!bounds.intersects(box)) continue;
      int y = box.minY() - 1;
      if (y < bounds.minY() || y > bounds.maxY()) continue;
      for (var pos :
          BlockPos.betweenClosed(
              Math.max(box.minX(), bounds.minX()),
              y,
              Math.max(box.minZ(), bounds.minZ()),
              Math.min(box.maxX(), bounds.maxX()),
              y,
              Math.min(box.maxZ(), bounds.maxZ()))) {
        if (level.getBlockState(pos).is(planks)) floor.add(pos.immutable());
      }
    }
    for (var pos :
        detached(
            floor,
            neighbor -> {
              if (!level.getBlockState(neighbor).isAir()) return false;
              // Across a chunk seam the next corridor may not have placed its floor yet.
              // Mirror StructurePiece.isInterior before treating that space as empty.
              return bounds.isInside(neighbor)
                  || neighbor.getY() + 1
                      >= level.getHeight(
                          Heightmap.Types.OCEAN_FLOOR_WG, neighbor.getX(), neighbor.getZ());
            })) {
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }

  static Set<BlockPos> detached(Set<BlockPos> floor, Predicate<BlockPos> empty) {
    var visited = new HashSet<BlockPos>();
    var result = new HashSet<BlockPos>();
    for (var start : floor) {
      if (!visited.add(start)) continue;
      var group = new ArrayList<BlockPos>();
      group.add(start);
      boolean attached = false;
      for (int i = 0; i < group.size(); i++) {
        for (var direction : Direction.values()) {
          var neighbor = group.get(i).relative(direction);
          if (floor.contains(neighbor)) {
            if (visited.add(neighbor)) group.add(neighbor);
          } else if (!attached && !empty.test(neighbor)) {
            attached = true;
          }
        }
      }
      if (!attached) result.addAll(group);
    }
    return result;
  }
}
