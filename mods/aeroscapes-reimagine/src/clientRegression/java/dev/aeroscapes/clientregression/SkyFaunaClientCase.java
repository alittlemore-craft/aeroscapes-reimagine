package dev.aeroscapes.clientregression;

import com.chaosthedude.explorerscompass.ExplorersCompass;
import com.chaosthedude.explorerscompass.gui.ExplorersCompassScreen;
import com.chaosthedude.explorerscompass.gui.StructureSearchList;
import com.chaosthedude.explorerscompass.util.CompassState;
import com.chaosthedude.explorerscompass.util.StructureUtils;
import dev.aeroscapes.fossilregression.FossilFootprint;
import dev.aeroscapes.qualityoflife.CompassSearch;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import io.github.alittlemorecraft.sky_fauna.CloudJelly;
import io.github.alittlemorecraft.sky_fauna.FaunaEncounters;
import io.github.alittlemorecraft.sky_fauna.FaunaMaterials;
import io.github.alittlemorecraft.sky_fauna.SkyRay;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleSize;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.WhaleWalking;
import io.github.alittlemorecraft.sky_fauna.Whales;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

final class SkyFaunaClientCase {
  private final Set<Long> seeds = new HashSet<>();
  private List<ResourceLocation> previousCompassKeys;
  private BlockPos locate;
  private BlockPos compassOrigin;
  private long started;
  private UUID plot;
  private BlockPos start;
  private BlockPos site;
  private int whaleId;
  private final Set<Integer> members = new HashSet<>();
  private double launchY;
  private double previousY;
  private double peakY;
  private boolean launched;

  static void add(ClientTest test) {
    var probe = new SkyFaunaClientCase();
    for (String fixture : new String[] {"fauna-a", "fauna-b"}) {
      if (fixture.equals("fauna-b")) {
        test.step(
            "Close the first world",
            () -> {
              test.game.level.disconnect();
              test.game.disconnect(
                  new GenericMessageScreen(Component.translatable("menu.savingLevel")));
              test.game.setScreen(new TitleScreen());
            });
        test.await(
            "Finish saving the first world",
            180,
            () -> test.game.getOverlay() == null && test.game.level == null);
      }
      long seed = fixture.equals("fauna-a") ? 328990995504325370L : 5594303292586524676L;
      EvasionDeckClientCase.createWorld(test, fixture, seed, true);
      test.await(
          "Require a fresh independent seed for " + fixture,
          45,
          LedgeClientCase.server(
              test,
              p -> {
                var level = p.serverLevel();
                ClientTest.require(
                    level.getSeed() == seed && probe.seeds.add(seed), "Unexpected fixture seed");
                probe.start = p.blockPosition();
                level.setDayTime(6000);
                level.setWeatherParameters(12000, 0, false, false);
                ClientTest.require(
                    level == level.getServer().overworld(), "Expected the pack overworld");
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.giveExperienceLevels(5);
                return true;
              }));
      if (fixture.equals("fauna-a")) {
        for (var size : WhaleSize.values()) {
          test.await(
              "Prepare clear loaded sky for " + size,
              60,
              LedgeClientCase.server(
                  test,
                  player -> {
                    var pos =
                        probe.start.atY(
                            player.serverLevel().getMaxBuildHeight() - 40 - size.ordinal() * 25);
                    int distance =
                        switch (size) {
                          case CALF -> 21;
                          case ADULT -> 30;
                          case GIANT -> 44;
                        };
                    hover(player, pos.offset(-distance / 2, distance / 2, -distance), -27, 24);
                    return true;
                  }));
          waitTicks(test, 30);
          test.await(
              "Kill a real whale and inspect the Sable plot " + size,
              90,
              LedgeClientCase.server(test, player -> probe.fresh(player, size)));
          test.await(
              "Inspect settled remains " + size,
              30,
              LedgeClientCase.server(
                  test,
                  player -> {
                    var level = player.serverLevel();
                    if (level.getGameTime() - probe.started < 40) return false;
                    var remains = SubLevelContainer.getContainer(level).getSubLevel(probe.plot);
                    ClientTest.require(remains != null, "Lost suspended carcass");
                    counts(level, remains.getPlot().getCenterBlock(), size);
                    return true;
                  }));
          test.await(
              "Receive the remains on the client",
              45,
              () ->
                  SubLevelContainer.getContainer(test.game.level).getSubLevel(probe.plot) != null);
          // A Sable plot can be visible to the client before all its meshes arrive.
          waitTicks(test, 100);
          frames(test, fixture + "-fresh-" + size.name().toLowerCase(java.util.Locale.ROOT), 1, 1);
        }
      }
      for (String path : new String[] {"giant_sky_ray_fossil", "long_necked_flyer_fossil"}) {
        var id = ResourceLocation.fromNamespaceAndPath("sky_fauna", path);
        test.await(
            "Start /locate from the initial player position",
            45,
            LedgeClientCase.server(
                test,
                p -> {
                  hover(p, probe.start.atY(p.serverLevel().getMaxBuildHeight() - 40), 0, -20);
                  return true;
                }));
        waitTicks(test, 20);
        test.await(
            "Locate and inspect the natural structure " + id,
            300,
            LedgeClientCase.server(test, p -> probe.search(p, id)));
        test.await(
            "Receive Explorer's Compass in the selected hand",
            20,
            () -> test.game.player.getMainHandItem().is(ExplorersCompass.explorersCompass));
        test.step(
            "Use the held compass",
            () -> {
              probe.previousCompassKeys = ExplorersCompass.allowedStructureKeys;
              test.use();
            });
        test.await(
            "Receive and display the current compass list for " + id,
            45,
            () ->
                test.screen(ExplorersCompassScreen.class)
                    // SyncPacket replaces this list. The screen clears synced after rebuilding
                    // rows.
                    && ExplorersCompass.allowedStructureKeys != probe.previousCompassKeys
                    && !ExplorersCompass.synced
                    && test.hasButton("aeroscapes_reimagine.compass.range_free"));
        test.step(
            "Check the selectable target and enable the extended search " + id,
            () -> {
              var screen = (ExplorersCompassScreen) test.game.screen;
              ClientTest.require(
                  screen.sortStructures().contains(id), "Absent from compass choices: " + id);
              ClientTest.require(
                  I18n.exists(id.toLanguageKey("structure")), "Untranslated structure " + id);
              ClientRegression.LOG.info(
                  "Compass choice {} {}", id, StructureUtils.getPrettyStructureName(id));
              test.click("aeroscapes_reimagine.compass.range_free");
            });
        test.step(
            "Search for the selected structure " + id,
            () -> {
              ClientTest.require(
                  test.hasButton("aeroscapes_reimagine.compass.range_far"),
                  "Extended search unavailable");
              var choice =
                  test.game.screen.children().stream()
                      .filter(StructureSearchList.class::isInstance)
                      .map(StructureSearchList.class::cast)
                      .flatMap(list -> list.children().stream())
                      .filter(entry -> id.equals(entry.getStructureKey()))
                      .findFirst()
                      .orElseThrow(() -> new AssertionError("Missing compass row for " + id));
              ClientTest.require(choice.isEnabled(), "Disabled compass row for " + id);
              choice.searchForStructure();
            });
        test.await(
            "Receive a compass result for " + id,
            300,
            () -> {
              var stack = test.game.player.getMainHandItem();
              ClientTest.require(
                  ExplorersCompass.explorersCompass.getState(stack) != CompassState.NOT_FOUND,
                  "No result within the extended radius for " + id);
              return id.toString().equals(stack.get(ExplorersCompass.STRUCTURE_ID_COMPONENT))
                  && ExplorersCompass.explorersCompass.getState(stack) == CompassState.FOUND;
            });
        test.await(
            "Validate the destination from compass coordinates " + id,
            240,
            LedgeClientCase.server(
                test,
                p -> {
                  var compass = ExplorersCompass.explorersCompass;
                  var stack = p.getMainHandItem();
                  var pos =
                      new BlockPos(
                          compass.getFoundStructureX(stack), 0, compass.getFoundStructureZ(stack));
                  ClientTest.require(
                      id.equals(compass.getStructureKey(stack)) && !compass.getIsGroup(stack),
                      "Wrong target");
                  ClientTest.require(
                      CompassSearch.within(
                          probe.compassOrigin,
                          pos.getX(),
                          pos.getZ(),
                          CompassSearch.EXTENDED_RADIUS),
                      "Found structure outside compass reach");
                  probe.site = inspect(p.serverLevel(), id, pos, "compass");
                  hover(p, probe.site.above(72), 0, 89);
                  return true;
                }));
        test.await(
            "Load the destination",
            90,
            () ->
                test.game.level.isLoaded(probe.site)
                    && test.game.player.blockPosition().distSqr(probe.site.above(72)) < 4);
        waitTicks(test, 150);
        frames(test, fixture + "-" + path + "-above", 1, 1);
        test.await(
            "View the actual fossil from the ground",
            45,
            LedgeClientCase.server(
                test,
                p -> {
                  hover(p, probe.site.offset(-39, 24, -43), -42, 23);
                  return true;
                }));
        waitTicks(test, 95);
        frames(test, fixture + "-" + path + "-side", 1, 1);
        test.await(
            "Stand beside the bones on natural ground",
            60,
            LedgeClientCase.server(
                test,
                p -> {
                  var level = p.serverLevel();
                  for (int distance = 22; distance <= 38; distance++) {
                    for (var side : Direction.Plane.HORIZONTAL) {
                      var column = probe.site.relative(side, distance);
                      for (int dy = 4; dy >= -12; dy--) {
                        var feet = column.above(dy);
                        if (!level.isEmptyBlock(feet)
                            || !level.isEmptyBlock(feet.above())
                            || level.getBlockState(feet.below()).is(Blocks.BONE_BLOCK)
                            || !level
                                .getBlockState(feet.below())
                                .isFaceSturdy(level, feet.below(), Direction.UP)) continue;
                        boolean clear = true;
                        for (int step = 1; step <= 6; step++) {
                          var ahead = feet.relative(side.getOpposite(), step);
                          if (!level.isEmptyBlock(ahead.above())
                              || !level.isEmptyBlock(ahead.above(2))) clear = false;
                        }
                        if (!clear) continue;
                        p.getAbilities().flying = false;
                        p.onUpdateAbilities();
                        p.teleportTo(
                            level,
                            feet.getX() + .5,
                            feet.getY(),
                            feet.getZ() + .5,
                            side.getOpposite().toYRot(),
                            -7);
                        return true;
                      }
                    }
                  }
                  throw new IllegalStateException("No walkable ground beside " + id);
                }));
        waitTicks(test, 55);
        test.await("Confirm grounded inspection", 30, () -> test.game.player.onGround());
        frames(test, fixture + "-" + path + "-ground", 1, 1);
      }
    }
  }

  static void motion(ClientTest test) {
    var probe = new SkyFaunaClientCase();
    EvasionDeckClientCase.createWorld(test, "fauna-motion", 145L, false);
    test.await(
        "Prepare a clear sky for normal animation",
        60,
        LedgeClientCase.server(
            test,
            p -> {
              var level = p.serverLevel();
              level.setDayTime(6000);
              level.setWeatherParameters(12000, 0, false, false);
              p.setGameMode(GameType.CREATIVE);
              probe.start = p.blockPosition().atY(level.getMaxBuildHeight() - 70);
              hover(p, probe.start.offset(0, 5, -35), 0, 0);
              return true;
            }));
    waitTicks(test, 45);
    for (var size : WhaleSize.values()) {
      var name = "fauna-" + size.name().toLowerCase(java.util.Locale.ROOT);
      test.await(
          "Observe a singing " + size,
          30,
          LedgeClientCase.server(
              test,
              p -> {
                var level = p.serverLevel();
                var whale = Whales.SKY_WHALE.get().create(level);
                ClientTest.require(whale != null, "Could not create a whale");
                whale.setSizeClass(size);
                whale.setVariant(WhaleVariant.CHERRY);
                var at = probe.start;
                var distance = Math.round(25 * size.factor());
                hover(p, at.offset(0, (int) (7 * size.factor()), -distance), 0, 5);
                whale.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 115, 0);
                whale.yBodyRot = whale.yBodyRotO = 115;
                whale.setEscortVelocity(Vec3.ZERO);
                whale.setUUID(
                    new UUID(
                        8675309 + size.ordinal(), Math.floorMod(-level.getGameTime() - 15, 280)));
                ClientTest.require(level.addFreshEntity(whale), "Whale was rejected");
                probe.whaleId = whale.getId();
                whale.playSound(Whales.AMBIENT.get(), 6, 1);
                return true;
              }));
      test.await(
          "Track size, habitat, breathing and throat movement together " + size,
          30,
          () ->
              test.game.level.getEntity(probe.whaleId) instanceof SkyWhale whale
                  && whale.getVariant() == WhaleVariant.CHERRY
                  && whale.sizeClass() == size
                  && Math.abs(whale.getScale() - size.factor()) < .001
                  && whale.breathProgress(0) > .15
                  && whale.songProgress(0) > .1);
      frames(test, name + "-song", 16, 3);
      test.await(
          "View crowns and flippers " + size,
          30,
          LedgeClientCase.server(
              test,
              p -> {
                hover(
                    p,
                    probe.start.offset(
                        (int) (-12 * size.factor()),
                        (int) (20 * size.factor()),
                        (int) (12 * size.factor())),
                    -135,
                    42);
                return true;
              }));
      waitTicks(test, 15);
      frames(test, name + "-habitat", 1, 1);
      test.await(
          "Leave the next sky sample empty",
          30,
          LedgeClientCase.server(
              test,
              p -> {
                p.serverLevel().getEntity(probe.whaleId).discard();
                return true;
              }));
    }
    for (boolean colony : new boolean[] {false, true}) {
      var name = colony ? "jelly" : "ray";
      test.await(
          "Position a natural observer for " + name,
          45,
          LedgeClientCase.server(
              test,
              p -> {
                hover(p, probe.start, 0, 0);
                return true;
              }));
      waitTicks(test, 45);
      test.await(
          "Spawn a natural group of " + name,
          60,
          LedgeClientCase.server(test, p -> probe.encounter(p, colony)));
      test.await(
          "Track all members " + name,
          45,
          () -> probe.members.stream().allMatch(id -> test.game.level.getEntity(id) != null));
      waitTicks(test, 120);
      test.await(
          "Frame the whole moving group " + name,
          45,
          LedgeClientCase.server(test, p -> probe.observeGroup(p, colony)));
      waitTicks(test, 15);
      if (colony)
        test.await(
            "Start before the leading contraction",
            30,
            () -> Math.floorMod(test.game.level.getGameTime(), 160) >= 150);
      frames(test, "fauna-" + name, 32, 3);
      test.await(
          "Finish " + name,
          45,
          LedgeClientCase.server(
              test,
              p -> {
                for (int id : probe.members) {
                  var entity = p.serverLevel().getEntity(id);
                  ClientTest.require(entity != null && entity.isAlive(), "Missing flight member");
                  entity.discard();
                }
                probe.members.clear();
                return true;
              }));
    }
  }

  private boolean observeGroup(ServerPlayer player, boolean colony) {
    var positions =
        members.stream()
            .map(id -> player.serverLevel().getEntity(id).getBoundingBox().getCenter())
            .toList();
    Vec3 centre = Vec3.ZERO;
    Vec3 span = Vec3.ZERO;
    for (var a : positions) {
      centre = centre.add(a);
      for (var b : positions) {
        var delta = a.subtract(b);
        if (delta.horizontalDistance() > span.horizontalDistance()) span = delta;
      }
    }
    centre = centre.scale(1.0 / positions.size());
    var side = new Vec3(-span.z, 0, span.x).normalize();
    double distance = Math.max(colony ? 16 : 25, span.horizontalDistance() * .82);
    var camera = centre.add(side.scale(distance)).add(0, distance * .52, 0);
    hover(
        player,
        BlockPos.containing(camera),
        (float) Math.toDegrees(Math.atan2(side.x, -side.z)),
        29);
    return true;
  }

  private boolean encounter(ServerPlayer player, boolean colony) {
    var level = player.serverLevel();
    var vicinity = new AABB(start).inflate(140);
    for (int i = 0; i < 48; i++) {
      var seed = colony ? 14403 + i : 100 + i;
      int count = FaunaEncounters.spawnNear(level, player, RandomSource.create(seed), colony);
      if (count == 0) continue;
      var entities =
          level.getEntitiesOfClass(
              net.minecraft.world.entity.Mob.class,
              vicinity,
              mob -> colony ? mob instanceof CloudJelly : mob instanceof SkyRay);
      ClientTest.require(entities.size() == count, "Unexpected second encounter");
      if (count < 3) {
        entities.forEach(net.minecraft.world.entity.Entity::discard);
        continue;
      }
      var centre = Vec3.ZERO;
      for (var entity : entities) {
        members.add(entity.getId());
        centre = centre.add(entity.getBoundingBox().getCenter());
      }
      centre = centre.scale(1.0 / count);
      hover(
          player,
          BlockPos.containing(centre.add(0, colony ? 6 : 28, colony ? -28 : -32)),
          0,
          colony ? 12 : 38);
      ClientRegression.LOG.info(
          "Natural encounter colony={} seed={} count={} centre={}", colony, seed, count, centre);
      return true;
    }
    return false;
  }

  static void tail(ClientTest test) {
    EvasionDeckClientCase.createWorld(test, "fauna-tail", 145L, false);
    for (var size : new WhaleSize[] {WhaleSize.ADULT, WhaleSize.GIANT}) {
      var probe = new SkyFaunaClientCase();
      test.await(
          "Hold a live " + size + " in level flight",
          45,
          LedgeClientCase.server(
              test,
              p -> {
                var level = p.serverLevel();
                p.setGameMode(GameType.CREATIVE);
                probe.start = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 135);
                hover(p, probe.start.offset(0, 20, -24), 0, 30);
                var whale = Whales.SKY_WHALE.get().create(level);
                ClientTest.require(whale != null, "Could not spawn the tail fixture");
                whale.setSizeClass(size);
                whale.setVariant(WhaleVariant.STONE);
                whale.setEscortVelocity(Vec3.ZERO);
                whale.moveTo(Vec3.atBottomCenterOf(probe.start), 0, 0);
                ClientTest.require(level.addFreshEntity(whale), "Tail fixture was rejected");
                probe.whaleId = whale.getId();
                return true;
              }));
      test.await(
          "Receive the live tail " + size,
          60,
          () ->
              test.game.level.getEntity(probe.whaleId) instanceof SkyWhale whale
                  && whale.sizeClass() == size);
      waitTicks(test, 20);
      test.await(
          "Land on the moving tail " + size,
          30,
          LedgeClientCase.server(
              test,
              p -> {
                var whale = p.serverLevel().getEntity(probe.whaleId);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(
                    p.serverLevel(),
                    whale.getX(),
                    whale.getY() + 9 * size.factor(),
                    whale.getZ() - 7 * size.factor(),
                    0,
                    55);
                return true;
              }));
      test.await(
          "Client is standing on the tail " + size,
          30,
          () -> test.game.player.onGround() && WhaleWalking.hasSupport(test.game.player));
      test.await(
          "Server confirms animated support " + size,
          30,
          LedgeClientCase.server(test, p -> p.onGround() && WhaleWalking.hasSupport(p)));
      test.step(
          "Start measuring the actual rider " + size,
          () -> probe.previousY = test.game.player.getY());
      test.await(
          "Measure rise after the native tail flick " + size,
          240,
          () -> {
            double y = test.game.player.getY();
            if (!probe.launched && y - probe.previousY > 1.1) {
              probe.launchY = probe.previousY;
              probe.peakY = y;
              probe.launched = true;
            }
            probe.previousY = y;
            if (!probe.launched) return false;
            probe.peakY = Math.max(probe.peakY, y);
            if (y >= probe.peakY - .05) return false;
            double rise = probe.peakY - probe.launchY;
            ClientRegression.LOG.info(
                "Tail rise {} launch={} peak={} rise={}", size, probe.launchY, probe.peakY, rise);
            ClientTest.require(
                Math.abs(rise - (size == WhaleSize.GIANT ? 100 : 15)) < 1,
                "Unexpected rise " + rise);
            return true;
          });
      test.await(
          "Server received the tail flight " + size,
          20,
          LedgeClientCase.server(
              test,
              p -> {
                if (p.getY() < probe.peakY - 4) return false;
                p.serverLevel().getEntity(probe.whaleId).discard();
                return true;
              }));
    }
  }

  private static void hover(ServerPlayer player, BlockPos pos, float yaw, float pitch) {
    player.getAbilities().flying = true;
    player.onUpdateAbilities();
    player.teleportTo(
        player.serverLevel(), pos.getX() + .5, pos.getY(), pos.getZ() + .5, yaw, pitch);
  }

  private static void waitTicks(ClientTest test, int ticks) {
    long[] until = new long[1];
    test.step("Start settling interval", () -> until[0] = test.game.level.getGameTime() + ticks);
    test.await(
        "Let tracking and chunks settle",
        60,
        () ->
            test.game.level.getGameTime() >= until[0]
                && test.game.screen == null
                && test.game.getOverlay() == null);
  }

  private static void frames(ClientTest test, String name, int count, int stride) {
    var saved = new AtomicInteger();
    var hidden = new boolean[1];
    var recorder =
        new Consumer<RenderFrameEvent.Post>() {
          int next;
          long due;

          @Override
          public void accept(RenderFrameEvent.Post event) {
            if (next >= count || test.game.level == null || test.game.screen != null) return;
            long now = test.game.level.getGameTime();
            if (now < due) return;
            due = now + stride;
            var file = name + "-" + next++ + ".png";
            ClientRegression.LOG.info("Frame {} at tick {}", file, now);
            Screenshot.grab(
                test.game.gameDirectory,
                file,
                test.game.getMainRenderTarget(),
                result -> saved.incrementAndGet());
          }
        };
    test.step(
        "Record " + name,
        () -> {
          hidden[0] = test.game.options.hideGui;
          test.game.options.hideGui = true;
          NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, recorder);
        });
    test.await(
        "Save " + name,
        90,
        () -> {
          if (saved.get() != count) return false;
          for (int i = 0; i < count; i++)
            if (!Files.isRegularFile(
                test.game
                    .gameDirectory
                    .toPath()
                    .resolve("screenshots")
                    .resolve(name + "-" + i + ".png"))) return false;
          return true;
        });
    test.step(
        "Stop recording " + name,
        () -> {
          NeoForge.EVENT_BUS.unregister(recorder);
          test.game.options.hideGui = hidden[0];
        });
  }

  private boolean fresh(ServerPlayer player, WhaleSize size) {
    var level = player.serverLevel();
    int y = level.getMaxBuildHeight() - 40 - size.ordinal() * 25;
    var origin = start.atY(y);
    for (int x = -2; x <= 2; x++)
      for (int z = -2; z <= 2; z++)
        level.getChunk((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z);
    var container = SubLevelContainer.getContainer(level);
    var prior = new HashSet<UUID>();
    for (var ship : container.getAllSubLevels()) prior.add(ship.getUniqueId());
    var whale = Whales.SKY_WHALE.get().create(level);
    ClientTest.require(whale != null, "Whale unavailable");
    whale.setSizeClass(size);
    whale.moveTo(origin.getX() + .5, origin.getY(), origin.getZ() + .5, 37, 0);
    whale.setNoAi(true);
    ClientTest.require(level.addFreshEntity(whale), "Whale did not spawn");
    whale.hurt(level.damageSources().genericKill(), 1000000);
    ClientTest.require(whale.isDeadOrDying(), "Whale did not die");
    var added =
        container.getAllSubLevels().stream()
            .filter(
                ship ->
                    !prior.contains(ship.getUniqueId())
                        && "sky_fauna:fresh_whale_remains".equals(ship.getName()))
            .toList();
    ClientTest.require(added.size() == 1, "Expected one suspended skeleton, got " + added.size());
    var ship = added.getFirst();
    plot = ship.getUniqueId();
    started = level.getGameTime();
    counts(level, ship.getPlot().getCenterBlock(), size);
    return true;
  }

  private static void counts(ServerLevel level, BlockPos centre, WhaleSize size) {
    int meat = 0, fat = 0, bone = 0, intact = 0, cracked = 0;
    for (var p : BlockPos.betweenClosed(centre.offset(-13, -4, -27), centre.offset(13, 10, 27))) {
      if (!level.isLoaded(p)) continue;
      var state = level.getBlockState(p);
      if (state.is(Blocks.BONE_BLOCK)) bone++;
      if (state.is(FaunaMaterials.WHALE_MEAT_BLOCK.get())) meat++;
      if (state.is(FaunaMaterials.WHALE_BLUBBER_BLOCK.get())) fat++;
      if (state.is(FaunaMaterials.WHALE_BONE_BLOCK.get())) intact++;
      if (state.is(FaunaMaterials.CRACKED_WHALE_BONE_BLOCK.get())) cracked++;
    }
    ClientRegression.LOG.info(
        "FRESH {} meat={} fat={} ordinary={} intact={} cracked={}",
        size,
        meat,
        fat,
        bone,
        intact,
        cracked);
    boolean valid =
        switch (size) {
          case CALF -> bone > 0 && bone < 120 && meat + fat + intact + cracked == 0;
          case ADULT -> bone > 0 && meat == 72 && fat == 18 && intact == 3 && cracked == 3;
          case GIANT -> bone > 0 && meat >= 144 && fat >= 36 && intact == 16 && cracked == 24;
        };
    ClientTest.require(valid, "Wrong fresh yield for " + size);
  }

  private boolean search(ServerPlayer player, ResourceLocation id) {
    locate = null;
    var source =
        new CommandSource() {
          @Override
          public void sendSystemMessage(Component message) {
            if (message.getContents() instanceof TranslatableContents content
                && content.getKey().equals("commands.locate.structure.success")) {
              var target = (Component) content.getArgs()[1];
              var parts = target.getStyle().getClickEvent().getValue().split(" ");
              locate = new BlockPos(Integer.parseInt(parts[2]), 0, Integer.parseInt(parts[4]));
            }
            ClientRegression.LOG.info("LOCATE {} {}", id, message.getString());
          }

          @Override
          public boolean acceptsSuccess() {
            return true;
          }

          @Override
          public boolean acceptsFailure() {
            return true;
          }

          @Override
          public boolean shouldInformAdmins() {
            return false;
          }
        };
    var level = player.serverLevel();
    level
        .getServer()
        .getCommands()
        .performPrefixedCommand(
            player.createCommandSourceStack().withSource(source).withPermission(2),
            "locate structure " + id);
    ClientTest.require(locate != null, "No /locate result for " + id);
    inspect(level, id, locate, "locate");
    compassOrigin = player.blockPosition();
    // The command can locate exceptionally rare structures outside the compass range.
    // Start a separate expedition in that region, without overriding the search radius.
    if (!CompassSearch.within(
        compassOrigin, locate.getX(), locate.getZ(), CompassSearch.EXTENDED_RADIUS)) {
      int region = CompassSearch.EXTENDED_RADIUS;
      int x = Math.floorDiv(locate.getX(), region) * region + region / 2;
      int z = Math.floorDiv(locate.getZ(), region) * region + region / 2;
      compassOrigin = new BlockPos(x, compassOrigin.getY(), z);
      hover(player, compassOrigin, 0, -20);
    }
    ClientRegression.LOG.info("Compass origin {} for {} on {}", compassOrigin, id, level.getSeed());
    player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(ExplorersCompass.explorersCompass));
    return true;
  }

  private static BlockPos inspect(
      ServerLevel level, ResourceLocation id, BlockPos target, String path) {
    var type = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id);
    var start = level.getChunk(target.getX() >> 4, target.getZ() >> 4).getStartForStructure(type);
    ClientTest.require(start != null && start.isValid(), "No natural structure at " + target);
    var bounds = start.getBoundingBox();
    for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++)
      for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) level.getChunk(x, z);
    var footprint = FossilFootprint.nonWhale(level, start);
    var bones = new HashSet<BlockPos>();
    var grounded = new ArrayDeque<BlockPos>();
    for (var pos : footprint) {
      var state = level.getBlockState(pos);
      ClientTest.require(
          !state.is(FaunaMaterials.WHALE_BONE_BLOCK.get())
              && !state.is(FaunaMaterials.CRACKED_WHALE_BONE_BLOCK.get()),
          "Unexpected whale bone at " + pos);
      if (!state.is(Blocks.BONE_BLOCK)) continue;
      bones.add(pos.immutable());
      var below = level.getBlockState(pos.below());
      if (!below.is(Blocks.BONE_BLOCK) && below.isFaceSturdy(level, pos.below(), Direction.UP))
        grounded.add(pos.immutable());
    }
    int count = bones.size();
    while (!grounded.isEmpty()) {
      var p = grounded.remove();
      if (bones.remove(p)) for (var side : Direction.values()) grounded.add(p.relative(side));
    }
    ClientRegression.LOG.info(
        "FOSSIL {} seed={} id={} target={} bounds={} bones={} unsupported={}",
        path,
        level.getSeed(),
        id,
        target,
        bounds,
        count,
        bones.size());
    ClientTest.require(
        count > 200 && bones.isEmpty(), "Insufficient or unsupported remains at " + target);
    return bounds.getCenter();
  }
}
