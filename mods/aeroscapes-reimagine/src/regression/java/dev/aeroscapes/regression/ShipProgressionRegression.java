package dev.aeroscapes.regression;

import com.herobrot.tieredneo.api.TieredNeoAPI;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.aeroscapes.equipment.workshop.ManualForgeAnvil;
import dev.aeroscapes.equipment.workshop.WorkshopManufacture;
import harmonised.pmmo.api.APIUtils;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Tests selected loaded survival recipes and loot in a disposable server. */
@EventBusSubscriber(modid = "aeroscapes_regression", value = Dist.DEDICATED_SERVER)
public final class ShipProgressionRegression {
  private ShipProgressionRegression() {}

  @SubscribeEvent
  public static void onStarted(ServerStartedEvent event) {
    if (!Boolean.getBoolean("aeroscapes.regression.shipProgression")) return;
    ServerLevel level = event.getServer().overworld();
    verifyLoot(level);
    verifyFieldGuide(level);
    verifyToolRecipes(level);
    verifyCopperHook(level);
    verifyHigherHooks(level);
    smelt(level, "minecraft:raw_iron", "minecraft:iron_ingot");
    smelt(level, "minecraft:raw_copper", "minecraft:copper_ingot");
    smelt(level, "create:raw_zinc", "create:zinc_ingot");
    processingData(
        level,
        "create:pressing/iron_ingot",
        "create:pressing",
        "create:iron_sheet",
        1,
        "minecraft:iron_ingot");
    processingData(
        level,
        "create:mixing/brass_ingot",
        "create:mixing",
        "create:brass_ingot",
        2,
        "minecraft:copper_ingot",
        "create:zinc_ingot");
    orderedProcessingData(
        level,
        "create:item_application/andesite_casing_from_log",
        "create:andesite_casing",
        "minecraft:stripped_oak_log",
        "create:andesite_alloy");
    orderedProcessingData(
        level,
        "create:item_application/brass_casing_from_log",
        "create:brass_casing",
        "minecraft:stripped_oak_log",
        "create:brass_ingot");
    craft(level, 1, "minecraft:oak_planks", 4, "minecraft:oak_log");
    craft(level, 1, "minecraft:stick", 4, "minecraft:oak_planks", "minecraft:oak_planks");
    craft(level, 1, "minecraft:iron_nugget", 9, "minecraft:iron_ingot");
    processingData(
        level,
        "minecraft:bucket",
        "overgeared:forging",
        "minecraft:bucket",
        1,
        "minecraft:iron_ingot",
        "",
        "minecraft:iron_ingot",
        "",
        "minecraft:iron_ingot",
        "");
    craft(
        level,
        3,
        "minecraft:furnace",
        1,
        "minecraft:cobblestone",
        "minecraft:cobblestone",
        "minecraft:cobblestone",
        "minecraft:cobblestone",
        "",
        "minecraft:cobblestone",
        "minecraft:cobblestone",
        "minecraft:cobblestone",
        "minecraft:cobblestone");
    craft(
        level,
        2,
        "create:andesite_alloy",
        1,
        "minecraft:iron_nugget",
        "minecraft:andesite",
        "minecraft:andesite",
        "minecraft:iron_nugget");
    craft(level, 1, "create:shaft", 8, "create:andesite_alloy", "create:andesite_alloy");
    craft(level, 2, "create:cogwheel", 1, "create:shaft", "minecraft:oak_planks");
    craft(
        level,
        3,
        "create:water_wheel",
        1,
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "create:shaft",
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "minecraft:oak_planks");
    craft(
        level,
        3,
        "create:basin",
        1,
        "create:andesite_alloy",
        "",
        "create:andesite_alloy",
        "create:andesite_alloy",
        "create:andesite_alloy",
        "create:andesite_alloy");
    craft(
        level,
        3,
        "create:whisk",
        1,
        "",
        "create:andesite_alloy",
        "",
        "create:iron_sheet",
        "create:andesite_alloy",
        "create:iron_sheet",
        "create:iron_sheet",
        "create:iron_sheet",
        "create:iron_sheet");
    craft(
        level,
        1,
        "create:mechanical_mixer",
        1,
        "create:cogwheel",
        "create:andesite_casing",
        "create:whisk");
    craft(
        level,
        3,
        "create:mechanical_saw",
        1,
        "",
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "minecraft:iron_ingot",
        "create:iron_sheet",
        "",
        "create:andesite_casing",
        "");
    craft(
        level,
        3,
        "create:propeller",
        1,
        "",
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "create:andesite_alloy",
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "");
    craft(
        level,
        3,
        "create:empty_blaze_burner",
        1,
        "",
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "minecraft:netherrack",
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "");
    craft(
        level,
        2,
        "create:super_glue",
        1,
        "minecraft:slime_ball",
        "create:iron_sheet",
        "minecraft:iron_nugget",
        "minecraft:slime_ball");
    craft(
        level,
        3,
        "create:large_cogwheel",
        1,
        "create:shaft",
        "minecraft:oak_planks",
        "minecraft:oak_planks");
    craft(
        level,
        1,
        "create:mechanical_press",
        1,
        "create:shaft",
        "create:andesite_casing",
        "minecraft:iron_block");
    craft(
        level,
        2,
        "aeronautics:white_envelope",
        4,
        "minecraft:white_wool",
        "minecraft:stick",
        "minecraft:stick",
        "minecraft:white_wool");
    craft(
        level,
        3,
        "simulated:physics_assembler",
        1,
        "",
        "minecraft:lever",
        "",
        "create:andesite_alloy",
        "create:andesite_casing",
        "create:andesite_alloy");
    craft(
        level,
        1,
        "simulated:steering_wheel",
        1,
        "create:large_cogwheel",
        "create:andesite_casing",
        "create:shaft");
    craft(
        level,
        1,
        "aeronautics:propeller_bearing",
        1,
        "minecraft:oak_slab",
        "create:iron_sheet",
        "create:brass_casing");
    craft(
        level,
        3,
        "aeronautics:adjustable_burner",
        1,
        "create:iron_sheet",
        "",
        "create:iron_sheet",
        "create:iron_sheet",
        "minecraft:coal_block",
        "create:iron_sheet",
        "create:andesite_alloy",
        "minecraft:redstone",
        "create:andesite_alloy");
    craft(
        level,
        1,
        "simulated:red_portable_engine",
        1,
        "create:iron_sheet",
        "simulated:engine_assembly",
        "minecraft:blast_furnace");
    sampleNaturalResources(level);
    ShipMachineRegression.start(level);
  }

  private static Item item(String id) {
    ResourceLocation key = ResourceLocation.parse(id);
    if (!BuiltInRegistries.ITEM.containsKey(key))
      throw new IllegalStateException("Missing item " + id);
    return BuiltInRegistries.ITEM.get(key);
  }

  private static ItemStack stack(String id) {
    return id.isEmpty() ? ItemStack.EMPTY : new ItemStack(item(id));
  }

  private static void verifyFieldGuide(ServerLevel level) {
    var input = CraftingInput.of(2, 1, List.of(stack("minecraft:paper"), stack("minecraft:stick")));
    var server = level.getServer();
    var guideId = ResourceLocation.parse("aeroscapes_reimagine:field_guide");
    var recipe =
        server
            .getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, input, level)
            .orElseThrow(() -> new IllegalStateException("Field guide has no replacement recipe"));
    var stack = recipe.value().assemble(input, level.registryAccess());
    var component =
        BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse("modonomicon:book_id"));
    if (!recipe.id().equals(guideId)
        || !stack.is(item("modonomicon:modonomicon"))
        || stack.getCount() != 1
        || component == null
        || !guideId.equals(stack.get(component))
        || recipe.value().getRemainingItems(input).stream().anyMatch(item -> !item.isEmpty()))
      throw new IllegalStateException("Field guide recipe loses its book id or has a collision");
    var starter = ResourceLocation.parse("aeroscapes_reimagine:guide/field_guide");
    if (server.getAdvancements().get(starter) == null)
      throw new IllegalStateException("Field guide no longer has its first-log recipe unlock");
  }

  private static void verifyToolRecipes(ServerLevel level) {
    craft(
        level,
        3,
        "minecraft:wooden_pickaxe",
        1,
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "minecraft:oak_planks",
        "",
        "minecraft:stick",
        "",
        "",
        "minecraft:stick",
        "");
    processingData(
        level,
        "overgeared:stone_pickaxe_head",
        "overgeared:rock_knapping",
        "overgeared:stone_pickaxe_head",
        1);
    craft(
        level, 2, "minecraft:stone_pickaxe", 1, "overgeared:stone_pickaxe_head", "minecraft:stick");
    craft(
        level,
        3,
        "overgeared:copper_smithing_hammer",
        1,
        "",
        "minecraft:copper_ingot",
        "",
        "",
        "minecraft:stick",
        "minecraft:copper_ingot",
        "minecraft:stick",
        "",
        "");
    craft(
        level,
        3,
        "overgeared:wooden_tongs",
        1,
        "",
        "minecraft:stick",
        "",
        "minecraft:stick",
        "minecraft:stick",
        "minecraft:stick",
        "",
        "minecraft:stick",
        "");
    smelt(level, "minecraft:copper_ingot", "overgeared:heated_copper_ingot");
    craft(
        level,
        3,
        "minecraft:blast_furnace",
        1,
        "minecraft:iron_ingot",
        "minecraft:iron_ingot",
        "minecraft:iron_ingot",
        "minecraft:iron_ingot",
        "minecraft:furnace",
        "minecraft:iron_ingot",
        "minecraft:smooth_stone",
        "minecraft:smooth_stone",
        "minecraft:smooth_stone");
    cooking(level, RecipeType.BLASTING, "minecraft:raw_iron", "overgeared:heated_iron_ingot");
    cooking(level, RecipeType.BLASTING, "minecraft:iron_ingot", "overgeared:heated_iron_ingot");
    for (String material : List.of("copper", "iron")) {
      String head = "overgeared:" + material + "_pickaxe_head";
      String heated = "overgeared:heated_" + material + "_ingot";
      processingData(level, head, "overgeared:forging", head, 1, heated, heated, heated);
      boolean starter = material.equals("copper");
      String pickaxe = starter ? "overgeared:copper_pickaxe" : "minecraft:iron_pickaxe";
      craft(level, 2, pickaxe, 1, head, "minecraft:stick");
      if (WorkshopManufacture.allowed(null, stack(head), true) != starter
          || WorkshopManufacture.allowed(null, stack(pickaxe), false) != starter)
        throw new IllegalStateException("Unexpected manufacturing talent gate for " + pickaxe);
    }
  }

  private static void verifyCopperHook(ServerLevel level) {
    ItemStack ironChain = craftChain(level, "minecraft:iron");
    ItemStack zincChain = craftChain(level, "create:zinc");
    String head = "endurance:copper_hook_head";
    String hook = "endurance:copper_grappling_hook";
    String blank = "aeroscapes_reimagine:forged_copper";
    String ingot = "minecraft:copper_ingot";
    String copperNugget = "overgeared:copper_nugget";
    rejectCraft(level, head, craftingInput(2, ingot, ingot, copperNugget, ingot));
    rejectCraft(level, head, craftingInput(3, "", ingot, "", ingot, "minecraft:flint", ingot));
    rejectCraft(level, head, craftingInput(2, blank, blank, "minecraft:iron_nugget", blank));
    rejectCraft(
        level, "endurance:grappling_hook_handle", handleInput(stack("farmersdelight:rope")));
    rejectCraft(
        level,
        hook,
        craftingInput(3, "", "", head, "", "minecraft:chain", "", "minecraft:stick", "", ""));
    if (!WorkshopManufacture.allowed(null, stack(hook), false)
        || !WorkshopManufacture.finishedEquipment(stack(hook)))
      throw new IllegalStateException("Copper hook must be ungated finished equipment");

    BlockPos position = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 16);
    BlockState original = level.getBlockState(position);
    try (var session =
        TestShipPlayerSession.create(
            level,
            UUID.randomUUID(),
            "CopperHook",
            Vec3.atBottomCenterOf(position.above()),
            null)) {
      ServerPlayer player = session.player;
      ProgressionRegression.listPlayer(level, player, true);
      try {
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        ItemStack blanks = selectCopperBlanks(level, position, player);
        level.setBlockAndUpdate(position, Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu =
            new CraftingMenu(
                2, player.getInventory(), ContainerLevelAccess.create(level, position));
        player.containerMenu = menu;
        for (var chain : List.of(ironChain, zincChain)) {
          ItemStack nugget = stack(chain == ironChain ? copperNugget : "create:copper_nugget");
          ItemStack handle =
              takeEnduranceCraft(player, menu, "grappling_hook_handle", handleInput(chain));
          ItemStack headStack =
              takeEnduranceCraft(
                  player,
                  menu,
                  "copper_hook_head",
                  CraftingInput.of(
                      2, 2, List.of(blanks.split(1), blanks.split(1), nugget, blanks.split(1))));
          long practice = APIUtils.getXp("smithing", player);
          var finished =
              takeEnduranceCraft(
                  player,
                  menu,
                  "copper_grappling_hook",
                  CraftingInput.of(2, 1, List.of(headStack, handle)));
          if (!finished.isDamageableItem() || finished.getDamageValue() != 0)
            throw new IllegalStateException(
                "Crafted copper hook durability should start undamaged, got "
                    + finished.getDamageValue()
                    + " of "
                    + finished.getMaxDamage());
          if (!finished.has(TieredNeoAPI.tierComponentType()))
            throw new IllegalStateException(
                "Crafted copper hook did not receive its workshop quality");
          long gained = APIUtils.getXp("smithing", player) - practice;
          if (gained != 20)
            throw new IllegalStateException(
                "Crafted copper hook gave " + gained + " Smithing XP, expected 20");
        }
      } finally {
        ProgressionRegression.listPlayer(level, player, false);
      }
    } finally {
      level.setBlockAndUpdate(position, original);
    }
    LogUtils.getLogger()
        .info(
            "Copper hook regression passed: stone recipe selection, both nugget providers, iron and"
                + " zinc chain handles, crafting quality and practice");
  }

  private static ItemStack craftChain(ServerLevel level, String metal) {
    return craft(
        level, 1, "minecraft:chain", 1, metal + "_nugget", metal + "_ingot", metal + "_nugget");
  }

  private static CraftingInput handleInput(ItemStack chain) {
    return CraftingInput.of(
        2,
        2,
        List.of(stack("minecraft:oak_planks"), chain, ItemStack.EMPTY, stack("minecraft:string")));
  }

  private static ItemStack selectCopperBlanks(
      ServerLevel level, BlockPos position, ServerPlayer player) {
    var stone =
        BuiltInRegistries.BLOCK.get(ResourceLocation.parse("overgeared:stone_smithing_anvil"));
    level.setBlockAndUpdate(position, stone.defaultBlockState());
    var entity = level.getBlockEntity(position);
    if (!(entity instanceof Container anvil) || !(entity instanceof ManualForgeAnvil forge))
      throw new IllegalStateException("Missing Overgeared stone forging anvil");

    var expected = ResourceLocation.parse("aeroscapes_reimagine:forge_fitting_copper");
    try {
      // Check the live stone inventory and recipe; native completion applies minigame quality.
      var selectedRecipe = entity.getClass().getMethod("getCurrentRecipeHolder");
      var hasRecipe = entity.getClass().getMethod("hasRecipe");
      anvil.setItem(0, stack("overgeared:heated_copper_ingot"));
      anvil.setItem(2, stack("overgeared:heated_copper_ingot"));
      if (!(selectedRecipe.invoke(entity) instanceof Optional<?> selection)
          || !(selection.orElse(null) instanceof RecipeHolder<?> recipe)
          || !recipe.id().equals(expected)
          || !Boolean.TRUE.equals(hasRecipe.invoke(entity))
          || !forge.aeroscapes$prepareStrike(player))
        throw new IllegalStateException(
            "Stone forge did not select the ungated copper blank recipe");

      ItemStack result = recipe.value().getResultItem(level.registryAccess());
      if (!result.is(item("aeroscapes_reimagine:forged_copper")) || result.getCount() != 2)
        throw new IllegalStateException("Stone forge recipe did not yield two copper blanks");
      return result.copyWithCount(3 * result.getCount());
    } catch (ReflectiveOperationException exception) {
      throw new IllegalStateException("Could not check the Overgeared stone forge", exception);
    } finally {
      anvil.clearContent();
    }
  }

  private static ItemStack takeEnduranceCraft(
      ServerPlayer player, CraftingMenu menu, String path, CraftingInput input) {
    ServerLevel level = player.serverLevel();
    var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
    var recipeId = ResourceLocation.fromNamespaceAndPath("endurance", path);
    Item output = item(recipeId.toString());
    if (matches.size() != 1
        || !matches.getFirst().id().equals(recipeId)
        || matches.getFirst().value().getRemainingItems(input).stream()
            .anyMatch(stack -> !stack.isEmpty()))
      throw new IllegalStateException("Unexpected crafting matches or remainders for " + recipeId);
    for (int y = 0; y < input.height(); y++)
      for (int x = 0; x < input.width(); x++) menu.getSlot(1 + 3 * y + x).set(input.getItem(x, y));
    menu.clicked(0, 0, ClickType.PICKUP, player);
    var result = menu.getCarried();
    if (!result.is(output)
        || result.getCount() != 1
        || menu.slots.subList(1, 10).stream().anyMatch(slot -> slot.hasItem()))
      throw new IllegalStateException(
          "Crafting table did not consume inputs and produce " + recipeId);
    menu.setCarried(ItemStack.EMPTY);
    return result;
  }

  private static void rejectCraft(ServerLevel level, String output, CraftingInput input) {
    if (level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level).stream()
        .anyMatch(
            recipe -> recipe.value().assemble(input, level.registryAccess()).is(item(output))))
      throw new IllegalStateException("Unexpected substitution while crafting " + output);
  }

  private static void verifyHigherHooks(ServerLevel level) {
    for (String material : List.of("iron", "gold")) {
      String blank = "aeroscapes_reimagine:forged_" + material;
      String ingot = "minecraft:" + material + "_ingot";
      String head = "endurance:" + material + "_hook_head";
      rejectCraft(level, head, craftingInput(3, "", ingot, "", ingot, "minecraft:flint", ingot));
      craft(level, 2, head, 1, blank, blank, "minecraft:" + material + "_nugget", blank);
    }
    processingData(
        level,
        "endurance:diamond_hook_head",
        "overgeared:forging",
        "endurance:diamond_hook_head",
        1,
        "minecraft:diamond",
        "",
        "minecraft:diamond",
        "",
        "minecraft:diamond",
        "");
    String diamond = "minecraft:diamond";
    rejectCraft(
        level,
        "endurance:diamond_hook_head",
        craftingInput(3, "", diamond, "", diamond, "minecraft:flint", diamond));
    rejectCraft(
        level,
        "endurance:netherite_hook_head",
        craftingInput(3, "minecraft:flint", "minecraft:netherite_ingot", "minecraft:flint"));
    verifyHookGrips(level);
    for (String part : List.of("hook_head", "grappling_hook")) {
      var input =
          new SmithingRecipeInput(
              stack("minecraft:netherite_upgrade_smithing_template"),
              stack("endurance:diamond_" + part),
              stack("aeroscapes_reimagine:forged_netherite"));
      var netherite = "endurance:netherite_" + part;
      var recipe =
          level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level).orElseThrow();
      var output = recipe.value().assemble(input, level.registryAccess());
      if (!output.is(item(netherite)) || output.getCount() != 1)
        throw new IllegalStateException("Unexpected smithing result for " + netherite);
    }
  }

  private static void verifyHookGrips(ServerLevel level) {
    String standard = "endurance:grappling_hook_handle";
    String soft = "endurance:soft_grappling_hook_handle";
    String stabilizing = "endurance:stabilizing_grappling_hook_handle";
    craft(level, 2, soft, 1, standard, "minecraft:leather");
    craft(level, 2, stabilizing, 1, standard, "minecraft:iron_ingot");
    var recipes = level.getRecipeManager();
    for (String handle : List.of(standard, soft, stabilizing)) {
      var duplicate =
          new SmithingRecipeInput(
              stack("minecraft:netherite_upgrade_smithing_template"),
              stack(handle),
              stack("endurance:netherite_hook_head"));
      if (recipes.getRecipeFor(RecipeType.SMITHING, duplicate, level).isPresent())
        throw new IllegalStateException("Netherite assembly consumes a second template: " + handle);
      for (String material : List.of("copper", "iron", "gold", "diamond", "netherite")) {
        String hook = "endurance:" + material + "_grappling_hook";
        var assembled = craft(level, 2, hook, 1, "endurance:" + material + "_hook_head", handle);
        var same = new SmithingRecipeInput(ItemStack.EMPTY, assembled, stack(handle));
        if (recipes.getRecipeFor(RecipeType.SMITHING, same, level).isPresent())
          throw new IllegalStateException("Identical grip accepted: " + hook + " " + handle);
        if (handle.equals(standard)) continue;
        var input = new SmithingRecipeInput(ItemStack.EMPTY, stack(hook), stack(handle));
        var refit = recipes.getRecipeFor(RecipeType.SMITHING, input, level).orElseThrow();
        var replaced = refit.value().assemble(input, level.registryAccess());
        if (!ItemStack.matches(assembled, replaced))
          throw new IllegalStateException(
              "Crafted and refitted hooks differ: " + hook + " " + handle);
      }
    }
    LogUtils.getLogger().info("Hook assembly and refit regression passed");
  }

  private static CraftingInput craftingInput(int width, String... slots) {
    return CraftingInput.of(
        width,
        slots.length / width,
        Arrays.stream(slots).map(ShipProgressionRegression::stack).toList());
  }

  private static ItemStack craft(
      ServerLevel level, int width, String output, int count, String... slots) {
    return craft(level, output, count, craftingInput(width, slots));
  }

  private static ItemStack craft(ServerLevel level, String output, int count, CraftingInput input) {
    var recipe =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, input, level)
            .orElseThrow(() -> new IllegalStateException("No crafting recipe for " + output));
    ItemStack actual = recipe.value().assemble(input, level.registryAccess());
    if (!actual.is(item(output)) || actual.getCount() != count)
      throw new IllegalStateException("Unexpected crafting result for " + output + ": " + actual);
    if (recipe.value().getRemainingItems(input).stream()
        .anyMatch(remaining -> !remaining.isEmpty()))
      throw new IllegalStateException("Unexpected crafting remainder for " + output);
    return actual;
  }

  private static void smelt(ServerLevel level, String inputId, String outputId) {
    cooking(level, RecipeType.SMELTING, inputId, outputId);
  }

  private static void cooking(
      ServerLevel level,
      RecipeType<? extends AbstractCookingRecipe> type,
      String inputId,
      String outputId) {
    SingleRecipeInput input = new SingleRecipeInput(stack(inputId));
    var recipe =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(type, input, level)
            .orElseThrow(() -> new IllegalStateException("No " + type + " recipe for " + inputId));
    ItemStack output = recipe.value().assemble(input, level.registryAccess());
    if (!output.is(item(outputId)) || output.getCount() != 1)
      throw new IllegalStateException("Unexpected " + type + " result for " + inputId);
    if (recipe.value().getRemainingItems(input).stream()
        .anyMatch(remaining -> !remaining.isEmpty()))
      throw new IllegalStateException("Unexpected " + type + " remainder for " + inputId);
  }

  private static void processingData(
      ServerLevel level,
      String recipeId,
      String typeId,
      String outputId,
      int count,
      String... inputIds) {
    var recipe =
        level
            .getServer()
            .getRecipeManager()
            .byKey(ResourceLocation.parse(recipeId))
            .orElseThrow(() -> new IllegalStateException("Missing processing recipe " + recipeId))
            .value();
    ItemStack output = recipe.getResultItem(level.registryAccess());
    if (!ResourceLocation.parse(typeId)
        .equals(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType())))
      throw new IllegalStateException("Unexpected recipe type for " + recipeId);
    if (!output.is(item(outputId)) || output.getCount() != count)
      throw new IllegalStateException(
          "Unexpected processing result for " + recipeId + ": " + output);
    if (recipe.getIngredients().size() != inputIds.length)
      throw new IllegalStateException("Unexpected ingredient count in " + recipeId);
    if (!matchesIngredients(recipe.getIngredients(), inputIds, 0, new boolean[inputIds.length]))
      throw new IllegalStateException("Unexpected ingredients in " + recipeId);
  }

  private static boolean matchesIngredients(
      List<Ingredient> ingredients, String[] inputs, int index, boolean[] used) {
    if (index == inputs.length) return true;
    for (int slot = 0; slot < ingredients.size(); slot++) {
      if (!used[slot] && ingredients.get(slot).test(stack(inputs[index]))) {
        used[slot] = true;
        if (matchesIngredients(ingredients, inputs, index + 1, used)) return true;
        used[slot] = false;
      }
    }
    return false;
  }

  private static void orderedProcessingData(
      ServerLevel level, String recipeId, String outputId, String first, String second) {
    var recipe =
        level
            .getServer()
            .getRecipeManager()
            .byKey(ResourceLocation.parse(recipeId))
            .orElseThrow(() -> new IllegalStateException("Missing processing recipe " + recipeId))
            .value();
    ItemStack output = recipe.getResultItem(level.registryAccess());
    if (!ResourceLocation.parse("create:item_application")
            .equals(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()))
        || !output.is(item(outputId))
        || output.getCount() != 1
        || recipe.getIngredients().size() != 2
        || !recipe.getIngredients().get(0).test(stack(first))
        || !recipe.getIngredients().get(1).test(stack(second)))
      throw new IllegalStateException("Unexpected item application recipe " + recipeId);
  }

  private static void verifyLoot(ServerLevel level) {
    ServerPlayer player =
        new ServerPlayer(
            level.getServer(),
            level,
            new GameProfile(UUID.fromString("a2b67f8b-ea5a-4cc9-91e3-4a24ebd4e9f1"), "AeroSmoke"),
            ClientInformation.createDefault());
    BlockPos pos = level.getSharedSpawnPos();
    for (String[] gate :
        List.of(
            new String[] {"minecraft:copper_ore", "minecraft:wooden_pickaxe"},
            new String[] {"minecraft:iron_ore", "minecraft:stone_pickaxe"},
            new String[] {"minecraft:deepslate_iron_ore", "minecraft:stone_pickaxe"},
            new String[] {"natures_spirit:chert_iron_ore", "minecraft:stone_pickaxe"},
            new String[] {"aeroscapes_reimagine:blackstone_iron_ore", "minecraft:stone_pickaxe"},
            new String[] {"irons_spellbooks:mithril_ore", "overgeared:copper_pickaxe"},
            new String[] {"irons_spellbooks:deepslate_mithril_ore", "overgeared:steel_pickaxe"},
            new String[] {"create:zinc_ore", "overgeared:copper_pickaxe"},
            new String[] {"minecraft:redstone_ore", "overgeared:copper_pickaxe"})) {
      var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(gate[0])).defaultBlockState();
      player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack(gate[1]));
      if (state.canHarvestBlock(level, pos, player))
        throw new IllegalStateException(gate[1] + " bypasses the harvest tier for " + gate[0]);
    }
    for (String[] pair :
        List.of(
            new String[] {"minecraft:stone", "minecraft:cobblestone", "minecraft:wooden_pickaxe"},
            new String[] {"minecraft:iron_ore", "minecraft:raw_iron", "overgeared:copper_pickaxe"},
            new String[] {
              "minecraft:deepslate_iron_ore", "minecraft:raw_iron", "overgeared:copper_pickaxe"
            },
            new String[] {
              "natures_spirit:chert_iron_ore", "minecraft:raw_iron", "overgeared:copper_pickaxe"
            },
            new String[] {
              "aeroscapes_reimagine:blackstone_iron_ore",
              "minecraft:raw_iron",
              "overgeared:copper_pickaxe"
            },
            new String[] {
              "irons_spellbooks:mithril_ore",
              "irons_spellbooks:raw_mithril",
              "minecraft:netherite_pickaxe"
            },
            new String[] {
              "irons_spellbooks:deepslate_mithril_ore",
              "irons_spellbooks:raw_mithril",
              "minecraft:netherite_pickaxe"
            },
            new String[] {
              "minecraft:copper_ore", "minecraft:raw_copper", "minecraft:stone_pickaxe"
            },
            new String[] {"minecraft:coal_ore", "minecraft:coal", "minecraft:stone_pickaxe"},
            new String[] {"create:zinc_ore", "create:raw_zinc", "minecraft:iron_pickaxe"},
            new String[] {
              "minecraft:redstone_ore", "minecraft:redstone", "minecraft:iron_pickaxe"
            })) {
      ResourceLocation blockId = ResourceLocation.parse(pair[0]);
      if (!BuiltInRegistries.BLOCK.containsKey(blockId))
        throw new IllegalStateException("Missing block " + pair[0]);
      BlockState state = BuiltInRegistries.BLOCK.get(blockId).defaultBlockState();
      ItemStack tool = stack(pair[2]);
      player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
      if (!state.canHarvestBlock(level, pos, player))
        throw new IllegalStateException(pair[2] + " cannot harvest " + pair[0]);
      if (Block.getDrops(state, level, pos, null, player, tool).stream()
          .noneMatch(drop -> drop.is(item(pair[1]))))
        throw new IllegalStateException("No expected drop for " + pair[0]);
    }
  }

  private static void sampleNaturalResources(ServerLevel level) {
    if (level.getSeed() != 1)
      throw new IllegalStateException("Use seed 1 for the natural resource sample");
    ChunkPos center = new ChunkPos(level.getSharedSpawnPos());
    Map<String, Integer> counts = new LinkedHashMap<>();
    Map<String, BlockPos> first = new LinkedHashMap<>();
    BlockPos firstLog = null;
    BlockPos firstWater = null;
    for (String name : List.of("andesite", "coal", "iron", "copper", "zinc", "redstone"))
      counts.put(name, 0);
    BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
    for (int chunkX = center.x - 2; chunkX <= center.x + 2; chunkX++) {
      for (int chunkZ = center.z - 2; chunkZ <= center.z + 2; chunkZ++) {
        var chunk = level.getChunk(chunkX, chunkZ);
        for (int section = 0; section < chunk.getSections().length; section++) {
          if (chunk.getSections()[section].hasOnlyAir()) continue;
          int minY = level.getMinBuildHeight() + section * 16;
          for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
              for (int y = 0; y < 16; y++) {
                position.set(chunkX * 16 + x, minY + y, chunkZ * 16 + z);
                BlockState sampled = chunk.getBlockState(position);
                if (firstLog == null && sampled.is(BlockTags.LOGS)) firstLog = position.immutable();
                if (firstWater == null
                    && sampled.getFluidState().is(FluidTags.WATER)
                    && sampled.getFluidState().isSource()
                    && sampled.getBlock() instanceof BucketPickup)
                  firstWater = position.immutable();
                String id = BuiltInRegistries.BLOCK.getKey(sampled.getBlock()).toString();
                String resource =
                    switch (id) {
                      case "minecraft:andesite" -> "andesite";
                      case "minecraft:coal_ore",
                          "minecraft:deepslate_coal_ore",
                          "natures_spirit:chert_coal_ore" ->
                          "coal";
                      case "minecraft:iron_ore",
                          "minecraft:deepslate_iron_ore",
                          "natures_spirit:chert_iron_ore" ->
                          "iron";
                      case "minecraft:copper_ore",
                          "minecraft:deepslate_copper_ore",
                          "natures_spirit:chert_copper_ore" ->
                          "copper";
                      case "create:zinc_ore", "create:deepslate_zinc_ore" -> "zinc";
                      case "minecraft:redstone_ore",
                          "minecraft:deepslate_redstone_ore",
                          "natures_spirit:chert_redstone_ore" ->
                          "redstone";
                      default -> null;
                    };
                if (resource != null) {
                  counts.put(resource, counts.get(resource) + 1);
                  first.putIfAbsent(resource, position.immutable());
                }
              }
        }
      }
    }
    LogUtils.getLogger()
        .info(
            "Ship progression natural sample: seed={}, center={}, radius=2 chunks, counts={}",
            level.getSeed(),
            center,
            counts);
    for (var entry : counts.entrySet()) {
      if (entry.getValue() == 0)
        throw new IllegalStateException("No " + entry.getKey() + " in the seed-1 spawn sample");
    }
    ServerPlayer player =
        new ServerPlayer(
            level.getServer(),
            level,
            new GameProfile(UUID.fromString("a2b67f8b-ea5a-4cc9-91e3-4a24ebd4e9f1"), "AeroSmoke"),
            ClientInformation.createDefault());
    if (firstLog != null) {
      BlockState log = level.getBlockState(firstLog);
      ItemStack hand = ItemStack.EMPTY;
      if (!log.canHarvestBlock(level, firstLog, player)
          || Block.getDrops(log, level, firstLog, null, player, hand).stream()
              .noneMatch(drop -> drop.is(log.getBlock().asItem())))
        throw new IllegalStateException("Natural log cannot be harvested by hand at " + firstLog);
    }
    if (firstWater != null) {
      BlockState water = level.getBlockState(firstWater);
      ItemStack filled =
          ((BucketPickup) water.getBlock()).pickupBlock(player, level, firstWater, water);
      if (!filled.is(item("minecraft:water_bucket")))
        throw new IllegalStateException("Natural water cannot fill a bucket at " + firstWater);
    }
    LogUtils.getLogger()
        .info("Ship progression natural extras: log={}, water source={}", firstLog, firstWater);
    if (firstLog == null || firstWater == null)
      throw new IllegalStateException(
          "Seed-1 spawn sample (5x5 chunks) lacks a natural log or source of water");
    for (var entry : first.entrySet()) {
      String resource = entry.getKey();
      String toolId =
          switch (resource) {
            case "iron" -> "overgeared:copper_pickaxe";
            case "zinc", "redstone" -> "minecraft:iron_pickaxe";
            default -> "minecraft:stone_pickaxe";
          };
      String expected =
          switch (resource) {
            case "andesite" -> "minecraft:andesite";
            case "coal" -> "minecraft:coal";
            case "iron" -> "minecraft:raw_iron";
            case "copper" -> "minecraft:raw_copper";
            case "zinc" -> "create:raw_zinc";
            case "redstone" -> "minecraft:redstone";
            default -> throw new IllegalStateException("Unexpected sampled resource " + resource);
          };
      BlockPos pos = entry.getValue();
      BlockState state = level.getBlockState(pos);
      ItemStack tool = stack(toolId);
      player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
      if (!state.canHarvestBlock(level, pos, player))
        throw new IllegalStateException(
            toolId + " cannot harvest natural " + resource + " at " + pos);
      if (Block.getDrops(state, level, pos, null, player, tool).stream()
          .noneMatch(drop -> drop.is(item(expected))))
        throw new IllegalStateException("No expected drop for natural " + resource + " at " + pos);
    }
  }
}
