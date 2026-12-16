package dev.aeroscapes.clientregression;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.aeroscapes.races.AppearanceChoices;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceNetwork;
import dev.aeroscapes.races.RaceTraits;
import dev.aeroscapes.races.client.RaceClient;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import virtuoel.pehkui.api.ScaleTypes;

final class VisualCompatibilityCase {
  private static final ResourceLocation RACK =
      ResourceLocation.parse("minecolonies:blockminecoloniesrack");

  private VisualCompatibilityCase() {}

  static void add(ClientTest test) {
    test.fixture("rescue");
    test.step(
        "Raiders keep their skin layout with custom armor", () -> checkRaiderSkins(test.game));
    test.step("Pirate hats keep their own armor layout", () -> checkPirateHat(test.game));
    test.step("Bred ducks have a coat", () -> checkDuckSkin(test.game));
    test.step(
        "Prepare the scene",
        () -> {
          test.game.options.menuBackgroundBlurriness().set(5);
          test.game.options.guiScale().set(3);
          test.command("gamerule sendCommandFeedback false");
          test.command("gamemode survival");
          test.command("item replace entity @s weapon.mainhand with minecraft:air");
          test.command("item replace entity @s weapon.offhand with minecraft:air");
          test.command("fill ~-5 ~6 ~-5 ~5 ~6 ~5 minecraft:stone");
          test.command("tp @s ~ ~7 ~ 0 0");
        });
    test.check(
        "Inherited coats use compatible models and mooshrooms retain Details",
        () -> {
          var resources = test.game.getResourceManager();
          var livestock = List.of("cow", "pig", "chicken", "sheep");
          var models =
              resources.listResources(
                  "optifine/cem",
                  key ->
                      livestock.stream()
                          .anyMatch(
                              animal -> key.getPath().equals("optifine/cem/" + animal + ".jem")));
          for (String animal : livestock) {
            var key = ResourceLocation.withDefaultNamespace("optifine/cem/" + animal + ".jem");
            var expected = "file/FreshAnimations_v1.11.1_1.20+.zip";
            if (!resources.getResource(key).orElseThrow().sourcePackId().equals(expected)
                || !models.get(key).sourcePackId().equals(expected)) return false;
          }
          var mooshroom = ResourceLocation.withDefaultNamespace("optifine/cem/mooshroom.jem");
          return resources
              .getResource(mooshroom)
              .orElseThrow()
              .sourcePackId()
              .equals("file/FA+Details-v2.4.1.zip");
        });
    for (Race race : Race.values()) {
      test.step("Apply the " + race.id() + " appearance and scale", () -> selectRace(test, race));
      for (String material :
          List.of("leather", "chainmail", "iron", "golden", "diamond", "netherite")) {
        addArmorScreens(test, race, material, true);
      }
      addArmorScreens(test, race, "leather", false);
      test.step(
          "Render every registered player armor item on " + race.id(),
          () -> checkArmorCatalog(test, race));
    }
    addRack(test);
  }

  private static void checkRaiderSkins(Minecraft game) {
    var invalid = new ArrayList<ResourceLocation>();
    for (String camp : List.of("", "camp")) {
      for (String role :
          List.of(
              "barbarian",
              "archerbarbarian",
              "chiefbarbarian",
              "pirate",
              "archerpirate",
              "chiefpirate",
              "drownedpirate",
              "drownedarcherpirate",
              "drownedchiefpirate")) {
        var id = ResourceLocation.fromNamespaceAndPath("minecolonies", camp + role);
        var mob = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow().create(game.level);
        var renderer = game.getEntityRenderDispatcher().getRenderer(mob);
        if (!(renderer instanceof LivingEntityRenderer<?, ?> living)
            || !(living.getModel() instanceof HumanoidModel<?> model)
            || game.getResourceManager().getResource(renderer.getTextureLocation(mob)).isEmpty()) {
          invalid.add(id);
          continue;
        }
        var vertices = new ArmorVertices();
        model.body.render(new PoseStack(), vertices, LightTexture.FULL_BRIGHT, 0);
        // The torso occupies rows 16 through 31 of the native 64x32 skin.
        // An inflated body clips through both the inner and outer equipment layers.
        if (vertices.minV != 0.5F || vertices.maxV != 1F || vertices.halfWidth != 4F / 16F)
          invalid.add(id);
      }
    }
    ClientTest.require(invalid.isEmpty(), "Invalid raider skins: " + invalid);
  }

  private static void checkPirateHat(Minecraft game) {
    var captain =
        (Mob)
            BuiltInRegistries.ENTITY_TYPE
                .getOptional(ResourceLocation.parse("minecolonies:chiefpirate"))
                .orElseThrow()
                .create(game.level);
    var helmet = captain.getItemBySlot(EquipmentSlot.HEAD);
    var armor = (ArmorItem) helmet.getItem();
    var texture =
        ClientHooks.getArmorTexture(
            captain,
            helmet,
            armor.getMaterial().value().layers().getFirst(),
            false,
            EquipmentSlot.HEAD);
    captain.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
    captain.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
    var buffers = new HashMap<RenderType, ArmorVertices>();
    game.getEntityRenderDispatcher()
        .render(
            captain,
            0,
            0,
            0,
            0,
            0,
            new PoseStack(),
            type -> buffers.computeIfAbsent(type, ignored -> new ArmorVertices()),
            LightTexture.FULL_BRIGHT);
    var hat = buffers.get(RenderType.armorCutoutNoCull(texture));
    ClientTest.require(
        hat != null && hat.rendered && hat.maxV == 0.5F,
        "Invalid pirate hat layout for "
            + texture
            + ": "
            + (hat == null ? "no vertices" : hat.maxV));
  }

  private static void checkDuckSkin(Minecraft game) {
    var type =
        BuiltInRegistries.ENTITY_TYPE
            .getOptional(ResourceLocation.parse("fowlplay:duck"))
            .orElseThrow();
    var duck = (Mob) type.create(game.level);
    var data = new CompoundTag();
    duck.addAdditionalSaveData(data);
    data.putBoolean("domestic", true);
    duck.readAdditionalSaveData(data);
    var texture = game.getEntityRenderDispatcher().getRenderer(duck).getTextureLocation(duck);
    ClientTest.require(
        game.getResourceManager().getResource(texture).isPresent(),
        "Missing domestic duck texture: " + texture);
  }

  private static void selectRace(ClientTest test, Race race) {
    var player = test.game.player;
    var profession = Profession.BLACKSMITH;
    var character = CharacterClass.WARRIOR;
    RaceClient.accept(
        new RaceNetwork.Snapshot(
            player.getUUID(),
            race.id(),
            0,
            Race.DEFAULT_TINT,
            AppearanceChoices.NONE,
            character.id(),
            character.starters().getFirst(),
            profession.id(),
            profession.starters().getFirst(),
            "",
            true,
            false));
    ScaleTypes.WIDTH.getScaleData(player).setScale(RaceTraits.width(race));
    ScaleTypes.HEIGHT.getScaleData(player).setScale(RaceTraits.height(race));
    player.refreshDimensions();
  }

  private static void checkArmorCatalog(ClientTest test, Race race) {
    var player = test.game.player;
    var renderer = test.game.getEntityRenderDispatcher();
    var equipped = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
    for (var slot : EquipmentSlot.values()) {
      if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
        equipped.put(slot, player.getItemBySlot(slot));
        player.setItemSlot(slot, ItemStack.EMPTY);
      }
    }
    int pieces = 0;
    var missing = new ArrayList<ResourceLocation>();
    try {
      for (var item : BuiltInRegistries.ITEM) {
        if (!(item instanceof ArmorItem armor) || !equipped.containsKey(armor.getEquipmentSlot()))
          continue;
        var slot = armor.getEquipmentSlot();
        var stack = new ItemStack(item);
        player.setItemSlot(slot, stack);
        var armorLayers =
            armor.getMaterial().value().layers().stream()
                .map(
                    layer ->
                        ClientHooks.getArmorTexture(
                            player, stack, layer, slot == EquipmentSlot.LEGS, slot))
                .map(RenderType::armorCutoutNoCull)
                .toList();
        var buffers = new HashMap<RenderType, ArmorVertices>();
        renderer.render(
            player,
            0,
            0,
            0,
            0,
            0,
            new PoseStack(),
            type -> buffers.computeIfAbsent(type, ignored -> new ArmorVertices()),
            LightTexture.FULL_BRIGHT);
        player.setItemSlot(slot, ItemStack.EMPTY);
        if (armorLayers.stream()
            .map(buffers::get)
            .anyMatch(buffer -> buffer != null && buffer.rendered)) pieces++;
        else missing.add(BuiltInRegistries.ITEM.getKey(item));
      }
    } finally {
      equipped.forEach(player::setItemSlot);
    }
    ClientTest.require(pieces > 24, "The " + race.id() + " armor render omitted modded equipment");
    ClientRegression.LOG.info(
        "{} produced armor vertices for {} registered pieces", race.id(), pieces);
    if (!missing.isEmpty()) {
      ClientRegression.LOG.info("{} used no humanoid armor render pass for {}", race.id(), missing);
    }
  }

  private static void addArmorScreens(ClientTest test, Race race, String material, boolean chest) {
    test.step(
        "Equip " + material + " on " + race.id(),
        () -> {
          for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            test.command(
                "item replace entity @s armor."
                    + slot.getName()
                    + " with "
                    + armor(material, slot, chest));
          }
        });
    test.await(
        "Equipment reaches client",
        () -> {
          for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            if (!BuiltInRegistries.ITEM
                .getKey(test.game.player.getItemBySlot(slot).getItem())
                .toString()
                .equals(armor(material, slot, chest))) return false;
          }
          return true;
        });
    test.step(
        "Open the inventory", () -> KeyMapping.click(test.game.options.keyInventory.getKey()));
    test.await("Inventory appears", () -> test.screen(InventoryScreen.class));
    String file = race.id() + "-" + material + (chest ? "" : "-without-chestplate");
    captureScreen(test, file + "-inventory.png");
    test.step(
        "Close inventory and turn camera",
        () -> {
          test.game.player.closeContainer();
          test.game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
          test.game.player.setXRot(0);
        });
    test.await("Return to the world", () -> test.game.screen == null);
    captureWorld(test, file + "-world.png");
  }

  private static void addRack(ClientTest test) {
    test.step(
        "Place a rack",
        () -> {
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          var pos = rackPosition(test);
          test.command("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + RACK);
        });
    test.await(
        "Rack is present",
        () ->
            BuiltInRegistries.BLOCK
                .getKey(test.game.level.getBlockState(rackPosition(test)).getBlock())
                .equals(RACK));
    test.step(
        "Open the native rack",
        () -> {
          var pos = rackPosition(test);
          test.game.gameMode.useItemOn(
              test.game.player,
              InteractionHand.MAIN_HAND,
              new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        });
    test.await(
        "Rack screen opens",
        () -> test.screen("com.minecolonies.core.client.gui.containers.WindowRack"));
    captureScreen(test, "minecolonies-rack.png");
  }

  private static String armor(String material, EquipmentSlot slot, boolean chest) {
    if (!chest && slot == EquipmentSlot.CHEST) return "minecraft:air";
    var piece =
        switch (slot) {
          case HEAD -> "helmet";
          case CHEST -> "chestplate";
          case LEGS -> "leggings";
          case FEET -> "boots";
          default -> throw new IllegalArgumentException(slot.toString());
        };
    return "minecraft:" + material + "_" + piece;
  }

  private static BlockPos rackPosition(ClientTest test) {
    return test.game.player.blockPosition().east();
  }

  private static void captureScreen(ClientTest test, String file) {
    var captured = new AtomicBoolean();
    test.step(
        "Schedule screenshot " + file,
        () -> {
          var screen = test.game.screen;
          NeoForge.EVENT_BUS.addListener(
              ScreenEvent.Render.Post.class,
              new Consumer<ScreenEvent.Render.Post>() {
                @Override
                public void accept(ScreenEvent.Render.Post event) {
                  if (event.getScreen() != screen) return;
                  NeoForge.EVENT_BUS.unregister(this);
                  screenshot(test, file);
                  captured.set(true);
                }
              });
        });
    test.await("Draw screenshot " + file, captured::get);
  }

  private static void captureWorld(ClientTest test, String file) {
    var captured = new AtomicBoolean();
    test.step(
        "Schedule screenshot " + file,
        () ->
            NeoForge.EVENT_BUS.addListener(
                RenderFrameEvent.Post.class,
                new Consumer<RenderFrameEvent.Post>() {
                  @Override
                  public void accept(RenderFrameEvent.Post event) {
                    if (test.game.screen != null) return;
                    NeoForge.EVENT_BUS.unregister(this);
                    screenshot(test, file);
                    captured.set(true);
                  }
                }));
    test.await("Draw screenshot " + file, captured::get);
  }

  private static void screenshot(ClientTest test, String file) {
    Screenshot.grab(
        test.game.gameDirectory,
        file,
        test.game.getMainRenderTarget(),
        message -> ClientRegression.LOG.info("{}", message.getString()));
  }

  private static final class ArmorVertices implements VertexConsumer {
    private boolean rendered;
    private float halfWidth;
    private float minV = 1F;
    private float maxV;

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
      rendered = true;
      halfWidth = Math.max(halfWidth, Math.abs(x));
      return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
      return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
      minV = Math.min(minV, v);
      maxV = Math.max(maxV, v);
      return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
      return this;
    }
  }
}
