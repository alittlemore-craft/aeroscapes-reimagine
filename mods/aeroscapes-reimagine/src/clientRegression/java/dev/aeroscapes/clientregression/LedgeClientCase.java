package dev.aeroscapes.clientregression;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.alittlemorecraft.endurance.hook.HookClient;
import io.github.alittlemorecraft.endurance.hook.HookItem;
import io.github.alittlemorecraft.endurance.hook.Hooks;
import io.github.alittlemorecraft.endurance.ledge.LedgeClient;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork.Motion;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class LedgeClientCase {
  private LedgeClientCase() {}

  static void add(ClientTest test) {
    fixture(test);
    shortJump(test);
    catchEdge(test);
    var reserve = new double[1];
    test.step(
        "Read the stamina before traversing",
        () -> reserve[0] = StaminaReserve.get(test.game.player).stamina());
    capture(test, "ledge-hands.png");
    test.step(
        "View both hands from behind",
        () -> test.game.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    capture(test, "ledge-observer.png");
    for (int yaw : new int[] {35, 70, 110, 175, -175, -110, -70, -35}) {
      // Keep the camera outside the wall even when the player looks back.
      boolean front = Math.abs(yaw) > 90;
      test.step(
          "Look away from the lip at " + yaw,
          () -> {
            test.game.options.setCameraType(
                front ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            // Shoulder Surfing handles turn input before it writes the player's rotation.
            var player = test.game.player;
            player.turn(Mth.wrapDegrees(yaw - player.getYRot()) / .15, 0);
          });
      test.await(
          "Face " + yaw + " while gripping",
          () -> {
            float view = test.game.gameRenderer.getMainCamera().getYRot();
            return Ledges.hanging(test.game.player)
                && Math.abs(Mth.wrapDegrees(view - yaw - (front ? 180 : 0))) < 1;
          });
      int[] settle = new int[1];
      test.await(
          "Let the grip transfer", () -> ++settle[0] >= 8 && Ledges.hanging(test.game.player));
      capture(test, "ledge-turn-" + (yaw < 0 ? "left-" : "right-") + Math.abs(yaw) + ".png");
    }
    test.step(
        "Face the wall and try to raise a shield",
        () -> {
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          test.game.player.turn(Mth.wrapDegrees(-test.game.player.getYRot()) / .15, 0);
          test.use();
        });
    traverse(test, true);
    test.check(
        "No shield use or selection change while gripping",
        () ->
            !test.game.player.isUsingItem()
                && test.game.player.getMainHandItem().is(Items.IRON_SWORD)
                && test.game.player.getOffhandItem().is(Items.SHIELD));
    test.await(
        "Receive the stamina deduction",
        () -> StaminaReserve.get(test.game.player).stamina() < reserve[0]);
    climb(test, "first");
    returnToBase(test);
    catchEdge(test, true);
    test.step(
        "Watch the return traverse and climb from behind",
        () -> test.game.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    traverse(test, false);
    climb(test, "third");
    returnToBase(test);
    var keys = new InputConstants.Key[2];
    test.step(
        "Rebind Jump and Sneak in the disposable instance",
        () -> {
          keys[0] = test.game.options.keyJump.getKey();
          keys[1] = test.game.options.keyShift.getKey();
          test.game.options.keyJump.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J));
          test.game.options.keyShift.setKey(
              InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
          KeyMapping.resetMapping();
        });
    catchEdge(test);
    capture(test, "ledge-rebound.png");
    test.step(
        "Press the remapped Sneak key",
        () -> KeyMapping.set(test.game.options.keyShift.getKey(), true));
    test.await(
        "Leave the edge and land at its base",
        () ->
            !Ledges.hanging(test.game.player)
                && test.game.player.onGround()
                && test.game.player.getY() < 294.1);
    test.step(
        "Restore the test controls",
        () -> {
          KeyMapping.set(test.game.options.keyShift.getKey(), false);
          test.game.options.keyJump.setKey(keys[0]);
          test.game.options.keyShift.setKey(keys[1]);
          KeyMapping.resetMapping();
        });
    reel(test);
    for (boolean low : new boolean[] {true, false}) {
      fence(test, low, false);
      fence(test, low, true);
    }
  }

  private static void fence(ClientTest test, boolean low, boolean observer) {
    Motion expected = low ? Motion.VAULT : Motion.BARRIER;
    var motion =
        new MotionFrames(
            test, (low ? "vault" : "barrier") + (observer ? "-third" : "-first"), expected);
    test.await(
        "Approach a fence on level ground",
        server(
            test,
            p -> {
              var level = p.serverLevel();
              for (var pos : BlockPos.betweenClosed(7, 293, 6, 9, 297, 11)) {
                var block =
                    pos.getY() == 293
                        ? Blocks.STONE
                        : pos.getZ() == 8 && pos.getY() < (low ? 295 : 296)
                            ? Blocks.OAK_FENCE
                            : Blocks.AIR;
                level.setBlock(pos, block.defaultBlockState(), 2);
              }
              p.connection.teleport(8.5, 294, 7.85, 0, observer ? 8 : 42);
              return true;
            }));
    test.await(
        "Settle in front of the fence",
        () -> test.game.player.onGround() && Math.abs(test.game.player.getZ() - 7.85) < .01);
    waitForInput(test);
    motion.begin();
    test.step(
        "Hold Jump to cross the fence",
        () -> {
          test.game.options.setCameraType(
              observer ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
          test.game.options.keyJump.setDown(true);
        });
    test.await(
        "Start " + expected,
        () -> {
          var state = LedgeClient.state(test.game.player);
          if (state == null || state.motion() != expected) return false;
          ClientTest.require(
              Math.abs(state.hand().y - (low ? 295 : 296)) < .001,
              "Expected grip on visible fence, got " + state.hand());
          ClientTest.require(state.duration() == (low ? 15 : 33), "Fence pace changed");
          test.game.options.keyJump.setDown(false);
          return true;
        });
    test.await(
        "Land beyond the fence",
        () ->
            !Ledges.hanging(test.game.player)
                && test.game.player.onGround()
                && test.game.player.getZ() > 8.9);
    motion.finish();
  }

  private static void returnToBase(ClientTest test) {
    test.step(
        "Return to the takeoff point",
        () -> {
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          test.command("tp @s 8.5 294 7.55 0 0");
        });
    test.await(
        "Stand at the base again",
        () -> test.game.player.getY() < 294.1 && test.game.player.onGround());
    waitForInput(test);
  }

  private static void traverse(ClientTest test, boolean left) {
    var motion = new MotionFrames(test, left ? "left-first" : "right-third", false);
    motion.begin();
    test.step(
        left ? "Move left along the lip" : "Move right along the lip",
        () -> (left ? test.game.options.keyLeft : test.game.options.keyRight).setDown(true));
    test.await(
        "Travel more than one hand cycle facing south",
        () -> {
          double distance = test.game.player.getX() - 8.5;
          return (left ? distance : -distance) > 1.2 && Ledges.hanging(test.game.player);
        });
    test.step(
        "Stop traversing",
        () -> (left ? test.game.options.keyLeft : test.game.options.keyRight).setDown(false));
    motion.finish();
  }

  private static void climb(ClientTest test, String view) {
    var motion = new MotionFrames(test, "climb-" + view, true);
    motion.begin();
    test.step("Hold Jump without forward movement", () -> test.game.options.keyJump.setDown(true));
    test.await(
        "Climb onto the top",
        () ->
            !Ledges.hanging(test.game.player)
                && test.game.player.getY() >= 295.99
                && test.game.player.getZ() > 8);
    test.step("Stop holding Jump", () -> test.game.options.keyJump.setDown(false));
    test.await(
        "Land with both stacks intact",
        () ->
            test.game.player.onGround()
                && test.game.player.getMainHandItem().is(Items.IRON_SWORD)
                && test.game.player.getOffhandItem().is(Items.SHIELD));
    motion.finish();
  }

  // Read the framebuffer during movement. Wait for PNG encoding only after releasing the key.
  static final class MotionFrames implements Consumer<RenderFrameEvent.Post> {
    private final ClientTest test;
    private final String label;
    private final Motion route;
    private final boolean climb;
    private final double[] marks;
    private final AtomicInteger saved = new AtomicInteger();
    private double start;
    private int taken;
    private boolean ready;

    MotionFrames(ClientTest test, String label, boolean climb) {
      this.test = test;
      this.label = label;
      this.climb = climb;
      this.route = null;
      marks = climb ? new double[] {.25, 1, 1.65} : new double[] {.15, .53, .91};
    }

    MotionFrames(ClientTest test, String label, Motion route) {
      this.test = test;
      this.label = label;
      this.route = route;
      this.climb = false;
      marks = new double[] {.05, .30, .55};
    }

    void begin() {
      test.step(
          "Record " + label,
          () -> {
            start = climb ? test.game.player.getY() : test.game.player.getX();
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, this);
          });
    }

    private String file(int index) {
      return "ledge-" + label + "-" + (index < 0 ? "ready" : index + 1) + ".png";
    }

    private boolean needsPreparation() {
      return climb || route == Motion.ASSIST;
    }

    @Override
    public void accept(RenderFrameEvent.Post event) {
      var player = test.game.player;
      if (taken == marks.length || player == null || !Ledges.hanging(player)) return;
      float partial = test.game.gameRenderer.getMainCamera().getPartialTickTime();
      var sample = LedgeClient.pose(player, partial);
      if (sample == null || route != null && sample.motion() != route) return;
      if (needsPreparation()) {
        var indicator = LedgeClient.indicator(player, partial);
        if (indicator == null) return;
        if (route == Motion.ASSIST) {
          ClientTest.require(
              player.level().getEntity(sample.helper()) instanceof Player helper
                  && indicator.equals(LedgeClient.indicator(helper, partial)),
              "Climber and helper saw different progress");
        }
        if (indicator.preparing()) {
          if (!ready && indicator.fill() >= .3F) {
            ready = true;
            save(file(-1), indicator.fill());
          }
          return;
        }
        ClientTest.require(
            !indicator.blocked()
                && indicator.fill() == sample.progress()
                && sample.duration() == (climb ? 28 : 13),
            "HUD did not follow the lift");
      }
      var point = sample.feet();
      double distance =
          route != null ? sample.progress() : climb ? point.y - start : Math.abs(point.x - start);
      if (distance < marks[taken]) return;
      save(file(taken++), distance);
    }

    private void save(String name, double distance) {
      ClientRegression.LOG.info("Capture {} at {}", name, distance);
      Screenshot.grab(
          test.game.gameDirectory,
          name,
          test.game.getMainRenderTarget(),
          result -> saved.incrementAndGet());
    }

    void finish() {
      test.step(
          "Stop recording " + label,
          () -> {
            NeoForge.EVENT_BUS.unregister(this);
            ClientTest.require(taken == marks.length, "Only " + taken + " frames of " + label);
            ClientTest.require(!needsPreparation() || ready, "No readiness frame of " + label);
            ClientTest.require(
                LedgeClient.indicator(test.game.player, 1) == null,
                "Lingering climb indicator after " + label);
          });
      test.await(
          "Save " + label,
          30,
          () -> {
            if (saved.get() != marks.length + (ready ? 1 : 0)) return false;
            var directory = test.game.gameDirectory.toPath().resolve("screenshots");
            for (int i = ready ? -1 : 0; i < marks.length; i++)
              if (!Files.isRegularFile(directory.resolve(file(i)))) return false;
            return true;
          });
    }
  }

  private static void reel(ClientTest test) {
    var reel = new KeyMapping[1];
    var original = new InputConstants.Key[1];
    var remapped = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_KP_8);
    test.step(
        "Rebind Reel In independently of Sneak",
        () -> {
          reel[0] =
              Arrays.stream(test.game.options.keyMappings)
                  .filter(mapping -> mapping.getName().equals("key.endurance.reel_in"))
                  .findFirst()
                  .orElseThrow();
          original[0] = reel[0].getKey();
          reel[0].setKey(remapped);
          KeyMapping.resetMapping();
        });
    test.await(
        "Equip a hook below the same lip",
        server(
            test,
            p -> {
              var item =
                  BuiltInRegistries.ITEM
                      .getOptional(ResourceLocation.parse("endurance:iron_grappling_hook"))
                      .orElseThrow();
              p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
              p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
              p.connection.teleport(8.5, 294, 7.63, 0, -53);
              return true;
            }));
    test.await(
        "Aim the iron hook just below the rim",
        () ->
            test.game.player.onGround()
                && test.game.player.getMainHandItem().getItem() instanceof HookItem
                && Math.abs(test.game.player.getZ() - 7.63) < .02
                && Math.abs(test.game.player.getXRot() + 53) < 1);
    test.step("Cast the hook using the normal binding", test::use);
    test.await("The server anchor catches", server(test, Hooks::anchored));
    test.await("The client receives the chain", () -> HookClient.deployed(test.game.player));
    test.await(
        "Remove the launch platform beneath the chain",
        server(
            test,
            p -> {
              for (int z = 6; z <= 7; z++)
                p.serverLevel()
                    .setBlockAndUpdate(new BlockPos(8, 293, z), Blocks.AIR.defaultBlockState());
              return true;
            }));
    test.await(
        "Hang from a taut chain without pressing Jump",
        server(test, p -> Hooks.loadBearing(p) && !Ledges.hanging(p)));
    var motion = new MotionFrames(test, "hook", Motion.HOOK);
    motion.begin();
    test.step("Wind only the remapped reel", () -> KeyMapping.set(remapped, true));
    test.check(
        "The reel is independent of Sneak and Jump",
        () ->
            reel[0].isDown()
                && !test.game.options.keyShift.isDown()
                && !test.game.options.keyJump.isDown());
    test.await(
        "Move from the anchor into a handhold",
        () -> Ledges.hanging(test.game.player) && !HookClient.deployed(test.game.player));
    test.await(
        "Continue winding through touchdown",
        () ->
            !Ledges.hanging(test.game.player)
                && test.game.player.onGround()
                && test.game.player.getY() >= 295.99
                && test.game.player.getZ() > 8);
    motion.finish();
    test.step(
        "Restore the original reel",
        () -> {
          KeyMapping.set(remapped, false);
          reel[0].setKey(original[0]);
          KeyMapping.resetMapping();
        });
  }

  static void fixture(ClientTest test) {
    test.fixture("glider-flight");
    test.await(
        "Set up a two-block lip in a disposable world",
        90,
        server(
            test,
            player -> {
              var level = player.serverLevel();
              player.stopRiding();
              player.setGameMode(GameType.SURVIVAL);
              for (BlockPos pos : BlockPos.betweenClosed(3, 293, 3, 13, 300, 13)) {
                var block =
                    pos.getY() == 293 || pos.getZ() >= 8 && pos.getY() < 296
                        ? Blocks.STONE
                        : Blocks.AIR;
                level.setBlock(pos, block.defaultBlockState(), 2);
              }
              player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
              player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
              var stamina = StaminaReserve.get(player);
              stamina.setDepleted(false);
              stamina.setStamina(stamina.maxStamina());
              player.connection.teleport(8.5, 294, 7.55, 0, 0);
              return true;
            }));
    test.await(
        "Stand in Survival facing the lip",
        30,
        () ->
            test.game.player.onGround()
                && Math.abs(test.game.player.getY() - 294) < .01
                && test.game.player.getMainHandItem().is(Items.IRON_SWORD)
                && test.game.player.getOffhandItem().is(Items.SHIELD));
    waitForInput(test);
    test.step(
        "Use the first-person view",
        () -> test.game.options.setCameraType(CameraType.FIRST_PERSON));
  }

  // World entry can stall the render thread longer than the entire jump-to-climb window.
  static void waitForInput(ClientTest test) {
    test.await(
        "Client input ticks settle after world entry",
        120,
        new BooleanSupplier() {
          private int steady;
          private long last;

          public boolean getAsBoolean() {
            long now = System.nanoTime();
            if (now - last > 150_000_000L || test.game.screen != null) steady = 0;
            last = now;
            return ++steady >= 30;
          }
        });
  }

  private static void shortJump(ClientTest test) {
    test.step(
        "Tap Jump once on the ground",
        () -> KeyMapping.set(test.game.options.keyJump.getKey(), true));
    test.step(
        "Release Jump after one input sample",
        () -> KeyMapping.set(test.game.options.keyJump.getKey(), false));
    test.await(
        "Jump past the lip and return to the floor without grabbing",
        new BooleanSupplier() {
          private boolean rose;

          @Override
          public boolean getAsBoolean() {
            var player = test.game.player;
            ClientTest.require(!Ledges.hanging(player), "A short takeoff tap caught the lip");
            if (!player.onGround() && player.getY() > 294.8) rose = true;
            return rose && player.onGround() && player.getY() < 294.1;
          }
        });
    test.await(
        "The server also sees an ordinary landing",
        server(test, p -> !Ledges.hanging(p) && p.onGround() && p.getY() < 294.1));
  }

  static void catchEdge(ClientTest test) {
    catchEdge(test, false);
  }

  private static void catchEdge(ClientTest test, boolean secondPress) {
    test.step(
        "Jump from the floor using the current binding",
        () -> {
          ClientTest.require(test.game.player.onGround(), "Jump must start on the floor");
          KeyMapping.set(test.game.options.keyJump.getKey(), true);
        });
    // Each test step runs after player input. The first sample includes takeoff.
    var inputs = new int[1];
    test.await(
        secondPress ? "Press Jump again in the air" : "Hold Jump for four input samples",
        () -> {
          int sample = ++inputs[0];
          var jump = test.game.options.keyJump.getKey();
          if (secondPress && sample == 1) KeyMapping.set(jump, false);
          if (secondPress && sample == 2) {
            ClientTest.require(
                !test.game.player.onGround(), "Second press needs an airborne player");
            KeyMapping.set(jump, true);
          }
          if (sample < (secondPress ? 3 : 4)) {
            ClientTest.require(
                !Ledges.hanging(test.game.player), "Caught before a deliberate reach");
            return false;
          }
          KeyMapping.set(jump, false);
          return true;
        });
    test.await("Catch the lip in the air", () -> Ledges.hanging(test.game.player));
    var ticks = new int[1];
    test.await(
        "Early release leaves the character hanging",
        () -> ++ticks[0] > 6 && Ledges.hanging(test.game.player));
  }

  static BooleanSupplier server(ClientTest test, Predicate<ServerPlayer> operation) {
    return new BooleanSupplier() {
      private CompletableFuture<Boolean> pending;

      @Override
      public boolean getAsBoolean() {
        if (pending != null && !pending.isDone()) return false;
        if (pending != null && pending.join()) return true;
        var server = test.game.getSingleplayerServer();
        var id = test.game.player.getUUID();
        pending = server.submit(() -> operation.test(server.getPlayerList().getPlayer(id)));
        return false;
      }
    };
  }

  static void capture(ClientTest test, String name) {
    var completed = new AtomicBoolean();
    test.step(
        "Schedule " + name,
        () ->
            NeoForge.EVENT_BUS.addListener(
                RenderFrameEvent.Post.class,
                new Consumer<RenderFrameEvent.Post>() {
                  @Override
                  public void accept(RenderFrameEvent.Post event) {
                    if (!Ledges.hanging(test.game.player)) return;
                    NeoForge.EVENT_BUS.unregister(this);
                    Screenshot.grab(
                        test.game.gameDirectory,
                        name,
                        test.game.getMainRenderTarget(),
                        result -> completed.set(true));
                  }
                }));
    test.await(
        "Capture " + name,
        30,
        () ->
            completed.get()
                && Files.isRegularFile(
                    test.game.gameDirectory.toPath().resolve("screenshots").resolve(name)));
  }
}
