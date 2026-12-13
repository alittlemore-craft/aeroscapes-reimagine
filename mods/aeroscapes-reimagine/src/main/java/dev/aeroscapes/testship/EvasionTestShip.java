package dev.aeroscapes.testship;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.blocks.portable_engine.PortableEngineBlockEntity;
import dev.simulated_team.simulated.content.blocks.throttle_lever.ThrottleLeverBlockEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

final class EvasionTestShip {
  static final String MARKER = "evasion";
  static final String MACHINERY_GALLERY = "evasion_machinery_gallery";
  static final String MESSAGE = "message.aeroscapes_reimagine.test_ship.";
  private static final ResourceLocation MEDIUM =
      ResourceLocation.parse("smoke_screens:smoke_medium");
  private static final ResourceLocation CLUTCH = ResourceLocation.parse("create:clutch");
  private static final int COOLDOWN = 8;
  private static final int PHASE = 4;
  private static final int CRUISE_THRUST = 13;
  private static final int IDLE_THRUST = 15;
  private static final List<Lane> TRAIL = List.of(Lane.CREATE, Lane.CONNECTED, Lane.LOGISTICS);

  enum Lane {
    CREATE("create", "create:fluid_tank", -2, 2, -6, Direction.EAST, true),
    LOGISTICS(
        "logistics",
        "fluidlogistics:horizontal_multi_fluid_tank",
        -4,
        -2,
        -6,
        Direction.WEST,
        true),
    CONNECTED("connected", "create_connected:fluid_vessel", -6, 0, -10, Direction.EAST, false);

    final String name;
    final String tankId;
    final int legacyHeight;
    final Hardware gallery;
    final boolean advanced;

    Lane(
        String name,
        String tankId,
        int legacyHeight,
        int x,
        int z,
        Direction side,
        boolean advanced) {
      this.name = name;
      this.tankId = tankId;
      this.legacyHeight = legacyHeight;
      this.gallery = new Hardware(new BlockPos(x, -2, z), side);
      this.advanced = advanced;
    }

    Hardware hardware(ServerSubLevel ship) {
      if (ship.getUserDataTag().getCompound(TestShips.MARKER).getBoolean(MACHINERY_GALLERY))
        return gallery;
      return new Hardware(new BlockPos(0, legacyHeight, -2), gallery.side());
    }
  }

  private record Hardware(BlockPos generator, Direction side) {
    BlockPos clutch() {
      return generator().south();
    }

    BlockPos lever() {
      return clutch().relative(side);
    }

    BlockPos engine() {
      return generator().south(3);
    }

    BlockPos pump() {
      return generator().relative(side, 2);
    }

    BlockPos tank() {
      return generator().relative(side, 3);
    }
  }

  private EvasionTestShip() {}

  static boolean available() {
    var mods = ModList.get();
    return mods.isLoaded("smoke_screens")
        && mods.isLoaded("create")
        && mods.isLoaded("aeronautics")
        && mods.isLoaded("simulated")
        && mods.isLoaded("aerocompact")
        && mods.isLoaded("fluidlogistics")
        && mods.isLoaded("create_connected");
  }

  static void fitSteering(Map<BlockPos, BlockState> blocks, BlockState frame) {
    // The wheel exposes its held state at the rear. While released, subtract 15
    // from both side outputs so a saved wheel angle cannot fire a thruster.
    blocks.put(
        TestAirshipBlueprint.WHEEL.south(),
        Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
    for (int side : new int[] {-1, 1}) {
      Direction outward = side < 0 ? Direction.WEST : Direction.EAST;
      BlockPos engine = steeringEngine(side);
      blocks.put(engine.below(), frame);
      blocks.put(
          engine,
          block("aerocompact:small_airplane_engine")
              .setValue(BlockStateProperties.HORIZONTAL_FACING, outward));
      blocks.put(
          TestAirshipBlueprint.WHEEL.relative(outward),
          Blocks.COMPARATOR
              .defaultBlockState()
              .setValue(ComparatorBlock.FACING, outward.getOpposite())
              .setValue(ComparatorBlock.MODE, ComparatorMode.SUBTRACT));
      blocks.put(
          TestAirshipBlueprint.WHEEL.south().relative(outward),
          Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.SOUTH));
      blocks.put(
          TestAirshipBlueprint.WHEEL.south(2).relative(outward),
          Blocks.REDSTONE_WALL_TORCH
              .defaultBlockState()
              .setValue(RedstoneWallTorchBlock.FACING, outward));
      blocks.put(
          steeringLink(side),
          block("create:redstone_link").setValue(BlockStateProperties.FACING, Direction.DOWN));
    }
  }

  static CompoundTag steeringSettings(
      ServerSubLevel ship, BlockPos relative, CompoundTag previous) {
    for (int side : new int[] {-1, 1}) {
      boolean engine = relative.equals(steeringEngine(side));
      if (!engine && !relative.equals(steeringLink(side))) continue;
      if (!isEvasion(ship)) return previous;
      var registries = ship.getLevel().registryAccess();
      // The steering signal on each side of the wheel drives the opposite stern engine.
      int signalSide = engine ? -side : side;
      var keys = TestAirshipBlueprint.privateFrequency(ship, signalSide < 0 ? 2 : 3);
      var data = previous == null ? new CompoundTag() : previous;
      if (engine) {
        var frequencies = new ListTag();
        keys.forEach(key -> frequencies.add(key.saveOptional(registries)));
        data.put("Frequencies", frequencies);
        data.put("Fuel", new ItemStack(Items.COAL_BLOCK, 8).saveOptional(registries));
      } else {
        data.putBoolean("Transmitter", true);
        data.put("FrequencyFirst", keys.getFirst().saveOptional(registries));
        data.put("FrequencyLast", keys.getLast().saveOptional(registries));
      }
      return data;
    }
    return previous;
  }

  private static BlockPos steeringEngine(int side) {
    return new BlockPos(side * 2, 1, -10);
  }

  private static BlockPos steeringLink(int side) {
    return new BlockPos(side * 2, 0, 4);
  }

  static boolean isEvasion(ServerSubLevel ship) {
    return TestShips.isFixture(ship)
        && ship.getUserDataTag().getCompound(TestShips.MARKER).getBoolean(MARKER);
  }

  static ServerSubLevel owned(ServerPlayer owner) throws CommandSyntaxException {
    var ship = TestShips.ship(owner);
    TestShips.require(isEvasion(ship), "evasion_type");
    return ship;
  }

  static void fit(Map<BlockPos, BlockState> blocks) {
    for (var lane : Lane.values()) {
      var hardware = lane.gallery;
      var origin = hardware.generator();
      String type = lane.advanced ? "advanced_smoke_generator" : "smoke_generator";
      blocks.put(
          origin,
          block("smoke_screens:" + type).setValue(BlockStateProperties.FACING, Direction.NORTH));
      blocks.put(
          hardware.clutch(),
          block(CLUTCH.toString())
              .setValue(BlockStateProperties.AXIS, Direction.Axis.Z)
              .setValue(BlockStateProperties.POWERED, true));
      blocks.put(
          origin.south(2),
          block("create:shaft").setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
      blocks.put(
          hardware.engine(),
          block("simulated:red_portable_engine")
              .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
      blocks.put(
          hardware.lever(),
          Blocks.LEVER
              .defaultBlockState()
              .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
              .setValue(BlockStateProperties.HORIZONTAL_FACING, hardware.side())
              .setValue(BlockStateProperties.POWERED, true));
      blocks.put(
          origin.relative(hardware.side()),
          block("create:glass_fluid_pipe").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
      var pumpFacing = hardware.side().getOpposite();
      blocks.put(
          hardware.pump(),
          block("create:mechanical_pump").setValue(BlockStateProperties.FACING, pumpFacing));
      blocks.put(
          hardware.pump().south(),
          block("create:cogwheel").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
      blocks.put(
          hardware.tank().south(),
          block("create:creative_motor").setValue(BlockStateProperties.FACING, pumpFacing));
      blocks.put(hardware.tank(), block(lane.tankId));
    }
  }

  static void stock(ServerSubLevel ship) {
    closeClutches(ship);
    var level = ship.getLevel();
    for (var lane : Lane.values()) {
      var clutchPos = at(ship, lane.hardware(ship).clutch());
      if (!hasClutch(ship, lane)
          || !level.hasNeighborSignal(clutchPos)
          || !level.getBlockState(clutchPos).getValue(BlockStateProperties.POWERED)) {
        throw new IllegalStateException("Demonstration clutch was not disengaged: " + lane.name);
      }
    }
    var medium = BuiltInRegistries.FLUID.getOptional(MEDIUM).orElseThrow();
    for (var lane : Lane.values()) {
      var hardware = lane.hardware(ship);
      var chamber =
          Objects.requireNonNull(fluidHandler(ship, hardware.generator(), hardware.side()));
      var tank =
          Objects.requireNonNull(
              fluidHandler(ship, hardware.tank(), hardware.side().getOpposite()));
      if (chamber.fill(new FluidStack(medium, 600), FluidAction.EXECUTE) != 600
          || tank.fill(new FluidStack(medium, 2200), FluidAction.EXECUTE) != 2200)
        throw new IllegalStateException("Could not stock Evasion demonstration lane " + lane.name);
      var engine =
          TestAirshipBlueprint.entity(ship, hardware.engine(), PortableEngineBlockEntity.class);
      if (!engine.inventory.insertSlot(new ItemStack(Items.COAL_BLOCK, 8), 0, false).isEmpty())
        throw new IllegalStateException("Demonstration engine rejected fuel: " + lane.name);
    }
  }

  static void status(ServerSubLevel ship, CommandSourceStack source) {
    for (var lane : Lane.values()) {
      var hardware = lane.hardware(ship);
      var chamber = fluidHandler(ship, hardware.generator(), hardware.side());
      var tank = fluidHandler(ship, hardware.tank(), hardware.side().getOpposite());
      var level = ship.getLevel();
      var generator = level.getBlockEntity(at(ship, hardware.generator()));
      var pump = level.getBlockEntity(at(ship, hardware.pump()));
      var label = Component.translatable(MESSAGE + "evasion_lane_" + lane.name);
      Component line;
      if (chamber == null
          || tank == null
          || !(generator instanceof KineticBlockEntity shaft)
          || !(pump instanceof KineticBlockEntity pumpDrive)) {
        line = Component.translatable(MESSAGE + "evasion_incomplete_lane", label);
      } else {
        line =
            Component.translatable(
                MESSAGE + "evasion_status",
                label,
                smokeAmount(chamber),
                chamber.getTankCapacity(0),
                smokeAmount(tank),
                Math.round(Math.abs(shaft.getSpeed())),
                Math.round(Math.abs(pumpDrive.getSpeed())));
      }
      source.sendSuccess(() -> line, false);
    }
  }

  private static BlockState block(String id) {
    return BuiltInRegistries.BLOCK
        .getOptional(ResourceLocation.parse(id))
        .orElseThrow()
        .defaultBlockState();
  }

  private static BlockPos at(ServerSubLevel ship, BlockPos offset) {
    return ship.getPlot().getCenterBlock().offset(offset);
  }

  private static IFluidHandler fluidHandler(ServerSubLevel ship, BlockPos pos, Direction side) {
    return ship.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at(ship, pos), side);
  }

  private static int smokeAmount(IFluidHandler handler) {
    int amount = 0;
    for (int tank = 0; tank < handler.getTanks(); tank++) {
      var contents = handler.getFluidInTank(tank);
      if (MEDIUM.equals(BuiltInRegistries.FLUID.getKey(contents.getFluid()))) {
        amount += contents.getAmount();
      }
    }
    return amount;
  }

  private static boolean hasClutch(ServerSubLevel ship, Lane lane) {
    var hardware = lane.hardware(ship);
    var level = ship.getLevel();
    var lever = level.getBlockState(at(ship, hardware.lever()));
    return lever.is(Blocks.LEVER)
        && lever.getValue(BlockStateProperties.ATTACH_FACE) == AttachFace.WALL
        && lever.getValue(BlockStateProperties.HORIZONTAL_FACING) == hardware.side()
        && CLUTCH.equals(
            BuiltInRegistries.BLOCK.getKey(
                level.getBlockState(at(ship, hardware.clutch())).getBlock()));
  }

  private static void clutch(ServerSubLevel ship, Lane lane, boolean closed) {
    if (!hasClutch(ship, lane)) return;
    var hardware = lane.hardware(ship);
    var level = ship.getLevel();
    var position = at(ship, hardware.lever());
    var state = level.getBlockState(position);
    if (state.getValue(BlockStateProperties.POWERED) != closed) {
      level.setBlockAndUpdate(position, state.setValue(BlockStateProperties.POWERED, closed));
    }
    var clutchPos = at(ship, hardware.clutch());
    // Create's schematic placement can leave the clutch state out of sync with its lever.
    if (level.getBlockState(clutchPos).getValue(BlockStateProperties.POWERED) != closed) {
      level.neighborChanged(clutchPos, Blocks.LEVER, position);
    }
  }

  private static void closeClutches(ServerSubLevel ship) {
    for (var lane : Lane.values()) clutch(ship, lane, true);
  }

  private static ThrottleLeverBlockEntity drive(ServerSubLevel ship) {
    var blockEntity = ship.getLevel().getBlockEntity(at(ship, TestAirshipBlueprint.DRIVE_LEVER));
    return blockEntity instanceof ThrottleLeverBlockEntity lever ? lever : null;
  }

  static final class Controls {
    private final Map<ServerSubLevel, Run> active = new HashMap<>();

    private static final class Run {
      private boolean cruise;
      private List<Lane> timeline = List.of();
      private int opened;
      private long firstOpen;

      private boolean idle() {
        return !cruise && timeline.isEmpty();
      }
    }

    void startTrail(ServerSubLevel ship, Lane only) throws CommandSyntaxException {
      for (var lane : Lane.values()) TestShips.require(hasClutch(ship, lane), "evasion_controls");
      closeClutches(ship);
      var run = active.computeIfAbsent(ship, ignored -> new Run());
      run.timeline = only == null ? TRAIL : List.of(only);
      run.opened = 0;
      // Let any previous puff finish its native cooldown before re-phasing the clutches.
      run.firstOpen = ship.getLevel().getGameTime() + COOLDOWN;
    }

    void stopSmoke(ServerSubLevel ship) {
      closeClutches(ship);
      var run = active.get(ship);
      if (run != null) {
        run.timeline = List.of();
        if (run.idle()) active.remove(ship);
      }
    }

    void setCruise(ServerSubLevel ship, boolean enabled) throws CommandSyntaxException {
      var lever = drive(ship);
      TestShips.require(lever != null, "evasion_controls");
      if (enabled) {
        lever.setSignal(CRUISE_THRUST);
        active.computeIfAbsent(ship, ignored -> new Run()).cruise = true;
      } else {
        lever.setSignal(IDLE_THRUST);
        var run = active.get(ship);
        if (run != null) {
          run.cruise = false;
          if (run.idle()) active.remove(ship);
        }
      }
    }

    void loaded(ServerSubLevel ship) {
      if (!active.containsKey(ship) && isEvasion(ship)) stopHardware(ship);
    }

    void removed(ServerSubLevel ship) {
      active.remove(ship);
    }

    void stop(ServerSubLevel ship) {
      active.remove(ship);
      stopHardware(ship);
    }

    void tick() {
      var iterator = active.entrySet().iterator();
      while (iterator.hasNext()) {
        var entry = iterator.next();
        var ship = entry.getKey();
        if (ship.isRemoved() || !isEvasion(ship)) {
          iterator.remove();
          continue;
        }
        var marker = ship.getUserDataTag().getCompound(TestShips.MARKER);
        if (!marker.hasUUID("owner")
            || ship.getLevel().getPlayerByUUID(marker.getUUID("owner")) == null
            || !update(ship, entry.getValue())) {
          stopHardware(ship);
          iterator.remove();
        }
      }
    }

    private static boolean update(ServerSubLevel ship, Run run) {
      long now = ship.getLevel().getGameTime();
      if (run.opened < run.timeline.size() && now >= run.firstOpen + PHASE * run.opened) {
        var lane = run.timeline.get(run.opened);
        if (!hasClutch(ship, lane)) return false;
        clutch(ship, lane, false);
        run.opened++;
      }
      return !run.cruise || drive(ship) != null;
    }

    private static void stopHardware(ServerSubLevel ship) {
      closeClutches(ship);
      var lever = drive(ship);
      if (lever != null && lever.getState() != IDLE_THRUST) lever.setSignal(IDLE_THRUST);
    }
  }
}
