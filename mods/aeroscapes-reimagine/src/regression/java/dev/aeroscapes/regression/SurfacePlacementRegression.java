package dev.aeroscapes.regression;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class SurfacePlacementRegression {
  private SurfacePlacementRegression() {}

  static void verify(ServerLevel level) {
    if (level.getSeed() == 5594303292586524676L) {
      verifyFloor(level, "terralith:desert_outpost", -427, 1924);
      verifyFloor(level, "minecolonies:barbarian_camp", 194, 232);
      verifyFloor(level, "minecolonies:desert_camp", -1039, 24);
      return;
    }
    if (level.getSeed() != 328990995504325370L)
      throw new IllegalArgumentException("Use the slope regression seed");
    verifyFloor(level, "terralith:desert_outpost", -832, -695);
    verifyFloor(level, "minecolonies:barbarian_camp", -38, -248);
    verifyFloor(level, "minecolonies:desert_camp", -1365, -84);
    verifySite(level, "terralith:desert_outpost", -16, -20);
    verifySite(level, "minecolonies:barbarian_camp", -41, 16);
    verifySite(level, "terralith:underground/oak_cabin", -29, -11);
    verifySite(level, "terralith:underground/oak_cabin", -15, -15);
  }

  private static void verifyFloor(ServerLevel level, String id, int x, int z) {
    verifySite(level, id, x, z, true);
  }

  private static void verifySite(ServerLevel level, String id, int x, int z) {
    verifySite(level, id, x, z, false);
  }

  private static void verifySite(ServerLevel level, String id, int x, int z, boolean required) {
    var structure =
        level
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .get(ResourceLocation.parse(id));
    if (structure == null) throw new IllegalStateException("Missing " + id);
    var start = level.getChunk(x, z).getStartForStructure(structure);
    if (start == null || !start.isValid()) {
      if (required)
        throw new IllegalStateException("Missing natural site " + id + " " + x + "," + z);
      LogUtils.getLogger().info("Unsuitable site skipped {} {},{}", id, x, z);
      return;
    }
    var box = start.getPieces().getFirst().getBoundingBox();
    LogUtils.getLogger().info("Slope regression {} at {}", id, box);
    if (id.equals("terralith:underground/oak_cabin")) {
      cabin(level, box);
      return;
    }
    for (int bx = box.minX(); bx <= box.maxX(); bx++) {
      for (int bz = box.minZ(); bz <= box.maxZ(); bz++) {
        var base = new BlockPos(bx, box.minY(), bz);
        if (!level.getBlockState(base).isAir() && level.getBlockState(base.below()).isAir())
          throw new IllegalStateException("Exposed platform " + base);
      }
    }
  }

  static void cabin(ServerLevel level, BoundingBox box) {
    int y = box.maxY() + 1;
    for (int x = box.minX(); x <= box.maxX(); x++) {
      for (int z = box.minZ(); z <= box.maxZ(); z++) {
        var foundation = new BlockPos(x, box.minY() - 1, z);
        if (!level.getBlockState(foundation).isSolidRender(level, foundation))
          throw new IllegalStateException("Unsupported cabin floor " + foundation);
        var above = new BlockPos(x, y, z);
        if (!level.getBlockState(above).isAir() || !level.getBlockState(above.above()).isAir())
          throw new IllegalStateException("Blocked cabin roof " + above);
        boolean covered = false;
        for (int dy = 3; dy <= 12; dy++)
          if (level.getBlockState(above.above(dy)).isSolidRender(level, above.above(dy)))
            covered = true;
        if (!covered) throw new IllegalStateException("Cabin exposed to sky " + above);
      }
    }
    for (int x = box.minX() - 1; x <= box.maxX() + 1; x++) {
      for (int z = box.minZ() - 1; z <= box.maxZ() + 1; z++) {
        if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) continue;
        var feet = new BlockPos(x, box.minY(), z);
        var floor = level.getBlockState(feet).getCollisionShape(level, feet);
        // A thin ground covering such as moss carpet still leaves room to walk upright.
        if ((!floor.isEmpty() && floor.max(Direction.Axis.Y) + EntityType.PLAYER.getHeight() > 2)
            || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
            || !level.getBlockState(feet.below()).isSolidRender(level, feet.below()))
          throw new IllegalStateException("Obstructed cabin approach " + feet);
      }
    }
  }
}
