package dev.aeroscapes.regression;

import com.cyberday1.neoorigins.event.PlayerLifecycleEvents;
import com.mojang.logging.LogUtils;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import dev.aeroscapes.races.RaceTraits;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork.Input;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.SharedStamina;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class LedgeRaceRegression {
  private static final Input RELEASE = new Input(false, false, 0, false, 0, 0);
  private static final Input PULL = new Input(true, false, 0, false, 0, 0);
  private static int sequence;

  private LedgeRaceRegression() {}

  public static void verify(ServerLevel level) {
    var lip = level.getSharedSpawnPos().atY(288);
    var saved = new LinkedHashMap<BlockPos, BlockState>();
    try {
      for (var pos : BlockPos.betweenClosed(lip.offset(-3, -3, -3), lip.offset(3, 4, 3))) {
        saved.put(pos.immutable(), level.getBlockState(pos));
        boolean wall = pos.getZ() >= lip.getZ() && pos.getY() <= lip.getY();
        level.setBlock(pos, (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
      }
      var failures = new IllegalStateException("Ledge race checks failed");
      for (var race : Race.values()) {
        try {
          verifyRace(level, lip, race);
        } catch (RuntimeException | AssertionError error) {
          failures.addSuppressed(new IllegalStateException("Ledge check for " + race, error));
        }
      }
      if (failures.getSuppressed().length > 0) throw failures;
    } finally {
      saved.forEach((pos, state) -> level.setBlock(pos, state, 2));
    }
  }

  private static void verifyRace(ServerLevel level, BlockPos lip, Race race) {
    try (var session =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), race.id() + "Grip", Vec3.atCenterOf(lip.north()), null)) {
      var player = session.player;
      ProgressionRegression.listPlayer(level, player, true);
      try {
        PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        require(
            RaceIdentity.choose(
                    player,
                    race,
                    0,
                    CharacterClass.WARRIOR,
                    "quick_block",
                    Profession.BLACKSMITH,
                    "material_repair")
                && RaceIdentity.race(player) == race,
            "Character creation failed");
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        double width = player.getBbWidth();
        double height = player.getBbHeight();
        var dimensions = player.getDimensions(Pose.STANDING);
        LogUtils.getLogger()
            .info(
                "Ledge {} body={}x{}, standing={}x{}",
                race,
                width,
                height,
                dimensions.width(),
                dimensions.height());
        require(
            Math.abs(width - .6 * RaceTraits.width(race)) < 1.e-5
                && Math.abs(height - 1.8 * RaceTraits.height(race)) < 1.e-5,
            "Unexpected player dimensions " + width + " x " + height);
        // One block blocks every standing body. Two blocks admit even the tallest.
        check(session, lip, 0, 1, false);
        check(session, lip, 0, 2, false);
        // Snow raises the floor in eighths. Each opening separates two adjacent heights.
        for (int layers : new int[] {6, 4, 2}) check(session, lip, layers, 2, false);
        check(session, lip, 0, 2, true);
        roofs(session, lip);
        LogUtils.getLogger().info("Ledge exits passed for {}", race);
      } finally {
        ProgressionRegression.listPlayer(level, player, false);
      }
    }
  }

  private static void check(
      TestShipPlayerSession session, BlockPos lip, int snow, int opening, boolean side) {
    var player = session.player;
    var level = player.serverLevel();
    var ceiling = lip.above(1 + opening);
    var post = lip.above().west();
    var floor = lip.above();
    try {
      if (snow != 0) {
        level.setBlock(
            floor, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, snow), 2);
      }
      level.setBlock(ceiling, Blocks.STONE.defaultBlockState(), 2);
      if (side) level.setBlock(post, Blocks.STONE.defaultBlockState(), 2);
      double top = lip.getY() + 1 + (snow == 0 ? 0 : (snow - 1) / 8.);
      double inset = side ? .3125 : .5;
      double x = lip.getX() + inset;
      double height = player.getBbHeight();
      double radius = player.getBbWidth() / 2.;
      String label = "opening=" + (ceiling.getY() - top) + ", side=" + side;
      boolean fits = height < ceiling.getY() - top && radius < inset;
      var landing = new Vec3(x, top, lip.getZ() + .5);
      var body = player.getBoundingBox().move(landing.subtract(player.position())).deflate(1.e-5);
      require(level.noCollision(player, body) == fits, "Invalid collision fixture " + label);
      var stamina = StaminaReserve.get(player);
      stamina.setStamina(800);
      stamina.setDepleted(false);
      player.moveTo(x, top - height + .06, lip.getZ() - radius - .09, 0, 0);
      player.setOnGround(false);
      player.setKnownMovement(new Vec3(0, -.14, 0));
      tick(session, PULL);
      require(Ledges.hanging(player), "Failed to catch " + label);
      var grip = player.position();
      require(
          Math.abs(grip.y + height - top) < .12 && Math.abs(grip.z + radius - lip.getZ()) < .045,
          "Grip does not fit body " + label + " at " + grip);
      for (int i = 0; i < 38 && Ledges.hanging(player); i++) {
        tick(session, PULL);
        require(
            level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
            "Body clipped during pull " + label + " at " + player.position());
        if (!fits) {
          require(
              Ledges.hanging(player) && player.position().distanceToSqr(grip) < 1.e-6,
              "Blocked pull moved the player " + label + " at " + player.position());
        }
      }
      tick(session, RELEASE);
      if (!fits) {
        require(
            Ledges.hanging(player) && player.position().distanceToSqr(grip) < 1.e-6,
            "Releasing a blocked pull caused a jump " + label);
        level.setBlock(ceiling, Blocks.AIR.defaultBlockState(), 2);
        if (side) level.setBlock(post, Blocks.AIR.defaultBlockState(), 2);
        for (int i = 0; i < 38 && Ledges.hanging(player); i++) tick(session, PULL);
      }
      var box = player.getBoundingBox().deflate(1.e-5);
      require(
          !Ledges.hanging(player)
              && Math.abs(player.getY() - top) < .05
              && box.minZ >= lip.getZ()
              && level.noCollision(player, box)
              && !level.noCollision(player, box.move(0, -.08, 0)),
          "Failed to stand on the open ledge " + label + " at " + player.position());
      for (int i = 0; i < 8; i++) tick(session, RELEASE);
    } finally {
      for (var pos : new BlockPos[] {ceiling, floor, post}) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
      }
    }
  }

  private static void roofs(TestShipPlayerSession session, BlockPos lip) {
    var level = session.player.serverLevel();
    try {
      for (var pos : new BlockPos[] {lip.west(), lip.east()})
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
      for (var stair : Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates()) {
        if (stair.getValue(StairBlock.WATERLOGGED)) continue;
        roof(session, lip, stair, false);
      }
      roof(session, lip, Blocks.STONE_SLAB.defaultBlockState(), false);
      roof(session, lip, Blocks.DIRT_PATH.defaultBlockState(), false);
      level.setBlock(lip.west().below(), Blocks.AIR.defaultBlockState(), 2);
      level.setBlock(lip.above(), Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 4), 2);
      roof(session, lip, Blocks.STONE.defaultBlockState(), true);
    } finally {
      level.setBlock(lip.above(), Blocks.AIR.defaultBlockState(), 2);
      level.setBlock(lip.west().below(), Blocks.STONE.defaultBlockState(), 2);
      for (var pos : new BlockPos[] {lip.west(), lip, lip.east(), lip.south(), lip.south().above()})
        level.setBlock(
            pos, (pos.getY() == lip.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
    }
  }

  private static void roof(
      TestShipPlayerSession session, BlockPos lip, BlockState state, boolean inset) {
    var player = session.player;
    var level = player.serverLevel();
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    level.setBlock(lip.south().above(), state, flags);
    level.setBlock(lip, state, flags);
    require(level.getBlockState(lip).equals(state), "Changed roof fixture " + state);
    var shapes = state.getCollisionShape(level, lip).toAabbs();
    AABB front =
        shapes.stream()
            .filter(box -> box.minZ == 0)
            .max(java.util.Comparator.comparingDouble(box -> box.maxY))
            .orElseThrow();
    double x = lip.getX() + front.getCenter().x;
    double top = lip.getY() + front.maxY;
    var reserve = StaminaReserve.get(player);
    reserve.setStamina(800);
    reserve.setDepleted(false);
    double reach = top - player.getBbHeight() * .96;
    double gap = player.getBbWidth() / 2 + .08;
    if (inset) player.moveTo(lip.getX() - gap, reach, lip.getZ() + .5, -90, 0);
    else player.moveTo(x, reach, lip.getZ() - gap, 0, 0);
    player.setOnGround(false);
    player.setKnownMovement(new Vec3(0, -.14, 0));
    tick(session, PULL);
    require(Ledges.hanging(player), "Missed the front lip of " + state);
    for (int i = 0; i < 38; i++) {
      tick(session, PULL);
      require(
          level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
          "Clipped " + state + " at " + player.position());
    }
    require(
        !Ledges.hanging(player)
            && player.onGround()
            && Math.abs(player.getY() - top) < .05
            && player.getZ() > lip.getZ()
            && player.getZ() < lip.getZ() + 1
            && player.getX() > lip.getX()
            && player.getX() < lip.getX() + 1
            && !level.noCollision(player, player.getBoundingBox().move(0, -.08, 0)),
        "Failed to land on " + state + " at " + player.position());
  }

  private static void tick(TestShipPlayerSession session, Input input) {
    var player = session.player;
    session.receivePlayPayload(input.stamped(++sequence), "2");
    Ledges.prepare(new ServerTickEvent.Pre(() -> true, player.serverLevel().getServer()));
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    Ledges.tick(player);
  }

  private static void require(boolean condition, String reason) {
    if (!condition) throw new IllegalStateException(reason);
  }
}
