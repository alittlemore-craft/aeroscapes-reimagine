package dev.aeroscapes.clientregression;

import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.lwjgl.glfw.GLFW;

final class EvasionGeneratorClientCase {
  private static final BlockPos POS = new BlockPos(8, 292, 10);
  private static final Vec3 PLATE = Vec3.upFromBottomCenterOf(POS, 1);
  private final ClientTest test;
  private final List<String> lost = new ArrayList<>();
  private final boolean baseline =
      ModList.get()
          .getModContainerById("evasion")
          .orElseThrow()
          .getModInfo()
          .getVersion()
          .toString()
          .equals("0.1.0.alpha.7");

  private EvasionGeneratorClientCase(ClientTest test) {
    this.test = test;
  }

  static void add(ClientTest test) {
    var scenario = new EvasionGeneratorClientCase(test);
    EvasionDeckClientCase.createWorld(test, "evasion-generator");
    test.step(
        "Set a nonzero blur and first-person view",
        () -> {
          test.game.options.menuBackgroundBlurriness().set(5);
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
        });
    for (boolean advanced : new boolean[] {false, true}) scenario.tier(advanced);
    test.step(
        "All settings survive either order in one visit",
        () -> ClientTest.require(scenario.lost.isEmpty(), "Single-row commit: " + scenario.lost));
  }

  private void tier(boolean advanced) {
    String name = advanced ? "advanced_smoke_generator" : "smoke_generator";
    var original = new InputConstants.Key[1];
    test.step(
        "Choose scale and Use binding for " + name,
        () -> {
          original[0] = test.game.options.keyUse.getKey();
          if (advanced && !baseline) {
            var free =
                java.util.stream.IntStream.rangeClosed(GLFW.GLFW_KEY_F13, GLFW.GLFW_KEY_F24)
                    .mapToObj(InputConstants.Type.KEYSYM::getOrCreate)
                    .filter(
                        key ->
                            java.util.Arrays.stream(test.game.options.keyMappings)
                                .noneMatch(mapping -> mapping.getKey().equals(key)))
                    .findFirst()
                    .orElseThrow();
            test.game.options.keyUse.setKey(free);
            KeyMapping.resetMapping();
          }
          test.game.options.guiScale().set(advanced ? 3 : 2);
          test.game.resizeDisplay();
        });
    for (boolean reverse : new boolean[] {false, true}) {
      install(name, advanced, !baseline && reverse);
      open();
      if (baseline) {
        test.step(
            "Attempt two edits on the original selector",
            () -> {
              var screen = (ValueSettingsScreen) test.game.screen;
              var distance = screen.getCoordinateOfValue(0, 5);
              var radius = screen.getCoordinateOfValue(1, 4);
              var first = reverse ? radius : distance;
              var last = reverse ? distance : radius;
              screen.mouseClicked(first.x, first.y, 0);
              screen.mouseReleased(first.x, first.y, 0);
              screen.mouseClicked(last.x, last.y, 0);
              screen.mouseReleased(last.x, last.y, 0);
              release(last.x, last.y);
            });
        test.await(
            "Record actual server values on 1.5.1",
            LedgeClientCase.server(
                test,
                player -> {
                  var settings = read(player.level());
                  if (settings.distance == 3 && settings.radius == 8) return false;
                  String attempt = name + " reverse=" + reverse + " -> " + settings;
                  ClientRegression.LOG.info("Evasion settings baseline {}", attempt);
                  if (settings.distance != 5 || settings.radius != 4) lost.add(attempt);
                  return true;
                }));
        continue;
      }
      String prefix = name + (reverse ? "-powered" : "-idle");
      releaseAndCheck();
      capture(prefix + "-normal.png");
      test.step(
          "Change both scales, correct one and select Emergency",
          () -> {
            if (reverse) set(1, 4);
            set(0, 8);
            set(0, 5);
            if (!reverse) set(1, 4);
            set(2, 8);
          });
      capture(prefix + "-draft.png");
      test.check(
          "No setting was sent while editing",
          () -> read(test.game.level).equals(new Saved(3, 8, false)));
      test.step("Apply once", () -> button(true));
      test.check("Apply closes the menu", () -> test.game.screen == null);
      awaitSaved(5, 4, true);
      if (reverse) {
        test.await(
            "The rotating generator fired and started its cooldown",
            LedgeClientCase.server(
                test,
                player -> {
                  var world = player.serverLevel();
                  var tag = world.getBlockEntity(POS).saveWithoutMetadata(world.registryAccess());
                  return tag.getLong("NextBurst") > world.getGameTime();
                }));
      }
      open();
      releaseAndCheck();
      capture(prefix + "-saved.png");
      test.step(
          "Change both values and mode, then cancel",
          () -> {
            set(0, 0);
            set(1, 8);
            set(2, 0);
          });
      capture(prefix + "-endpoints.png");
      test.step(
          "Discard pending values",
          () -> {
            if (reverse) test.key(GLFW.GLFW_KEY_ESCAPE);
            else button(false);
          });
      test.check("Cancellation closes the menu", () -> test.game.screen == null);
      awaitSaved(5, 4, true);
      open();
      releaseAndCheck();
      capture(prefix + "-restored.png");
      test.step(
          "Apply a distance edit without touching the other rows",
          () -> {
            set(0, 0);
            button(true);
          });
      awaitSaved(0, 4, true);
    }
    test.step(
        "Restore Use",
        () -> {
          test.game.options.keyUse.setKey(original[0]);
          KeyMapping.resetMapping();
        });
  }

  private void install(String name, boolean advanced, boolean powered) {
    var generator = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("evasion:" + name));
    test.await(
        "Prepare a fresh " + name,
        90,
        LedgeClientCase.server(
            test,
            player -> {
              var world = player.serverLevel();
              for (var pos : BlockPos.betweenClosed(POS.offset(-2, 0, -3), POS.offset(6, 4, 1))) {
                world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
              }
              world.setBlockAndUpdate(POS.north(2), Blocks.STONE.defaultBlockState());
              world.setBlockAndUpdate(
                  POS,
                  generator
                      .defaultBlockState()
                      .setValue(BlockStateProperties.FACING, Direction.EAST));
              if (powered) {
                var tank =
                    world.getCapability(Capabilities.FluidHandler.BLOCK, POS, Direction.NORTH);
                int amount = advanced ? 8000 : 1000;
                var medium =
                    BuiltInRegistries.FLUID.get(ResourceLocation.parse("evasion:smoke_medium"));
                ClientTest.require(
                    tank != null
                        && tank.fill(
                                new FluidStack(medium, amount), IFluidHandler.FluidAction.EXECUTE)
                            == amount,
                    "Generator chamber fill failed");
                var motor =
                    BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor"));
                world.setBlockAndUpdate(
                    POS.west(),
                    motor
                        .defaultBlockState()
                        .setValue(BlockStateProperties.FACING, Direction.EAST));
              }
              player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
              player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
              player.connection.teleport(8.5, 293, 8.5, 0, 25);
              return true;
            }));
    test.await(
        "Stand by the control plate",
        90,
        () ->
            test.game.player.onGround()
                && test.game.level.getBlockState(POS).is(generator)
                && test.game.level.getBlockEntity(POS) != null
                && read(test.game.level).equals(new Saved(3, 8, false))
                && test.game.player.getMainHandItem().isEmpty()
                && test.game.player.getOffhandItem().isEmpty());
  }

  private void open() {
    // A previous click and the client block-entity replacement can share a render tick.
    int[] ready = new int[1];
    test.step(
        "Wait for a fresh Use press",
        () -> {
          test.game.options.keyUse.setDown(false);
          ready[0] = test.game.player.tickCount + 10;
        });
    test.await(
        "Aim at the real top plate",
        () -> {
          if (test.game.player.tickCount < ready[0]) return false;
          test.game.player.lookAt(EntityAnchorArgument.Anchor.EYES, PLATE);
          return test.game.hitResult instanceof BlockHitResult hit
              && hit.getBlockPos().equals(POS)
              && hit.getDirection() == Direction.UP
              && hit.getLocation().distanceTo(PLATE) < .15;
        });
    test.step(
        "Hold Use on the generator",
        () -> {
          test.game.options.keyUse.setDown(true);
          test.use();
        });
    test.await(
        "The generator settings open",
        () ->
            test.game.screen != null
                && (test.game.screen instanceof ValueSettingsScreen
                    || ClientTest.translated(
                        test.game.screen.getTitle(), "block.evasion.generator.settings.label")));
  }

  private void releaseAndCheck() {
    test.step("Release Use", () -> release(0, 0));
    test.check("Release leaves the settings open", () -> test.game.screen != null);
  }

  private void release(double x, double y) {
    var use = test.game.options.keyUse;
    use.setDown(false);
    var key = use.getKey();
    if (key.getType() == InputConstants.Type.MOUSE)
      test.game.screen.mouseReleased(x, y, key.getValue());
    else test.game.screen.keyReleased(key.getValue(), 0, 0);
  }

  private void set(int row, int step) {
    var screen = test.game.screen;
    int left = Math.max(10, (screen.width - 400) / 2);
    int x = left + 100 + Math.round((screen.width - 2 * left - 124) * step / 8F);
    int y = screen.height / 2 - 48 + (row == 0 ? 8 : row == 1 ? 19 : 38);
    screen.mouseClicked(x, y, 0);
    screen.mouseReleased(x, y, 0);
  }

  private void button(boolean apply) {
    var screen = test.game.screen;
    screen.mouseClicked(screen.width / 2 + (apply ? 52 : -69), screen.height / 2 + 52, 0);
  }

  private record Saved(int distance, int radius, boolean emergency) {}

  private static Saved read(Level world) {
    var tag = world.getBlockEntity(POS).saveWithoutMetadata(world.registryAccess());
    return new Saved(
        tag.getInt("ExhaustDistanceStep"),
        tag.getInt("SmokeRadiusStep"),
        tag.getBoolean("Emergency"));
  }

  private void awaitSaved(int distance, int radius, boolean emergency) {
    var expected = new Saved(distance, radius, emergency);
    test.await(
        "Server stored " + expected,
        LedgeClientCase.server(test, player -> read(player.level()).equals(expected)));
    test.await("Client received " + expected, () -> read(test.game.level).equals(expected));
  }

  private void capture(String name) {
    var completed = new AtomicBoolean();
    test.step(
        "Schedule " + name,
        () -> {
          var screen = test.game.screen;
          NeoForge.EVENT_BUS.addListener(
              ScreenEvent.Render.Post.class,
              new Consumer<ScreenEvent.Render.Post>() {
                @Override
                public void accept(ScreenEvent.Render.Post event) {
                  if (screen != event.getScreen()) return;
                  NeoForge.EVENT_BUS.unregister(this);
                  Screenshot.grab(
                      test.game.gameDirectory,
                      name,
                      test.game.getMainRenderTarget(),
                      ignored -> completed.set(true));
                }
              });
        });
    test.await(
        "Save " + name,
        30,
        () ->
            completed.get()
                && Files.isRegularFile(
                    test.game.gameDirectory.toPath().resolve("screenshots").resolve(name)));
  }
}
