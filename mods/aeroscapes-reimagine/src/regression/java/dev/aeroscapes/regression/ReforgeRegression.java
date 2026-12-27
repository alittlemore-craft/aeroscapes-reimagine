package dev.aeroscapes.regression;

import com.herobrot.tieredneo.api.ModifierUtils;
import com.herobrot.tieredneo.api.TieredNeoAPI;
import com.herobrot.tieredneo.reforge.ReforgeMenu;
import dev.aeroscapes.equipment.ReforgeProfiles;
import dev.aeroscapes.equipment.armor.ArmorEffects;
import dev.aeroscapes.equipment.armor.ArmorProficiency;
import dev.aeroscapes.equipment.armor.SpecialistArmor;
import dev.aeroscapes.equipment.combat.RangedReforges;
import dev.aeroscapes.magic.PreparedAbilities;
import dev.aeroscapes.magic.SpellKnowledge;
import dev.aeroscapes.movement.EnduranceClimbingReforge;
import dev.aeroscapes.progression.ProgressionBridge;
import io.github.alittlemorecraft.endurance.hook.HookItem;
import io.github.alittlemorecraft.endurance.hook.Hooks;
import io.github.alittlemorecraft.endurance.rope.ClimbingGearEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.MagicHelper;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.IPresetSpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.capabilities.magic.MagicManager;
import io.redspace.ironsspellbooks.compat.Curios;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.item.weapons.AutoloaderCrossbow;
import io.redspace.ironsspellbooks.registries.EntityRegistry;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.puffish.skillsmod.SkillsMod;
import sfiomn.legendarysurvivaloverhaul.api.thirst.HydrationEnum;
import sfiomn.legendarysurvivaloverhaul.api.thirst.ThirstUtil;
import top.theillusivec4.curios.common.inventory.container.CuriosContainer;

final class ReforgeRegression {
  private ReforgeRegression() {}

  static void verify(ServerLevel level) {
    var pickaxe = new ItemStack(Items.IRON_PICKAXE);
    var silkTouch =
        level
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.SILK_TOUCH);
    pickaxe.enchant(silkTouch, 1);
    pickaxe.set(DataComponents.CUSTOM_NAME, Component.literal("Cliff mine"));
    var legacy = profile("pick_legendary_tunnel");
    var stoneEdge = profile("tool_fine_with_stone_edge");
    ModifierUtils.applyTierToStack(pickaxe, legacy, TieredNeoAPI.getTierAttribute(legacy));

    var base = TieredNeoAPI.getTierAttribute(profile("tool_fine"));
    var variant = TieredNeoAPI.getTierAttribute(stoneEdge);
    require(variant != null && variant.isValid(Items.IRON_PICKAXE), "Stone-edge pick is valid");
    require(!variant.isValid(Items.IRON_SHOVEL), "Stone edge does not leak to shovels");
    require(
        variant.getAttributes().stream()
            .anyMatch(
                attribute ->
                    attribute.getAttributeTypeID().equals("tieredneo:generic.dig_speed")
                        && attribute.getEntityAttributeModifier().amount()
                            == base.getAttributes()
                                .getFirst()
                                .getEntityAttributeModifier()
                                .amount()),
        "Good stone-edge pick keeps the established mining speed");

    for (Item item :
        List.of(
            Items.IRON_PICKAXE,
            Items.IRON_SHOVEL,
            Items.IRON_AXE,
            Items.IRON_HOE,
            Items.SHEARS,
            Items.FISHING_ROD,
            Items.IRON_SWORD,
            Items.BOW,
            Items.CROSSBOW,
            registered("irons_spellbooks:autoloader_crossbow"),
            Items.TRIDENT,
            Items.MACE,
            Items.SHIELD,
            registered("farmersdelight:iron_knife"),
            registered("hybrid_aquatic:coral_pickaxe"),
            registered("supplementaries:slingshot"),
            registered("tide:starlight_bow"))) {
      verifyPool(item, 2);
    }
    for (String weapon :
        List.of(
            "irons_spellbooks:magehunter",
            "irons_spellbooks:spellbreaker",
            "irons_spellbooks:keeper_flamberge",
            "irons_spellbooks:legionnaire_flamberge",
            "irons_spellbooks:decrepit_scythe",
            "irons_spellbooks:hellrazor",
            "irons_spellbooks:boreal_blade",
            "irons_spellbooks:twilight_gale",
            "irons_spellbooks:misery",
            "create:cardboard_sword",
            "create:potato_cannon",
            "wetland_whimsy:dagger",
            "tide:sailfish",
            "tide:swordfish",
            "tide:blazing_swordfish",
            "quark:pickarang",
            "quark:flamerang",
            "immersive_weathering:ice_sickle",
            "farmersdelight:skillet",
            "spawn:coastal_crab_claw")) {
      var item = registered(weapon);
      verifyPool(item, 1);
      require(!TieredNeoAPI.getReforgeBaseItems(item).isEmpty(), weapon + " has a mapped material");
    }
    for (String gear :
        List.of(
            "minecraft:iron_helmet",
            "minecraft:iron_chestplate",
            "minecraft:iron_leggings",
            "minecraft:iron_boots",
            "hybrid_aquatic:diving_helmet",
            "hybrid_aquatic:diving_suit",
            "hybrid_aquatic:diving_leggings",
            "hybrid_aquatic:diving_boots",
            "irons_spellbooks:wandering_magician_chestplate",
            "irons_spellbooks:graybeard_staff",
            "irons_spellbooks:iron_spell_book",
            "irons_spellbooks:mana_ring",
            "minecraft:brush",
            "betterarcheology:iron_brush",
            "naturalist:capture_net",
            "hapi:creature_net",
            "spawn:casting_net",
            "legendarysurvivaloverhaul:canteen",
            "legendarysurvivaloverhaul:medkit",
            "quark:seed_pouch",
            "create:extendo_grip",
            "create_aeronautics_throwable_rope_connector:rope_connector_launcher",
            "minecraft:spyglass",
            "exposure:camera",
            "crittersandcompanions:pearl_necklace_1",
            "minecraft:wolf_armor")) {
      verifyPool(registered(gear), 1);
    }
    for (var set : SpecialistArmor.Set.values()) {
      for (var piece : set.items()) {
        verifyPool(piece, 1);
        require(
            !TieredNeoAPI.getReforgeBaseItems(piece).isEmpty(), "Specialist armor has a material");
      }
    }
    require(
        ReforgeProfiles.paidGrades(registered("irons_spellbooks:claymore")).isEmpty(),
        "Test claymore has no paid pool");

    var pickPool =
        ReforgeProfiles.paidGrades(Items.IRON_PICKAXE).stream()
            .flatMap(grade -> grade.outcomes().stream())
            .map(ReforgeProfiles.Outcome::id)
            .toList();
    require(
        pickPool.containsAll(List.of(legacy, stoneEdge, profile("pick_legendary_collector"))),
        "Both established and new picks appear in the paid pool");
    ModifierUtils.removeItemStackAttribute(pickaxe);
    ModifierUtils.setItemStackAttribute(null, pickaxe, true);
    require(
        pickPool.contains(TieredNeoAPI.getTierId(pickaxe)), "Rerolled pick has a listed profile");
    require(pickaxe.getEnchantmentLevel(silkTouch) == 1, "Reroll keeps Silk Touch");
    require(
        pickaxe.getHoverName().getString().equals("Cliff mine"), "Reroll keeps the custom name");
    require(!pickaxe.isDamaged(), "A clean item stays clean after the reroll");

    try (var session =
        TestShipPlayerSession.create(
            level,
            UUID.randomUUID(),
            "ReforgeCheck",
            Vec3.atBottomCenterOf(level.getSharedSpawnPos()),
            null)) {
      var player = session.player;
      var basePickaxe = ranked(Items.IRON_PICKAXE, "tool_exceptional");
      var orePickaxe = ranked(Items.IRON_PICKAXE, "tool_exceptional_with_ore_edge");
      require(
          breakSpeed(player, orePickaxe, Blocks.IRON_ORE)
              > breakSpeed(player, basePickaxe, Blocks.IRON_ORE),
          "Ore profile adds mining speed through the gameplay event");
      require(
          breakSpeed(player, orePickaxe, Blocks.STONE)
              == breakSpeed(player, basePickaxe, Blocks.STONE),
          "Ore profile keeps the base speed when mining stone");

      var ordinaryBow = ranked(Items.BOW, "ranged_ordinary");
      var fineBow = ranked(Items.BOW, "ranged_fine_with_bow_tempo");
      var poorBow = ranked(Items.BOW, "ranged_poor_with_bow_drag");
      int normalCharge = looseArrow(player, ordinaryBow);
      require(looseArrow(player, fineBow) > normalCharge, "Fine bow charges faster");
      require(looseArrow(player, poorBow) < normalCharge, "Poor bow charges slower");

      verifyTravelEquipment(level, player);
      verifyCollector(player);
      verifyAutoloader(player);
      verifyWeaponSpell(player, "spellbreaker", SpellRegistry.COUNTERSPELL_SPELL.get(), 1);
      verifyWeaponSpell(player, "hellrazor", SpellRegistry.RAISE_HELL_SPELL.get(), 3);
      verifyWeaponSpell(player, "boreal_blade", SpellRegistry.FROSTBITE_SPELL.get(), 3);
      verifyWeaponSpell(player, "twilight_gale", SpellRegistry.VOLT_STRIKE_SPELL.get(), 5);
      verifyWeaponSpell(player, "misery", SpellRegistry.WITHER_SKULL_SPELL.get(), 8);
      var claw = registered("spawn:coastal_crab_claw").getDefaultInstance();
      var charge = new CompoundTag();
      charge.putInt("ShotsLeft", 8);
      charge.putBoolean("Charging", true);
      claw.set(DataComponents.CUSTOM_DATA, CustomData.of(charge));
      paidReforge(player, claw);
      require(
          CustomData.of(charge).equals(claw.get(DataComponents.CUSTOM_DATA)),
          "Paid reforging preserves the claw's native reservoir and charging flag");
      verifyFieldStorage(player);
      verifyTheurgy(player);
      verifySharedDefense(player);
      verifyArmorSpellSelection(player);
      verifySpecialistArmor(session);
      verifyPaidCasting(player);
      verifyEngineering(player);
    }
  }

  private static void verifyTravelEquipment(ServerLevel level, ServerPlayer player) {
    var hookMaterials =
        java.util.Map.of(
            "copper", Items.COPPER_INGOT,
            "iron", Items.IRON_INGOT,
            "gold", Items.GOLD_INGOT,
            "diamond", Items.DIAMOND,
            "netherite", Items.NETHERITE_INGOT);
    hookMaterials.forEach(
        (material, catalyst) -> {
          var hook = registered("endurance:" + material + "_grappling_hook");
          verifyPool(hook, 2);
          require(
              TieredNeoAPI.getReforgeBaseItems(hook).contains(catalyst),
              material + " hook retains its reforge material");
        });
    for (var action : ClimbingGearEvent.Action.values()) {
      var family =
          switch (action) {
            case PICK_CLIMB -> "climbing_pick";
            case TETHER_RECOVERY -> "safety_tether";
            case TROLLEY_BRAKE -> "zipline_trolley";
          };
      for (String prefix : List.of("", "reinforced_")) {
        var gear = registered("endurance:" + prefix + family);
        verifyPool(gear, 1);
        var material =
            !prefix.isEmpty()
                ? Items.DIAMOND
                : action == ClimbingGearEvent.Action.TETHER_RECOVERY
                    ? Items.LEATHER
                    : Items.IRON_INGOT;
        require(
            TieredNeoAPI.getReforgeBaseItems(gear).contains(material),
            family + " reforge material");
        paidReforge(player, gear.getDefaultInstance());
        var best = ranked(gear, family + "_legendary");
        var path = ReforgeProfiles.path(best);
        for (var used : ClimbingGearEvent.Action.values()) {
          double expected =
              used != action ? 1 : action == ClimbingGearEvent.Action.TETHER_RECOVERY ? 1.2 : 0.8;
          require(
              EnduranceClimbingReforge.multiplier(used, path) == expected,
              family + " grade must only affect its own action");
        }
      }
    }
    for (String tier : List.of("basic", "woven", "reinforced")) {
      var glider = registered("endurance:" + tier + "_glider");
      verifyPool(glider, 2);
      require(
          TieredNeoAPI.getReforgeBaseItems(glider).contains(Items.LEATHER),
          tier + " glider retains its reforge material");
      paidReforge(player, glider.getDefaultInstance());
    }

    var hook = (HookItem) registered("endurance:iron_grappling_hook");
    var ordinary = hook.getDefaultInstance();
    var legendary = ranked(hook, "hook_legendary_stabilizer_with_first_catch");
    var reachKey =
        ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse("endurance:long_reach"));
    var reach = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(reachKey);
    var name = Component.literal("Travel fixture");
    for (var stack : List.of(ordinary, legendary)) {
      stack.enchant(reach, 2);
      stack.set(DataComponents.CUSTOM_NAME, name);
    }
    require(
        hook.range(ordinary, level) == 19 && hook.range(legendary, level) == 23,
        "Long Reach II stacks with the legendary hook range");
    require(
        Math.abs(hook.reelSpeed(legendary, level) - hook.reelSpeed(ordinary, level) * 1.30F)
            < 0.00001F,
        "Legendary hook winds thirty percent faster");

    var origin = BlockPos.containing(player.getEyePosition());
    var anchor = origin.south();
    var previousOrigin = level.getBlockState(origin);
    var previousAnchor = level.getBlockState(anchor);
    float previousHunger = player.getFoodData().getExhaustionLevel();
    var previousStack = player.getOffhandItem();
    float previousYaw = player.getYRot();
    float previousPitch = player.getXRot();
    try {
      level.setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());
      level.setBlockAndUpdate(anchor, Blocks.STONE.defaultBlockState());
      player.setYRot(0);
      player.setXRot(0);
      for (var stack : List.of(ordinary, legendary)) {
        player.getFoodData().setExhaustion(0);
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        hook.use(level, player, InteractionHand.OFF_HAND);
        float expectedHunger = 1.1F / 1.5F * (stack == legendary ? 0.75F : 1.0F);
        require(
            Math.abs(player.getFoodData().getExhaustionLevel() - expectedHunger) < 0.0001F,
            "Actual offhand cast spends the hook's reforged food cost");
        player.getRandom().setSeed(2);
        for (int tick = 0; tick < 4 && !Hooks.anchored(player); tick++) Hooks.tick(player);
        require(Hooks.anchored(player), "Endurance hook attaches to the fixture block");
        require(
            stack.getDamageValue() == (stack == legendary ? 0 : 1),
            "Legendary wear saving applies on the actual attachment");
        Hooks.release(player);
      }
    } finally {
      Hooks.release(player);
      level.setBlockAndUpdate(origin, previousOrigin);
      level.setBlockAndUpdate(anchor, previousAnchor);
      player.setYRot(previousYaw);
      player.setXRot(previousPitch);
      player.setItemInHand(InteractionHand.OFF_HAND, previousStack);
      player.getFoodData().setExhaustion(previousHunger);
    }

    var damagedAttempt = new ReforgeMenu(1, player.getInventory(), ContainerLevelAccess.NULL);
    damagedAttempt.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 2));
    damagedAttempt.getSlot(1).set(ordinary);
    damagedAttempt.getSlot(2).set(new ItemStack(Items.LAPIS_LAZULI, 2));
    damagedAttempt.reforge();
    require(
        TieredNeoAPI.getTierId(ordinary) == null
            && damagedAttempt.getSlot(0).getItem().getCount() == 2
            && damagedAttempt.getSlot(2).getItem().getCount() == 2,
        "TieredNeo rejects damaged hooks without taking the ingredients");
    require(
        hook.isValidRepairItem(ordinary, new ItemStack(Items.IRON_INGOT)),
        "The iron hook retains its repair ingredient");
    ordinary.setDamageValue(0);
    paidReforge(player, ordinary);
    require(
        ordinary.getDamageValue() == 0
            && ordinary.getEnchantmentLevel(reach) == 2
            && name.equals(ordinary.get(DataComponents.CUSTOM_NAME)),
        "Paid Endurance hook reforging keeps enchantments and custom name");
  }

  private static void verifyEngineering(ServerPlayer player) {
    verifyEngineeringGear(
        player,
        registered("createbigcannons:ram_rod").getDefaultInstance(),
        registered("create:piston_extension_pole"),
        "cannon_loading");
    verifyEngineeringGear(
        player,
        registered("createbigcannons:worm").getDefaultInstance(),
        Items.IRON_INGOT,
        "cannon_loading");
    verifyEngineeringGear(
        player,
        registered("createbigcannons:cannon_welder").getDefaultInstance(),
        registered("create:brass_sheet"),
        "cannon_welding");
    verifyEngineeringGear(
        player,
        registered("createbigcannons:block_armor_inspection_tool").getDefaultInstance(),
        Items.IRON_INGOT,
        "cannon_inspection");
    verifyEngineeringGear(
        player,
        registered("createbigcannons:gas_mask").getDefaultInstance(),
        Items.LEATHER,
        "gas_mask");
    verifySwitchLinkPearl(player);
  }

  private static void verifyEngineeringGear(
      ServerPlayer player, ItemStack stack, Item material, String family) {
    var item = stack.getItem();
    verifyPool(item, 1);
    require(
        TieredNeoAPI.getReforgeBaseItems(item).equals(List.of(material)),
        item + " accepts its engineering reforge material");
    for (var grade : ReforgeProfiles.paidGrades(item)) {
      require(
          grade.outcomes().size() == 1
              && grade.outcomes().getFirst().id().equals(profile(family + "_" + grade.key())),
          item + " offers its " + grade.key() + " engineering effect");
    }
    paidReforge(player, stack);
  }

  private static void verifySwitchLinkPearl(ServerPlayer player) {
    var level = player.serverLevel();
    var position = player.blockPosition();
    int x = position.getX();
    int z = position.getZ();
    var surface = Heightmap.Types.WORLD_SURFACE;
    int y = Math.max(level.getHeight(surface, x, z), level.getHeight(surface, x + 2, z)) + 2;
    var source = new BlockPos(x, y, z);
    var target = source.east(2);
    var positions = List.of(source, target, source.below(), target.below());
    require(positions.stream().allMatch(level::isEmptyBlock), "Switch fixture has space");
    var lever =
        BuiltInRegistries.BLOCK
            .get(ResourceLocation.parse("rsgauges:industrial_lever"))
            .defaultBlockState()
            .setValue(BlockStateProperties.FACING, Direction.UP);
    var pearlItem = registered("rsgauges:switchlink_pearl");
    var dropArea = new AABB(source).inflate(1);
    var installer = FakePlayerFactory.getMinecraft(level);
    var previous = installer.getMainHandItem();
    try {
      level.setBlockAndUpdate(source.below(), Blocks.STONE.defaultBlockState());
      level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
      require(
          level.setBlockAndUpdate(source, lever) && level.setBlockAndUpdate(target, lever),
          "Place supported RSGauges switches");
      installer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL));
      level.getBlockState(target).attack(level, target, installer);
      var linked = installer.getMainHandItem();
      var binding = linked.get(DataComponents.CUSTOM_DATA);
      require(
          linked.is(pearlItem) && binding != null, "RSGauges binds an actual Switch Link Pearl");
      verifyEngineeringGear(player, linked, Items.ENDER_PEARL, "switchlink_pearl");
      var grade = TieredNeoAPI.getTierId(linked);
      require(
          binding.equals(linked.get(DataComponents.CUSTOM_DATA)), "Reforge keeps native link data");

      level.getBlockState(source).attack(level, source, installer);
      require(
          installer.getMainHandItem().isEmpty(), "The source consumes exactly one linked pearl");
      var installed = level.getBlockEntity(source);
      require(installed != null, "Source switch has a block entity");
      var registries = level.registryAccess();
      var restored =
          BlockEntity.loadStatic(
              source,
              level.getBlockState(source),
              installed.saveWithFullMetadata(registries),
              registries);
      require(restored != null, "Source switch deserializes a fresh block entity");
      level.setBlockEntity(restored);
      require(level.removeBlock(source, false), "Removing the reloaded source ejects the link");

      var drops =
          level.getEntitiesOfClass(ItemEntity.class, dropArea, e -> e.getItem().is(pearlItem));
      require(
          drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
          "Exactly one pearl is returned after save and reload");
      var recovered = drops.getFirst().getItem();
      require(grade.equals(TieredNeoAPI.getTierId(recovered)), "The ejected pearl keeps its grade");
      var expectedLink = binding.copyTag();
      expectedLink.remove("cdtime");
      require(
          CustomData.of(expectedLink).equals(recovered.get(DataComponents.CUSTOM_DATA)),
          "The ejected pearl retains its target and link mode");
    } finally {
      installer.setItemInHand(InteractionHand.MAIN_HAND, previous);
      positions.forEach(pos -> level.removeBlock(pos, false));
      level
          .getEntitiesOfClass(ItemEntity.class, dropArea, e -> e.getItem().is(pearlItem))
          .forEach(Entity::discard);
    }
  }

  private static void verifyTheurgy(ServerPlayer player) {
    var rod = registered("theurgy:divination_rod_t1");
    verifyPool(rod, 1);
    require(
        TieredNeoAPI.getReforgeBaseItems(rod).contains(Items.GLASS),
        "The glass divination rod accepts glass in the paid reforge menu");
    var ordinary = ranked(rod, "divination_ordinary");
    var slow = ranked(rod, "divination_poor_slow");
    var fast = ranked(rod, "divination_legendary_depth");
    int duration = ordinary.getUseDuration(player);
    require(
        slow.getUseDuration(player) > duration && fast.getUseDuration(player) < duration,
        "Divination rank changes the native charge time");
    var wand = registered("theurgy:mercurial_wand");
    verifyPool(wand, 1);
    require(
        TieredNeoAPI.getReforgeBaseItems(wand).contains(registered("theurgy:mercury_shard")),
        "The Mercurial Wand accepts a mercury shard in the paid reforge menu");
  }

  private static void verifyAutoloader(ServerPlayer player) {
    var item = (AutoloaderCrossbow) registered("irons_spellbooks:autoloader_crossbow");
    var normal = ranked(item, "ranged_ordinary");
    var fast = ranked(item, "ranged_fine_with_crossbow_tempo");
    var slow = ranked(item, "ranged_poor_with_crossbow_drag");
    int duration = AutoloaderCrossbow.getChargeDuration(fast, player);
    require(
        duration < AutoloaderCrossbow.getChargeDuration(normal, player)
            && AutoloaderCrossbow.getChargeDuration(slow, player)
                > AutoloaderCrossbow.getChargeDuration(normal, player)
            && AutoloaderCrossbow.getChargeDuration(normal, player)
                == 3 * CrossbowItem.getChargeDuration(new ItemStack(Items.CROSSBOW), player),
        "Reforging changes the auto charge without removing Iron's native multiplier");
    require(
        TieredNeoAPI.getReforgeBaseItems(item).contains(Items.IRON_INGOT),
        "The autoloader uses an iron ingot");
    var level = player.serverLevel();
    player.getInventory().clearContent();
    player.setItemInHand(InteractionHand.MAIN_HAND, fast);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 3));
    item.use(level, player, InteractionHand.MAIN_HAND);
    require(AutoloaderCrossbow.isLoading(fast), "Native use starts automatic loading");
    item.inventoryTick(fast, level, player, 0, true);
    player.setPose(Pose.CROUCHING);
    item.use(level, player, InteractionHand.MAIN_HAND);
    player.setPose(Pose.STANDING);
    require(
        !AutoloaderCrossbow.isLoading(fast) && player.getOffhandItem().getCount() == 3,
        "Native cancellation keeps all ammunition");
    item.use(level, player, InteractionHand.MAIN_HAND);
    item.inventoryTick(fast, level, player, 0, true);
    fast = ItemStack.parse(level.registryAccess(), fast.save(level.registryAccess())).orElseThrow();
    player.setItemInHand(InteractionHand.MAIN_HAND, fast);
    require(
        AutoloaderCrossbow.isLoading(fast)
            && AutoloaderCrossbow.getLoadingTicks(fast) == 1
            && ReforgeProfiles.has(fast, "ranged_fine_with_crossbow_tempo"),
        "Saving the ranked autoloader preserves an in-progress charge");
    for (int tick = 1; tick <= duration; tick++) item.inventoryTick(fast, level, player, 0, true);
    require(
        !CrossbowItem.isCharged(fast) && player.getOffhandItem().getCount() == 3,
        "The autoloader does not consume ammunition before the native completion tick");
    item.inventoryTick(fast, level, player, 0, true);
    require(
        CrossbowItem.isCharged(fast) && player.getOffhandItem().getCount() == 2,
        "The autoloader loads exactly one arrow");
    var charged = fast.get(DataComponents.CHARGED_PROJECTILES);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    paidReforge(player, fast);
    require(
        charged != null && charged.equals(fast.get(DataComponents.CHARGED_PROJECTILES)),
        "Paid reforging preserves the loaded projectile component");
    ModifierUtils.removeItemStackAttribute(fast);
    ModifierUtils.applyTierToStack(
        fast,
        profile("crossbow_epic_with_trajectory"),
        TieredNeoAPI.getTierAttribute(profile("crossbow_epic_with_trajectory")));
    player.setItemInHand(InteractionHand.MAIN_HAND, fast);
    item.use(level, player, InteractionHand.MAIN_HAND);
    var arrows =
        level.getEntitiesOfClass(
            AbstractArrow.class,
            player.getBoundingBox().inflate(4),
            arrow -> arrow.getOwner() == player);
    try {
      require(
          arrows.size() == 1 && RangedReforges.handled(arrows.getFirst()),
          "Native auto shot spawns one arrow with the reforge launch data");
      require(
          !CrossbowItem.isCharged(fast)
              && AutoloaderCrossbow.isLoading(fast)
              && player.getOffhandItem().getCount() == 2,
          "The shot starts the next load and does not spend its ammunition early");
    } finally {
      arrows.forEach(AbstractArrow::discard);
    }
  }

  private static void verifyWeaponSpell(
      ServerPlayer player, String weapon, AbstractSpell spell, int level) {
    var item = registered("irons_spellbooks:" + weapon);
    var stack = item.getDefaultInstance();
    ((IPresetSpellContainer) item).initializeSpellContainer(stack);
    paidReforge(player, stack);
    var builtIn = ISpellContainer.getOrCreate(stack).getSpellAtIndex(0);
    require(
        builtIn.getSpell() == spell && builtIn.getLevel() == level && builtIn.isLocked(),
        weapon + " keeps its locked native spell and level after paid reforging");
  }

  private static void paidReforge(ServerPlayer player, ItemStack stack) {
    var material = TieredNeoAPI.getReforgeBaseItems(stack.getItem());
    require(!material.isEmpty(), "Fixture has an explicit reforge material: " + stack.getItem());
    var menu = new ReforgeMenu(1, player.getInventory(), ContainerLevelAccess.NULL);
    require(menu.getSlot(1).getMaxStackSize() == 1, "One piece of equipment per paid attempt");
    menu.getSlot(0).set(new ItemStack(material.getFirst(), 2));
    menu.getSlot(1).set(stack);
    menu.getSlot(2).set(new ItemStack(Items.LAPIS_LAZULI, 2));
    menu.reforge();
    var actual = TieredNeoAPI.getTierId(stack);
    require(
        ReforgeProfiles.paidGrades(stack.getItem()).stream()
            .flatMap(grade -> grade.outcomes().stream())
            .anyMatch(outcome -> outcome.id().equals(actual)),
        "Paid roll belongs to the EMI outcome pool");
    require(
        menu.getSlot(0).getItem().getCount() == 1 && menu.getSlot(2).getItem().getCount() == 1,
        "Reforge spends exactly one material and one catalyst");
  }

  private static void verifyFieldStorage(ServerPlayer player) {
    var canteen = registered("legendarysurvivaloverhaul:canteen").getDefaultInstance();
    ThirstUtil.setCapacityTag(canteen, 2);
    ThirstUtil.setHydrationEnumTag(canteen, HydrationEnum.PURIFIED);
    paidReforge(player, canteen);
    require(
        ThirstUtil.getCapacityTag(canteen) == 2
            && ThirstUtil.getHydrationEnumTag(canteen) == HydrationEnum.PURIFIED,
        "Paid reforging preserves water quantity and purity");
    var item = registered("quark:seed_pouch");
    var pouch = ranked(item, "seed_pouch_legendary_row");
    var seeds = new SimpleContainer(new ItemStack(Items.WHEAT_SEEDS, 8));
    require(
        item.overrideStackedOnOther(pouch, new Slot(seeds, 0, 0, 0), ClickAction.SECONDARY, player)
            && seeds.isEmpty(),
        "Quark loads the actual seeds into the pouch");
    var storedItem =
        BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse("quark:stored_item"));
    require(storedItem != null && pouch.has(storedItem), "The pouch contains a native seed type");
    var seed = pouch.get(storedItem);
    paidReforge(player, pouch);
    require(
        Integer.valueOf(8).equals(seedCount(pouch)) && seed.equals(pouch.get(storedItem)),
        "Paid reforging preserves the stored seeds");
    var tier = profile("seed_pouch_legendary_row");
    ModifierUtils.removeItemStackAttribute(pouch);
    ModifierUtils.applyTierToStack(pouch, tier, TieredNeoAPI.getTierAttribute(tier));
    verifySeedRow(player, pouch);
  }

  private static Object seedCount(ItemStack pouch) {
    var count =
        BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse("quark:item_count"));
    return count == null ? null : pouch.get(count);
  }

  private static void verifySeedRow(ServerPlayer player, ItemStack pouch) {
    var level = player.serverLevel();
    Direction forward = player.getDirection();
    BlockPos start = player.blockPosition().relative(forward);
    int surface = Integer.MIN_VALUE;
    for (int step = 0; step < 3; step++) {
      BlockPos column = start.relative(forward, step);
      surface =
          Math.max(
              surface,
              level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()));
    }
    BlockPos origin = new BlockPos(start.getX(), surface, start.getZ());
    Vec3 previousPosition = player.position();
    var positions = List.of(origin, origin.relative(forward), origin.relative(forward, 2));
    List<BlockState> soil = positions.stream().map(level::getBlockState).toList();
    List<BlockState> top = positions.stream().map(pos -> level.getBlockState(pos.above())).toList();
    try {
      player.setPos(Vec3.atBottomCenterOf(origin.relative(forward.getOpposite()).above()));
      for (BlockPos pos : positions) {
        level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
      }
      var obstacle = positions.getLast().above();
      level.setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
      require(
          Blocks.WHEAT.defaultBlockState().canSurvive(level, positions.get(1).above()),
          "The next crop has native growing conditions before testing the obstacle");
      player.setItemInHand(InteractionHand.MAIN_HAND, pouch);
      var hit =
          new BlockHitResult(Vec3.atCenterOf(origin).add(0, 0.5, 0), Direction.UP, origin, false);
      require(
          pouch.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit))
              == InteractionResult.CONSUME,
          "Seed pouch places through Quark's native use");
      require(
          Integer.valueOf(6).equals(seedCount(pouch))
              && level.getBlockState(origin.above()).is(Blocks.WHEAT)
              && level.getBlockState(positions.get(1).above()).is(Blocks.WHEAT)
              && level.getBlockState(obstacle).is(Blocks.STONE),
          "A legendary row spends one stored seed per crop and stops at the obstacle: count="
              + seedCount(pouch)
              + " crops="
              + positions.stream().map(pos -> level.getBlockState(pos.above())).toList());
    } finally {
      player.setPos(previousPosition);
      for (int index = 0; index < positions.size(); index++) {
        level.setBlockAndUpdate(positions.get(index), soil.get(index));
        level.setBlockAndUpdate(positions.get(index).above(), top.get(index));
      }
    }
  }

  private static void verifySharedDefense(ServerPlayer player) {
    player.setItemSlot(
        EquipmentSlot.HEAD,
        ranked(Items.IRON_HELMET, "armor_head_legendary_air_with_second_impact"));
    player.setItemSlot(
        EquipmentSlot.CHEST,
        ranked(
            registered("irons_spellbooks:wandering_magician_chestplate"),
            "magic_armor_chest_legendary_ward_with_return_ward"));
    NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    var arrow = new Arrow(EntityType.ARROW, player.serverLevel());
    var arrowHit = new DamageContainer(player.damageSources().arrow(arrow, null), 8.0F);
    var spellHit = new DamageContainer(player.damageSources().magic(), 8.0F);
    NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(player, arrowHit));
    NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(player, spellHit));
    require(
        NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(player, arrowHit)).getNewDamage() == 8.0F
            && NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(player, spellHit)).getNewDamage()
                == 8.0F,
        "Untrained pieces suppress their physical and magical reforge responses");

    var skills = SkillsMod.getInstance();
    var combat = ResourceLocation.parse(ProgressionBridge.COMBAT_CATEGORY);
    skills.tryUnlockSkill(player, combat, "heavy_armor_handling", true);
    var magic = ResourceLocation.parse(ProgressionBridge.MAGIC_CATEGORY);
    skills.tryUnlockSkill(player, magic, "caster_armor_handling", true);
    NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(player, arrowHit));
    NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(player, spellHit));
    var reduced = NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(player, arrowHit));
    var blocked = NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(player, spellHit));
    require(
        reduced.getNewDamage() == 6.0F && blocked.getNewDamage() == 8.0F,
        "Physical and magic defensive responses share one activation budget");
    player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
    player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
  }

  private static void verifyArmorSpellSelection(ServerPlayer player) {
    var skills = SkillsMod.getInstance();
    var combat = ResourceLocation.parse(ProgressionBridge.COMBAT_CATEGORY);
    String training = "heavy_armor_handling";
    var helmSpell = SpellRegistry.MAGIC_MISSILE_SPELL.get();
    var offhandSpell = SpellRegistry.HEALING_CIRCLE_SPELL.get();
    var helmet = new ItemStack(Items.IRON_HELMET);
    var held = new ItemStack(Items.STICK);
    var helmSpells = ISpellContainer.create(1, true, true).mutableCopy();
    var heldSpells = ISpellContainer.create(1, true, false).mutableCopy();
    require(helmSpells.addSpell(helmSpell, 1, false), "Helmet fixture holds a spell");
    require(heldSpells.addSpell(offhandSpell, 1, false), "Offhand fixture holds a spell");
    ISpellContainer.set(helmet, helmSpells.toImmutable());
    ISpellContainer.set(held, heldSpells.toImmutable());
    var previousOffhand = player.getOffhandItem();
    player.setItemSlot(EquipmentSlot.HEAD, helmet);
    player.setItemInHand(InteractionHand.OFF_HAND, held);
    try {
      skills.lockSkill(player, combat, training);
      var untrained = new SpellSelectionManager(player);
      require(
          untrained.getSpellsForSlot(EquipmentSlot.HEAD.getName()).isEmpty()
              && untrained.getSpellForSlot(SpellSelectionManager.OFFHAND, 0).getSpell()
                  == offhandSpell,
          "Untrained armor is absent from Iron's spell selection and the offhand still works");

      skills.tryUnlockSkill(player, combat, training, true);
      var trained = new SpellSelectionManager(player);
      require(
          trained.getSpellForSlot(EquipmentSlot.HEAD.getName(), 0).getSpell() == helmSpell
              && trained.getSpellForSlot(SpellSelectionManager.OFFHAND, 0).getSpell()
                  == offhandSpell,
          "Training restores Iron's worn armor spell without changing the held spell");
    } finally {
      player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
      player.setItemInHand(InteractionHand.OFF_HAND, previousOffhand);
    }
  }

  private static void verifySpecialistArmor(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var skills = SkillsMod.getInstance();
    var combat = ResourceLocation.parse(ProgressionBridge.COMBAT_CATEGORY);
    var ranger = ResourceLocation.parse(ProgressionBridge.RANGER_CATEGORY);
    var protection =
        level
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.PROTECTION);
    double armorBefore = player.getAttributeValue(Attributes.ARMOR);
    var leather = new ItemStack(Items.LEATHER_CHESTPLATE);
    player.setItemSlot(EquipmentSlot.CHEST, leather);
    detectEquipmentUpdates(player);
    double armorWithLeather = player.getAttributeValue(Attributes.ARMOR);
    player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
    detectEquipmentUpdates(player);
    require(
        armorWithLeather - armorBefore == 3.0
            && player.getAttributeValue(Attributes.ARMOR) == armorBefore,
        "Wearing and removing ordinary leather updates armor in the fixture");
    var zombie = new Zombie(EntityType.ZOMBIE, level);
    var melee = player.damageSources().mobAttack(zombie);
    var projectile = player.damageSources().arrow(new Arrow(EntityType.ARROW, level), zombie);
    var iron =
        List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
    for (int index = 0; index < iron.size(); index++) {
      var slot = ArmorProficiency.SLOTS.get(index);
      var stack = new ItemStack(iron.get(index));
      if (slot == EquipmentSlot.CHEST) stack.enchant(protection, 4);
      player.setItemSlot(slot, stack);
    }
    detectEquipmentUpdates(player);
    require(
        armorSpeed(player) == -0.04, "Trained heavy armor gives a four-percent movement penalty");
    float ironMelee = protectedHit(player, melee);
    float ironProjectile = protectedHit(player, projectile);
    skills.lockSkill(player, combat, "heavy_armor_handling");
    detectEquipmentUpdates(player);
    require(
        armorSpeed(player) == -0.24 && protectedHit(player, melee) > ironMelee,
        "The same untrained iron slows retreat and loses protection");
    skills.tryUnlockSkill(player, combat, "heavy_armor_handling", true);
    for (var slot : ArmorProficiency.SLOTS) player.setItemSlot(slot, ItemStack.EMPTY);
    var inventory = player.inventoryMenu;
    var source = inventory.getSlot(9);
    var previous = source.getItem();
    var menus = List.of(inventory, new CuriosContainer(121, player.getInventory()));
    for (var set : SpecialistArmor.Set.values()) {
      String talent =
          set == SpecialistArmor.Set.WINDWARD ? "ranger_armor_training" : "rogue_armor_training";
      for (var piece : set.items()) {
        var stack = piece.getDefaultInstance();
        var slot = player.getEquipmentSlotForItem(stack);
        var menuSlot = inventory.getSlot(8 - slot.getIndex());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        require(
            !stack.canEquip(slot, player)
                && !menuSlot.mayPlace(stack)
                && !stack
                    .use(level, player, InteractionHand.MAIN_HAND)
                    .getResult()
                    .consumesAction(),
            "Untrained specialist armor is denied by the equipment predicate, menu and item use");
        require(session.takeArmorEquipDenial() != null, "Item use names the required training");
        for (var menu : menus) {
          var input = menu.getSlot(9);
          for (int button : new int[] {0, 1}) {
            input.set(piece.getDefaultInstance());
            menu.clicked(9, button, ClickType.QUICK_MOVE, player);
            var denial = session.takeArmorEquipDenial();
            require(
                player.getItemBySlot(slot).isEmpty() && input.getItem().is(piece),
                "Shift-click cannot equip untrained " + piece + " from " + menu.getClass());
            require(
                denial != null
                    && denial.getArgs().length == 1
                    && set.trainingName().equals(denial.getArgs()[0]),
                "Shift-click reports the required training for " + piece);
          }
        }
      }
      skills.tryUnlockSkill(player, ranger, talent, true);
      for (var piece : set.items()) {
        var stack = piece.getDefaultInstance();
        var slot = player.getEquipmentSlotForItem(stack);
        require(stack.canEquip(slot, player), "Ranger talent permits equipping the matching set");
        if (slot == EquipmentSlot.CHEST) stack.enchant(protection, 4);
        for (var menu : menus) {
          var input = menu.getSlot(9);
          for (int button : new int[] {0, 1}) {
            player.setItemSlot(slot, ItemStack.EMPTY);
            input.set(stack.copy());
            menu.clicked(9, button, ClickType.QUICK_MOVE, player);
            require(
                input.getItem().isEmpty()
                    && ItemStack.isSameItemSameComponents(player.getItemBySlot(slot), stack)
                    && session.takeArmorEquipDenial() == null,
                "Shift-click equips trained " + piece + " from " + menu.getClass());
          }
        }
      }
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      detectEquipmentUpdates(player);
      double trainedDefense = player.getAttributeValue(Attributes.ARMOR);
      int setDefense = set == SpecialistArmor.Set.WINDWARD ? 14 : 13;
      require(trainedDefense - armorBefore == setDefense, "Trained defense for " + set);
      require(
          set == SpecialistArmor.Set.WINDWARD
              ? protectedHit(player, projectile) < ironProjectile
                  && protectedHit(player, melee) > ironMelee
              : protectedHit(player, melee) < ironMelee
                  && protectedHit(player, projectile) > ironProjectile,
          "Matched Protection IV comparison distinguishes each set's specialty: " + set);
      if (set == SpecialistArmor.Set.WINDWARD) verifyWindwardEffects(player);
      else verifyDuskstrideEffects(player);

      var chest = player.getItemBySlot(EquipmentSlot.CHEST);
      float trainedProtection =
          EnchantmentHelper.getDamageProtection(
              level,
              player,
              player.damageSources().mobAttack(new Zombie(EntityType.ZOMBIE, level)));
      skills.lockSkill(player, ranger, talent);
      detectEquipmentUpdates(player);
      float undertrainedProtection =
          EnchantmentHelper.getDamageProtection(
              level,
              player,
              player.damageSources().mobAttack(new Zombie(EntityType.ZOMBIE, level)));
      double defenseLoss = setDefense * 0.90;
      double undertrainedDefense = player.getAttributeValue(Attributes.ARMOR);
      require(
          player.getItemBySlot(EquipmentSlot.CHEST) == chest
              && ArmorProficiency.undertrained(player, chest)
              && Math.abs(trainedDefense - undertrainedDefense - defenseLoss) < 0.001
              && trainedProtection == 4.0F
              && undertrainedProtection == trainedProtection,
          "Refund preserves "
              + set
              + " and Protection while scaling base armor ("
              + trainedDefense
              + " to "
              + undertrainedDefense
              + ", Protection "
              + trainedProtection
              + " to "
              + undertrainedProtection
              + ")");
      skills.tryUnlockSkill(player, ranger, talent, true);
      detectEquipmentUpdates(player);
      require(
          player.getItemBySlot(EquipmentSlot.CHEST) == chest
              && player.getAttributeValue(Attributes.ARMOR) == trainedDefense,
          "Relearning restores defense without replacing the equipped piece");
      for (var slot : ArmorProficiency.SLOTS) player.setItemSlot(slot, ItemStack.EMPTY);
    }
    source.set(previous);
  }

  private static void verifyWindwardEffects(ServerPlayer player) {
    var level = player.serverLevel();
    var target = new Zombie(EntityType.ZOMBIE, level);
    var arrow = new Arrow(EntityType.ARROW, level);
    var incomingArrow = player.damageSources().arrow(arrow, target);
    require(
        Math.abs(armorDamage(player, incomingArrow) - 8.2F) < 0.001F,
        "Windward jacket reduces projectile damage by 18 percent");

    var outgoingArrow = player.damageSources().arrow(arrow, player);
    target.setPos(player.getX() + 7.99, player.getY(), player.getZ());
    require(
        Math.abs(armorDamage(target, outgoingArrow) - 10.8F) < 0.001F,
        "Windward hood provides its own 8 percent arrow bonus within eight blocks");
    target.setPos(player.getX() + 8.0, player.getY(), player.getZ());
    require(
        Math.abs(armorDamage(target, outgoingArrow) - 13.176F) < 0.001F,
        "Full Windward adds its 22 percent arrow multiplier at eight blocks");
    var boots = player.getItemBySlot(EquipmentSlot.FEET);
    player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
    try {
      require(
          Math.abs(armorDamage(target, outgoingArrow) - 10.8F) < 0.001F,
          "A mixed set preserves the hood's arrow bonus");
    } finally {
      player.setItemSlot(EquipmentSlot.FEET, boots);
    }

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
    try {
      player.startUsingItem(InteractionHand.MAIN_HAND);
      require(armorSpeed(player) == 0.44, "Windward adds 40 percent while drawing");
    } finally {
      player.stopUsingItem();
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      armorSpeed(player);
    }
  }

  private static void verifyDuskstrideEffects(ServerPlayer player) {
    var level = player.serverLevel();
    var target = new Zombie(EntityType.ZOMBIE, level);
    require(
        Math.abs(armorDamage(player, player.damageSources().mobAttack(target)) - 8.8F) < 0.001F
            && Math.abs(armorDamage(player, player.damageSources().fall()) - 6.5F) < 0.001F,
        "Duskstride vest and boots reduce melee and fall damage");

    var attack =
        new LivingDamageEvent.Post(
            target, new DamageContainer(player.damageSources().playerAttack(player), 10.0F));
    var levelData = (ServerLevelData) level.getLevelData();
    long now = level.getGameTime();
    player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(registered("wetland_whimsy:dagger")));
    player.setSprinting(true);
    try {
      player.resetAttackStrengthTicker();
      ArmorEffects.meleeHit(attack);
      require(armorSpeed(player) == 0.16, "Duskstride sprints faster before the opening hit");

      fullyChargeAttack(player);
      ArmorEffects.meleeHit(attack);
      require(armorSpeed(player) == 0.44, "A charged light hit starts the Duskstride burst");
      levelData.setGameTime(now + 59);
      ArmorEffects.meleeHit(attack);
      require(armorSpeed(player) == 0.44, "Duskstride burst lasts 60 ticks");
      levelData.setGameTime(now + 60);
      require(armorSpeed(player) == 0.16, "A second hit does not extend the Duskstride burst");
      levelData.setGameTime(now + 119);
      ArmorEffects.meleeHit(attack);
      require(armorSpeed(player) == 0.16, "Duskstride cooldown lasts 120 ticks");
      levelData.setGameTime(now + 120);
      ArmorEffects.meleeHit(attack);
      require(armorSpeed(player) == 0.44, "Duskstride can trigger again at tick 120");

      var boots = player.getItemBySlot(EquipmentSlot.FEET);
      player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
      try {
        require(armorSpeed(player) == 0.15, "Removing one piece ends the Duskstride burst");
      } finally {
        player.setItemSlot(EquipmentSlot.FEET, boots);
      }
      require(armorSpeed(player) == 0.16, "Reequipping does not restore the spent burst");
    } finally {
      player.resetAttackStrengthTicker();
      player.setSprinting(false);
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      levelData.setGameTime(now + 240);
      armorSpeed(player);
      levelData.setGameTime(now);
    }
  }

  private static float armorDamage(LivingEntity wearer, DamageSource source) {
    var damage = new LivingDamageEvent.Pre(wearer, new DamageContainer(source, 10.0F));
    ArmorEffects.armorDamage(damage);
    return damage.getNewDamage();
  }

  private static float protectedHit(ServerPlayer player, DamageSource source) {
    float damage =
        CombatRules.getDamageAfterAbsorb(
            player,
            10.0F,
            source,
            (float) player.getAttributeValue(Attributes.ARMOR),
            (float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
    float enchantment = EnchantmentHelper.getDamageProtection(player.serverLevel(), player, source);
    damage = CombatRules.getDamageAfterMagicAbsorb(damage, enchantment);
    var event = new LivingDamageEvent.Pre(player, new DamageContainer(source, damage));
    ArmorEffects.armorDamage(event);
    return event.getNewDamage();
  }

  private static double armorSpeed(ServerPlayer player) {
    ArmorEffects.movement(new PlayerTickEvent.Post(player));
    var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
    return speed.getModifier(profile("armor_movement")).amount();
  }

  private static void fullyChargeAttack(ServerPlayer player) {
    try {
      var ticker = LivingEntity.class.getDeclaredField("attackStrengthTicker");
      ticker.setAccessible(true);
      ticker.setInt(player, 100);
    } catch (ReflectiveOperationException error) {
      throw new IllegalStateException("Could not prepare a charged attack in the fixture", error);
    }
  }

  private static void detectEquipmentUpdates(ServerPlayer player) {
    // This ServerStarted fixture has no game connection ticking its equipment.
    try {
      var method = LivingEntity.class.getDeclaredMethod("detectEquipmentUpdates");
      method.setAccessible(true);
      method.invoke(player);
    } catch (ReflectiveOperationException failure) {
      throw new IllegalStateException("Could not drive native equipment detection", failure);
    }
  }

  private static void verifyPaidCasting(ServerPlayer player) {
    var level = player.serverLevel();
    var spell = SpellRegistry.MAGIC_MISSILE_SPELL.get();
    var regeneration = player.getAttribute(AttributeRegistry.MANA_REGEN);
    require(regeneration != null, "The fixture has Iron's mana regeneration attribute");
    regeneration.setBaseValue(0.0);
    require(
        player.getAttributeValue(AttributeRegistry.MANA_REGEN) == 0.0,
        "Cast-cost measurement excludes passive regeneration");
    var staff =
        ranked(
            registered("irons_spellbooks:graybeard_staff"),
            "staff_epic_combat_with_combat_economy");
    player.setItemInHand(InteractionHand.MAIN_HAND, staff);
    var book = ranked(registered("irons_spellbooks:iron_spell_book"), "spellbook_legendary_refund");
    var magic = MagicData.getPlayerMagicData(player);
    magic.setServerPlayer(player);
    magic.getSyncedData();
    Utils.setPlayerSpellbookStack(player, book);
    require(
        Utils.getPlayerSpellbookStack(player) == book, "Fixture equips the ranked Curios focus");
    AbilitiesRegression.unlockMastery(player, spell, 5);
    AbilitiesRegression.unlock(player, "magic_spell_magic_missile");
    int rank = 4;
    var learned = SpellKnowledge.unlocked(player);
    require(SpellKnowledge.cap(spell, learned) >= rank, "Fixture can use rank-four Magic Missile");
    var abilityData = player.getPersistentData().getCompound("aeroscapes_reimagine_abilities");
    var ranks = abilityData.getCompound("ranks");
    ranks.putInt(spell.getSpellId(), rank);
    abilityData.put("ranks", ranks);
    player.getPersistentData().put("aeroscapes_reimagine_abilities", abilityData);
    require(SpellKnowledge.rank(player, spell, learned) == rank, "Fixture has stored rank four");
    PreparedAbilities.edit(player, 0, spell.getSpellId());
    require(
        PreparedAbilities.preparation(player).slots().getFirst().equals(spell.getSpellId()),
        "Fixture prepares Magic Missile before casting");
    magic.setMana(100.0F);
    require(
        SpellKnowledge.canStart(spell, player, book, rank, CastSource.SPELLBOOK, false),
        "Loaded spellbook, prepared rank and mastery permit a native cast");
    require(
        spell.attemptInitiateCast(
            book, rank, level, player, CastSource.SPELLBOOK, true, Curios.SPELLBOOK_SLOT),
        "Native spellbook combat cast starts");
    ((MagicManager) MagicHelper.MAGIC_MANAGER).tick(level);
    int nativeCost = spell.getManaCost(rank);
    double discountedCost = Math.ceil(nativeCost * 0.92);
    require(discountedCost < nativeCost, "Fixture spell costs enough to measure the discount");
    double expected = 100.0F - discountedCost;
    require(
        magic.getMana() == expected && magic.getPlayerCooldowns().isOnCooldown(spell),
        "The staff discounts a paid spell and keeps its native cooldown: "
            + magic.getMana()
            + " expected "
            + expected);
    float paidMana = magic.getMana();
    var source = SpellDamageSource.source(player, spell);
    NeoForge.EVENT_BUS.post(new LivingDeathEvent(new Zombie(EntityType.ZOMBIE, level), source));
    require(magic.getMana() == paidMana + 8.0F, "The legendary book refunds one paid kill");
    NeoForge.EVENT_BUS.post(new LivingDeathEvent(new Zombie(EntityType.ZOMBIE, level), source));
    require(magic.getMana() == paidMana + 8.0F, "A second kill cannot repeat the refund");
    magic.getPlayerCooldowns().removeCooldown(spell.getSpellId());
    var scroll = ItemRegistry.SCROLL.get().getDefaultInstance();
    ISpellContainer.createScrollContainer(spell, 4, scroll);
    player.setItemInHand(InteractionHand.OFF_HAND, scroll);
    float before = magic.getMana();
    require(
        spell.attemptInitiateCast(scroll, 4, level, player, CastSource.SCROLL, true, "offhand"),
        "Native scroll combat cast starts");
    ((MagicManager) MagicHelper.MAGIC_MANAGER).tick(level);
    NeoForge.EVENT_BUS.post(new LivingDeathEvent(new Zombie(EntityType.ZOMBIE, level), source));
    require(magic.getMana() == before && !magic.isCasting(), "A scroll remains a free cast");
    var missiles =
        level.getEntities(
            EntityRegistry.MAGIC_MISSILE_PROJECTILE.get(),
            player.getBoundingBox().inflate(2),
            projectile -> projectile.getOwner() == player);
    require(missiles.size() == 2, "Each cast creates one native projectile");
    missiles.forEach(Entity::discard);
  }

  private static void verifyCollector(ServerPlayer player) {
    var inventory = player.getInventory();
    inventory.clearContent();
    var collector = ranked(Items.IRON_PICKAXE, "pick_legendary_collector");
    player.setItemInHand(InteractionHand.MAIN_HAND, collector);
    var collected = dropStone(player, collector);
    require(
        collected.isRemoved() && inventory.countItem(Items.COBBLESTONE) == 3,
        "Collector picks up the actual stack once");
    for (int slot = 0; slot < inventory.items.size(); slot++) {
      if (slot != inventory.selected) inventory.setItem(slot, new ItemStack(Items.DIRT, 64));
    }
    var remainder = dropStone(player, collector);
    try {
      require(
          remainder.isAlive()
              && remainder.getItem().getCount() == 3
              && inventory.countItem(Items.COBBLESTONE) == 0,
          "Collector leaves the original drop when the inventory is full");
    } finally {
      remainder.discard();
    }
  }

  private static ItemEntity dropStone(ServerPlayer player, ItemStack tool) {
    var level = player.serverLevel();
    var pos = player.blockPosition();
    var drop =
        new ItemEntity(
            level,
            player.getX(),
            player.getY(),
            player.getZ(),
            new ItemStack(Items.COBBLESTONE, 3));
    drop.setDefaultPickUpDelay();
    CommonHooks.handleBlockDrops(
        level,
        pos,
        Blocks.STONE.defaultBlockState(),
        null,
        new ArrayList<>(List.of(drop)),
        player,
        tool);
    return drop;
  }

  private static float breakSpeed(ServerPlayer player, ItemStack stack, Block block) {
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    return NeoForge.EVENT_BUS
        .post(
            new PlayerEvent.BreakSpeed(
                player, block.defaultBlockState(), 10.0F, player.blockPosition()))
        .getNewSpeed();
  }

  private static ItemStack ranked(Item item, String path) {
    var stack = new ItemStack(item);
    var id = profile(path);
    var tier = TieredNeoAPI.getTierAttribute(id);
    require(tier != null && tier.isValid(item), "Missing fixture profile " + id);
    ModifierUtils.applyTierToStack(stack, id, tier);
    return stack;
  }

  private static int looseArrow(ServerPlayer player, ItemStack bow) {
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    return NeoForge.EVENT_BUS
        .post(new ArrowLooseEvent(player, bow, player.serverLevel(), 20, true))
        .getCharge();
  }

  private static void verifyPool(Item item, int minimumLegendary) {
    var grades = ReforgeProfiles.paidGrades(item);
    String name = BuiltInRegistries.ITEM.getKey(item).toString();
    require(
        grades.stream()
            .map(ReforgeProfiles.PaidGrade::weight)
            .toList()
            .equals(List.of(12, 47, 22, 11, 5, 3)),
        name + " preserves all six paid grade chances");
    var paid = new HashSet<ResourceLocation>();
    var legendary = new HashSet<ResourceLocation>();
    for (var grade : grades) {
      for (var outcome : grade.outcomes()) {
        require(outcome.profile().isValid(item) && paid.add(outcome.id()), name + " paid profile");
        if (grade.key().equals("legendary")) legendary.add(outcome.id());
      }
    }
    require(legendary.size() >= minimumLegendary, name + " offers its legendary outcomes");
    for (int attempt = 0; attempt < 96; attempt++) {
      require(
          paid.contains(ModifierUtils.getRandomAttributeIDFor(null, item, true)),
          name + " actual paid rolls stay in the displayed pool");
      var natural = ModifierUtils.getRandomAttributeIDFor(null, item, false);
      require(paid.contains(natural) && !legendary.contains(natural), name + " natural pool");
    }
  }

  private static Item registered(String id) {
    var key = ResourceLocation.parse(id);
    require(BuiltInRegistries.ITEM.containsKey(key), "Missing " + id);
    return BuiltInRegistries.ITEM.get(key);
  }

  private static ResourceLocation profile(String path) {
    return ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", path);
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
