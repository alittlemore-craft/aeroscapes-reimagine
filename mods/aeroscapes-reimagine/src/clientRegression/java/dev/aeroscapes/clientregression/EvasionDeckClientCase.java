package dev.aeroscapes.clientregression;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import dev.aeroscapes.testship.TestShips;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinhelpers.CanFallAtleastHelper;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.joml.Vector3d;

final class EvasionDeckClientCase {
  private static final BlockPos STAND = new BlockPos(8, 166, 8);
  private final ClientTest test;
  private UUID shipId;
  private CompletableFuture<Boolean> pending;
  private boolean touchedLadder;
  private int descentContactTicks;
  private boolean controlledDescent;
  private int lastLog;
  private int crouchedTicks;
  private double standingCameraHeight;

  private EvasionDeckClientCase(ClientTest test) {
    this.test = test;
  }

  static void add(ClientTest test) {
    new EvasionDeckClientCase(test).schedule(false);
  }

  static void addCrouch(ClientTest test) {
    new EvasionDeckClientCase(test).schedule(true);
  }

  static void createWorld(ClientTest test, String name) {
    createWorld(test, name, 145L, false);
  }

  static void createWorld(ClientTest test, String name, long seed, boolean structures) {
    Consumer<PlayerEvent.PlayerLoggedInEvent> choose = EvasionDeckClientCase::chooseGoblin;
    test.step(
        "Use a fresh goblin in the disposable world", () -> NeoForge.EVENT_BUS.addListener(choose));
    test.step(
        "Create a fresh disposable traversal world",
        () ->
            test.game
                .createWorldOpenFlows()
                .createFreshLevel(
                    name,
                    new LevelSettings(
                        name,
                        GameType.CREATIVE,
                        false,
                        Difficulty.PEACEFUL,
                        true,
                        new GameRules(),
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(seed, structures, false),
                    registries ->
                        registries
                            .registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.NORMAL)
                            .value()
                            .createWorldDimensions(),
                    new TitleScreen()));
    test.await(
        "Join the traversal world",
        180,
        () -> {
          if (test.screen(BackupConfirmScreen.class)
              && test.hasButton("selectWorld.backupJoinSkipButton")) {
            test.click("selectWorld.backupJoinSkipButton");
            return false;
          }
          return test.game.player != null
              && test.game.level != null
              && test.game.getSingleplayerServer() != null
              && test.game.screen == null
              && test.game.getOverlay() == null;
        });
    test.step("Stop listening for character creation", () -> NeoForge.EVENT_BUS.unregister(choose));
  }

  private void schedule(boolean crouch) {
    String route = test.optionalFixtureValue("evasion-deck.route");
    createWorld(test, "evasion-deck");
    test.await(
        "Prepare the launch platform",
        () ->
            server(
                player -> {
                  player.setGameMode(GameType.CREATIVE);
                  var world = player.serverLevel();
                  for (int x = -1; x <= 1; x++) {
                    for (int z = 0; z <= 3; z++) world.setChunkForced(x, z, true);
                  }
                  world.setBlockAndUpdate(STAND.below(), Blocks.STONE.defaultBlockState());
                  for (var pos : BlockPos.betweenClosed(0, 185, 12, 17, 204, 46)) {
                    if (!world.isEmptyBlock(pos))
                      world.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                  }
                  player.teleportTo(world, 8.5, 166, 8.5, 0, 0);
                  return true;
                }));
    test.await(
        "Spawn and track the native Evasion tender",
        120,
        () ->
            server(
                player -> {
                  if (!player.blockPosition().equals(STAND) || !player.onGround()) return false;
                  var chunks = player.serverLevel().getChunkSource();
                  for (int x = 0; x <= 1; x++) {
                    for (int z = 0; z <= 2; z++) {
                      if (chunks.getChunkNow(x, z) == null) return false;
                    }
                  }
                  command(player, "aeroscapes_test_ship evasion");
                  try {
                    shipId = TestShips.ship(player).getUniqueId();
                  } catch (CommandSyntaxException failure) {
                    throw new IllegalStateException(failure);
                  }
                  return true;
                }));
    test.await(
        "The goblin boards the real ship",
        90,
        () ->
            ship() != null
                && ship().isFinalized()
                && test.game.player.isPassenger()
                && test.game.player.getBbWidth() < 0.55F);
    test.await(
        "Start the native drive",
        () ->
            server(
                player -> {
                  command(player, "aeroscapes_test_ship evasion cruise");
                  return true;
                }));
    test.await(
        "Let the ship reach two blocks per second before dismounting",
        () -> server(EvasionDeckClientCase::underway));
    test.await(
        "Dismount the pilot chair",
        () ->
            server(
                player -> {
                  player.stopRiding();
                  return true;
                }));
    test.await("Client receives the dismount", () -> !test.game.player.isPassenger());
    if (crouch) {
      crouchThroughDeckPassage();
      return;
    }
    if (!"stairs".equals(route)) traverse(false);
    if (!"ladder".equals(route)) traverse(true);
  }

  private void crouchThroughDeckPassage() {
    var entrance = new Vec3(3.5, 1.01, -0.45);
    test.step(
        "Use the first-person camera",
        () -> test.game.options.setCameraType(CameraType.FIRST_PERSON));
    test.await(
        "Build a one-block-high passage on the moving deck",
        () ->
            server(
                player -> {
                  try {
                    var ship = TestShips.ship(player);
                    var origin = ship.getPlot().getCenterBlock();
                    var world = player.serverLevel();
                    for (int z = 1; z <= 4; z++) {
                      world.setBlockAndUpdate(
                          origin.offset(3, 2, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
                    }
                    place(player, entrance, new Vec3(0, 0, 1));
                    return true;
                  } catch (CommandSyntaxException failure) {
                    throw new IllegalStateException(failure);
                  }
                }));
    test.await(
        "Goblin stands on the exposed deck facing the passage",
        30,
        () -> {
          var local = relative();
          return Math.abs(local.x - entrance.x) < 0.2
              && Math.abs(local.y - entrance.y) < 0.14
              && local.z > -1.6
              && local.z < 0.4
              && test.game.player.onGround()
              && test.game.gameRenderer.getMainCamera().isInitialized()
              && cameraAtEyeHeight()
              && test.game.player.getBbHeight() > 1;
        });
    test.step("Measure the standing camera height", () -> standingCameraHeight = cameraHeight());
    test.step("Press the real Sneak binding", () -> test.game.options.keyShift.setDown(true));
    test.await(
        "The crouch flag and the crouched hitbox agree on the exposed deck",
        () -> {
          crouchedTicks = crouched() ? crouchedTicks + 1 : 0;
          return crouchedTicks >= 12;
        });
    test.await(
        "The first-person camera lowers with the goblin",
        () -> standingCameraHeight - cameraHeight() >= 0.14);
    test.step(
        "Record the rendered camera change",
        () ->
            ClientRegression.LOG.info(
                "Ship crouch camera lowers from {} to {} blocks above the feet",
                standingCameraHeight,
                cameraHeight()));
    test.step("Hold Sneak and walk into the passage", () -> test.game.options.keyUp.setDown(true));
    test.await("The crouched goblin walks under the roof", () -> relative().z > 2.15 && crouched());
    test.step(
        "Release both keys under the roof",
        () -> {
          test.game.options.keyShift.setDown(false);
          test.game.options.keyUp.setDown(false);
        });
    test.await(
        "The server keeps the crouched hitbox under the roof",
        () -> server(player -> player.getPose() == Pose.CROUCHING));
    test.await("The client retains the constrained crouch", this::crouched);
    test.step("Walk out of the passage", () -> test.game.options.keyUp.setDown(true));
    test.await(
        "Stand upright when the roof is clear",
        () -> relative().z > 5.4 && test.game.player.getPose() == Pose.STANDING);
    test.step("Release movement", () -> test.game.options.keyUp.setDown(false));
    test.await("The first-person camera rises after clearing the roof", this::cameraAtEyeHeight);
    test.step(
        "Record the restored camera height",
        () -> ClientRegression.LOG.info("Ship crouch camera rises to {}", cameraHeight()));
  }

  private boolean cameraAtEyeHeight() {
    return Math.abs(cameraHeight() - test.game.player.getEyeHeight()) < 0.08;
  }

  private double cameraHeight() {
    var camera = test.game.gameRenderer.getMainCamera();
    var position = camera.getPosition();
    var local =
        ship()
            .renderPose(camera.getPartialTickTime())
            .transformPositionInverse(new Vector3d(position.x, position.y, position.z));
    return local.y - ship().getPlot().getCenterBlock().getY() - relative().y;
  }

  private boolean crouched() {
    logCrouch();
    var player = test.game.player;
    return player.isCrouching() && player.getPose() == Pose.CROUCHING && player.getBbHeight() < 1;
  }

  private void logCrouch() {
    var player = test.game.player;
    if (player.tickCount - lastLog < 20) return;
    lastLog = player.tickCount;
    var box = player.getDimensions(Pose.CROUCHING).makeBoundingBox(player.position());
    ClientRegression.LOG.info(
        "Ship crouch local={} onGround={} key={} input={} pose={} visual={} height={} tracking={}"
            + " overlap={}",
        relative(),
        player.onGround(),
        test.game.options.keyShift.isDown(),
        player.input.shiftKeyDown,
        player.getPose(),
        player.isCrouching(),
        player.getBbHeight(),
        Sable.HELPER.getTrackingSubLevel(player) == ship(),
        CanFallAtleastHelper.canFallAtleastWithSubLevels(player.level(), box));
  }

  private void traverse(boolean stairs) {
    String route = stairs ? "stairs" : "ladder";
    var foot = stairs ? new Vec3(-2.5, -1.99, -2.7) : new Vec3(-1.48, -1.99, 0.89);
    var aim = stairs ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
    test.await(
        "Stand at the lower end of the " + route,
        () ->
            server(
                player -> {
                  place(player, foot, aim);
                  return true;
                }));
    test.step("Start measuring contact with the " + route, () -> touchedLadder = false);
    test.await(
        "The client reaches the foot of the route",
        30,
        () -> {
          var local = relative();
          log(test.game.player, local);
          if (stairs) return local.distanceTo(foot) < 0.7;
          return Math.abs(local.x - foot.x) < 0.2
              && Math.abs(local.y - foot.y) < 0.25
              && local.z > -0.15
              && local.z < 0.98;
        });
    test.step("Press the real Forward binding", () -> test.game.options.keyUp.setDown(true));
    test.await(
        "Climb from the machinery gallery to the deck using the " + route,
        12,
        () -> {
          var player = test.game.player;
          var local = relative();
          touchedLadder |= player.onClimbable();
          log(player, local);
          return local.y > 0.94 && (stairs || touchedLadder);
        });
    test.step("Release Forward", () -> test.game.options.keyUp.setDown(false));
    var top = stairs ? new Vec3(-2.5, 1.01, 1.8) : new Vec3(-0.63, 1.02, 0.5);
    test.await(
        "Enter the top of the route",
        () ->
            server(
                player -> {
                  place(player, top, aim.scale(-1));
                  return true;
                }));
    test.await(
        "Client begins descent at the correct hatch", 30, () -> relative().distanceTo(top) < 0.85);
    test.step(
        "Measure contact during the descent",
        () -> {
          descentContactTicks = 0;
          controlledDescent = false;
        });
    if (stairs) test.step("Walk down the steps", () -> test.game.options.keyUp.setDown(true));
    test.await(
        "Return to the gallery within the route",
        12,
        () -> {
          descentContactTicks = test.game.player.onClimbable() ? descentContactTicks + 1 : 0;
          controlledDescent |= descentContactTicks >= 14;
          var local = relative();
          log(test.game.player, local);
          return local.y < -1.84
              && (stairs || controlledDescent)
              && Math.abs(local.x - top.x) < 0.8
              && Math.abs(local.z - top.z) < 5;
        });
    test.step("Release movement", () -> test.game.options.keyUp.setDown(false));
  }

  private static void chooseGoblin(PlayerEvent.PlayerLoggedInEvent event) {
    if (!(event.getEntity() instanceof ServerPlayer player) || !RaceIdentity.awaitingChoice(player))
      return;
    var role = CharacterClass.RANGER;
    RaceIdentity.choose(
        player,
        Race.GOBLIN,
        0,
        role,
        role.starters().getFirst(),
        Profession.BLACKSMITH,
        "material_repair");
  }

  private boolean server(Predicate<ServerPlayer> operation) {
    if (pending != null) {
      if (!pending.isDone()) return false;
      boolean success = pending.join();
      pending = null;
      if (success) return true;
    }
    UUID playerId = test.game.player.getUUID();
    var server = test.game.getSingleplayerServer();
    pending = server.submit(() -> operation.test(server.getPlayerList().getPlayer(playerId)));
    return false;
  }

  private static void command(ServerPlayer player, String input) {
    try {
      player
          .server
          .getCommands()
          .getDispatcher()
          .execute(input, player.createCommandSourceStack().withPermission(2));
    } catch (CommandSyntaxException failure) {
      throw new IllegalStateException(failure);
    }
  }

  private static boolean underway(ServerPlayer player) {
    try {
      var ship = TestShips.ship(player);
      var physics = SubLevelContainer.getContainer(player.serverLevel()).physicsSystem();
      var velocity = physics.getPipeline().getLinearVelocity(ship, new Vector3d());
      return Math.hypot(velocity.x, velocity.z) >= 2.0;
    } catch (CommandSyntaxException failure) {
      throw new IllegalStateException(failure);
    }
  }

  private static void place(ServerPlayer player, Vec3 relative, Vec3 direction) {
    try {
      var ship = TestShips.ship(player);
      var pose = ship.logicalPose();
      var point =
          pose.transformPosition(
              Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()).add(relative));
      var forward = new Vector3d(direction.x, 0, direction.z).rotate(pose.orientation());
      player.connection.teleport(
          point.x,
          point.y + 0.12,
          point.z,
          (float) Math.toDegrees(Math.atan2(-forward.x, forward.z)),
          0);
      player.setDeltaMovement(Vec3.ZERO);
      ClientRegression.LOG.info(
          "Traversal setup position={} requested={}", player.position(), point);
    } catch (CommandSyntaxException failure) {
      throw new IllegalStateException(failure);
    }
  }

  private ClientSubLevel ship() {
    return (ClientSubLevel) SubLevelContainer.getContainer(test.game.level).getSubLevel(shipId);
  }

  private Vec3 relative() {
    var ship = ship();
    var point = test.game.player.position();
    var coordinates =
        ship.logicalPose().transformPositionInverse(new Vector3d(point.x, point.y, point.z));
    return new Vec3(coordinates.x, coordinates.y, coordinates.z)
        .subtract(Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()));
  }

  private void log(LocalPlayer player, Vec3 relative) {
    if (player.tickCount - lastLog < 20) return;
    lastLog = player.tickCount;
    var rung = ship().getPlot().getCenterBlock().offset(-1, (int) Math.floor(relative.y), 0);
    ClientRegression.LOG.info(
        "Gallery traversal local={} tracking={} ladder={} width={} collision={} nearest rung={}",
        relative,
        Sable.HELPER.getTrackingSubLevel(player) == ship(),
        player.onClimbable(),
        player.getBbWidth(),
        player.horizontalCollision,
        player.level().getBlockState(rung));
  }
}
