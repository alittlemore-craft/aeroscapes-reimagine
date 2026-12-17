package dev.aeroscapes.worldgen;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;

public final class TemplateStructureSupportTest {
  private TemplateStructureSupportTest() {}

  public static void main(String[] arguments) {
    verifyMineshaftFloor();
    var lower = new TemplateStructureSupport.Interval(0, 0, 0, 10);
    var upper = new TemplateStructureSupport.Interval(0, 0, 12, 20);
    var intervals = List.of(lower, upper);
    require(
        TemplateStructureSupport.support(intervals, 13) == upper,
        "Containing upper body wins over nearby lower body");
    require(
        TemplateStructureSupport.support(intervals, 21) == upper,
        "Nearest supported body below floor");
    require(
        TemplateStructureSupport.support(intervals, 11) == lower,
        "Overhead body cannot support a floor");
    require(
        TemplateStructureSupport.support(intervals, 24) == null,
        "Larger unsupported gap is rejected");
    System.out.println("Template support: stacked-body selection and unsupported gaps passed");
  }

  private static void verifyMineshaftFloor() {
    var single = new BlockPos(15, 40, 1);
    var corner = new BlockPos(5, 40, 6);
    var bridge = new BlockPos(9, 40, 9);
    var floor = Set.of(single, corner, corner.east(), corner.south(), bridge, bridge.east());
    var detached = MineshaftFloor.detached(floor, p -> !p.equals(bridge.east().below()));
    require(
        detached.equals(Set.of(single, corner, corner.east(), corner.south())),
        "Remove only floor fragments surrounded by air");
    var supports = Set.of(single.east(), corner.above(), bridge.west());
    require(
        MineshaftFloor.detached(floor, p -> !supports.contains(p)).isEmpty(),
        "Keep gallery spans touching neighboring floors, posts or the ceiling");
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
