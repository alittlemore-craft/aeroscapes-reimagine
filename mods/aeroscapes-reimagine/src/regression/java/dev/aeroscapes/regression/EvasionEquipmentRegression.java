package dev.aeroscapes.regression;

import io.github.alittlemorecraft.smoke_screens.SmokeArrows;
import io.github.alittlemorecraft.smoke_screens.SmokeCloudSync;
import io.github.alittlemorecraft.smoke_screens.SmokeCrossbowAmmo;
import io.github.alittlemorecraft.smoke_screens.SmokeProjectile;
import io.github.alittlemorecraft.smoke_screens.ThrownKnife;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class EvasionEquipmentRegression {
  private EvasionEquipmentRegression() {}

  static void verify(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var originalYaw = player.getYRot();
    var originalPitch = player.getXRot();
    var changed = new HashMap<BlockPos, BlockState>();
    try {
      verifyCrossbow(session, changed);
      verifyDispenser(session, changed);
      verifyKnife(player, changed);
    } finally {
      player.setYRot(originalYaw);
      player.setXRot(originalPitch);
      changed.forEach(level::setBlockAndUpdate);
    }
  }

  private static void verifyKnife(ServerPlayer player, Map<BlockPos, BlockState> changed) {
    var level = player.serverLevel();
    player.setYRot(0);
    player.setXRot(0);
    var eye = player.getEyePosition();
    for (int step = 1; step <= 4; step++) {
      put(level, BlockPos.containing(eye.add(0, 0, step)), Blocks.AIR.defaultBlockState(), changed);
    }
    var target = java.util.Objects.requireNonNull(EntityType.PIG.create(level));
    target.setNoAi(true);
    target.setNoGravity(true);
    target.moveTo(eye.x, eye.y - 0.5, eye.z + 3);
    require(level.addFreshEntity(target), "Unarmored knife target spawns");
    var knife =
        net.minecraft.core.registries.BuiltInRegistries.ITEM
            .get(ResourceLocation.parse("smoke_screens:throwing_knife"))
            .getDefaultInstance();
    player.setItemInHand(InteractionHand.MAIN_HAND, knife);
    knife.use(level, player, InteractionHand.MAIN_HAND);
    var projectiles = level.getEntitiesOfClass(ThrownKnife.class, new AABB(eye, eye).inflate(3));
    try {
      require(projectiles.size() == 1, "Using the knife launches its projectile");
      float health = target.getHealth();
      var projectile = projectiles.getFirst();
      for (int tick = 0; tick < 4 && !projectile.isRemoved(); tick++) projectile.tick();
      require(
          target.getHealth() == health - 6,
          "Thrown knife deals three hearts to an unarmored target");
    } finally {
      target.discard();
      projectiles.forEach(Entity::discard);
    }
  }

  private static void verifyCrossbow(
      TestShipPlayerSession session, Map<BlockPos, BlockState> changed) {
    var player = session.player;
    var level = player.serverLevel();
    var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
    var crossbow = Items.CROSSBOW.getDefaultInstance();
    crossbow.enchant(enchantments.getOrThrow(Enchantments.MULTISHOT), 1);
    player.setYRot(0);
    player.setXRot(0);
    var smoke = load(level, "aeroscapes_reimagine:smoke_arrow", "medium_medium");
    charge(player, crossbow, smoke);
    var restored =
        ItemStack.parse(level.registryAccess(), crossbow.save(level.registryAccess()))
            .orElseThrow();
    var ammo =
        restored
            .getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY)
            .getItems();
    require(
        ammo.size() == 3
            && ItemStack.isSameItemSameComponents(ammo.getFirst(), smoke)
            && ammo.subList(1, 3).stream()
                .allMatch(
                    arrow ->
                        arrow.is(Items.ARROW) && arrow.has(DataComponents.INTANGIBLE_PROJECTILE)),
        "A saved Multishot crossbow retains the load and two ordinary side arrows");
    player.setItemInHand(InteractionHand.MAIN_HAND, restored);
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    require(
        CrossbowItem.isCharged(restored)
            && restored.getDamageValue() == 0
            && arrows(player).isEmpty(),
        "An untrained Ranger cannot fire a smoke-loaded crossbow");
    var inventory = player.getInventory();
    int ordinaryAmmo = inventory.countItem(Items.ARROW);
    player.setShiftKeyDown(true);
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    player.setShiftKeyDown(false);
    int returned = inventory.findSlotMatchingItem(smoke);
    require(
        !CrossbowItem.isCharged(restored)
            && returned >= 0
            && inventory.countItem(smoke.getItem()) == 1
            && inventory.countItem(Items.ARROW) == ordinaryAmmo
            && arrows(player).isEmpty(),
        "Crouching returns the paid smoke load without firing or returning the Multishot copies");
    charge(player, restored, inventory.removeItem(returned, 1));
    MartialClassRegression.learnSmokeArrow(player);

    for (int step = 1; step < 5; step++) {
      put(
          level,
          BlockPos.containing(player.getEyePosition().add(0, 0, step)),
          step == 4 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(),
          changed);
    }
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    var arrows = arrows(player);
    try {
      var bolts = arrows.stream().filter(SmokeCrossbowAmmo::isSmokeBolt).toList();
      require(
          !CrossbowItem.isCharged(restored) && arrows.size() == 3 && bolts.size() == 1,
          "A trained Ranger fires one smoke bolt in the native Multishot spread");
      var bolt = bolts.getFirst();
      require(bolt.pickup == AbstractArrow.Pickup.DISALLOWED, "Smoke bolts cannot be retrieved");
      for (int tick = 0; tick < 5; tick++) bolt.tick();
      assertCloud(session, 3.5F, 12);
    } finally {
      arrows.forEach(Entity::discard);
    }

    var piercing = Items.CROSSBOW.getDefaultInstance();
    piercing.enchant(enchantments.getOrThrow(Enchantments.PIERCING), 2);
    charge(player, piercing, load(level, "aeroscapes_reimagine:smoke_arrow", "small_short"));
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    var pierced = arrows(player);
    try {
      require(
          pierced.size() == 1
              && pierced.getFirst().getPierceLevel() == 2
              && SmokeCrossbowAmmo.isSmokeBolt(pierced.getFirst()),
          "A smoke bolt retains vanilla Piercing");
    } finally {
      pierced.forEach(Entity::discard);
    }

    var ordinaryCrossbow = Items.CROSSBOW.getDefaultInstance();
    ordinaryCrossbow.enchant(enchantments.getOrThrow(Enchantments.MULTISHOT), 1);
    charge(player, ordinaryCrossbow, Items.ARROW.getDefaultInstance());
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    var ordinary = arrows(player);
    try {
      require(
          ordinary.size() == 3 && ordinary.stream().noneMatch(SmokeCrossbowAmmo::isSmokeBolt),
          "Ordinary Multishot arrows retain their native behavior");
    } finally {
      ordinary.forEach(Entity::discard);
    }

    var firework = Items.FIREWORK_ROCKET.getDefaultInstance();
    charge(player, Items.CROSSBOW.getDefaultInstance(), firework);
    Items.CROSSBOW.use(level, player, InteractionHand.MAIN_HAND);
    var rockets =
        level.getEntitiesOfClass(
            FireworkRocketEntity.class,
            player.getBoundingBox().inflate(3),
            rocket -> rocket.getOwner() == player);
    try {
      require(rockets.size() == 1, "An ordinary rocket still fires from the offhand charge");
    } finally {
      rockets.forEach(Entity::discard);
    }
  }

  private static void verifyDispenser(
      TestShipPlayerSession session, Map<BlockPos, BlockState> changed) {
    var player = session.player;
    var level = player.serverLevel();
    var dispenser = player.blockPosition().east(7).above();
    var outlet = dispenser.east();
    var power = dispenser.west();
    var target = outlet.east(2);
    put(level, power, Blocks.AIR.defaultBlockState(), changed);
    put(level, outlet, Blocks.STONE.defaultBlockState(), changed);
    put(
        level,
        dispenser,
        Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST),
        changed);
    var container = (DispenserBlockEntity) level.getBlockEntity(dispenser);
    require(container != null, "Install a working dispenser");
    var cartridge = load(level, "smoke_screens:smoke_cartridge", "small_long");
    container.setItem(0, cartridge.copyWithCount(2));
    pulse(level, dispenser, power);
    require(
        container.getItem(0).getCount() == 2 && !session.hasPayload(SmokeCloudSync.Batch.class),
        "A blocked outlet jams without spending a cartridge or making smoke");
    put(level, outlet, Blocks.AIR.defaultBlockState(), changed);
    pulse(level, dispenser, power);
    var cloud = assertCloud(session, 2.5F, 16);
    require(
        cloud.center().equals(Vec3.atCenterOf(outlet)) && container.getItem(0).getCount() == 1,
        "One pulse spends one cartridge and lays smoke at the outlet");

    put(level, outlet.east(), Blocks.AIR.defaultBlockState(), changed);
    put(level, target, Blocks.STONE.defaultBlockState(), changed);
    container.setItem(0, load(level, "smoke_screens:smoke_bomb", "large_short").copyWithCount(2));
    pulse(level, dispenser, power);
    var projectiles =
        level.getEntitiesOfClass(
            SmokeProjectile.class,
            new AABB(Vec3.atCenterOf(dispenser), Vec3.atCenterOf(target)).inflate(1));
    try {
      require(
          projectiles.size() == 1
              && container.getItem(0).getCount() == 1
              && !session.hasPayload(SmokeCloudSync.Batch.class),
          "A bomb travels as a single physical projectile, with no outlet cloud");
      var bomb = projectiles.getFirst();
      for (int tick = 0; tick < 6 && !bomb.isRemoved(); tick++) bomb.tick();
      cloud = assertCloud(session, 4.5F, 8);
      require(
          bomb.isRemoved() && cloud.center().x > outlet.getX() + 1,
          "The bomb makes smoke on impact");
    } finally {
      projectiles.forEach(Entity::discard);
      container.setItem(0, ItemStack.EMPTY);
    }
  }

  private static void pulse(ServerLevel level, BlockPos dispenser, BlockPos power) {
    level.setBlockAndUpdate(power, Blocks.REDSTONE_BLOCK.defaultBlockState());
    var state = level.getBlockState(dispenser);
    require(
        state.getValue(DispenserBlock.TRIGGERED), "A vanilla redstone edge triggers the dispenser");
    state.tick(level, dispenser, level.random);
    level.setBlockAndUpdate(power, Blocks.AIR.defaultBlockState());
  }

  private static void put(
      ServerLevel level, BlockPos pos, BlockState state, Map<BlockPos, BlockState> changed) {
    changed.putIfAbsent(pos, level.getBlockState(pos));
    level.setBlockAndUpdate(pos, state);
  }

  private static SmokeArrows.Cloud assertCloud(
      TestShipPlayerSession session, float radius, int seconds) {
    var cloud = session.takeSmokeCloud();
    require(
        cloud.radius() == radius && cloud.end() - cloud.start() == 20L * seconds,
        "Deployment preserves the loaded cloud radius and duration");
    return cloud;
  }

  private static List<AbstractArrow> arrows(ServerPlayer owner) {
    return owner
        .serverLevel()
        .getEntitiesOfClass(
            AbstractArrow.class,
            owner.getBoundingBox().inflate(5),
            arrow -> arrow.getOwner() == owner);
  }

  private static void charge(ServerPlayer player, ItemStack crossbow, ItemStack ammo) {
    require(!CrossbowItem.isCharged(crossbow), "Use an empty crossbow for each loading scenario");
    player.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
    player.setItemInHand(InteractionHand.OFF_HAND, ammo.copy());
    require(
        player.getProjectile(crossbow).is(ammo.getItem()),
        "Native crossbow selects the offhand item");
    Items.CROSSBOW.use(player.level(), player, InteractionHand.MAIN_HAND);
    Items.CROSSBOW.releaseUsing(crossbow, player.level(), player, 1);
    player.stopUsingItem();
    require(
        CrossbowItem.isCharged(crossbow) && player.getOffhandItem().isEmpty(),
        "Charging spends one ammunition and fills the native projectile component");
  }

  private static ItemStack load(ServerLevel level, String id, String load) {
    var stack = new CompoundTag();
    stack.putString("id", ResourceLocation.parse(id).toString());
    stack.putInt("count", 1);
    var components = new CompoundTag();
    components.putString("smoke_screens:load", load);
    stack.put("components", components);
    return ItemStack.parse(level.registryAccess(), stack).orElseThrow();
  }

  private static void require(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
