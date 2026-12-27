package dev.aeroscapes.clientregression;

import io.github.alittlemorecraft.endurance.ledge.LedgeClient;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.github.alittlemorecraft.endurance.rope.RopeClient;
import io.github.alittlemorecraft.endurance.rope.Ropes;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import top.theillusivec4.curios.api.CuriosApi;

final class ClimbingGearClientCase {
  private ClimbingGearClientCase() {}

  private static ItemStack gear(String id) {
    var result =
        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("endurance:" + id)));
    if (result.isEmpty()) throw new AssertionError("Unregistered climbing gear " + id);
    return result;
  }

  private static ItemStack tether(ServerPlayer player, ItemStack replacement) {
    var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
    var slot = inventory.getStacksHandler("safety_tether").orElseThrow();
    if (slot.getSlots() != 1 || !slot.getActiveStates().get(0))
      throw new AssertionError("Expected one active tether slot");
    if (replacement != null) {
      if (!replacement.isEmpty() && !slot.getStacks().isItemValid(0, replacement))
        throw new AssertionError("Tether slot rejected " + replacement);
      slot.getStacks().setStackInSlot(0, replacement);
    }
    return slot.getStacks().getStackInSlot(0);
  }

  static void add(ClientTest test) {
    EvasionDeckClientCase.createWorld(test, "climbing-gear");
    var game = test.game;
    soloPull(test);
    test.await(
        "Make a drop with a supported log",
        90,
        LedgeClientCase.server(
            test,
            p -> {
              p.stopRiding();
              p.setGameMode(GameType.SURVIVAL);
              var level = p.serverLevel();
              for (var pos : BlockPos.betweenClosed(3, 289, 3, 13, 307, 13)) {
                var block =
                    pos.getY() == 289 || pos.getY() == 301 && pos.getZ() <= 6
                        ? Blocks.STONE
                        : Blocks.AIR;
                level.setBlock(pos, block.defaultBlockState(), 2);
              }
              for (int y = 302; y < 305; y++)
                level.setBlock(new BlockPos(8, y, 8), Blocks.OAK_LOG.defaultBlockState(), 2);
              var s = StaminaReserve.get(p);
              s.setExtraStamina(0);
              s.setStamina(s.maxStamina());
              s.setDepleted(false);
              p.getInventory().selected = 0;
              p.getInventory().setItem(0, gear("climbing_rope").copyWithCount(32));
              p.getInventory().setItem(1, gear("zipline_trolley"));
              p.getInventory().setItem(2, ItemStack.EMPTY);
              p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHEARS));
              tether(p, gear("safety_tether"));
              tether(p, gear("reinforced_safety_tether"));
              p.connection.teleport(8.5, 302, 6.5, 0, 0);
              return true;
            }));
    test.await(
        "Stand near the log with rope in slot one",
        () ->
            game.player.onGround()
                && Math.abs(game.player.getY() - 302) < .02
                && game.player.getInventory().getItem(0).getCount() == 32);
    LedgeClientCase.waitForInput(test);
    test.step(
        "Pay out a rope through normal Use",
        () -> {
          game.options.setCameraType(CameraType.FIRST_PERSON);
          game.player.getInventory().selected = 0;
          game.options.keyUse.setDown(true);
          test.use();
        });
    test.await(
        "Pay out at least eight units",
        () -> game.player.getInventory().getItem(0).getCount() <= 24);
    test.step("Release Use", () -> game.options.keyUse.setDown(false));
    test.await(
        "Target the rope",
        LedgeClientCase.server(test, p -> Ropes.target(p).filter(s -> s.units() >= 8).isPresent()));
    var trolley = new GearFrames(test, "trolley-drop");
    test.step(
        "Mount on the hotbar-switch tick with offhand shears",
        () -> {
          game.player.getInventory().selected = 1;
          test.use();
        });
    test.await(
        "Slide down the rope", () -> Ropes.suspended(game.player) && game.player.getY() < 300.7);
    test.step("Switch away while riding", () -> game.player.getInventory().selected = 2);
    test.await(
        "Still riding with the trolley stored",
        LedgeClientCase.server(
            test,
            p ->
                p.getInventory().selected == 2
                    && Ropes.suspended(p)
                    && p.getY() < 299
                    && p.getOffhandItem().getDamageValue() == 0
                    && p.getInventory().getItem(1).is(gear("zipline_trolley").getItem())));
    var y = new AtomicReference<Double>();
    test.await(
        "Exhaust the rider",
        LedgeClientCase.server(
            test,
            p -> {
              y.set(p.getY());
              var stamina = StaminaReserve.get(p);
              stamina.setStamina(0);
              stamina.setDepleted(true);
              return true;
            }));
    test.await(
        "Tether catches the body and releases the hand",
        () ->
            Ropes.suspended(game.player)
                && !RopeClient.holdsRope(game.player)
                && game.player.getY() < y.get() - .3);
    test.await(
        "Wear and recovery under load",
        LedgeClientCase.server(
            test,
            p ->
                Ropes.suspended(p)
                    && tether(p, null).getDamageValue() > 0
                    && StaminaReserve.get(p).stamina() > 0));
    trolley.finish();
    var damage = new AtomicInteger();
    test.await(
        "Recover fully without taking the rope",
        LedgeClientCase.server(
            test,
            p -> {
              var stamina = StaminaReserve.get(p);
              stamina.setStamina(stamina.maxStamina());
              stamina.setDepleted(false);
              damage.set(tether(p, null).getDamageValue());
              return true;
            }));
    test.await(
        "Full stamina did not unload the tether",
        LedgeClientCase.server(
            test, p -> Ropes.suspended(p) && tether(p, null).getDamageValue() > damage.get()));
    test.await(
        "Break the last durability point",
        LedgeClientCase.server(
            test,
            p -> {
              var item = tether(p, null);
              item.setDamageValue(item.getMaxDamage() - 1);
              return true;
            }));
    test.await(
        "No hand grip was forced",
        LedgeClientCase.server(
            test,
            p ->
                !Ropes.gripping(p)
                    && tether(p, null).isEmpty()
                    && p.getInventory().getItem(1).getCount() == 1));
    test.await("Client releases suspended travel", () -> !Ropes.gripping(game.player));
    crossing(test);
  }

  // Observe the serialized route to aim at the actual moving strand, without changing solver state.
  private static CompoundTag route(ServerPlayer player, java.util.UUID id) {
    var level = player.serverLevel();
    var factory =
        new SavedData.Factory<SavedData>(
            () -> {
              throw new IllegalStateException("Missing live rope data");
            },
            (tag, lookup) -> {
              throw new IllegalStateException("Expected a loaded rope");
            });
    var data = level.getDataStorage().get(factory, "endurance_ropes");
    if (data == null) throw new IllegalStateException("No saved rope data");
    var lines =
        data.save(new CompoundTag(), level.registryAccess()).getList("lines", Tag.TAG_COMPOUND);
    for (int i = 0; i < lines.size(); i++) {
      var tag = lines.getCompound(i);
      if (id.equals(tag.getUUID("id"))) return tag;
    }
    throw new IllegalStateException("Missing live route " + id);
  }

  private static void crossing(ClientTest test) {
    var game = test.game;
    var line = new AtomicReference<java.util.UUID>();
    test.await(
        "Start above a flat crossing with exactly eight rope units",
        LedgeClientCase.server(
            test,
            p -> {
              var level = p.serverLevel();
              for (var pos : BlockPos.betweenClosed(29, 300, 4, 42, 312, 10)) {
                level.setBlock(
                    pos, (pos.getY() == 300 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
              }
              level.setBlock(new BlockPos(32, 308, 6), Blocks.STONE.defaultBlockState(), 2);
              level.setBlock(new BlockPos(32, 310, 8), Blocks.OAK_LOG.defaultBlockState(), 2);
              level.setBlock(new BlockPos(38, 302, 8), Blocks.OAK_LOG.defaultBlockState(), 2);
              p.getInventory().selected = 0;
              p.getInventory().setItem(0, gear("climbing_rope").copyWithCount(8));
              p.getInventory().setItem(1, ItemStack.EMPTY);
              p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
              p.connection.teleport(32.5, 309, 6.5, 0, 0);
              return true;
            }));
    test.await(
        "Receive upper log and rope",
        () ->
            game.player.onGround()
                && Math.abs(game.player.getY() - 309) < .01
                && game.player.getInventory().getItem(0).getCount() == 8
                && game.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(new BlockPos(32, 310, 8))
                && game.level.getBlockState(hit.getBlockPos()).is(Blocks.OAK_LOG));
    test.step(
        "Pay eight units",
        () -> {
          game.player.getInventory().selected = 0;
          game.options.keyUse.setDown(true);
          test.use();
        });
    test.await("Eight units in the line", () -> game.player.getMainHandItem().isEmpty());
    test.step("Stop feeding at the log", () -> game.options.keyUse.setDown(false));
    test.await(
        "Record the new line",
        LedgeClientCase.server(
            test,
            p -> {
              var target = Ropes.target(p);
              if (target.isEmpty() || target.get().units() != 8) return false;
              line.set(target.get().line());
              p.serverLevel().setBlock(new BlockPos(32, 308, 6), Blocks.AIR.defaultBlockState(), 2);
              p.connection.teleport(32.5, 301, 6.5, 0, 0);
              return true;
            }));
    var settle = new AtomicInteger();
    test.await("Loose end settles below the knot", () -> settle.incrementAndGet() >= 90);
    test.await(
        "Aim from the floor at the actual loose end",
        LedgeClientCase.server(
            test,
            p -> {
              var node = route(p, line.get()).getList("points", Tag.TAG_COMPOUND).getCompound(16);
              double x = node.getDouble("x"), z = node.getDouble("z") - 1.15;
              float pitch =
                  (float)
                      -Math.toDegrees(
                          Math.atan2(node.getDouble("y") - 301 - p.getEyeHeight(), 1.15));
              p.getInventory().setItem(1, gear("climbing_rope").copyWithCount(4));
              p.connection.teleport(x, 301, z, 0, pitch);
              return true;
            }));
    test.await(
        "Loose end in reach",
        () -> game.player.onGround() && game.player.getInventory().getItem(1).getCount() == 4);
    test.step("Pick up the end with an empty hand", test::use);
    test.await(
        "Carry confirmed", () -> Ropes.gripping(game.player) && !Ropes.suspended(game.player));
    test.step(
        "Select spare rope and face along the crossing",
        () -> {
          game.player.getInventory().selected = 1;
          game.player.setYRot(-90);
          game.player.setXRot(0);
        });
    var idle = new AtomicInteger();
    test.step(
        "Hold Use while standing still",
        () -> {
          game.options.keyUse.setDown(true);
          test.use();
        });
    test.await("Wait beyond the tap window", () -> idle.incrementAndGet() > 9);
    test.check(
        "No material spent while stopped",
        () -> Ropes.gripping(game.player) && game.player.getMainHandItem().getCount() == 4);
    test.step("Finish the stationary hold", () -> game.options.keyUse.setDown(false));
    var stopped = new AtomicInteger();
    test.await("Release without dropping the end", () -> stopped.incrementAndGet() > 6);
    test.check(
        "Still carrying after idle hold",
        () -> Ropes.gripping(game.player) && game.player.getMainHandItem().getCount() == 4);
    test.step(
        "Hold Use to pay rope",
        () -> {
          game.options.keyUse.setDown(true);
          test.use();
        });
    var ready = new AtomicInteger();
    test.await("Pass the tap window before walking", () -> ready.incrementAndGet() > 5);
    test.step("Walk outward while holding Use", () -> game.options.keyUp.setDown(true));
    test.await(
        "Spend exactly two units",
        () -> {
          ClientTest.require(
              Math.abs(game.player.getY() - 301) < .001,
              "The rope lifted the player off flat ground");
          if (game.player.getMainHandItem().getCount() != 2) return false;
          game.options.keyUp.setDown(false);
          game.options.keyUse.setDown(false);
          return true;
        });
    var pause = new AtomicInteger();
    test.await("Let go of Use while keeping the end", () -> pause.incrementAndGet() > 8);
    test.check(
        "Still carrying ten units",
        () -> Ropes.gripping(game.player) && game.player.getMainHandItem().getCount() == 2);
    test.step(
        "Aim at the lower log",
        () -> {
          var eye = game.player.getEyePosition();
          double dx = 38.5 - eye.x, dz = 8 - eye.z;
          game.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
          game.player.setXRot(0);
        });
    test.step("Tap Use to tie", test::use);
    test.await(
        "Ten-unit diagonal is taut and the hand is free",
        LedgeClientCase.server(
            test,
            p -> {
              var points = route(p, line.get()).getList("points", Tag.TAG_COMPOUND);
              return !Ropes.gripping(p)
                  && points.size() == 21
                  && points.getCompound(20).getBoolean("taut")
                  && p.getMainHandItem().getCount() == 2;
            }));
    test.await("Release the carried rope", () -> !Ropes.gripping(game.player));
    for (boolean first : new boolean[] {true, false}) {
      picks(test, first);
      diagonal(test, line, first, "hands");
      diagonal(test, line, first, "wrench");
      diagonal(test, line, first, "zipline_trolley");
      diagonal(test, line, first, "reinforced_zipline_trolley");
    }
    test.step("Reset camera", () -> game.options.setCameraType(CameraType.FIRST_PERSON));
    test.step(
        "Close the climbing world",
        () -> {
          game.level.disconnect();
          game.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
          game.setScreen(new TitleScreen());
        });
    test.await(
        "Finish saving the climbing world",
        180,
        () -> game.getOverlay() == null && game.level == null);
  }

  private static void soloPull(ClientTest test) {
    var game = test.game;
    test.await(
        "Build a separate two-block lip",
        90,
        LedgeClientCase.server(
            test,
            player -> {
              player.setGameMode(GameType.SURVIVAL);
              var level = player.serverLevel();
              for (var pos : BlockPos.betweenClosed(19, 293, 3, 29, 300, 13)) {
                boolean solid = pos.getY() == 293 || pos.getZ() >= 8 && pos.getY() < 296;
                level.setBlock(pos, (solid ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
              }
              restoreStamina(player);
              player.connection.teleport(24.5, 294, 7.55, 0, 0);
              return true;
            }));
    test.await(
        "Stand under the lip",
        () -> game.player.onGround() && Math.abs(game.player.getY() - 294) < .01);
    LedgeClientCase.waitForInput(test);
    var frames = new GearFrames(test, "ledge");
    test.step("Hold Jump through the catch", () -> game.options.keyJump.setDown(true));
    test.await("Catch and settle", () -> Ledges.hanging(game.player));
    test.check("Wait before showing a pull", () -> LedgeClient.indicator(game.player, 0) == null);
    test.await(
        "Start the preparation ring",
        () -> {
          var indicator = LedgeClient.indicator(game.player, 1);
          return indicator != null && indicator.preparing();
        });
    test.await(
        "Start pulling up",
        () -> {
          var indicator = LedgeClient.indicator(game.player, 1);
          return indicator != null && !indicator.preparing();
        });
    test.step("Release after committing", () -> game.options.keyJump.setDown(false));
    test.await(
        "Finish on the lip", () -> !Ledges.hanging(game.player) && game.player.getY() >= 295.99);
    frames.finish();
  }

  private static void ticks(ClientTest test, String label, int count) {
    var elapsed = new AtomicInteger();
    test.await(label, () -> elapsed.incrementAndGet() >= count);
  }

  private static void restoreStamina(ServerPlayer player) {
    var reserve = StaminaReserve.get(player);
    reserve.setStamina(reserve.maxStamina());
    reserve.setDepleted(false);
  }

  private static void belt(ClientTest test, String tier, CameraType camera) {
    var game = test.game;
    test.step(
        "Face the camera for the harness check",
        () -> {
          game.options.setCameraType(camera);
          game.player.setXRot(camera.isFirstPerson() ? 80 : 0);
        });
    ticks(test, "Stand still", 6);
    var frames =
        new GearFrames(test, tier + "belt-" + (camera.isFirstPerson() ? "first" : "third"));
    ticks(test, "Record the standing belt", 8);
    // F1 also hides the body. Suppress only the HUD for a clear second look at the buckle.
    Consumer<RenderGuiEvent.Pre> hideOverlay = event -> event.setCanceled(true);
    test.step(
        "Inspect belt without the HUD",
        () -> NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, hideOverlay));
    if (camera.isFirstPerson()) {
      inspectView(test, 0, 90);
      ticks(test, "Record idle waist motion through a full breath", 88);
    }
    test.step("Crouch", () -> game.options.keyShift.setDown(true));
    test.await("Enter crouch", () -> game.player.isCrouching());
    ticks(test, "Hold crouch", 12);
    test.step("Stand", () -> game.options.keyShift.setDown(false));
    test.await("Leave crouch", () -> !game.player.isCrouching());
    ticks(test, "Settle after crouching", 8);
    test.step("Restore overlay", () -> NeoForge.EVENT_BUS.unregister(hideOverlay));
    frames.finish();
  }

  private static void picks(ClientTest test, boolean first) {
    var game = test.game;
    String tier = first ? "" : "reinforced_";
    var pick = gear(tier + "climbing_pick");
    var wall = first ? Blocks.MOSSY_STONE_BRICKS : Blocks.DEEPSLATE;
    test.await(
        "Stand on the ledge with both picks",
        LedgeClientCase.server(
            test,
            p -> {
              for (var pos : BlockPos.betweenClosed(44, 300, 1, 54, 314, 12)) {
                var block = pos.getY() == 300 ? Blocks.STONE : pos.getZ() == 10 ? wall : Blocks.AIR;
                p.serverLevel().setBlock(pos, block.defaultBlockState(), 2);
              }
              restoreStamina(p);
              p.getInventory().setItem(2, pick.copy());
              p.setItemInHand(InteractionHand.OFF_HAND, pick.copy());
              tether(p, gear(tier + "safety_tether"));
              p.connection.teleport(49.5, 301, 5.5, 0, 0);
              return true;
            }));
    test.step("Select a pair", () -> game.player.getInventory().selected = 2);
    test.await(
        "Receive both picks on the landing",
        () ->
            game.player.getMainHandItem().is(pick.getItem())
                && game.player.getOffhandItem().is(pick.getItem())
                && game.player.onGround()
                && Math.abs(game.player.getX() - 49.5) < .05);
    belt(test, tier, CameraType.FIRST_PERSON);
    belt(test, tier, CameraType.THIRD_PERSON_FRONT);
    test.step("Return to climbing view", () -> game.options.setCameraType(CameraType.FIRST_PERSON));
    test.await(
        "Move within reach of the wall",
        LedgeClientCase.server(
            test,
            p -> {
              p.connection.teleport(49.5, 301, 9.5, 0, 0);
              return true;
            }));
    test.await(
        "Target a solid pick surface",
        () ->
            game.player.getZ() > 9
                && game.hitResult instanceof BlockHitResult hit
                && game.level.getBlockState(hit.getBlockPos()).is(wall));
    test.step("Plant both picks", test::use);
    test.await("Receive the wall grip", () -> Ropes.suspended(game.player));
    if (!first)
      test.step(
          "Observe from behind", () -> game.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    var frames = new GearFrames(test, first ? "picks-first" : "picks-third");
    ticks(test, "Settle the picks", 6);
    test.step("Climb the wall", () -> game.options.keyUp.setDown(true));
    test.await("Climb two blocks", () -> game.player.getY() > 303);
    test.step(
        "Look away while still climbing",
        () -> game.player.turn(Mth.wrapDegrees(90 - game.player.getYRot()) / .15, 0));
    test.await(
        "Follow the turn in the active camera",
        () -> Math.abs(Mth.wrapDegrees(game.gameRenderer.getMainCamera().getYRot() - 90)) < 2);
    test.await(
        "Receive the turn",
        LedgeClientCase.server(test, p -> Math.abs(Mth.wrapDegrees(p.getYRot() - 90)) < 2));
    var stopped = new AtomicReference<Vec3>();
    test.await(
        "Record the held position",
        LedgeClientCase.server(
            test,
            p -> {
              stopped.set(p.position());
              return true;
            }));
    ticks(test, "Keep trying to climb while facing away", 14);
    test.check(
        "One pick follows the view and one stays planted",
        () -> {
          var player = game.player;
          var free = RopeClient.pickFacing(player, player.getMainHandItem(), true, 1);
          var support = RopeClient.pickFacing(player, player.getOffhandItem(), false, 1);
          return free != null
              && support != null
              && Math.abs(free - 90) < 2
              && Math.abs(support) < 2;
        });
    inspectView(test, 90, 80);
    inspectView(test, 180, 0);
    inspectView(test, 180, 80);
    inspectView(test, -90, 80);
    inspectView(test, -90, 0);
    test.await(
        "Stay on the wall without travel",
        LedgeClientCase.server(
            test,
            p -> {
              ClientTest.require(
                  Ropes.suspended(p) && p.position().distanceToSqr(stopped.get()) < .0001,
                  "Continued climbing or detached while facing away");
              return true;
            }));
    test.step(
        "Face the wall again",
        () -> game.player.turn(Mth.wrapDegrees(-game.player.getYRot()) / .15, 0));
    test.await("Resume the climb", () -> game.player.getY() > stopped.get().y + 1.2);
    test.step(
        "Traverse the face",
        () -> {
          game.options.keyUp.setDown(false);
          game.options.keyRight.setDown(true);
        });
    test.await("Move sideways", () -> Math.abs(game.player.getX() - stopped.get().x) > .9);
    test.step("Stop traversing", () -> game.options.keyRight.setDown(false));
    ticks(test, "Pause on the wall", 6);
    test.step("Release the picks", test::use);
    test.await("Leave the wall", () -> !Ropes.gripping(game.player));
    frames.finish();
  }

  private static void reel(ClientTest test, String direction, boolean down) {
    test.step(
        (down ? "Hold " : "Release ") + direction,
        () ->
            Arrays.stream(test.game.options.keyMappings)
                .filter(key -> key.getName().equals("key.endurance.reel_" + direction))
                .findFirst()
                .orElseThrow()
                .setDown(down));
  }

  private static void inspectView(ClientTest test, int yaw, int pitch) {
    test.await(
        "Turn to " + yaw + ", " + pitch,
        () -> {
          var player = test.game.player;
          float dx = Mth.wrapDegrees(yaw - player.getYRot());
          float dy = pitch - player.getXRot();
          double steps = Math.max(1, Math.max(Math.abs(dx), Math.abs(dy)) / 8.);
          player.turn(dx / steps / .15, dy / steps / .15);
          return steps == 1;
        });
    ticks(test, "Record this viewing angle", 8);
    test.check(
        "Camera reached requested angle",
        () -> {
          var camera = test.game.gameRenderer.getMainCamera();
          boolean front = test.game.options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
          return Math.abs(Mth.wrapDegrees(camera.getYRot() - yaw - (front ? 180 : 0))) < 2
              && Math.abs(camera.getXRot() - (front ? -pitch : pitch)) < 2;
        });
  }

  private static void diagonal(
      ClientTest test, AtomicReference<java.util.UUID> line, boolean first, String tool) {
    var game = test.game;
    boolean hands = tool.equals("hands");
    var stack =
        switch (tool) {
          case "hands" -> ItemStack.EMPTY;
          case "wrench" ->
              new ItemStack(
                  BuiltInRegistries.ITEM
                      .getOptional(ResourceLocation.parse("create:wrench"))
                      .orElseThrow());
          default -> gear(tool);
        };
    test.step("Aim in first person", () -> game.options.setCameraType(CameraType.FIRST_PERSON));
    test.await(
        "Stand beside the tied span",
        LedgeClientCase.server(
            test,
            p -> {
              restoreStamina(p);
              p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
              p.getInventory().setItem(2, stack.copy());
              var node = route(p, line.get()).getList("points", Tag.TAG_COMPOUND).getCompound(7);
              double x = node.getDouble("x");
              double z = node.getDouble("z") - 1.4;
              p.serverLevel()
                  .setBlock(BlockPos.containing(x, 306, z), Blocks.STONE.defaultBlockState(), 2);
              float pitch =
                  (float)
                      -Math.toDegrees(
                          Math.atan2(node.getDouble("y") - 307 - p.getEyeHeight(), 1.4));
              p.connection.teleport(x, 307, z, 0, pitch);
              return true;
            }));
    test.await(
        "Receive the riding tool",
        () ->
            game.player.onGround()
                && Math.abs(game.player.getY() - 307) < .05
                && game.player.getOffhandItem().isEmpty()
                && (hands
                    ? game.player.getMainHandItem().isEmpty()
                    : game.player.getMainHandItem().is(stack.getItem())));
    test.await(
        "Sight the diagonal",
        LedgeClientCase.server(
            test, p -> Ropes.target(p).filter(s -> s.line().equals(line.get())).isPresent()));
    ticks(test, "Wait for the synced strand", 6);
    var frames = new GearFrames(test, tool + (first ? "-first" : "-third"));
    test.step("Grip the diagonal", test::use);
    test.await("Take the rope", () -> Ropes.gripping(game.player));
    test.step(
        "Watch the working grip",
        () -> {
          if (!first) game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
          game.player.setXRot(tool.contains("trolley") ? -8 : 0);
        });
    if (hands) {
      reel(test, "in", true);
      test.await(
          "Pull up along the line", () -> Ropes.suspended(game.player) && game.player.getY() > 308);
      test.check(
          "Alternate both hands on the rope",
          () ->
              RopeClient.usesHand(game.player, InteractionHand.MAIN_HAND)
                  && RopeClient.usesHand(game.player, InteractionHand.OFF_HAND));
      reel(test, "in", false);
      ticks(test, "Pause the ascent", 6);
      inspectView(test, 60, -28);
      inspectView(test, -60, 35);
      inspectView(test, 0, 0);
      reel(test, "out", true);
      test.await("Climb down the line", () -> game.player.getY() < 305);
      reel(test, "out", false);
      ticks(test, "Pause the descent", 6);
      test.step("Let go by hand", test::use);
    } else {
      test.await(
          "Descend to the lower log",
          () -> Ropes.suspended(game.player) && game.player.getY() < 303);
      test.check(
          "Use the wrench hand or both trolley grips",
          () ->
              RopeClient.usesHand(game.player, InteractionHand.MAIN_HAND)
                  && RopeClient.usesHand(game.player, InteractionHand.OFF_HAND)
                      != tool.equals("wrench"));
      if (!first)
        test.step(
            "Observe the stop from behind the rider",
            () -> game.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      ticks(test, "Observe the end stop", 10);
      inspectView(test, 60, -35);
      inspectView(test, -60, 20);
      inspectView(test, 0, 0);
      test.step("Hold Jump to release", () -> game.options.keyJump.setDown(true));
    }
    test.await("Confirm release", () -> !Ropes.gripping(game.player));
    test.step("Release Jump", () -> game.options.keyJump.setDown(false));
    frames.finish();
  }
}
