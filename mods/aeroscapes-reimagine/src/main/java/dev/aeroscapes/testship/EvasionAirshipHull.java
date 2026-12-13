package dev.aeroscapes.testship;

import dev.eriksonn.aeronautics.content.blocks.propeller.small.BasePropellerBlock;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;

/** The Evasion tender reuses the test airship's drivetrain and bridge controls. */
final class EvasionAirshipHull {
  static final int STERN_SEAM = -12;
  static final int BOW_SEAM = 10;
  static final BlockPos AFT_BURNER = new BlockPos(0, 1, -1);
  static final BlockPos AUXILIARY_ENGINE = new BlockPos(0, 6, 3);
  static final BlockPos TOOLS = new BlockPos(2, 1, 5);
  private static final int MIDSHIP = 1;
  private static final int ENVELOPE_CENTER = -1;
  private static final int BALLOON_AXIS = 7;
  private static final int PROPELLER_AXIS = 6;
  private static final BlockState DECK = Blocks.SPRUCE_PLANKS.defaultBlockState();
  private static final BlockState FRAME = Blocks.DARK_OAK_PLANKS.defaultBlockState();
  private static final BlockState TRIM = Blocks.WAXED_EXPOSED_CUT_COPPER.defaultBlockState();

  private EvasionAirshipHull() {}

  static AABB clearance(BlockPos anchor) {
    return new AABB(-8, -5, STERN_SEAM - 4, 9, 14, 17)
        .move(anchor.getX(), anchor.getY(), anchor.getZ());
  }

  static void fit(Map<BlockPos, BlockState> blocks) {
    buildEnvelope(blocks);
    buildDeck(blocks);
    buildGallery(blocks);
    buildBridge(blocks);
    blocks.put(TOOLS, Blocks.BARREL.defaultBlockState());
    EvasionTestShip.fitSteering(blocks, FRAME);
    blocks.put(AFT_BURNER, blocks.get(TestAirshipBlueprint.BURNER));
    blocks.put(
        AUXILIARY_ENGINE,
        blocks
            .get(TestAirshipBlueprint.ENGINE)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
  }

  private static void buildEnvelope(Map<BlockPos, BlockState> blocks) {
    blocks
        .entrySet()
        .removeIf(
            entry -> {
              var id = BuiltInRegistries.BLOCK.getKey(entry.getValue().getBlock());
              return id.getNamespace().equals("aeronautics")
                  && id.getPath().equals("white_envelope");
            });
    var canvas = TestAirshipBlueprint.nativeBlock("aeronautics", "white_envelope");
    var band = TestAirshipBlueprint.nativeBlock("aeronautics", "cyan_envelope");
    var seam = TestAirshipBlueprint.nativeBlock("aeronautics", "gray_envelope");
    for (int z = STERN_SEAM; z <= BOW_SEAM; z++) {
      for (int y = 4; y <= 11; y++) {
        for (int x = -5; x <= 5; x++) {
          if (!insideEnvelope(x, y, z)) continue;
          for (var side : Direction.values()) {
            if (insideEnvelope(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()))
              continue;
            blocks.putIfAbsent(
                new BlockPos(x, y, z), y == BALLOON_AXIS ? band : y <= 5 ? seam : canvas);
            break;
          }
        }
      }
    }
    // The burner raycast must enter the envelope before hitting airtight canvas.
    for (int z = AFT_BURNER.getZ() - 1; z <= MIDSHIP + 1; z++) {
      blocks.remove(new BlockPos(0, 4, z));
    }
    blocks.put(new BlockPos(0, 5, MIDSHIP), seam);
    blocks.put(new BlockPos(0, 5, AFT_BURNER.getZ()), seam);
    extendSternDrive(blocks);
    extendBowDrive(blocks);
  }

  private static boolean insideEnvelope(int x, int y, int z) {
    int length = Math.abs(z - ENVELOPE_CENTER);
    if (length > BOW_SEAM - ENVELOPE_CENTER) return false;
    int width = length <= 5 ? 5 : length <= 8 ? 4 : 12 - length;
    double height = width >= 4 ? (y > BALLOON_AXIS ? 4.65 : 3.65) : width >= 2 ? 2.65 : 1.5;
    double across = (double) x / width;
    double above = (y - BALLOON_AXIS) / height;
    return across * across + above * above <= 1;
  }

  private static void extendBowDrive(Map<BlockPos, BlockState> blocks) {
    var original = TestAirshipBlueprint.REAR_PROPELLER;
    BlockState propeller = blocks.remove(original);
    var shaft = shaft(Axis.Z);
    for (int z = original.getZ(); z < BOW_SEAM; z++) {
      blocks.put(new BlockPos(0, PROPELLER_AXIS, z), shaft);
    }
    var end = new BlockPos(0, PROPELLER_AXIS, BOW_SEAM);
    blocks.put(end, sealedShaft());
    blocks.put(end.south(), propeller);
  }

  private static void extendSternDrive(Map<BlockPos, BlockState> blocks) {
    var original = TestAirshipBlueprint.FORWARD_PROPELLER;
    var propeller = blocks.remove(original);
    int split = STERN_SEAM + 4;
    var longitudinalShaft = shaft(Axis.Z);
    for (int z = original.getZ(); z > split; z--) {
      blocks.put(new BlockPos(0, PROPELLER_AXIS, z), longitudinalShaft);
    }
    var gearbox =
        TestAirshipBlueprint.nativeBlock("create", "gearbox")
            .setValue(BlockStateProperties.AXIS, Axis.Y);
    blocks.put(new BlockPos(0, PROPELLER_AXIS, split), gearbox);
    for (int side : new int[] {-1, 1}) {
      var turn = new BlockPos(side * 2, PROPELLER_AXIS, split);
      blocks.put(new BlockPos(side, PROPELLER_AXIS, split), shaft(Axis.X));
      blocks.put(turn, gearbox);
      blocks.put(turn.north(), longitudinalShaft);
      blocks.put(turn.north(2), sealedShaft());
      blocks.put(turn.north(3), longitudinalShaft);
      blocks.put(turn.north(4), propeller);
    }
    for (int z = split - 1; z > STERN_SEAM; z--) {
      blocks.put(new BlockPos(0, PROPELLER_AXIS, z), longitudinalShaft);
    }
    blocks.put(new BlockPos(0, PROPELLER_AXIS, STERN_SEAM), sealedShaft());
    blocks.put(
        new BlockPos(0, PROPELLER_AXIS, STERN_SEAM - 1),
        propeller.cycle(BasePropellerBlock.REVERSED));
  }

  private static BlockState shaft(Axis axis) {
    return TestAirshipBlueprint.nativeBlock("create", "shaft")
        .setValue(BlockStateProperties.AXIS, axis);
  }

  private static BlockState sealedShaft() {
    return TestAirshipBlueprint.nativeBlock("aeronautics", "gray_envelope_encased_shaft")
        .setValue(BlockStateProperties.AXIS, Axis.Z);
  }

  private static void buildDeck(Map<BlockPos, BlockState> blocks) {
    var rail =
        Blocks.SPRUCE_FENCE
            .defaultBlockState()
            .setValue(BlockStateProperties.NORTH, true)
            .setValue(BlockStateProperties.SOUTH, true);
    for (int z = -9; z <= 12; z++) {
      int distance = Math.abs(z - MIDSHIP);
      int width = distance <= 8 ? 5 : 13 - distance;
      for (int x = -width; x <= width; x++) {
        var deck = new BlockPos(x, 0, z);
        if (Math.abs(x) < width) blocks.putIfAbsent(deck, DECK);
        else {
          blocks.put(deck, FRAME);
          blocks.put(deck.above(), rail);
          if (distance < 9) blocks.putIfAbsent(deck.below(), z % 4 == 0 ? TRIM : FRAME);
        }
      }
    }
    for (int x : new int[] {-1, 1}) {
      for (int z : new int[] {-2, 4}) {
        for (int y = 1; y <= 3; y++) blocks.remove(new BlockPos(x, y, z));
      }
    }
    for (int side : new int[] {-1, 1}) {
      for (int z : new int[] {-3, 5}) {
        int x = side * 2;
        blocks.put(new BlockPos(x, 1, z), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        blocks.put(new BlockPos(x, 2, z), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        blocks.put(new BlockPos(x, 3, z), Blocks.CHAIN.defaultBlockState());
      }
    }
    for (int z : new int[] {-7, 8}) {
      for (int side : new int[] {-1, 1}) {
        blocks.put(new BlockPos(side * 4, 1, z), Blocks.LANTERN.defaultBlockState());
      }
    }
    var endRail =
        Blocks.SPRUCE_FENCE
            .defaultBlockState()
            .setValue(BlockStateProperties.WEST, true)
            .setValue(BlockStateProperties.EAST, true);
    for (int x = -2; x <= 2; x++) {
      blocks.putIfAbsent(new BlockPos(x, 1, -9), endRail);
      blocks.putIfAbsent(new BlockPos(x, 1, 12), endRail);
    }
  }

  private static void buildGallery(Map<BlockPos, BlockState> blocks) {
    EvasionTestShip.fit(blocks);
    var window =
        Blocks.GLASS_PANE
            .defaultBlockState()
            .setValue(BlockStateProperties.NORTH, true)
            .setValue(BlockStateProperties.SOUTH, true);
    var keel =
        Blocks.DARK_OAK_SLAB
            .defaultBlockState()
            .setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
    for (int z = -10; z <= 4; z++) {
      int width = Math.min(5, Math.min(z + 14, 6 - z));
      for (int x = -width; x <= width; x++) {
        blocks.put(new BlockPos(x, -3, z), Math.abs(x) == width ? FRAME : DECK);
        if (Math.abs(x) <= 1) blocks.put(new BlockPos(x, -4, z), keel);
      }
      for (int side : new int[] {-1, 1}) {
        int x = side * width;
        blocks.putIfAbsent(new BlockPos(x, -2, z), z % 4 == 0 ? TRIM : FRAME);
        blocks.putIfAbsent(new BlockPos(x, -1, z), z % 4 == 0 ? FRAME : window);
      }
    }
    var ladder =
        Blocks.LADDER
            .defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
    for (int y = -2; y <= 0; y++) {
      blocks.putIfAbsent(new BlockPos(0, y, 0), FRAME);
      blocks.put(new BlockPos(-1, y, 0), ladder);
    }
    var stairs =
        Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
    for (int step = 0; step < 3; step++) {
      var tread = new BlockPos(-3, -2 + step, -2 + step);
      for (int height = 1; height <= 2; height++) blocks.remove(tread.above(height));
      blocks.put(tread, stairs);
    }
    for (int z : new int[] {-7, -3, 2}) {
      blocks.put(
          new BlockPos(-1, -1, z),
          Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }
  }

  private static void buildBridge(Map<BlockPos, BlockState> blocks) {
    var glazing = Blocks.GLASS.defaultBlockState();
    for (int z = 3; z <= 6; z++) {
      for (int x = -2; x <= 2; x++) {
        blocks.putIfAbsent(new BlockPos(x, 3, z), Math.abs(x) == 2 ? FRAME : DECK);
      }
      for (int x : new int[] {-2, 2}) {
        blocks.putIfAbsent(new BlockPos(x, 1, z), FRAME);
        blocks.putIfAbsent(new BlockPos(x, 2, z), glazing);
      }
    }
    for (int x = -1; x <= 1; x++) {
      blocks.putIfAbsent(new BlockPos(x, 1, 6), FRAME);
      blocks.put(new BlockPos(x, 2, 6), glazing);
    }
    blocks.put(
        new BlockPos(0, 2, 5),
        Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
  }
}
