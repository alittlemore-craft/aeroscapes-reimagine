package dev.aeroscapes.fossilregression;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public final class FossilFootprint {
  private FossilFootprint() {}

  // A neighbouring whale can extend into a flyer's empty corners. Only bones and
  // support columns produced by this piece belong to its yield and support graph.
  public static Set<BlockPos> nonWhale(ServerLevel level, StructureStart start) {
    var expected = template(level, start);
    int floor = start.getBoundingBox().minY();
    var piece = start.getPieces().getFirst();
    var tag = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
    int base = BlockPos.of(tag.getLong("anchor")).getY();
    var positions = new java.util.HashSet<BlockPos>();
    for (var entry : expected.entrySet()) {
      if (entry.getValue() != Blocks.BONE_BLOCK)
        throw new IllegalStateException("Non-whale skeleton produced " + entry);
      var point = entry.getKey();
      positions.add(point);
      if (point.getY() != base) continue;
      while (point.getY() > floor && level.getBlockState(point.below()).is(Blocks.BONE_BLOCK)) {
        point = point.below();
        positions.add(point);
      }
    }
    for (var bone : positions) {
      if (!level.getBlockState(bone).is(Blocks.BONE_BLOCK)) continue;
      if (level.getBlockState(bone.below()).getBlock() instanceof ChestBlock)
        throw new IllegalStateException("Fossil blocks chest at " + bone.below());
      if (coveredByPillar(level, bone))
        throw new IllegalStateException("Basalt pillar covers fossil at " + bone);
    }
    return positions;
  }

  private static boolean coveredByPillar(ServerLevel level, BlockPos bone) {
    // Ignore the short shoreline formations. Tall basalt pillars rise at least 16 blocks.
    for (int height = 1; height <= 8; height++) {
      var state = level.getBlockState(bone.above(height));
      if (!state.is(Blocks.BASALT) && !state.is(Blocks.SMOOTH_BASALT)) return false;
    }
    return true;
  }

  public static Map<BlockPos, Block> template(ServerLevel level, StructureStart start) {
    if (start.getPieces().size() != 1) throw new IllegalStateException("Unexpected fossil pieces");
    var piece = start.getPieces().getFirst();
    var tag = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
    int base = BlockPos.of(tag.getLong("anchor")).getY();
    var blocks = new HashMap<BlockPos, Block>();
    var flat =
        (WorldGenLevel)
            Proxy.newProxyInstance(
                WorldGenLevel.class.getClassLoader(),
                new Class<?>[] {WorldGenLevel.class},
                (proxy, method, args) -> {
                  var pos = (BlockPos) args[0];
                  return switch (method.getName()) {
                    case "getBlockState" ->
                        blocks
                            .getOrDefault(pos, pos.getY() < base ? Blocks.STONE : Blocks.AIR)
                            .defaultBlockState();
                    case "setBlock" -> {
                      var state = (BlockState) args[1];
                      blocks.put(pos.immutable(), state.getBlock());
                      yield true;
                    }
                    default -> throw new IllegalStateException("Unexpected fossil call " + method);
                  };
                });
    var bounds = start.getBoundingBox();
    piece.postProcess(
        flat,
        level.structureManager(),
        level.getChunkSource().getGenerator(),
        RandomSource.create(0),
        bounds,
        start.getChunkPos(),
        bounds.getCenter());
    return blocks;
  }
}
