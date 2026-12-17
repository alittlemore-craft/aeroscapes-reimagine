package dev.aeroscapes.regression;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.herobrot.tieredneo.api.ModifierUtils;
import com.herobrot.tieredneo.api.TieredNeoAPI;
import io.github.alittlemorecraft.endurance.movement.SharedStamina;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.github.alittlemorecraft.endurance.movement.glider.GliderFlight;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import xox.labvorty.weaversparadise.data.recipes.ClothcraftingRecipeInput;
import xox.labvorty.weaversparadise.init.WeaversParadiseRecipes;

final class GliderRegression {
  private GliderRegression() {}

  static void runDedicated(ServerLevel level, Path output) {
    var report = new JsonObject();
    report.addProperty("seed", level.getSeed());
    try (var session =
        TestShipPlayerSession.create(
            level,
            UUID.fromString("256a9b30-64e2-46fd-8b21-e3b8055daa69"),
            "GliderFixture",
            Vec3.atCenterOf(level.getSharedSpawnPos().above(32)),
            null)) {
      report.add("torrent_totem", GroupThreeArcheologyRegression.mobility(level, session.player));
      report.add("gliders", run(level, session.player));
    }
    try {
      Files.writeString(
          output, new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n");
    } catch (IOException failure) {
      throw new IllegalStateException("Cannot write glider fixture evidence", failure);
    }
  }

  static JsonObject run(ServerLevel level, ServerPlayer player) {
    var tiers = craftTiers(level);
    var spawn = player.position();
    var stamina = StaminaReserve.get(player);
    var basic = tiers.get(0);
    player.setItemInHand(InteractionHand.MAIN_HAND, basic);
    double previousSteering = 0;
    double previousVerticalSpeed = -1;
    double[] expectedSteering = {0.0169, 0.026, 0.0351};
    for (int tier = 0; tier < tiers.size(); tier++) {
      player.setItemInHand(InteractionHand.MAIN_HAND, tiers.get(tier).copy());
      player.setOnGround(true);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      stamina.setDepleted(false);
      stamina.setStamina(500);
      falling(player);
      player.connection.aboveGroundTickCount = 27;
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(GliderFlight.isOpen(player), "Tier did not open while in the main hand");
      require(player.connection.aboveGroundTickCount == 0, "Open flight did not reset floating");
      verifySteering(player, expectedSteering[tier]);
      require(stamina.stamina() == 497, "Base glide cost differs from three stamina per tick");
      require(
          GliderFlight.steering(player) > previousSteering
              && player.getDeltaMovement().y > previousVerticalSpeed,
          "The next tier does not steer faster and sink more slowly");
      previousSteering = GliderFlight.steering(player);
      previousVerticalSpeed = player.getDeltaMovement().y;
      require(
          !player.causeFallDamage(10, 1, player.damageSources().fall()),
          "An open glider did not protect the landing");
      player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND);
      require(!GliderFlight.isOpen(player), "Manual folding leaves a glider open");
      falling(player);
      player.connection.aboveGroundTickCount = 27;
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(!GliderFlight.isOpen(player), "Automatically reopened during a manual fold");
      require(
          player.connection.aboveGroundTickCount == 27,
          "Folded flight unexpectedly reset vanilla floating");
      player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND);
      require(GliderFlight.isOpen(player), "Manual reopening did not open the glider");
    }

    var firePos = player.blockPosition().below(2);
    var original = level.getBlockState(firePos);
    try {
      level.setBlock(
          firePos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), 2);
      player.setItemInHand(InteractionHand.MAIN_HAND, basic.copy());
      player.setOnGround(true);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y < 0, "The basic tier gained height in an updraft");
      player.setItemInHand(InteractionHand.MAIN_HAND, tiers.get(1).copy());
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y > 0, "The woven tier did not gain height in an updraft");
      level.setBlock(
          firePos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false), 2);
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y < 0, "An extinguished campfire generated lift");
    } finally {
      level.setBlock(firePos, original, 2);
    }

    verifyGeyser(level, player, firePos, tiers);
    player.setOnGround(true);
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    player.setItemInHand(InteractionHand.MAIN_HAND, basic.copy());
    stamina.setStamina(0);
    stamina.setDepleted(true);
    for (int tick = 0; tick < 24; tick++) {
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(!GliderFlight.isOpen(player), "Exhausted glider opened early");
    }
    falling(player);
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    require(GliderFlight.isOpen(player), "First emergency opening missing");
    require(
        !player.causeFallDamage(10, 1, player.damageSources().fall()),
        "An open emergency glider did not protect the landing");
    player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND);
    require(
        player.causeFallDamage(8, 1, player.damageSources().fall()),
        "A folded glider prevented ordinary fall damage");

    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    player.setPos(spawn);
    player.setDeltaMovement(Vec3.ZERO);
    player.setOnGround(true);
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    stamina.setDepleted(false);
    stamina.setStamina(stamina.maxStamina());

    var result = new JsonObject();
    result.addProperty("basic_craft_and_two_sewn_upgrades", true);
    result.addProperty("preserved_name_dye_and_reforge", true);
    result.addProperty("equal_base_cost_and_distinct_tier_flight", true);
    result.addProperty("sprint_independent_native_woven_steering", true);
    result.addProperty("only_open_gliders_reset_the_floating_counter", true);
    result.addProperty("manual_and_emergency_landing_contracts", true);
    result.addProperty("basic_sink_woven_lift_and_extinguished_campfire", true);
    result.addProperty("active_geyser_uses_owned_lift_only_while_open", true);
    return result;
  }

  private static void verifySteering(ServerPlayer player, double speed) {
    var origin = player.position();
    var velocity = player.getDeltaMovement();
    boolean sprintingBefore = player.isSprinting();
    for (boolean sprinting : new boolean[] {false, true}) {
      player.setSprinting(sprinting);
      player.setDeltaMovement(Vec3.ZERO);
      var movement = player.handleRelativeFrictionAndCalculateMovement(new Vec3(0, 0, 1), 0.91F);
      require(
          Math.abs(movement.horizontalDistance() - speed) < 0.00001,
          "Glider horizontal input differs from the tier's baseline: " + movement);
    }
    player.setSprinting(sprintingBefore);
    player.setPos(origin);
    player.setDeltaMovement(velocity);
  }

  private static void verifyGeyser(
      ServerLevel level, ServerPlayer player, BlockPos position, List<ItemStack> tiers) {
    var geyser =
        BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("rocks:geyser")).orElseThrow();
    var active = (BooleanProperty) geyser.getStateDefinition().getProperty("active");
    var initial = level.getBlockState(position);
    var floor = level.getBlockState(position.below());
    var playerPosition = player.position();
    try {
      level.setBlock(position.below(), Blocks.STONE.defaultBlockState(), 2);
      level.setBlock(position, geyser.defaultBlockState().setValue(active, true), 2);
      player.setPos(position.getX() + 0.5, position.getY() + 2.05, position.getZ() + 0.5);

      player.setItemInHand(InteractionHand.MAIN_HAND, tiers.get(0).copy());
      player.setOnGround(true);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(GliderFlight.isOpen(player), "Basic glider failed to open in the geyser column");
      require(player.getDeltaMovement().y < 0, "Basic glider gained height from a geyser");
      tickGeyser(level, position);
      require(!player.hasEffect(MobEffects.LEVITATION), "Native lift bypassed basic flight");

      player.setItemInHand(InteractionHand.MAIN_HAND, tiers.get(1).copy());
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y > 0, "Woven glider missed the active geyser's lift");
      tickGeyser(level, position);
      require(!player.hasEffect(MobEffects.LEVITATION), "Native geyser lift stacked with gliding");

      level.setBlock(position, geyser.defaultBlockState().setValue(active, false), 2);
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y < 0, "An inactive geyser generated lift");
      level.setBlock(position, geyser.defaultBlockState().setValue(active, true), 2);

      player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND);
      require(!GliderFlight.isOpen(player), "Manual folding failed over the geyser");
      tickGeyser(level, position);
      var pulse =
          Objects.requireNonNull(
              player.getEffect(MobEffects.LEVITATION), "Folding suppressed native geyser lift");
      pulse.tick(player, () -> {});
      require(pulse.getDuration() == 1, "The native folded pulse normally lasts two ticks");
      falling(player);
      player.getMainHandItem().getItem().use(level, player, InteractionHand.MAIN_HAND);
      require(GliderFlight.isOpen(player), "Can reopen above an active geyser");
      tickGeyser(level, position);
      require(
          player.getEffect(MobEffects.LEVITATION) == pulse && pulse.getDuration() == 1,
          "Opening must let the folded pulse expire without removing or refreshing it");

      player.removeEffect(MobEffects.LEVITATION);
      player.setPos(position.getX() + 0.5, position.getY() + 8.5, position.getZ() + 0.5);
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y < 0, "Geyser lift reached above its column");

      level.setBlock(
          position, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), 2);
      falling(player);
      SharedStamina.playerTick(new PlayerTickEvent.Post(player));
      require(player.getDeltaMovement().y > 0, "Campfire lift did not extend above the geyser");
    } finally {
      player.removeEffect(MobEffects.LEVITATION);
      player.setPos(playerPosition);
      level.setBlock(position, initial, 2);
      level.setBlock(position.below(), floor, 2);
    }
  }

  private static void tickGeyser(ServerLevel level, BlockPos position) {
    var entity = Objects.requireNonNull(level.getBlockEntity(position));
    var state = level.getBlockState(position);
    @SuppressWarnings("unchecked")
    var type = (BlockEntityType<BlockEntity>) entity.getType();
    var ticker = Objects.requireNonNull(state.getTicker(level, type));
    ticker.tick(level, position, state, entity);
  }

  private static List<ItemStack> craftTiers(ServerLevel level) {
    var basic =
        craft(
            level,
            3,
            3,
            List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.LEATHER),
                ItemStack.EMPTY,
                new ItemStack(Items.STICK),
                new ItemStack(Items.LEATHER),
                new ItemStack(Items.STICK),
                new ItemStack(Items.STICK),
                ItemStack.EMPTY,
                new ItemStack(Items.STICK)));
    require(basic.is(item("endurance:basic_glider").getItem()), "Basic craft differs");
    var name = Component.literal("Flight fixture");
    basic.set(DataComponents.CUSTOM_NAME, name);
    var dye = new DyedItemColor(0x3399CC, true);
    basic.set(DataComponents.DYED_COLOR, dye);
    var qualityId = ResourceLocation.parse("aeroscapes_reimagine:glider_fine");
    var quality = TieredNeoAPI.getTierAttribute(qualityId);
    require(quality != null, "Glider reforge is missing");
    ModifierUtils.applyTierToStack(basic, qualityId, quality);

    var banner = new ItemStack(Items.BLUE_BANNER);
    var layers =
        new BannerPatternLayers.Builder()
            .add(
                level
                    .registryAccess()
                    .lookupOrThrow(Registries.BANNER_PATTERN)
                    .getOrThrow(BannerPatterns.SQUARE_TOP_LEFT),
                DyeColor.WHITE)
            .build();
    banner.set(DataComponents.BANNER_PATTERNS, layers);
    basic = craft(level, 2, 1, List.of(basic, banner));
    dye = new DyedItemColor(DyeColor.BLUE.getTextureDiffuseColor() & 0xFFFFFF, true);
    var wovenCanopy =
        sew(level, List.of(item("weaversparadise:wool_cloth"), new ItemStack(Items.STRING)));
    var woven = upgrade(level, basic, wovenCanopy, new ItemStack(Items.STICK), "woven_glider");
    var reinforcedCanopy =
        sew(
            level,
            List.of(
                item("weaversparadise:wool_cloth"),
                item("weaversparadise:wool_cloth"),
                new ItemStack(Items.LEATHER)));
    var reinforced =
        upgrade(
            level,
            woven,
            reinforcedCanopy,
            item("aeroscapes_reimagine:forged_iron"),
            "reinforced_glider");
    for (var stack : List.of(woven, reinforced)) {
      require(
          name.equals(stack.get(DataComponents.CUSTOM_NAME))
              && dye.equals(stack.get(DataComponents.DYED_COLOR))
              && layers.equals(stack.get(DataComponents.BANNER_PATTERNS))
              && qualityId.equals(TieredNeoAPI.getTierId(stack)),
          "Glider upgrade lost name, dye, banner, or reforge");
    }
    for (var stack : List.of(basic, woven, reinforced)) {
      stack.remove(TieredNeoAPI.tierComponentType());
      require(!stack.isDamageableItem(), "Configured glider wear reappeared");
    }
    return List.of(basic, woven, reinforced);
  }

  private static ItemStack sew(ServerLevel level, List<ItemStack> materials) {
    var cut = craft(level, materials.size(), 1, materials);
    var input = new ClothcraftingRecipeInput(cut);
    var pattern =
        level
            .getRecipeManager()
            .getRecipeFor(WeaversParadiseRecipes.CLOTHCRAFTING_TYPE.get(), input, level)
            .orElseThrow();
    var result = pattern.value().resolve(0).orElseThrow();
    return result.result().copyWithCount(result.count());
  }

  private static ItemStack upgrade(
      ServerLevel level, ItemStack base, ItemStack canopy, ItemStack frame, String tier) {
    var input = new SmithingRecipeInput(canopy, base, frame);
    var recipe =
        level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level).orElseThrow();
    var result = recipe.value().assemble(input, level.registryAccess());
    require(result.is(item("endurance:" + tier).getItem()), "Wrong upgrade output");
    return result;
  }

  private static ItemStack craft(
      ServerLevel level, int width, int height, List<ItemStack> materials) {
    var input = CraftingInput.of(width, height, materials);
    var recipe =
        level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
    return recipe.value().assemble(input, level.registryAccess());
  }

  private static ItemStack item(String id) {
    return new ItemStack(
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
  }

  private static void falling(ServerPlayer player) {
    player.setOnGround(false);
    player.fallDistance = 4;
    player.setDeltaMovement(0, -1, 0);
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
