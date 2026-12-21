package dev.aeroscapes.regression;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.aeroscapes.testship.TestAirshipBlueprint;
import dev.aeroscapes.testship.TestShipContainer;
import dev.aeroscapes.testship.TestShips;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.blocks.steering_wheel.SteeringWheelBlockEntity;
import io.github.alittlemorecraft.smoke_screens.AimedBlink;
import io.github.alittlemorecraft.smoke_screens.SmokeArrows;
import io.github.alittlemorecraft.smoke_screens.ThrownKnife;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.joml.Vector3d;

final class EvasionTestShipRegression {
  private static final BlockPos HOME = new BlockPos(8, 166, 8);
  private static final UUID PILOT = UUID.fromString("711bb94f-21e0-4d1b-8898-8bdcf1a454cd");
  private static final ResourceLocation FUEL = ResourceLocation.parse("evasion:smoke_medium");
  private static final int SAMPLE_INTERVAL = 8;
  private static final int BASIC_SMOKE_TICKS = 600;
  private static final int ADVANCED_SMOKE_TICKS = 1200;
  private static final List<Lane> LANES =
      List.of(
          new Lane("create", 2, -6, Direction.EAST, 8000, 10, 4.5F, 0, ADVANCED_SMOKE_TICKS),
          new Lane("logistics", -2, -6, Direction.WEST, 8000, 10, 4.5F, 8, ADVANCED_SMOKE_TICKS),
          new Lane("connected", 0, -10, Direction.EAST, 1000, 5, 2.5F, 4, BASIC_SMOKE_TICKS));

  private enum Phase {
    SETUP,
    BOARD,
    FEED,
    MOVE,
    TURN_PORT,
    TURN_STARBOARD,
    STOP,
    DONE
  }

  private record Lane(
      String name,
      int x,
      int z,
      Direction side,
      int capacity,
      int cost,
      float radius,
      int phase,
      int lifetime) {
    BlockPos generator(ServerSubLevel ship) {
      return ship.getPlot().getCenterBlock().offset(x, -2, z);
    }

    BlockPos tank(ServerSubLevel ship) {
      return generator(ship).relative(side, 3);
    }

    Vec3 outlet(ServerSubLevel ship) {
      return ship.logicalPose()
          .transformPosition(Vec3.atCenterOf(generator(ship)).relative(Direction.NORTH, 2.5));
    }
  }

  private record Fuel(int chamber, int stock) {
    int total() {
      return chamber + stock;
    }
  }

  private record Puff(Lane lane, SmokeArrows.Cloud cloud, long emittedAt) {}

  private final ServerLevel level;
  private final Field cloudField;
  private final Map<Lane, Fuel> original = new LinkedHashMap<>();
  private final List<Puff> puffs = new ArrayList<>();
  private final Map<Long, Vec3> centers = new LinkedHashMap<>();
  private TestShipPlayerSession session;
  private ServerSubLevel ship;
  private Phase phase = Phase.SETUP;
  private ThrownKnife deckKnife;
  private Vec3 knifeStart;
  private int elapsed;
  private int totalTicks;
  private long firstPuffAt;
  private long stoppedAt;
  private double headingAtTurn;
  private Map<Lane, Fuel> stoppedFuel;
  private Vector3d start;
  private double settledSpeedSum;
  private int settledSamples;
  private double lowestSettledUpright = 1;

  private EvasionTestShipRegression(ServerLevel level) throws ReflectiveOperationException {
    this.level = level;
    cloudField = SmokeArrows.class.getDeclaredField("CLOUDS");
    cloudField.setAccessible(true);
  }

  static void start(ServerLevel level) {
    for (int x = -2; x <= 2; x++)
      for (int z = -3; z <= 7; z++) {
        level.getChunk(x, z);
        level.setChunkForced(x, z, true);
      }
    level.setBlockAndUpdate(HOME.below(), Blocks.STONE.defaultBlockState());
    try {
      var probe = new EvasionTestShipRegression(level);
      NeoForge.EVENT_BUS.addListener(probe::tick);
      NeoForge.EVENT_BUS.addListener(probe::stopping);
    } catch (ReflectiveOperationException failure) {
      throw new IllegalStateException("Could not inspect the native generator cloud list", failure);
    }
  }

  private void tick(ServerTickEvent.Post event) {
    if (phase == Phase.DONE || event.getServer() != level.getServer()) return;
    try {
      require(++totalTicks <= 2500, "Demo timed out in " + phase);
      elapsed++;
      if (session != null) session.tick();
      switch (phase) {
        case SETUP -> setup();
        case BOARD -> board();
        case FEED -> feed();
        case MOVE -> move();
        case TURN_PORT -> turn(true);
        case TURN_STARBOARD -> turn(false);
        case STOP -> confirmStop();
        default -> throw new IllegalStateException("Unexpected phase " + phase);
      }
    } catch (Exception failure) {
      phase = Phase.DONE;
      throw new IllegalStateException("Evasion test-ship regression failed", failure);
    }
  }

  private void setup() throws CommandSyntaxException {
    if (elapsed < 25) return;
    RecipeCompatibilityRegression.verifySmokeShell(level);
    session =
        TestShipPlayerSession.create(
            level,
            PILOT,
            "EvasionPilot",
            new Vec3(HOME.getX() + .5, HOME.getY(), HOME.getZ() + .5),
            null);
    var dispatcher = level.getServer().getCommands().getDispatcher();
    try {
      dispatcher.execute(
          "aeroscapes_test_ship evasion",
          session.player.createCommandSourceStack().withPermission(0));
      throw new IllegalStateException("A non-operator created the Evasion test ship");
    } catch (CommandSyntaxException expected) {
      require(
          SubLevelContainer.getContainer(level).getAllSubLevels().isEmpty(),
          "Rejected command allocated a ship");
    }
    command("aeroscapes_test_ship evasion");
    ship = TestShips.ship(session.player);
    require(
        ship.logicalPose().position().y() >= 188, "The test ship spawned below island altitude");
    verifyDecks();
    original.putAll(snapshot());
    for (var lane : LANES) {
      var generator = lane.generator(ship);
      require(level.getBlockState(generator.north()).isAir(), "Blocked exhaust " + lane.name());
      var clutch = generator.south();
      require(
          level.hasNeighborSignal(clutch)
              && level.getBlockState(clutch).getValue(BlockStateProperties.POWERED),
          "Native clutch did not initialize disengaged for " + lane.name());
      var chamber = handler(generator, lane.side());
      require(
          chamber.getTankCapacity(0) == lane.capacity(),
          "Unexpected chamber capacity " + lane.name());
      require(
          level.getCapability(Capabilities.FluidHandler.BLOCK, generator, Direction.SOUTH) == null
              && level.getCapability(Capabilities.FluidHandler.BLOCK, generator, Direction.NORTH)
                  == null,
          "Exhaust and shaft faces must not expose the fluid input: " + lane.name());
      var tank = lane.tank(ship);
      require(
          FluidPipeBlock.canConnectTo(level, tank, level.getBlockState(tank), lane.side())
              && FluidPipeBlock.canConnectTo(
                  level, generator, level.getBlockState(generator), lane.side().getOpposite()),
          "Create cannot reach both ends of the pipeline for " + lane.name());
      LogUtils.getLogger()
          .info(
              "EVASION DEMO {} capacity {} mB initial {}",
              lane.name(),
              lane.capacity(),
              original.get(lane));
    }
    advance(Phase.BOARD);
  }

  private void verifyDecks() {
    var anchor = ship.getPlot().getCenterBlock();
    for (int z = -7; z <= 9; z++) {
      var walk = anchor.offset(3, 1, z);
      require(
          level.getBlockState(walk.below()).is(Blocks.SPRUCE_PLANKS)
              && level.getBlockState(walk).isAir()
              && level.getBlockState(walk.above()).isAir(),
          "Blocked weather-deck walkway at " + z);
    }
    for (int y = -2; y <= 0; y++) {
      require(
          level.getBlockState(anchor.offset(-1, y, 0)).is(Blocks.LADDER),
          "Gallery hatch is blocked");
    }
    for (int z = -5; z <= 1; z++) {
      var walk = anchor.offset(1, -2, z);
      require(
          level.getBlockState(walk.below()).is(Blocks.SPRUCE_PLANKS)
              && level.getBlockState(walk).isAir()
              && level.getBlockState(walk.above()).isAir(),
          "Blocked machinery aisle at " + z);
    }
  }

  private void board() {
    var check = session.takeBoardingCheck();
    if (check == null) {
      require(elapsed < 220, "Native boarding acknowledgement not received");
      return;
    }
    require(
        check.members().contains(ship.getUniqueId()) && session.receivedShipParts(check),
        "Ship family must be tracked before boarding");
    ((TestShipContainer) SubLevelContainer.getContainer(level))
        .aeroscapes$testShips()
        .boarding()
        .confirm(session.player, check.token());
    session.acknowledgeTeleport();
    require(session.player.isPassenger(), "Native boarding did not seat the pilot");
    advance(Phase.FEED);
  }

  private void feed() throws CommandSyntaxException, IllegalAccessException {
    require(clouds().isEmpty(), "A powered pump or a closed clutch produced smoke");
    var current = snapshot();
    require(
        current.entrySet().stream()
            .allMatch(entry -> entry.getValue().total() == original.get(entry.getKey()).total()),
        "Native pump feed created/lost smoke medium: " + current);
    var filled =
        current.entrySet().stream()
            .allMatch(
                entry ->
                    entry.getValue().chamber() > original.get(entry.getKey()).chamber()
                        && entry.getValue().stock() < original.get(entry.getKey()).stock());
    if (!filled) {
      require(elapsed < 180, "Not all three native pumps moved fluid from the tanks: " + current);
      return;
    }
    for (var lane : LANES) {
      require(
          Math.abs(speed(lane.generator(ship))) < 0.1F, "Idle shaft is spinning " + lane.name());
      require(
          Math.abs(speed(lane.generator(ship).relative(lane.side(), 2))) > 0.1F,
          "Native pump not rotating " + lane.name());
    }
    LogUtils.getLogger()
        .info("EVASION DEMO all three finite tanks fed separate chambers: {}", current);
    start = new Vector3d(ship.logicalPose().position());
    logFlightPose(0, start);
    command("aeroscapes_test_ship evasion cruise");
    firstPuffAt = level.getGameTime() + SAMPLE_INTERVAL;
    command("aeroscapes_test_ship evasion trail");
    advance(Phase.MOVE);
  }

  private Vec3 deck() {
    var walk = ship.getPlot().getCenterBlock().offset(3, 1, -4);
    return ship.logicalPose().transformPosition(Vec3.atBottomCenterOf(walk));
  }

  private void testMovingDeck() {
    var target = deck();
    try (var shooter =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "DeckRanger", target.add(0, .5, 0), null)) {
      var player = shooter.player;
      player.setXRot(90);
      player.setOnGround(false);
      var aim = AimedBlink.aim(player, 1, 1);
      require(
          aim.valid() && aim.supported() && aim.point().distanceTo(target) < .1,
          "Blink must find the moving weather deck under the player: " + aim + " above " + target);
      require(AimedBlink.blink(player, 1, aim.point(), true), "Blink to the moving deck");
      shooter.acknowledgeTeleport();
      require(
          player.onGround() && player.position().distanceTo(target) < .1,
          "Land on the moving deck");
      var knife =
          BuiltInRegistries.ITEM
              .get(ResourceLocation.parse("evasion:throwing_knife"))
              .getDefaultInstance();
      player.setItemInHand(InteractionHand.MAIN_HAND, knife);
      knife.use(level, player, InteractionHand.MAIN_HAND);
      var knives = level.getEntitiesOfClass(ThrownKnife.class, player.getBoundingBox().inflate(3));
      require(knives.size() == 1 && knife.isEmpty(), "Throw one knife into the deck");
      deckKnife = knives.getFirst();
      for (int tick = 0; tick < 4 && !deckKnife.embedded(); tick++) deckKnife.tick();
      knifeStart = deckKnife.position();
      require(
          deckKnife.embedded() && knifeStart.distanceTo(target) < .35,
          "Knife must stick to the moving deck, found " + knifeStart + " near " + target);
    }
  }

  private void move() throws IllegalAccessException, CommandSyntaxException {
    if (elapsed == 240) testMovingDeck();
    if (elapsed == 400) {
      require(
          deckKnife.embedded()
              && !deckKnife.isRemoved()
              && deckKnife.position().distanceTo(knifeStart) > 8
              && deckKnife.position().distanceTo(deck()) < .65,
          "Knife must remain fixed on the moving weather deck");
      deckKnife.discard();
    }
    var present = clouds();
    long tick = level.getGameTime();
    for (var cloud : present) {
      Vec3 older = centers.putIfAbsent(cloud.id(), cloud.center());
      require(older == null || older.equals(cloud.center()), "Old cloud moved with ship");
      int lifetime = cloud.radius() == 2.5F ? BASIC_SMOKE_TICKS : ADVANCED_SMOKE_TICKS;
      if (cloud.end() != tick + lifetime) continue;
      var matched =
          LANES.stream()
              .filter(lane -> lane.radius() == cloud.radius())
              .filter(lane -> lane.outlet(ship).distanceTo(cloud.center()) < 1.0)
              .toList();
      require(matched.size() == 1, "Cloud does not match its moving exhaust: " + cloud);
      Vec3 inset = cloud.exhaust().scale(0.5);
      require(
          cloud.directed()
              && !cloud.covers(
                  cloud.center().subtract(inset.scale(2)), cloud.center().subtract(inset))
              && cloud.covers(cloud.center().add(inset), cloud.center().add(inset.scale(2))),
          "New smoke must conceal only in front of the outlet");
      puffs.add(new Puff(matched.getFirst(), cloud, tick));
    }
    if (elapsed % 30 == 0) logFlightPose(elapsed, start);
    if (elapsed >= 240) {
      var velocity = flightVelocity();
      settledSpeedSum += Math.hypot(velocity.x, velocity.z);
      settledSamples++;
      lowestSettledUpright = Math.min(lowestSettledUpright, upright());
    }
    if (elapsed < 410) return;
    var amount = snapshot();
    double gap = 0;
    for (var lane : LANES) {
      var emitted = puffs.stream().filter(puff -> puff.lane() == lane).toList();
      require(emitted.size() >= 45, "Missing exhaust samples in " + lane.name());
      long startDelay = emitted.getFirst().emittedAt() - firstPuffAt - lane.phase();
      require(
          startDelay >= 0 && startDelay <= 4,
          "Wrong first phase in " + lane.name() + " " + emitted);
      for (int i = 1; i < emitted.size(); i++) {
        var previous = emitted.get(i - 1);
        var current = emitted.get(i);
        require(
            current.emittedAt() - previous.emittedAt() == SAMPLE_INTERVAL,
            "Wrong production cadence in " + lane.name());
        require(
            current.cloud().trailId() > 0
                && current.cloud().trailId() == previous.cloud().trailId(),
            "A running generator disconnected its smoke trail: " + lane.name());
        double spacing = previous.cloud().center().distanceTo(current.cloud().center());
        require(
            spacing < lane.radius(), "Ship outran the smoke in " + lane.name() + ": " + spacing);
        gap = Math.max(gap, spacing);
      }
      require(
          original.get(lane).total() - amount.get(lane).total() == lane.cost() * emitted.size(),
          "Wrong consumption in " + lane.name() + ": " + amount.get(lane));
      require(Math.abs(speed(lane.generator(ship))) > 0.1F, "Generator has no native shaft power");
    }
    var position = ship.logicalPose().position();
    double distance = Math.hypot(position.x() - start.x, position.z() - start.z);
    require(distance >= 15, "Native flight did not travel the demonstration course: " + distance);
    require(
        position.y() >= start.y - 3, "The loaded tender lost altitude in cruise: " + position.y());

    double average = settledSpeedSum / settledSamples;
    require(average >= 3.5, "Native cruise missed its sustained speed: " + average);
    require(
        lowestSettledUpright >= Math.cos(Math.toRadians(5)),
        "Loaded hull tilted over five degrees in settled cruise: "
            + Math.toDegrees(Math.acos(lowestSettledUpright)));
    LogUtils.getLogger()
        .info(
            "EVASION DEMO native movement {} blocks at {} blocks/s settled, max same-exhaust"
                + " gap {} blocks, {} exact-cost world-space emissions",
            distance,
            average,
            gap,
            puffs.size());
    stoppedFuel = amount;
    stoppedAt = level.getGameTime();
    command("aeroscapes_test_ship evasion stop");
    headingAtTurn = heading();
    TestShipRegression.steer(session.player, wheel(), wheel().directionConvert(-45.0F));
    advance(Phase.TURN_PORT);
  }

  private void turn(boolean port) throws CommandSyntaxException {
    if (elapsed % 20 == 0) {
      LogUtils.getLogger()
          .info(
              "EVASION DEMO {} tick={} heading={}, wheel={}, engine(-/+)= {}/{}",
              phase,
              elapsed,
              heading(),
              wheel().getAngle(),
              steeringThrottle(-1),
              steeringThrottle(1));
    }
    if (elapsed < 120) return;
    double change = Mth.wrapDegrees(heading() - headingAtTurn);
    require(
        (port ? change : -change) >= 12,
        "Mouse input did not turn the hull in " + phase + ": " + change);
    require(
        Math.max(steeringThrottle(-1), steeringThrottle(1)) > 0
            && Math.min(steeringThrottle(-1), steeringThrottle(1)) == 0,
        "The wheel must drive exactly one lateral engine");
    if (port) {
      headingAtTurn = heading();
      TestShipRegression.steer(session.player, wheel(), wheel().directionConvert(45.0F));
      advance(Phase.TURN_STARBOARD);
      return;
    }
    wheel().stopHolding();
    command("aeroscapes_test_ship evasion cruise stop");
    advance(Phase.STOP);
  }

  private double heading() {
    var forward = new Vector3d(0, 0, 1).rotate(ship.logicalPose().orientation());
    return Math.toDegrees(Math.atan2(forward.x, forward.z));
  }

  private int steeringThrottle(int side) {
    var position = ship.getPlot().getCenterBlock().offset(side * 2, 1, -10);
    var engine = Objects.requireNonNull(level.getBlockEntity(position));
    return engine.saveCustomOnly(level.registryAccess()).getByte("Throttle");
  }

  private SteeringWheelBlockEntity wheel() {
    return TestAirshipBlueprint.entity(
        ship, TestAirshipBlueprint.WHEEL, SteeringWheelBlockEntity.class);
  }

  private void confirmStop() throws IllegalAccessException, CommandSyntaxException {
    long lingered = level.getGameTime() - stoppedAt;
    for (var lane : LANES) {
      var samples = puffs.stream().filter(puff -> puff.lane() == lane).toList();
      var earlier = samples.get(samples.size() - 2);
      var last = samples.getLast();
      long now = level.getGameTime();
      long end = last.emittedAt() + lane.lifetime();
      if (now == earlier.emittedAt() + lane.lifetime()) {
        var remaining = clouds();
        require(
            remaining.stream().noneMatch(cloud -> cloud.id() == earlier.cloud().id())
                && remaining.stream().anyMatch(cloud -> cloud.id() == last.cloud().id()),
            "Smoke from the same trail must expire per segment: " + lane.name());
      }
      if (now == end - 1 || now == end) {
        require(
            clouds().stream().anyMatch(cloud -> cloud.id() == last.cloud().id()) == (now < end),
            "The stopped exhaust expired at the wrong age: " + lane.name());
      }
    }
    if (lingered < ADVANCED_SMOKE_TICKS + SAMPLE_INTERVAL) return;
    require(
        steeringThrottle(-1) == 0 && steeringThrottle(1) == 0,
        "A released helm kept a lateral engine running");
    var current = snapshot();
    require(
        clouds().stream().noneMatch(cloud -> cloud.directed()),
        "Smoke did not clear after the clutch was cut");
    for (var lane : LANES) {
      var fuel = current.get(lane);
      require(
          fuel.total() == stoppedFuel.get(lane).total()
              && fuel.chamber() > 0
              && Math.abs(speed(lane.generator(ship))) < 0.1F,
          "Clutch off changed conserved fuel or shaft speed " + lane.name() + ": " + fuel);
    }
    LogUtils.getLogger().info("EVASION DEMO basic smoke lasted 30s, advanced smoke lasted 60s");
    command("aeroscapes_test_ship leave");
    session.acknowledgeTeleport();
    require(
        !session.player.isPassenger() && session.player.blockPosition().equals(HOME),
        "Leaving the Evasion ship did not restore the existing safe return point");
    command("aeroscapes_test_ship remove");
    require(ship.isRemoved(), "The Evasion root remained after standard removal");
    phase = Phase.DONE;
    LogUtils.getLogger().info("Evasion native test ship at island altitude passed");
  }

  private double upright() {
    return new Vector3d(0, 1, 0).rotate(ship.logicalPose().orientation()).y;
  }

  private void logFlightPose(int tick, Vector3d origin) {
    var position = ship.logicalPose().position();
    var velocity = flightVelocity();
    LogUtils.getLogger()
        .info(
            "EVASION DEMO pose tick={} upright={} quaternion={} position={} velocity={} travel={}"
                + " altitudeDelta={}",
            tick,
            upright(),
            ship.logicalPose().orientation(),
            position,
            velocity,
            Math.hypot(position.x() - origin.x, position.z() - origin.z),
            position.y() - origin.y);
  }

  private Vector3d flightVelocity() {
    return SubLevelContainer.getContainer(level)
        .physicsSystem()
        .getPipeline()
        .getLinearVelocity(ship, new Vector3d());
  }

  private void advance(Phase next) {
    phase = next;
    elapsed = 0;
  }

  private Map<Lane, Fuel> snapshot() {
    var result = new LinkedHashMap<Lane, Fuel>();
    for (var lane : LANES) {
      result.put(
          lane,
          new Fuel(
              amount(handler(lane.generator(ship), lane.side())),
              amount(handler(lane.tank(ship), lane.side().getOpposite()))));
    }
    return Map.copyOf(result);
  }

  private IFluidHandler handler(BlockPos position, Direction side) {
    return Objects.requireNonNull(
        level.getCapability(Capabilities.FluidHandler.BLOCK, position, side),
        "Missing fluid capability " + position + "/" + side);
  }

  private static int amount(IFluidHandler handler) {
    int total = 0;
    for (int i = 0; i < handler.getTanks(); i++) {
      var fluid = handler.getFluidInTank(i);
      if (FUEL.equals(BuiltInRegistries.FLUID.getKey(fluid.getFluid()))) total += fluid.getAmount();
    }
    return total;
  }

  private float speed(BlockPos position) {
    if (!(level.getBlockEntity(position) instanceof KineticBlockEntity entity)) {
      throw new IllegalStateException("Missing kinetic block entity at " + position);
    }
    return entity.getSpeed();
  }

  private List<SmokeArrows.Cloud> clouds() throws IllegalAccessException {
    Object data = cloudField.get(null);
    if (!(data instanceof Map<?, ?> map))
      throw new IllegalStateException("Unexpected smoke storage");
    if (!(map.get(level) instanceof List<?> entries)) return List.of();
    return entries.stream().map(SmokeArrows.Cloud.class::cast).toList();
  }

  private void command(String command) throws CommandSyntaxException {
    level
        .getServer()
        .getCommands()
        .getDispatcher()
        .execute(command, session.player.createCommandSourceStack().withPermission(2));
  }

  private void stopping(ServerStoppingEvent event) {
    if (session != null) session.close();
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
