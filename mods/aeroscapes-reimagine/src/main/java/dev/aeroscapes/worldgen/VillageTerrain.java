package dev.aeroscapes.worldgen;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Keep whole native streets and houses connected to the castle on a single shelf. */
final class VillageTerrain {
  private final Structure.GenerationContext context;
  private final StructureTerrain terrain;
  private final Map<BlockPos, Integer> ground = new HashMap<>();

  private VillageTerrain(Structure.GenerationContext context) {
    this.context = context;
    terrain = new StructureTerrain(context);
  }

  static boolean connected(
      Structure.GenerationContext context, PiecesContainer pieces, StructurePiecesBuilder builder) {
    return new VillageTerrain(context).fit(pieces, builder);
  }

  private boolean fit(PiecesContainer pieces, StructurePiecesBuilder builder) {
    var root = pieces.pieces().getFirst();
    int y = root.getBoundingBox().minY();
    int houses = 0;
    builder.clear();
    for (var piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece pool)
          || !(pool.getElement() instanceof SinglePoolElement single)) return false;
      var box = pool.getBoundingBox();
      if (pool != root && pool.getJunctions().isEmpty()) continue;
      // JigsawPlacement appends parents first. The first junction on a child names its parent's
      // connector.
      var joint = pool == root ? null : column(pool.getJunctions().getFirst());
      if (joint != null && !ground.containsKey(joint)) continue;
      if (box.getXSpan() == 1 && box.getZSpan() == 1) {
        if (box.minY() >= ground.get(joint) && box.minY() - ground.get(joint) <= 12)
          builder.addPiece(pool);
        continue;
      }
      if (Math.abs(box.minY() - y) > 12
          || context.heightAccessor().isOutsideBuildHeight(box.maxY())) continue;
      boolean road = single.getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
      var floor = footprint(pool, single, road);
      if (floor.isEmpty()) {
        if (pool == root) return false;
        continue;
      }
      if (joint != null && !linked(floor, joint, road)) continue;
      if (!road && pool != root) houses++;
      ground.putAll(floor);
      builder.addPiece(pool);
    }
    if (houses < 2) return false;
    // Beardifier uses junctions even when the corresponding child was rejected.
    for (var piece : builder.build().pieces()) {
      var pool = (PoolElementStructurePiece) piece;
      pool.getJunctions().removeIf(j -> !ground.containsKey(column(j)));
    }
    return true;
  }

  private static BlockPos column(JigsawJunction joint) {
    return new BlockPos(joint.getSourceX(), 0, joint.getSourceZ());
  }

  private Map<BlockPos, Integer> footprint(
      PoolElementStructurePiece pool, SinglePoolElement single, boolean road) {
    var settings = new StructurePlaceSettings().setRotation(pool.getRotation());
    var template =
        single.template.map(context.structureTemplateManager()::getOrCreate, value -> value);
    var palette = settings.getRandomPalette(template.palettes, pool.getPosition());
    var floor = new HashMap<BlockPos, Integer>();
    for (var info : palette.blocks()) {
      if (info.state().isAir()) continue;
      var pos =
          StructureTemplate.calculateRelativePosition(settings, info.pos())
              .offset(pool.getPosition());
      int x = pos.getX(), z = pos.getZ();
      if (info.pos().getY() != 0) {
        if (!road && info.pos().getY() > 3 && terrain.solid(x, pos.getY(), z)) return Map.of();
        continue;
      }
      int y = pos.getY();
      if (ground.containsKey(pos.atY(0))) return Map.of();
      if (road) {
        y =
            context
                    .chunkGenerator()
                    .getBaseHeight(
                        x,
                        z,
                        Heightmap.Types.WORLD_SURFACE_WG,
                        context.heightAccessor(),
                        context.randomState())
                - 1;
        if (Math.abs(y - pos.getY()) > 5 || !terrain.solid(x, y, z)) return Map.of();
      } else if (!terrain.solid(x, y - 4, z)) return Map.of();
      floor.put(pos.atY(0), y);
    }
    return floor;
  }

  private boolean linked(Map<BlockPos, Integer> floor, BlockPos start, boolean road) {
    var reachable = new HashSet<BlockPos>();
    var queue = new ArrayDeque<BlockPos>();
    queue.add(start);
    while (!queue.isEmpty()) {
      var p = queue.remove();
      int y = p.equals(start) ? ground.get(p) : floor.get(p);
      for (var dir : Direction.Plane.HORIZONTAL) {
        var next = p.relative(dir);
        var h = floor.get(next);
        if (h == null || Math.abs(h - y) > 1 || !reachable.add(next)) continue;
        if (!road) return true;
        queue.add(next);
      }
    }
    return reachable.size() == floor.size();
  }
}
