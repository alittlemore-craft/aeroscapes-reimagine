package dev.aeroscapes.regression;

import com.cyberday1.neoorigins.event.PlayerLifecycleEvents;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import io.github.alittlemorecraft.endurance.compat.CarryHands;
import io.github.alittlemorecraft.endurance.hook.Hooks;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork.Input;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork.Motion;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork.State;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.SharedStamina;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.github.alittlemorecraft.endurance.movement.glider.GliderFlight;
import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

final class LedgeRegression {
  private static final Input RELEASE = new Input(false, false, 0, false, 0, 0);
  private static final Input CATCH = new Input(true, false, 0, false, 0, 0);

  private static int sequence;

  private LedgeRegression() {}

  static void verify(ServerLevel level) {
    var lip = new BlockPos(level.getSharedSpawnPos().getX(), 288, level.getSharedSpawnPos().getZ());
    Map<BlockPos, BlockState> saved = new LinkedHashMap<>();
    try {
      for (var pos : BlockPos.betweenClosed(lip.offset(-3, -3, -3), lip.offset(3, 4, 3))) {
        saved.put(pos.immutable(), level.getBlockState(pos));
        level.setBlock(
            pos,
            (pos.getZ() >= lip.getZ() && pos.getY() <= lip.getY() ? Blocks.STONE : Blocks.AIR)
                .defaultBlockState(),
            2);
      }
      ladders(level, lip.above(2));
      level.setBlock(lip.north().below(2), Blocks.STONE.defaultBlockState(), 2);
      batchedJump(level, lip, false);
      batchedJump(level, lip, true);
      lowStair(level, lip);
      level.setBlock(lip.north().below(2), Blocks.AIR.defaultBlockState(), 2);
      var start = Vec3.atLowerCornerOf(lip).add(.5, -.7, -.39);
      try (var climber =
              TestShipPlayerSession.create(level, UUID.randomUUID(), "Grip", start, null);
          var helper =
              TestShipPlayerSession.create(
                  level,
                  UUID.randomUUID(),
                  "Rescue",
                  Vec3.atLowerCornerOf(lip).add(.5, 1, .47),
                  null);
          var second =
              TestShipPlayerSession.create(
                  level,
                  UUID.randomUUID(),
                  "Second",
                  Vec3.atLowerCornerOf(lip).add(1.3, 1, .47),
                  null)) {
        exercise(climber, helper, second, lip);
        stairRescue(climber, helper, lip);
      }
      try (var session =
          TestShipPlayerSession.create(level, UUID.randomUUID(), "Traversal", start, null)) {
        gear(session, lip);
        corners(session, lip);
        interruptions(session, lip);
      }
      barriers(level, lip);
      raisedWall(level, lip);
    } finally {
      saved.forEach((pos, state) -> level.setBlock(pos, state, 2));
    }
  }

  private static void prepareMovement(TestShipPlayerSession session) {
    prepareMovement(session, Race.HUMAN);
  }

  private static void prepareMovement(TestShipPlayerSession session, Race race) {
    var player = session.player;
    PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
    require(
        RaceIdentity.choose(
            player,
            race,
            0,
            CharacterClass.WARRIOR,
            "quick_block",
            Profession.BLACKSMITH,
            "material_repair"),
        "The climber must finish character creation before moving");
    var stamina = StaminaReserve.get(player);
    stamina.setDepleted(false);
    stamina.setStamina(800);
    player.setOnGround(true);
    player.connection.resetPosition();
  }

  private static void ladders(ServerLevel level, BlockPos lip) {
    var center = Vec3.atBottomCenterOf(lip);
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "Rungs", center, null)) {
      prepareMovement(session);
      var player = session.player;
      for (var out : Direction.Plane.HORIZONTAL) {
        var backing = lip.relative(out.getOpposite());
        var ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, out);
        for (int dy = -1; dy <= 1; dy++) {
          level.setBlock(backing.above(dy), Blocks.STONE.defaultBlockState(), 2);
          level.setBlock(lip.above(dy), ladder, 2);
        }
        var normal = Vec3.atLowerCornerOf(out.getNormal());
        var along = Vec3.atLowerCornerOf(out.getClockWise().getNormal());
        var front = center.add(0, 1 - player.getBbHeight() * .96, 0);
        for (int sign : new int[] {-1, 1}) {
          reset(session, lip);
          player.setPos(front.add(normal.scale(.39 - .3125)).add(along.scale(sign * .52)));
          player.setYRot(out.getOpposite().toYRot() + sign * 30);
          tick(session, CATCH);
          require(!Ledges.hanging(player), "Caught continuous ladder at " + out + " edge " + sign);
        }
        var ledge = lip.relative(out.getClockWise());
        level.setBlock(ledge, Blocks.STONE.defaultBlockState(), 2);
        reset(session, lip);
        player.setPos(front.add(normal.scale(.89)).add(along));
        player.setYRot(out.getOpposite().toYRot());
        tick(session, CATCH);
        require(Ledges.hanging(player), "Ladder suppressed adjacent ledge " + out);
        reset(session, lip);
        level.setBlock(ledge, Blocks.AIR.defaultBlockState(), 2);
        for (int dy = -1; dy <= 1; dy++) {
          level.setBlock(lip.above(dy), Blocks.AIR.defaultBlockState(), 2);
          level.setBlock(backing.above(dy), Blocks.AIR.defaultBlockState(), 2);
        }
      }
    }
  }

  private static void batchedJump(ServerLevel level, BlockPos lip, boolean reach) {
    var base = Vec3.atLowerCornerOf(lip).add(.5, -1, -.45);
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "BatchedJump", base, null)) {
      var player = session.player;
      prepareMovement(session);
      session.receivePlayPayload(CATCH.stamped(++sequence), "2");
      // A burst of movement packets must not substitute for a deliberate reach.
      for (double height : new double[] {.42, .753, 1.001}) {
        if (reach && height == .753) {
          session.receivePlayPayload(RELEASE.stamped(++sequence), "2");
          session.receivePlayPayload(CATCH.stamped(++sequence), "2");
        }
        player.connection.handleMovePlayer(
            new ServerboundMovePlayerPacket.Pos(base.x, base.y + height, base.z, false));
        require(player.getY() > base.y, "Server rejected jump movement");
        if (!reach || height == .42) require(!Ledges.hanging(player), "Caught on takeoff");
        else require(Ledges.hanging(player), "Missed the fresh press between moves");
      }
      tick(session, RELEASE);
      if (!reach) {
        require(!Ledges.hanging(player), "An ordinary jump caught a wall");
        return;
      }
      require(Ledges.hanging(player), "Missed a reachable lip between server ticks");
      require(state(session).motion() == Motion.HANG, "The catch also launched the climber");
      for (int i = 1; i <= 10; i++) {
        tick(session, CATCH);
        var waiting = state(session);
        require(
            waiting.motion() == Motion.HANG && waiting.readiness() == 0 && waiting.progress() == 0,
            "Solo preparation started during the pause at " + i);
      }
      for (int i = 1; i <= 10; i++) {
        tick(session, CATCH);
        var preparing = state(session);
        require(
            preparing.motion() == Motion.HANG
                && preparing.readiness() == i / 10F
                && preparing.progress() == 0
                && !preparing.blocked(),
            "Solo readiness at " + i);
      }
      double before = StaminaReserve.get(player).stamina();
      float progress = 0;
      for (int i = 1; i <= 28; i++) {
        tick(session, CATCH);
        if (i == 28) break;
        var state = state(session);
        require(
            state.motion() == Motion.PULL
                && state.duration() == 28
                && state.readiness() == 0
                && state.progress() > progress,
            "Incorrect solo progress at " + i);
        if (i >= 18) require(state.progress() == (i - 8) / 20F, "Changed late pace at " + i);
        progress = state.progress();
      }
      require(
          !Ledges.hanging(player)
              && player.onGround()
              && Math.abs(before - StaminaReserve.get(player).stamina() - 91) < 1.e-5,
          "Solo lift duration or stamina cost changed");
    }
  }

  private static void lowStair(ServerLevel level, BlockPos lip) {
    var stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
    level.setBlock(lip, stair, 2);
    var base = Vec3.atLowerCornerOf(lip).add(.5, -1, -.45);
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "LowStair", base, null)) {
      prepareMovement(session);
      var player = session.player;
      player.connection.handleMovePlayer(
          new ServerboundMovePlayerPacket.Pos(base.x, base.y + .42, base.z, false));
      require(Math.abs(player.getY() - base.y - .42) < .001, "Rejected stair approach");
      tick(session, CATCH);
      require(Ledges.hanging(player) && player.getY() >= base.y, "Missed the 1.5 block tread");
      for (int i = 0; i < 48; i++) {
        tick(session, CATCH);
        require(
            level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
            "Clipped the approach floor or stair at " + i);
      }
      require(
          !Ledges.hanging(player)
              && player.onGround()
              && player.getZ() > lip.getZ()
              && Math.abs(player.getY() - lip.getY() - .5) < .05,
          "Failed to land on the lower tread " + player.position());
    } finally {
      level.setBlock(lip, Blocks.STONE.defaultBlockState(), 2);
    }
  }

  private static void stairRescue(
      TestShipPlayerSession climber, TestShipPlayerSession helper, BlockPos lip) {
    var level = climber.player.serverLevel();
    var stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
    try {
      for (int i = -1; i <= 1; i++) level.setBlock(lip.offset(i, 0, 0), stair, 2);
      reset(climber, lip);
      var player = climber.player;
      player.setPos(Vec3.atLowerCornerOf(lip).add(.5, .5 - player.getBbHeight() * .96, -.39));
      tick(climber, CATCH);
      require(Ledges.hanging(player), "Missed lower tread before rescue");
      aim(helper, climber);
      var request = new Input(false, true, 0, true, player.getId(), 0);
      helper.receivePlayPayload(request.stamped(++sequence), "2");
      int token = lift(climber, helper);
      for (int i = 1; i < 18; i++) {
        tick(climber, use(token));
        require(
            level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
            "Clipped the stair during rescue at " + i);
      }
      require(
          !Ledges.hanging(player)
              && player.onGround()
              && Math.abs(player.getY() - lip.getY() - .5) < .05
              && player.getZ() > lip.getZ()
              && !player.getBoundingBox().intersects(helper.player.getBoundingBox()),
          "Could not land beside the helper on the lower tread " + player.position());
    } finally {
      for (int i = -1; i <= 1; i++)
        level.setBlock(lip.offset(i, 0, 0), Blocks.STONE.defaultBlockState(), 2);
    }
  }

  private enum Exit {
    OPEN,
    NO_LANDING,
    LOW_CEILING,
    OBSTRUCTED
  }

  private static void barriers(ServerLevel level, BlockPos lip) {
    for (var pos : BlockPos.betweenClosed(lip.offset(-3, -3, -3), lip.offset(3, 4, 3)))
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    level.setBlock(lip, Blocks.OAK_FENCE.defaultBlockState(), 2);
    for (int height : new int[] {1, 2}) {
      if (height == 2) level.setBlock(lip.above(), Blocks.OAK_FENCE.defaultBlockState(), 2);
      for (var exit : Exit.values()) crossFence(level, lip, height, exit, true);
    }
    level.setBlock(lip.above(), Blocks.AIR.defaultBlockState(), 2);
    crossFence(level, lip, 1, Exit.OPEN, false);
  }

  private static void raisedWall(ServerLevel level, BlockPos lip) {
    for (int x = -2; x <= 2; x++) {
      level.setBlock(lip.offset(x, -1, 0), Blocks.OAK_LOG.defaultBlockState(), 2);
      level.setBlock(lip.offset(x, -1, 1), Blocks.FARMLAND.defaultBlockState(), 2);
      level.setBlock(lip.offset(x, 0, 0), Blocks.STONE_BRICK_WALL.defaultBlockState(), 3);
    }
    for (var race : Race.values()) {
      for (boolean below : new boolean[] {false, true}) {
        var origin = Vec3.atLowerCornerOf(lip);
        try (var session =
            TestShipPlayerSession.create(
                level, UUID.randomUUID(), "GardenWall", origin.add(.5, -1, -.5), null)) {
          var player = session.player;
          prepareMovement(session, race);
          double radius = player.getBbWidth() / 2;
          var label = race + " from " + (below ? "the log face" : "the narrow rim");
          if (below) {
            player.setOnGround(false);
            player.setPos(origin.add(.5, -player.getBbHeight() * .96, -radius - .01));
            player.setKnownMovement(new Vec3(0, -.15, 0));
            player.connection.resetPosition();
          } else {
            double face = level.getBlockState(lip).getCollisionShape(level, lip).bounds().minZ;
            var start = origin.add(.5, 0, face - radius - .002);
            player.setPos(start);
            player.connection.resetPosition();
            require(!level.noCollision(player, player.getBoundingBox().move(0, -.08, 0)), label);
            for (double rise : new double[] {.42, .753, 1.001}) {
              player.connection.handleMovePlayer(
                  new ServerboundMovePlayerPacket.Pos(start.x, start.y + rise, start.z, false));
              require(Math.abs(player.getY() - start.y - rise) < .001, "Rejected jump " + label);
            }
          }
          tick(session, CATCH);
          require(Ledges.hanging(player), "No grip " + label);
          if (below)
            require(Math.abs(state(session).hand().y - origin.y) < .001, "Skipped log " + label);
          double peak = player.getY();
          for (int i = 0; i < 45 && Ledges.hanging(player); i++) {
            tick(session, CATCH);
            peak = Math.max(peak, player.getY());
            require(
                level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
                "Clipped " + label);
          }
          require(
              !Ledges.hanging(player)
                  && peak >= origin.y + 1.5
                  && player.onGround()
                  && player.getZ() > origin.z + 1
                  && Math.abs(player.getY() - origin.y + .0625) < .001,
              "Missed farmland " + label + " at " + player.position());
        }
      }
    }
  }

  private static void crossFence(
      ServerLevel level, BlockPos lip, int height, Exit exit, boolean floor) {
    var support = floor ? Blocks.STONE : Blocks.AIR;
    level.setBlock(lip.north().below(), support.defaultBlockState(), 2);
    level.setBlock(lip.below(), support.defaultBlockState(), 2);
    var landing = lip.south().below();
    var ceiling = lip.above(height + 2);
    var obstruction = lip.south().above(height);
    level.setBlock(landing, Blocks.STONE.defaultBlockState(), 2);
    switch (exit) {
      case NO_LANDING -> level.setBlock(landing, Blocks.AIR.defaultBlockState(), 2);
      case LOW_CEILING -> level.setBlock(ceiling, Blocks.STONE.defaultBlockState(), 2);
      case OBSTRUCTED -> level.setBlock(obstruction, Blocks.STONE.defaultBlockState(), 2);
      case OPEN -> {}
    }
    String label = "fence height=" + height + " exit=" + exit + " approach floor=" + floor;
    var base = Vec3.atLowerCornerOf(lip).add(.5, 0, -.15);
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "Fence", base, null)) {
      var player = session.player;
      prepareMovement(session);
      if (floor) {
        require(!level.noCollision(player, player.getBoundingBox().move(0, -.08, 0)), label);
        for (double rise : new double[] {.42, .753, 1.001}) {
          player.connection.handleMovePlayer(
              new ServerboundMovePlayerPacket.Pos(base.x, base.y + rise, base.z, false));
          require(Math.abs(player.getY() - base.y - rise) < .001, "Rejected approach " + label);
          require(!Ledges.hanging(player), "Caught before reaching " + label);
        }
      } else {
        player.setOnGround(false);
        player.setKnownMovement(new Vec3(0, -.15, 0));
      }
      tick(session, CATCH);
      boolean vault = floor && height == 1;
      if (vault && exit != Exit.OPEN) {
        require(!Ledges.hanging(player) && player.getZ() < lip.getZ(), "Unsafe vault " + label);
        return;
      }
      require(Ledges.hanging(player), "Missed " + label);
      if (!vault) {
        var grip = player.position();
        require(state(session).motion() == Motion.HANG, "Skipped handhold " + label);
        if (exit != Exit.OPEN) {
          for (int i = 0; i < 8; i++) tick(session, CATCH);
          tick(session, RELEASE);
          require(
              Ledges.hanging(player) && grip.distanceToSqr(player.position()) < 1.e-6,
              "Lost the grip at a blocked exit " + label);
          return;
        }
        for (int i = 0; i < 5; i++) tick(session, CATCH);
      }
      float progress = -1;
      double peak = player.getY();
      for (int i = 0; i < 33 && Ledges.hanging(player); i++) {
        var state = state(session);
        require(
            state.motion() == (vault ? Motion.VAULT : Motion.BARRIER)
                && state.progress() >= 0
                && state.progress() > progress
                && Ledges.cost(player) > 0,
            "Incorrect movement, progress or cost " + label);
        progress = state.progress();
        peak = Math.max(peak, player.getY());
        var previous = player.position();
        tick(session, RELEASE);
        require(
            level.noCollision(player, player.getBoundingBox().deflate(1.e-5))
                && previous.distanceTo(player.position()) <= .31,
            "Clipped or skipped part of the crossing " + label);
      }
      require(
          !Ledges.hanging(player)
              && peak >= base.y + height + .5
              && Math.abs(player.getY() - base.y) < .01
              && player.getZ() > lip.getZ() + 1
              && !level.noCollision(player, player.getBoundingBox().move(0, -.08, 0)),
          "Did not land beyond " + label + " at " + player.position());
    } finally {
      level.setBlock(ceiling, Blocks.AIR.defaultBlockState(), 2);
      level.setBlock(obstruction, Blocks.AIR.defaultBlockState(), 2);
    }
  }

  private static void exercise(
      TestShipPlayerSession climber,
      TestShipPlayerSession helper,
      TestShipPlayerSession second,
      BlockPos lip) {
    var player = climber.player;
    var stamina = StaminaReserve.get(player);
    stamina.setDepleted(false);
    stamina.setStamina(800);
    player.setOnGround(false);
    player.setKnownMovement(new Vec3(0, -1.2, 0));
    player.setYRot(0);
    var main = new ItemStack(Items.IRON_SWORD);
    var off = new ItemStack(Items.SHIELD);
    main.setDamageValue(13);
    off.setDamageValue(27);
    for (int slot = 0; slot < 36; slot++)
      player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
    player.setItemInHand(InteractionHand.MAIN_HAND, main);
    player.setItemInHand(InteractionHand.OFF_HAND, off);
    var savedMain = main.copy();
    var savedOff = off.copy();
    tick(climber, CATCH);
    require(!Ledges.hanging(player), "Caught a fast fall");
    player.setKnownMovement(new Vec3(0, -.14, 0));
    tick(climber, CATCH);
    require(Ledges.hanging(player), "Missed a controlled approach");
    Vec3 at = player.position();
    double before = stamina.stamina();
    tick(climber, RELEASE);
    double idle = before - stamina.stamina();
    require(idle > 0 && Ledges.hanging(player), "Lost grip or recovered stamina while hanging");
    before = stamina.stamina();
    tick(climber, new Input(false, false, 1, false, 0, 0));
    require(
        player.getX() > at.x && before - stamina.stamina() > idle,
        "Traversal failed to move or cost extra");
    var lateral = state(climber);
    require(
        lateral.travel() > 0
            && Math.abs(lateral.travel() - (player.getX() - at.x)) < 1.e-6
            && lateral.out().z < -.99
            && Math.abs(lateral.hand().z - lip.getZ()) < 1.e-6,
        "The handhold did not follow the wall");
    var ceiling = lip.above(2);
    player.serverLevel().setBlock(ceiling, Blocks.STONE.defaultBlockState(), 2);
    for (int i = 0; i < 19; i++) tick(climber, CATCH);
    require(state(climber).blocked(), "Blocked grip reported completion");
    tick(climber, RELEASE);
    var cancelled = state(climber);
    require(
        !cancelled.blocked()
            && cancelled.readiness() == 0
            && Ledges.hanging(player)
            && Math.abs(player.getY() - at.y) < .01,
        "Blocked hold jumped or crossed the ceiling");
    player.serverLevel().setBlock(ceiling, Blocks.AIR.defaultBlockState(), 2);
    aim(helper, climber);
    aim(second, climber);
    var request = new Input(false, true, 0, true, player.getId(), 0);
    helper.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
    helper.receivePlayPayload(request.stamped(++sequence), "2");
    tick(climber, use(0));
    require(state(climber).offer() == 0, "Helper with occupied hands made an offer");
    helper.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    carryOn(helper, climber);
    helper.receivePlayPayload(request.stamped(++sequence), "2");
    tick(climber, use(0));
    int token = state(climber).offer();
    require(token != 0 && Ledges.cost(player) > 0, "An offer took the load or failed to arrive");
    second.receivePlayPayload(request.stamped(++sequence), "2");
    tick(climber, use(0));
    tick(climber, use(token));
    var offer = state(climber);
    require(
        token == offer.offer() && !offer.assisted(), "A stale press or competing helper took over");
    second.receivePlayPayload(RELEASE.stamped(++sequence), "2");
    tick(climber, RELEASE);
    climber.receivePlayPayload(use(token).stamped(sequence - 1), "2");
    Ledges.prepare(new ServerTickEvent.Pre(() -> true, player.serverLevel().getServer()));
    require(Ledges.cost(player) > 0, "An old packet accepted an offer");
    tick(climber, use(token));
    var assisted = state(climber);
    require(
        assisted.assisted()
            && assisted.motion() == Motion.ASSIST
            && assisted.readiness() == .2F
            && assisted.progress() == 0
            && assisted.helper() == helper.player.getId()
            && Ledges.cost(player) == 0
            && Ledges.cost(helper.player) > 0,
        "Transfer charged the wrong player");
    tick(climber, RELEASE);
    require(
        !state(climber).assisted() && Ledges.cost(player) > 0,
        "Climber release left the helper paying");
    tick(climber, RELEASE);
    token = state(climber).offer();
    tick(climber, use(token));
    require(state(climber).assisted(), "A fresh offer did not restart the lift");
    helper.receivePlayPayload(RELEASE.stamped(++sequence), "2");
    tick(climber, use(token));
    require(
        !state(climber).assisted() && player.getY() == at.y,
        "Helper release lost the independent grip");
    helper.receivePlayPayload(request.stamped(++sequence), "2");
    tick(climber, RELEASE);
    token = state(climber).offer();
    tick(climber, use(token));
    helper.player.setOnGround(false);
    tick(climber, use(token));
    require(!state(climber).assisted() && player.getY() == at.y, "Lift continued without footing");
    helper.player.setOnGround(true);
    groupedInput(climber, helper, request);
    support(climber, helper, lip);
    competition(climber, helper, second, request);
    stamina.setStamina(0);
    stamina.setDepleted(true);
    for (int i = 0; i < 99; i++) {
      tick(climber, new Input(i % 2 == 0, false, 1, false, 0, 0));
      require(
          Ledges.hanging(player) && player.getY() == at.y && player.getX() < at.x + .15,
          "Slipping player moved alone");
    }
    var slipping = state(climber);
    require(slipping.slipping() && slipping.offer() != 0, "Last chance to accept was lost");
    token = slipping.offer();
    double initial = StaminaReserve.get(helper.player).stamina();
    for (int i = 1; i <= 18; i++) {
      tick(climber, use(token));
      SharedStamina.playerTick(new PlayerTickEvent.Post(helper.player));
      if (i == 18) break;
      var lift = state(climber);
      require(
          lift.assisted()
              && !lift.slipping()
              && lift.helper() == helper.player.getId()
              && lift.readiness() == (i <= 5 ? i / 5F : 0)
              && lift.progress() == Math.max(0, i - 5) / 13F
              && Ledges.cost(player) == 0
              && Ledges.cost(helper.player) > 0,
          "Last-tick rescue lost support, progress or payer at " + i);
    }
    require(
        !Ledges.hanging(player) && player.getY() >= lip.getY() + 1 && player.getZ() > lip.getZ(),
        "Last-tick rescue failed");
    require(
        stamina.stamina() == 0
            && Math.abs(initial - StaminaReserve.get(helper.player).stamina() - 91) < 1.e-5,
        "Helper did not pay for rescue");
    require(
        ItemStack.matches(savedMain, player.getMainHandItem())
            && ItemStack.matches(savedOff, player.getOffhandItem()),
        "Held stacks changed with a full inventory");
  }

  private static void groupedInput(
      TestShipPlayerSession climber, TestShipPlayerSession helper, Input request) {
    var grip = climber.player.position();
    for (boolean releaseHelper : new boolean[] {true, false}) {
      int token = lift(climber, helper);
      if (releaseHelper) {
        helper.receivePlayPayload(RELEASE.stamped(++sequence), "2");
        helper.receivePlayPayload(request.stamped(++sequence), "2");
      } else {
        climber.receivePlayPayload(RELEASE.stamped(++sequence), "2");
      }
      tick(climber, use(token));
      var cancelled = state(climber);
      require(
          !cancelled.assisted()
              && cancelled.offer() != token
              && climber.player.position().distanceToSqr(grip) < 1.e-6
              && Ledges.cost(helper.player) == 0
              && Ledges.cost(climber.player) > 0,
          "Lost a same-tick release by " + (releaseHelper ? "helper" : "climber"));
    }
    tick(climber, use(0));
    var offer = state(climber);
    require(!offer.assisted() && offer.offer() != 0, "Expected an offer while Use was down");
    climber.receivePlayPayload(RELEASE.stamped(++sequence), "2");
    tick(climber, use(offer.offer()));
    require(state(climber).assisted(), "A fresh press after a preheld offer was ignored");
    tick(climber, RELEASE);
    tick(climber, RELEASE);
    int token = state(climber).offer();
    require(token != 0, "No offer before grouped consent");
    climber.receivePlayPayload(use(token).stamped(++sequence), "2");
    climber.receivePlayPayload(RELEASE.stamped(++sequence), "2");
    tick(climber, use(token));
    var cancelled = state(climber);
    require(
        !cancelled.assisted() && cancelled.offer() != token && Ledges.cost(helper.player) == 0,
        "Released consent survived until the first lift tick");
  }

  private static int lift(TestShipPlayerSession climber, TestShipPlayerSession helper) {
    tick(climber, RELEASE);
    int token = state(climber).offer();
    require(token != 0, "No offer before interrupting the lift");
    tick(climber, use(token));
    require(
        state(climber).assisted()
            && Ledges.cost(helper.player) > 0
            && Ledges.cost(climber.player) == 0,
        "Expected a working lift before interruption");
    return token;
  }

  private static void support(
      TestShipPlayerSession climber, TestShipPlayerSession helper, BlockPos lip) {
    var player = helper.player;
    var level = player.serverLevel();
    var original = player.position();
    var grip = climber.player.position();
    var floor = lip.west();
    player.setPos(Vec3.atLowerCornerOf(floor).add(.5, 1, .5));
    for (String reason :
        new String[] {"missing floor", "exhaustion", "out of reach", "blocked landing"}) {
      aim(helper, climber);
      int token = lift(climber, helper);
      switch (reason) {
        case "missing floor" -> {
          level.setBlock(floor, Blocks.AIR.defaultBlockState(), 2);
          require(
              player.onGround()
                  && level.noCollision(player, player.getBoundingBox().move(0, -.08, 0)),
              "Lost the stale ground flag control");
        }
        case "exhaustion" -> {
          var reserve = StaminaReserve.get(player);
          reserve.setStamina(0);
          reserve.setDepleted(true);
        }
        case "out of reach" -> player.setPos(Vec3.atLowerCornerOf(lip).add(3.5, 1, 2.5));
        case "blocked landing" -> level.setBlock(lip.above(2), Blocks.STONE.defaultBlockState(), 2);
      }
      tick(climber, use(token));
      var state = state(climber);
      require(
          !state.assisted()
              && state.offer() == 0
              && Ledges.hanging(climber.player)
              && climber.player.position().distanceToSqr(grip) < 1.e-6
              && Ledges.cost(player) == 0
              && Ledges.cost(climber.player) > 0,
          "Lift survived " + reason + " or failed to return to the original grip");
      level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
      level.setBlock(lip.above(2), Blocks.AIR.defaultBlockState(), 2);
      player.setPos(Vec3.atLowerCornerOf(floor).add(.5, 1, .5));
    }
    player.setPos(original);
    aim(helper, climber);
  }

  private static void competition(
      TestShipPlayerSession climber,
      TestShipPlayerSession helper,
      TestShipPlayerSession second,
      Input request) {
    helper.receivePlayPayload(RELEASE.stamped(++sequence), "2");
    second.receivePlayPayload(request.stamped(++sequence), "2");
    tick(climber, RELEASE);
    int token = state(climber).offer();
    require(token != 0, "Second helper could not offer a hand");
    helper.receivePlayPayload(request.stamped(++sequence), "2");
    double before = StaminaReserve.get(helper.player).stamina();
    double paying = StaminaReserve.get(second.player).stamina();
    for (int i = 0; i < 3; i++) {
      tick(climber, use(token));
      var state = state(climber);
      require(
          state.offer() == token
              && state.assisted()
              && Ledges.cost(second.player) > 0
              && Ledges.cost(helper.player) == 0
              && Ledges.cost(climber.player) == 0,
          "Competing helper stole the lift or paid twice");
      SharedStamina.playerTick(new PlayerTickEvent.Post(helper.player));
      SharedStamina.playerTick(new PlayerTickEvent.Post(second.player));
    }
    require(
        StaminaReserve.get(helper.player).stamina() >= before
            && StaminaReserve.get(second.player).stamina() < paying,
        "Only the active helper should spend stamina");
    Ledges.logout(new PlayerEvent.PlayerLoggedOutEvent(second.player));
    second.close();
    tick(climber, use(token));
    require(
        !state(climber).assisted()
            && Ledges.hanging(climber.player)
            && Ledges.cost(helper.player) == 0
            && Ledges.cost(climber.player) > 0,
        "Disconnect transferred consent or left the helper paying");
    tick(climber, use(token));
    var next = state(climber);
    require(
        next.offer() != 0 && next.offer() != token && !next.assisted(),
        "Disconnect reused the old offer");
    tick(climber, use(next.offer()));
    require(!state(climber).assisted(), "Held Use accepted the replacement helper");
    tick(climber, RELEASE);
    tick(climber, use(token));
    require(
        !state(climber).assisted(), "A fresh press accepted a disconnected helper's stale token");
    require(
        lift(climber, helper) == next.offer(), "Fresh consent did not transfer to the new helper");
    tick(climber, RELEASE);
    require(
        !state(climber).assisted() && Ledges.cost(helper.player) == 0,
        "Replacement helper kept paying");
  }

  private static void carryOn(TestShipPlayerSession helper, TestShipPlayerSession climber) {
    var player = helper.player;
    var target = climber.player;
    require(
        player.isShiftKeyDown() && !CarryHands.occupied(player),
        "Missing empty-handed crouch control");
    try {
      var manager = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
      var data = manager.getMethod("getCarryData", Player.class).invoke(null, player);
      var type = data.getClass();
      var write = manager.getMethod("setCarryData", Player.class, type);
      var original = type.getMethod("clone").invoke(data);
      try {
        type.getMethod("setKeyPressed", boolean.class).invoke(data, true);
        write.invoke(null, player, data);
        player.tickCount++; // Carry On rejects a pickup on the tick it received its state.
        var general =
            NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, target));
        var specific =
            NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.EntityInteractSpecific(
                    player, InteractionHand.MAIN_HAND, target, Vec3.ZERO));
        require(
            general.isCanceled()
                && specific.isCanceled()
                && !CarryHands.occupied(player)
                && !target.isPassenger(),
            "Crouch-use picked up the climber");
        type.getMethod("setCarryingPlayer").invoke(data);
        write.invoke(null, player, data);
        require(CarryHands.occupied(player), "Carry On cargo missing from fixture");
        tick(climber, use(0));
        require(state(climber).offer() == 0, "Carry On cargo left hands free for an offer");
      } finally {
        write.invoke(null, player, original);
      }
      require(!CarryHands.occupied(player), "Helper failed to put down cargo");
    } catch (ReflectiveOperationException failure) {
      throw new IllegalStateException("Cannot exercise the pinned Carry On payload", failure);
    }
  }

  private static void reset(TestShipPlayerSession session, BlockPos lip) {
    var player = session.player;
    if (Ledges.hanging(player)) {
      tick(session, RELEASE);
      tick(session, new Input(false, true, 0, false, 0, 0));
    }
    require(!Ledges.hanging(player), "Previous hold survived Sneak");
    player.setOnGround(true);
    for (int i = 0; i < 7; i++) tick(session, RELEASE);
    player.setOnGround(false);
    player.setPos(Vec3.atLowerCornerOf(lip).add(.5, -.7, -.39));
    player.setKnownMovement(new Vec3(0, -.12, 0));
    player.setDeltaMovement(0, -.12, 0);
    player.setYRot(0);
    player.setXRot(0);
    var reserve = StaminaReserve.get(player);
    reserve.setDepleted(false);
    reserve.setStamina(900);
  }

  private static ItemStack item(String name) {
    return new ItemStack(
        BuiltInRegistries.ITEM
            .getOptional(ResourceLocation.fromNamespaceAndPath("endurance", name))
            .orElseThrow());
  }

  private static void gear(TestShipPlayerSession session, BlockPos lip) {
    var player = session.player;
    var level = player.serverLevel();
    var glider = item("basic_glider");
    player.setItemInHand(InteractionHand.MAIN_HAND, glider);
    reset(session, lip);
    player.fallDistance = 4;
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    require(GliderFlight.isOpen(player), "No automatic deployment before the edge");
    tick(session, CATCH);
    require(!Ledges.hanging(player) && GliderFlight.isOpen(player), "Hand catch folded the glider");
    glider.getItem().use(level, player, InteractionHand.MAIN_HAND);
    player.setYRot(180);
    tick(session, CATCH);
    require(
        !Ledges.hanging(player) && !GliderFlight.isOpen(player),
        "A missed grab reopened the glider");
    glider.getItem().use(level, player, InteractionHand.MAIN_HAND);
    require(GliderFlight.isOpen(player), "Manual reopen after a miss failed");
    glider.getItem().use(level, player, InteractionHand.MAIN_HAND);
    player.setYRot(0);
    tick(session, CATCH);
    require(
        Ledges.hanging(player) && !GliderFlight.isOpen(player), "Could not catch after folding");
    tick(session, RELEASE);
    tick(session, CATCH);
    player.setYRot(180);
    tick(session, RELEASE);
    require(
        !Ledges.hanging(player)
            && player.getDeltaMovement().z < -.2
            && player.getDeltaMovement().y > .2,
        "Fresh tap did not leap along the view");

    var hook = item("iron_grappling_hook");
    player.setItemInHand(InteractionHand.MAIN_HAND, hook);
    cast(session, lip);
    hookControl(session, 4);
    require(
        !Hooks.anchored(player) && !Ledges.hanging(player) && player.getDeltaMovement().y > .25,
        "Jump failed to release the taut chain");
    cast(session, lip);
    var shift = new Input(false, true, 0, false, 0, 0);
    tick(session, shift);
    level.setBlock(lip.above(2), Blocks.STONE.defaultBlockState(), 2);
    hookControl(session, 1);
    require(Hooks.anchored(player) && !Ledges.hanging(player), "Blocked landing lost the anchor");
    level.setBlock(lip.above(2), Blocks.AIR.defaultBlockState(), 2);
    hookControl(session, 1);
    require(
        !Hooks.anchored(player) && Ledges.hanging(player),
        "Continued winding did not transfer to the clear ledge");
    tick(session, shift);
    require(Ledges.hanging(player), "Held reel binding dropped the new grip");
    require(state(session).motion() == Motion.HOOK, "Lost the hook finish after transfer");
    for (int i = 1; i < 13; i++) tick(session, shift);
    require(
        !Ledges.hanging(player) && player.getY() >= lip.getY() + 1 && player.getZ() > lip.getZ(),
        "Hook transfer failed to finish the climb");
    try {
      level.setBlock(
          lip,
          Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH),
          2);
      cast(session, lip, .15);
      tick(session, shift);
      hookControl(session, 1);
      require(!Hooks.anchored(player) && Ledges.hanging(player), "No hook transfer to lower tread");
      for (int i = 0; i < 13; i++) {
        tick(session, shift);
        require(
            level.noCollision(player, player.getBoundingBox().deflate(1.e-5)),
            "Clipped stair after reeling");
      }
      require(
          !Ledges.hanging(player)
              && player.onGround()
              && player.getZ() > lip.getZ()
              && Math.abs(player.getY() - lip.getY() - .5) < .05,
          "Could not reel onto lower tread " + player.position());
    } finally {
      level.setBlock(lip, Blocks.STONE.defaultBlockState(), 2);
    }
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
  }

  private static void cast(TestShipPlayerSession session, BlockPos lip) {
    cast(session, lip, .65);
  }

  private static void cast(TestShipPlayerSession session, BlockPos lip, double eyeHeight) {
    reset(session, lip);
    var player = session.player;
    player.setPos(Vec3.atLowerCornerOf(lip).add(.5, eyeHeight - player.getEyeHeight(), -.62));
    player.setXRot(-26);
    player.getMainHandItem().getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
    for (int i = 0; i < 4 && !Hooks.anchored(player); i++) Hooks.tick(player);
    require(
        Hooks.anchored(player) && Hooks.loadBearing(player),
        "Could not catch a taut chain on the lip");
  }

  private static void hookControl(TestShipPlayerSession session, int flags) {
    var id = ResourceLocation.fromNamespaceAndPath("endurance", "hook_controls");
    var codec = NetworkRegistry.getCodec(id, ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND);
    require(codec != null, "Missing Endurance hook input codec");
    var buf =
        new RegistryFriendlyByteBuf(
            Unpooled.buffer(), session.player.registryAccess(), ConnectionType.NEOFORGE);
    try {
      buf.writeByte(flags);
      buf.writeVarInt(++sequence);
      session.receivePlayPayload(codec.decode(buf), "6");
      Hooks.tick(session.player);
    } finally {
      buf.release();
    }
  }

  private static void corners(TestShipPlayerSession session, BlockPos lip) {
    var level = session.player.serverLevel();
    var player = session.player;
    var left = new Input(false, false, 1, false, 0, 0);
    for (int z = -3; z < 0; z++)
      for (int y = -2; y <= 0; y++)
        level.setBlock(lip.offset(1, y, z), Blocks.STONE.defaultBlockState(), 2);
    reset(session, lip);
    tick(session, CATCH);
    for (int i = 0; i < 11; i++) tick(session, left);
    var pos = player.position().subtract(Vec3.atLowerCornerOf(lip));
    require(
        Ledges.hanging(player) && pos.x > .5 && pos.x < .75 && pos.z < -.95,
        "Could not traverse the inside corner " + pos);
    level.setBlock(lip.offset(0, -1, -3), Blocks.STONE.defaultBlockState(), 2);
    for (int i = 0; i < 9; i++) tick(session, left);
    Vec3 stopped = player.position();
    double travel = state(session).travel();
    require(
        stopped.z > lip.getZ() - 1.71 && stopped.z < lip.getZ() - 1.5,
        "Did not reach the body obstruction");
    for (int i = 0; i < 5; i++) tick(session, left);
    require(
        Ledges.hanging(player)
            && player.position().distanceToSqr(stopped) < 1.e-6
            && state(session).travel() == travel,
        "Traversed through a blocked body path");
    level.setBlock(lip.offset(0, -1, -3), Blocks.AIR.defaultBlockState(), 2);
    reset(session, lip);
    for (int z = -3; z <= 3; z++)
      for (int x = 1; x <= 3; x++)
        for (int y = -3; y <= 0; y++)
          level.setBlock(lip.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
    tick(session, CATCH);
    for (int i = 0; i < 16; i++) tick(session, left);
    pos = player.position().subtract(Vec3.atLowerCornerOf(lip));
    require(
        Ledges.hanging(player) && pos.x > 1.25 && pos.z > .15,
        "Could not traverse the outside corner " + pos);
    reset(session, lip);
    for (int z = 0; z <= 3; z++)
      for (int x = 1; x <= 3; x++)
        for (int y = -3; y <= 0; y++)
          level.setBlock(lip.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
  }

  private static void interruptions(TestShipPlayerSession session, BlockPos lip) {
    var player = session.player;
    tick(session, CATCH);
    require(Ledges.hanging(player), "No hold before dimension change");
    Ledges.dimension(
        new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
    require(!Ledges.hanging(player), "Dimension change kept the old hold");
    tick(session, CATCH);
    require(Ledges.hanging(player), "No hold before logout");
    Ledges.logout(new PlayerEvent.PlayerLoggedOutEvent(player));
    require(!Ledges.hanging(player), "Logout left a stale hold");
    tick(session, CATCH);
    require(Ledges.hanging(player), "No hold before death");
    Ledges.death(new LivingDeathEvent(player, player.damageSources().fall()));
    require(!Ledges.hanging(player), "Death left a stale hold");
    tick(session, CATCH);
    require(Ledges.hanging(player), "No hold before support removal");
    player.serverLevel().setBlock(lip, Blocks.AIR.defaultBlockState(), 2);
    tick(session, RELEASE);
    require(!Ledges.hanging(player), "Removing the supporting block left a stale hold");
    player.serverLevel().setBlock(lip, Blocks.STONE.defaultBlockState(), 2);
    reset(session, lip);
    tick(session, CATCH);
    require(Ledges.hanging(player), "No hold before exhaustion");
    var stamina = StaminaReserve.get(player);
    stamina.setStamina(0);
    stamina.setDepleted(true);
    for (int i = 0; i < 99; i++) tick(session, RELEASE);
    require(Ledges.hanging(player), "Grace period ended early");
    tick(session, RELEASE);
    require(!Ledges.hanging(player), "Grace period extended past 100 ticks");
    for (int i = 0; i < 12; i++) tick(session, i % 2 == 0 ? CATCH : RELEASE);
    require(!Ledges.hanging(player), "Repeated grabs renewed the grace period");
  }

  private static void aim(TestShipPlayerSession helper, TestShipPlayerSession climber) {
    var player = helper.player;
    player.setOnGround(true);
    player.setShiftKeyDown(true);
    StaminaReserve.get(player).setDepleted(false);
    StaminaReserve.get(player).setStamina(800);
    var direction =
        climber
            .player
            .position()
            .add(0, climber.player.getBbHeight() - .03, 0)
            .subtract(player.getEyePosition());
    player.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
    player.setXRot(
        (float) Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance())));
  }

  private static State state(TestShipPlayerSession climber) {
    return climber.takePayload(State.class);
  }

  private static Input use(int token) {
    return new Input(false, false, 0, true, 0, token);
  }

  private static void tick(TestShipPlayerSession climber, Input input) {
    var player = climber.player;
    climber.receivePlayPayload(input.stamped(++sequence), "2");
    Ledges.prepare(new ServerTickEvent.Pre(() -> true, player.serverLevel().getServer()));
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    Ledges.tick(player);
  }

  private static void require(boolean condition, String reason) {
    if (!condition) throw new IllegalStateException(reason);
  }
}
