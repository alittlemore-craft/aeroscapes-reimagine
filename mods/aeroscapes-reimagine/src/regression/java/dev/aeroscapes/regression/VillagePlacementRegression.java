package dev.aeroscapes.regression;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

final class VillagePlacementRegression {
  private VillagePlacementRegression() {}

  static void verify(ServerLevel level) {
    var structure =
        level
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .get(ResourceLocation.parse("terralith:fortified_village"));
    if (structure == null) throw new IllegalStateException("Missing fortified village");
    if (level.getSeed() == 5594303292586524676L) {
      var report = level.getChunk(8, -43).getStartForStructure(structure);
      if (report != null && report.isValid()) verifyShelf(report);
      verifyVillage(level, level.getChunk(-268, -175).getStartForStructure(structure));
      verifyVillage(level, level.getChunk(436, -902).getStartForStructure(structure));
      verifyRuin(level, "philipsruins:ocean_fortress", 439, -899, false);
      verifyRuin(level, "mvs:small_ruin", 441, -903, true);
    } else if (level.getSeed() == 328990995504325370L) {
      verifyVillage(level, level.getChunk(-826, -893).getStartForStructure(structure));
      verifyVillage(level, level.getChunk(1482, -716).getStartForStructure(structure));
      verifyRuin(level, "mvs:small_ruin", 1479, -714, false);
    } else throw new IllegalArgumentException("Use a village regression seed");
  }

  private static void verifyRuin(ServerLevel level, String id, int x, int z, boolean expected) {
    var structure =
        level
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .get(ResourceLocation.parse(id));
    if (structure == null) throw new IllegalStateException("Missing " + id);
    var start = level.getChunk(x, z).getStartForStructure(structure);
    if ((start != null && start.isValid()) != expected)
      throw new IllegalStateException("Expected " + id + " at " + x + ", " + z + " = " + expected);
  }

  private static void verifyShelf(StructureStart start) {
    var root = start.getPieces().getFirst().getBoundingBox();
    for (var piece : start.getPieces()) {
      var box = piece.getBoundingBox();
      if (box.getXSpan() > 1 && Math.abs(box.minY() - root.minY()) > 12)
        throw new IllegalStateException("Village split across shelves " + root + " and " + box);
    }
  }

  private static void verifyVillage(ServerLevel level, StructureStart start) {
    if (start == null || !start.isValid())
      throw new IllegalStateException("Lost natural village on " + level.getSeed());
    verifyShelf(start);
    var castle = (PoolElementStructurePiece) start.getPieces().getFirst();
    var gate = world(castle, new BlockPos(12, 1, 25));
    if (!(level.getBlockState(gate).getBlock() instanceof DoorBlock))
      throw new IllegalStateException("Castle entrance missing at " + gate);
    var footprint = new HashSet<BlockPos>();
    var targets = new HashSet<BlockPos>();
    int houses = 0;
    for (var piece : start.getPieces()) {
      var box = piece.getBoundingBox();
      // The castle's entry and its external road connectors are on different walls.
      for (int x = box.minX() - 3; x <= box.maxX() + 3; x++)
        for (int z = box.minZ() - 3; z <= box.maxZ() + 3; z++) footprint.add(new BlockPos(x, 0, z));
      if (!(piece instanceof PoolElementStructurePiece pool)
          || !(pool.getElement() instanceof SinglePoolElement single)) continue;
      boolean house =
          single.template.left().orElseThrow().getPath().startsWith("village/fortified/houses/");
      if (!house && pool != castle) continue;
      if (house) houses++;
      var template = single.template.map(level.getStructureManager()::getOrCreate, value -> value);
      var tops = new HashMap<BlockPos, BlockPos>();
      for (var info : template.palettes.getFirst().blocks()) {
        if (info.state().isAir()) continue;
        var pos = world(pool, info.pos());
        if (info.pos().getY() > 3) {
          verifyMasonry(level, pos, info.state());
          if (house) tops.merge(pos.atY(0), pos, (a, b) -> a.getY() > b.getY() ? a : b);
        } else if (house
            && (info.state().getBlock() instanceof FenceGateBlock
                || info.state().getBlock() instanceof DoorBlock
                    && info.state().getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)) {
          if (!level.getBlockState(pos).is(info.state().getBlock()))
            throw new IllegalStateException("Door or gate overwritten at " + pos);
          targets.add(pos);
        }
      }
      for (var top : tops.values()) {
        for (int dy = 1; dy <= 2; dy++) {
          var pos = top.above(dy);
          if (level.getBlockState(pos).isSolidRender(level, pos))
            throw new IllegalStateException("Covered village roof at " + pos);
        }
      }
    }
    if (houses < 2 || targets.isEmpty())
      throw new IllegalStateException("Missing village homes or entrances at " + gate);
    var reachable = routes(level, gate, footprint);
    for (var target : targets)
      if (!reachable.contains(target))
        throw new IllegalStateException("No route from castle " + gate + " to " + target);
    LogUtils.getLogger()
        .info(
            "Natural village {} has {} homes and {} reachable entrances",
            start.getChunkPos(),
            houses,
            targets.size());
  }

  private static void verifyMasonry(ServerLevel level, BlockPos pos, BlockState expected) {
    if (!expected.is(BlockTags.STONE_BRICKS)
        && !expected.is(Blocks.BRICKS)
        && !expected.is(Blocks.COBBLESTONE)
        && !expected.is(Blocks.MOSSY_COBBLESTONE)
        && !expected.is(BlockTags.STAIRS)
        && !expected.is(BlockTags.SLABS)
        && !expected.is(BlockTags.WALLS)) return;
    var actual = level.getBlockState(pos);
    if (actual.is(BlockTags.DIRT)
        || actual.is(Blocks.TERRACOTTA)
        || actual.is(Blocks.SMOOTH_BASALT)
        || actual.is(Blocks.SAND))
      throw new IllegalStateException(
          "Village masonry at " + pos + " changed from " + expected + " to " + actual);
  }

  private static BlockPos world(PoolElementStructurePiece pool, BlockPos local) {
    var settings = new StructurePlaceSettings().setRotation(pool.getRotation());
    return StructureTemplate.calculateRelativePosition(settings, local).offset(pool.getPosition());
  }

  private static Set<BlockPos> routes(ServerLevel level, BlockPos gate, Set<BlockPos> footprint) {
    var queue = new ArrayDeque<BlockPos>();
    var seen = new HashSet<BlockPos>();
    queue.add(gate);
    seen.add(gate);
    while (!queue.isEmpty()) {
      var current = queue.remove();
      for (var side : Direction.Plane.HORIZONTAL) {
        var neighbor = current.relative(side);
        if (!footprint.contains(neighbor.atY(0))) continue;
        for (int dy = -1; dy <= 1; dy++) {
          var next = neighbor.above(dy);
          if (seen.contains(next)
              || Math.abs(next.getY() - gate.getY()) > 15
              || !clear(level, next)
              || !clear(level, next.above())
              || dy > 0 && !clear(level, current.above(2))
              || dy < 0 && !clear(level, next.above(2))) continue;
          var floor = level.getBlockState(next.below());
          if (!standing(level, next.below(), floor)) continue;
          seen.add(next);
          queue.add(next);
        }
      }
    }
    return seen;
  }

  private static boolean standing(ServerLevel level, BlockPos pos, BlockState state) {
    if (!state.getFluidState().isEmpty()) return false;
    if (state.getBlock() instanceof StairBlock || state.getBlock() instanceof SlabBlock)
      return true;
    var shape = state.getCollisionShape(level, pos);
    return !shape.isEmpty()
        && shape.max(Direction.Axis.Y) <= 1
        && shape.max(Direction.Axis.Y) >= .875;
  }

  private static boolean clear(ServerLevel level, BlockPos pos) {
    var state = level.getBlockState(pos);
    if (!state.getFluidState().isEmpty()) return false;
    if (state.getBlock() instanceof FenceGateBlock
        || state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) return true;
    var shape = state.getCollisionShape(level, pos);
    return shape.isEmpty() || shape.max(Direction.Axis.Y) <= .125;
  }
}
