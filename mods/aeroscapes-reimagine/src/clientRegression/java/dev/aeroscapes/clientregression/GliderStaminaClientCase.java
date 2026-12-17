package dev.aeroscapes.clientregression;

import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.github.alittlemorecraft.endurance.movement.glider.GliderFlight;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class GliderStaminaClientCase {
  private static final Set<String> GLIDERS =
      Set.of("basic_glider", "woven_glider", "reinforced_glider");
  private static final Set<String> CANOPIES =
      Set.of("woven_glider_canopy", "reinforced_glider_canopy");
  private static final Set<String> DRINKS =
      Set.of(
          "energizing_mixture",
          "energizing_elixir_1",
          "energizing_elixir_2",
          "energizing_elixir_3",
          "enduring_mixture",
          "enduring_elixir_1",
          "enduring_elixir_2",
          "enduring_elixir_3");

  private GliderStaminaClientCase() {}

  static void add(ClientTest test) {
    test.fixture("glider-flight");
    verifyCreativeInventory(test);
    gallery(test);
    sprintOutOfThermal(test);
    test.step(
        "Return to the platform for the elixir", () -> test.command("tp @s 2.5 306 2.5 18 0"));
    test.await("Land before drinking the elixir", 35, () -> test.game.player.onGround());
    test.step(
        "Restore the ordinary fall-damage rule", () -> test.command("gamerule fallDamage true"));
    verifyTemporaryReserveAcrossDimensions(test);
  }

  private static void verifyCreativeInventory(ClientTest test) {
    test.step("Enter Creative mode", () -> test.command("gamemode creative"));
    test.await("Wait for Creative mode", () -> test.game.player.isCreative());
    test.step(
        "Open the actual Creative inventory",
        () -> KeyMapping.click(test.game.options.keyInventory.getKey()));
    test.await(
        "Wait for the Creative inventory", () -> test.screen(CreativeModeInventoryScreen.class));
    test.check(
        "All gliders can be taken from Tools and Utilities",
        () -> tabContains(CreativeModeTabs.TOOLS_AND_UTILITIES, GLIDERS));
    test.check(
        "Both canopies can be taken from Ingredients",
        () -> tabContains(CreativeModeTabs.INGREDIENTS, CANOPIES));
    test.check(
        "The eight stamina recipes can be found in Food and Drinks",
        () -> tabContains(CreativeModeTabs.FOOD_AND_DRINKS, DRINKS));
    test.check(
        "The Creative search tab indexes all 13 new items",
        () ->
            tabContains(CreativeModeTabs.SEARCH, GLIDERS)
                && tabContains(CreativeModeTabs.SEARCH, CANOPIES)
                && tabContains(CreativeModeTabs.SEARCH, DRINKS));
    test.step("Close the Creative inventory", () -> test.key(GLFW.GLFW_KEY_ESCAPE));
    test.await("Return to the world from Creative inventory", () -> test.game.screen == null);
    test.step(
        "Return to Survival for the movement scenarios", () -> test.command("gamemode survival"));
    test.await(
        "Survival flight rules have taken effect",
        35,
        () -> !test.game.player.isCreative() && !test.game.player.getAbilities().flying);
  }

  private static boolean tabContains(ResourceKey<CreativeModeTab> tab, Set<String> expected) {
    var found =
        BuiltInRegistries.CREATIVE_MODE_TAB.get(tab).getDisplayItems().stream()
            .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()))
            .filter(id -> id.getNamespace().equals("endurance"))
            .map(ResourceLocation::getPath)
            .collect(Collectors.toSet());
    return found.containsAll(expected);
  }

  private static void gallery(ClientTest test) {
    test.step(
        "Lay out the three tiers in the hotbar",
        () -> {
          test.command("gamerule sendCommandFeedback false");
          test.command("gamemode survival");
          test.command("gamerule fallDamage false");
          test.command("effect give @s minecraft:instant_health 1 1 true");
          test.command("gamerule announceAdvancements false");
          test.game.gui.getChat().clearMessages(false);
          test.command("setblock 2 305 2 minecraft:spruce_planks");
          test.command("tp @s 2.5 306 2.5 18 0");
          test.command("item replace entity @s hotbar.0 with endurance:basic_glider");
          test.command("item replace entity @s hotbar.1 with endurance:woven_glider");
          test.command("item replace entity @s hotbar.2 with endurance:reinforced_glider");
          test.command("item replace entity @s weapon.offhand with minecraft:shield");
          int slot = 0;
          for (var id : new TreeSet<>(CANOPIES)) {
            test.command("item replace entity @s inventory." + slot++ + " with endurance:" + id);
          }
          for (var id : new TreeSet<>(DRINKS)) {
            test.command("item replace entity @s inventory." + slot++ + " with endurance:" + id);
          }
        });
    test.await(
        "The three registered gliders are adjacent in the hotbar",
        40,
        () ->
            heldAt(test, 0, "basic") && heldAt(test, 1, "woven") && heldAt(test, 2, "reinforced"));
    test.step(
        "Open the inventory", () -> KeyMapping.click(test.game.options.keyInventory.getKey()));
    test.await("Inventory shows the three icons", () -> test.screen(InventoryScreen.class));
    captureFrame(test, "gallery-inventory.png", () -> test.screen(InventoryScreen.class));
    test.step("Close the inventory", () -> test.key(GLFW.GLFW_KEY_ESCAPE));
    galleryTier(test, "basic", 0, HumanoidArm.RIGHT);
    galleryTier(test, "woven", 1, HumanoidArm.RIGHT);
    galleryTier(test, "reinforced", 2, HumanoidArm.LEFT);
  }

  private static void galleryTier(ClientTest test, String name, int slot, HumanoidArm arm) {
    test.step(
        "Prepare " + name + " at the shared departure point",
        () -> {
          test.game.options.mainHand().set(arm);
          test.game.options.broadcastOptions();
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          test.game.player.getInventory().selected = slot;
          test.game.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
          test.command("tp @s 2.5 306 2.5 18 0");
        });
    test.await(
        "Refill on the departure platform with the " + name + " glider folded",
        45,
        () ->
            test.game.player.onGround()
                && test.game.player.getMainArm() == arm
                && StaminaReserve.get(test.game.player).stamina() >= 350);
    captureFrame(test, "gallery-" + name + "-held.png", () -> test.game.player.onGround());
    var startingReserve = new double[1];
    test.step(
        "Step into the fall",
        () -> {
          startingReserve[0] = StaminaReserve.get(test.game.player).stamina();
          test.command("tp @s 12 316 7 18 0");
        });
    test.await(
        "The " + name + " canopy opens and spends stamina",
        40,
        () ->
            GliderFlight.isOpen(test.game.player)
                && StaminaReserve.get(test.game.player).stamina() < startingReserve[0]);
    measureSink(
        test,
        name,
        switch (slot) {
          case 0 -> 0.10;
          case 1 -> 0.05;
          default -> 0.025;
        });
    capture(test, "gallery-" + name + "-level.png", true);
    test.step("Look up at the underside", () -> pitch(test, -63));
    capture(test, "gallery-" + name + "-up.png", true);
    test.step(
        "View both hands from in front",
        () -> {
          pitch(test, 0);
          test.game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
    capture(test, "gallery-" + name + "-front.png", true);
    if (slot == 1) {
      test.step(
          "Look down toward the landing and swing in the air",
          () -> {
            pitch(test, 33);
            KeyMapping.click(test.game.options.keyAttack.getKey());
          });
      capture(test, "gallery-woven-landing-aim.png", true);
    }
    test.step(
        "View the wing and the player from behind",
        () -> {
          pitch(test, 7);
          test.game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
    capture(test, "gallery-" + name + "-rear.png", true);
    test.step("Release the control bar and fold during descent", test::use);
    test.await(
        "The " + name + " glider folded in the air",
        35,
        () -> !GliderFlight.isOpen(test.game.player) && !test.game.player.onGround());
    capture(test, "gallery-" + name + "-fall-third-person.png", false);
    test.step(
        "Return to the first-person fall",
        () -> test.game.options.setCameraType(CameraType.FIRST_PERSON));
    capture(test, "gallery-" + name + "-fall-first-person.png", false);
  }

  private static void measureSink(ClientTest test, String name, double expected) {
    var start = new double[2];
    test.step(
        "Start measuring the actual descent of " + name,
        () -> {
          start[0] = test.game.player.tickCount;
          start[1] = test.game.player.getY();
        });
    test.await(
        "The " + name + " glider descends at its own rate for 30 client ticks",
        90,
        () -> {
          var player = test.game.player;
          ClientTest.require(GliderFlight.isOpen(player), name + " folded during steady descent");
          int ticks = player.tickCount - (int) start[0];
          if (ticks < 30) return false;
          double sink = (start[1] - player.getY()) / ticks;
          ClientRegression.LOG.info(
              "Measured {} descent: {} blocks per tick across {} ticks", name, sink, ticks);
          ClientTest.require(
              Math.abs(sink - expected) < 0.008,
              name + " descended at " + sink + " instead of " + expected);
          return true;
        });
  }

  private static void sprintOutOfThermal(ClientTest test) {
    test.step(
        "Place a lit campfire below an empty flight path",
        () -> {
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          test.game.player.getInventory().selected = 1;
          test.game.getConnection().send(new ServerboundSetCarriedItemPacket(1));
          test.command("tp @s 2.5 306 2.5 0 0");
          test.command("setblock 32 304 32 minecraft:stone");
          test.command("setblock 32 305 32 minecraft:campfire[lit=true]");
        });
    test.await(
        "The woven glider has reset on the departure block",
        () -> test.game.player.onGround() && !GliderFlight.isOpen(test.game.player));
    test.step(
        "Start a fall into the real campfire plume", () -> test.command("tp @s 32.5 311 32.5 0 0"));
    var previousY = new double[] {Double.NaN};
    test.await(
        "The open woven glider is rising in the plume",
        75,
        () -> {
          var player = test.game.player;
          double displacement = player.getY() - previousY[0];
          previousY[0] = player.getY();
          return GliderFlight.isOpen(player) && displacement > 0.015 && displacement < 0.30;
        });
    var lastTick = new int[1];
    var maximumDrop = new double[1];
    test.step(
        "Press the actual Sprint and Forward bindings while rising",
        () -> {
          lastTick[0] = test.game.player.tickCount;
          previousY[0] = test.game.player.getY();
          test.game.options.keyUp.setDown(true);
          test.game.options.keySprint.setDown(true);
        });
    var heldSprint = new AtomicBoolean();
    test.await(
        "Sprint across the edge of the plume without folding or dropping",
        75,
        () -> {
          var player = test.game.player;
          ClientTest.require(
              GliderFlight.isOpen(player), "The glider folded while leaving the plume");
          heldSprint.set(heldSprint.get() || player.isSprinting());
          int elapsed = player.tickCount - lastTick[0];
          if (elapsed > 0) {
            double drop = (previousY[0] - player.getY()) / elapsed;
            maximumDrop[0] = Math.max(maximumDrop[0], drop);
            ClientTest.require(drop < 0.065, "Unexpected drop while leaving the plume: " + drop);
            lastTick[0] = player.tickCount;
            previousY[0] = player.getY();
          }
          if (player.getZ() < 39.5) return false;
          ClientRegression.LOG.info(
              "Campfire sprint exit maximum descent: {} blocks per tick", maximumDrop[0]);
          return true;
        });
    test.step(
        "Release Sprint and Forward",
        () -> {
          test.game.options.keyUp.setDown(false);
          test.game.options.keySprint.setDown(false);
        });
    test.check("Sprint was active during the campfire exit", heldSprint::get);
    capture(test, "campfire-sprint-exit.png", true);
  }

  private static boolean heldAt(ClientTest test, int slot, String name) {
    return ResourceLocation.fromNamespaceAndPath("endurance", name + "_glider")
        .equals(
            BuiltInRegistries.ITEM.getKey(test.game.player.getInventory().getItem(slot).getItem()));
  }

  private static void pitch(ClientTest test, float angle) {
    test.game.player.setXRot(angle);
    test.game.player.xRotO = angle;
  }

  private static void verifyTemporaryReserveAcrossDimensions(ClientTest test) {
    var beforeTravel = new AtomicReference<LocalPlayer>();
    var elixir = ResourceLocation.fromNamespaceAndPath("endurance", "enduring_elixir_1");
    test.step(
        "Equip an enduring elixir in the first hotbar slot",
        () -> {
          test.game.player.getInventory().selected = 0;
          test.game.getConnection().send(new ServerboundSetCarriedItemPacket(0));
          test.command("item replace entity @s hotbar.0 with " + elixir);
        });
    test.await(
        "The player received the elixir",
        () ->
            elixir.equals(
                BuiltInRegistries.ITEM.getKey(test.game.player.getMainHandItem().getItem())));
    test.step(
        "Drink the elixir through the Use binding",
        () -> {
          var use = test.game.options.keyUse;
          use.setDown(true);
          KeyMapping.click(use.getKey());
        });
    test.await(
        "The HUD reserve contains the first elixir's 500 temporary stamina",
        () -> StaminaReserve.get(test.game.player).extraStamina() == 500);
    test.step(
        "Change dimension with an unchanged temporary reserve",
        () -> {
          test.game.options.keyUse.setDown(false);
          beforeTravel.set(test.game.player);
          test.command("execute in minecraft:the_nether run tp @s 0 150 0");
        });
    test.await(
        "The new client player displays the same temporary reserve",
        90,
        () ->
            test.game.player != null
                && test.game.player != beforeTravel.get()
                && test.game.player.level().dimension() == Level.NETHER
                && StaminaReserve.get(test.game.player).extraStamina() == 500);
    test.step(
        "Return to the Overworld",
        () -> test.command("execute in minecraft:overworld run tp @s 0 280 0"));
    test.await(
        "Rejoin the Overworld",
        90,
        () -> test.game.player != null && test.game.player.level().dimension() == Level.OVERWORLD);
  }

  private static void capture(ClientTest test, String name, boolean open) {
    captureFrame(
        test,
        name,
        () -> test.game.screen == null && GliderFlight.isOpen(test.game.player) == open);
  }

  private static void captureFrame(ClientTest test, String name, BooleanSupplier ready) {
    var completed = new AtomicBoolean();
    test.step(
        "Schedule a rendered frame for " + name,
        () ->
            NeoForge.EVENT_BUS.addListener(
                RenderFrameEvent.Post.class,
                new Consumer<RenderFrameEvent.Post>() {
                  @Override
                  public void accept(RenderFrameEvent.Post event) {
                    if (!ready.getAsBoolean()) return;
                    NeoForge.EVENT_BUS.unregister(this);
                    Screenshot.grab(
                        test.game.gameDirectory,
                        name,
                        test.game.getMainRenderTarget(),
                        result -> {
                          ClientRegression.LOG.info("{}", result.getString());
                          completed.set(true);
                        });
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
