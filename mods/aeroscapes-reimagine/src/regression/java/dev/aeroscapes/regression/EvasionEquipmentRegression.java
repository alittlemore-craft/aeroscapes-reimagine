package dev.aeroscapes.regression;

import io.github.alittlemorecraft.endurance.hook.Hooks;
import io.github.alittlemorecraft.smoke_screens.AimedBlink;
import io.github.alittlemorecraft.smoke_screens.BlinkPhial;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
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
      verifyKnifeFlight(player, changed);
      verifyPhials(player);
      verifyPickup(player, changed);
      verifyPowder(player, changed);
      verifyBlink(session, changed);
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
            .get(ResourceLocation.parse("evasion:throwing_knife"))
            .getDefaultInstance();
    player.setItemInHand(InteractionHand.MAIN_HAND, knife);
    knife.use(level, player, InteractionHand.MAIN_HAND);
    var projectiles = level.getEntitiesOfClass(ThrownKnife.class, new AABB(eye, eye).inflate(3));
    try {
      require(projectiles.size() == 1, "Using the knife launches its projectile");
      float health = target.getHealth();
      var projectile = projectiles.getFirst();
      for (int tick = 0; tick < 4 && !projectile.isRemoved(); tick++)
        level.tickNonPassenger(projectile);
      require(
          target.getHealth() == health - 6 && projectile.isRemoved(),
          "Thrown knife deals three hearts to an unarmored target");
    } finally {
      target.discard();
      projectiles.forEach(Entity::discard);
    }
  }

  private static ThrownKnife throwKnife(ServerPlayer player, Vec3 from, float pitch) {
    var level = player.serverLevel();
    player.absMoveTo(from.x, from.y, from.z, 0, pitch);
    var stack = gear("throwing_knife");
    player.getCooldowns().removeCooldown(stack.getItem());
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    stack.use(level, player, InteractionHand.MAIN_HAND);
    var shots =
        level.getEntitiesOfClass(
            ThrownKnife.class,
            player.getBoundingBox().inflate(2),
            shot -> shot.getOwner() == player);
    require(shots.size() == 1 && stack.isEmpty(), "One blade leaves the thrower's hand");
    return shots.getFirst();
  }

  private static void fly(ServerLevel level, ThrownKnife shot, int steps) {
    var clock = level.getServer().getWorldData().overworldData();
    // Direct projectile.tick() calls skip both entity age and the server's tick hooks.
    for (int i = 0; i < steps && !shot.isRemoved() && !shot.embedded(); i++) {
      clock.setGameTime(clock.getGameTime() + 1);
      level.tickNonPassenger(shot);
    }
  }

  private static void verifyKnifeFlight(ServerPlayer player, Map<BlockPos, BlockState> changed) {
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    long start = clock.getGameTime();
    var origin = player.position();
    var movement = player.getKnownMovement();
    var base =
        player.blockPosition().atY(Math.min(player.getBlockY(), level.getMaxBuildHeight() - 140));
    var launch = Vec3.atBottomCenterOf(base);
    var target = java.util.Objects.requireNonNull(EntityType.PIG.create(level));
    var shots = new java.util.ArrayList<ThrownKnife>();
    try {
      player.setKnownMovement(Vec3.ZERO);
      // Allow lateral dispersion for the full descent from the upper island.
      for (var pos : BlockPos.betweenClosed(base.offset(-1, -1, -1), base.offset(1, 135, 1))) {
        if (pos.getY() < base.getY())
          put(level, pos.immutable(), Blocks.STONE.defaultBlockState(), changed);
        else if (!level.isEmptyBlock(pos))
          put(level, pos.immutable(), Blocks.AIR.defaultBlockState(), changed);
      }
      var returning = throwKnife(player, launch, -90);
      shots.add(returning);
      player.setPos(launch.add(3, 0, 0));
      fly(level, returning, 62);
      require(
          !returning.isRemoved()
              && returning.tickCount == 62
              && returning.getY() > launch.y
              && returning.getDeltaMovement().y < 0,
          "A vertical knife survives the apex and descends");
      fly(level, returning, 35);
      require(
          returning.embedded() && Math.abs(returning.getY() - launch.y) < .3,
          "Stepping aside lets the returning knife stick in the floor");
      long impact = clock.getGameTime();
      clock.setGameTime(impact + 1199);
      level.tickNonPassenger(returning);
      require(!returning.isRemoved(), "Flight time does not shorten the pickup window");
      clock.setGameTime(impact + 1200);
      level.tickNonPassenger(returning);
      require(returning.isRemoved(), "The blade expires 60 seconds after impact");

      var falling = throwKnife(player, launch, -90);
      shots.add(falling);
      player.setPos(launch.add(3, 0, 0));
      fly(level, falling, 62);
      target.setNoAi(true);
      target.setNoGravity(true);
      target.setPos(falling.getX(), launch.y, falling.getZ());
      require(level.addFreshEntity(target), "A creature moves under the falling blade");
      float health = target.getHealth();
      fly(level, falling, 35);
      require(
          falling.isRemoved() && target.getHealth() == health - 6,
          "A descending knife deals three hearts and is spent on a living hit");
      target.discard();

      var dropped = throwKnife(player, launch.add(0, 132, 0), 90);
      shots.add(dropped);
      fly(level, dropped, 110);
      require(
          dropped.tickCount > 60 && dropped.embedded() && Math.abs(dropped.getY() - launch.y) < .3,
          "A throw down from a high island reaches the lower floor");
      dropped.discard();

      var edge = base.atY(level.getMinBuildHeight());
      for (int y = 0; y < 5; y++)
        put(level, edge.above(y), Blocks.AIR.defaultBlockState(), changed);
      var lost = throwKnife(player, Vec3.atBottomCenterOf(edge.above(2)), 90);
      shots.add(lost);
      fly(level, lost, 80);
      require(lost.isRemoved() && !lost.embedded(), "A miss into the void leaves no blade");
    } finally {
      shots.forEach(Entity::discard);
      target.discard();
      clock.setGameTime(start);
      player.absMoveTo(origin.x, origin.y, origin.z, 0, 0);
      player.setKnownMovement(movement);
    }
  }

  private static ItemStack gear(String name) {
    var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("evasion:" + name));
    require(item != Items.AIR, name + " is registered");
    return item.getDefaultInstance();
  }

  private static void verifyPhials(ServerPlayer player) {
    var level = player.serverLevel();
    var recipes = level.getRecipeManager();
    player.setOnGround(true);
    for (String name :
        List.of("slipstep_phial", "blink_phial", "blink_phial_ii", "blink_phial_iii")) {
      var phial = gear(name);
      phial.set(
          DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Keepsake"));
      player.setItemInHand(InteractionHand.MAIN_HAND, phial);
      var before = player.position();
      var copy = phial.copy();
      var result = phial.use(level, player, InteractionHand.MAIN_HAND);
      require(
          result.getResult() == InteractionResult.FAIL
              && !player.isUsingItem()
              && player.position().equals(before)
              && ItemStack.matches(copy, phial),
          name + " cannot be used in Survival and remains unchanged");
    }
    for (var input :
        List.of(
            new SmithingRecipeInput(
                Items.ENDER_PEARL.getDefaultInstance(),
                gear("blink_phial"),
                Items.DIAMOND.getDefaultInstance()),
            new SmithingRecipeInput(
                Items.POPPED_CHORUS_FRUIT.getDefaultInstance(),
                gear("blink_phial_ii"),
                Items.END_CRYSTAL.getDefaultInstance()))) {
      require(
          recipes.getRecipeFor(RecipeType.SMITHING, input, level).isEmpty(),
          "Old phials do not unlock standalone smithing upgrades in the pack");
    }
    var treasure =
        level
            .getServer()
            .reloadableRegistries()
            .getLootTable(
                ResourceKey.create(
                    Registries.LOOT_TABLE,
                    ResourceLocation.parse("evasion:inject/slipstep_dungeon")));
    var loot =
        new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, player.position())
            .create(LootContextParamSets.CHEST);
    for (int seed = 1; seed <= 512; seed++) {
      require(
          treasure.getRandomItems(loot, seed * 0x9e3779b97f4a7c15L).isEmpty(),
          "The pack replaces the shared phial chest injection");
    }
  }

  private static void verifyPowder(ServerPlayer player, Map<BlockPos, BlockState> changed) {
    var level = player.serverLevel();
    var input =
        CraftingInput.of(
            3,
            1,
            List.of(
                Items.GLOWSTONE_DUST.getDefaultInstance(),
                Items.SUGAR.getDefaultInstance(),
                Items.PAPER.getDefaultInstance()));
    var recipe =
        level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
    var powder = recipe.value().assemble(input, level.registryAccess());
    require(
        powder.is(gear("revealing_powder").getItem()) && powder.getCount() == 2,
        "Paper, sugar and glowstone dust make two doses");
    var invisible =
        BuiltInRegistries.MOB_EFFECT
            .getHolder(ResourceLocation.parse("irons_spellbooks:true_invisibility"))
            .orElseThrow();
    var origin = player.position();
    var wall = BlockPos.containing(player.getEyePosition()).south(2);
    put(level, wall, Blocks.STONE.defaultBlockState(), changed);
    var target = java.util.Objects.requireNonNull(EntityType.PIG.create(level));
    target.setNoAi(true);
    target.setNoGravity(true);
    target.setPos(origin.add(1, 0, 1.5));
    require(level.addFreshEntity(target), "Stationary powder target spawns");
    try {
      player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200));
      target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200));
      target.addEffect(new MobEffectInstance(invisible, 200));
      require(
          player.hasEffect(MobEffects.INVISIBILITY)
              && target.hasEffect(MobEffects.INVISIBILITY)
              && target.hasEffect(invisible),
          "Both kinds of invisibility are active before the throw");
      player.setItemInHand(InteractionHand.MAIN_HAND, powder);
      powder.use(level, player, InteractionHand.MAIN_HAND);
      var doses =
          level.getEntitiesOfClass(
              SmokeProjectile.class,
              player.getBoundingBox().inflate(3),
              p -> p.getItem().is(powder.getItem()));
      require(doses.size() == 1 && powder.getCount() == 1, "Throwing powder spends one dose");
      var dose = doses.getFirst();
      try {
        for (int i = 0; i < 5 && !dose.isRemoved(); i++) dose.tick();
        require(
            dose.isRemoved()
                && !player.hasEffect(MobEffects.INVISIBILITY)
                && !target.hasEffect(MobEffects.INVISIBILITY)
                && !target.hasEffect(invisible),
            "One burst dispels both invisibility effects and includes the thrower");
        target.addEffect(new MobEffectInstance(invisible, 200));
        require(target.hasEffect(invisible), "A fresh cast succeeds after the burst");
      } finally {
        dose.discard();
      }
    } finally {
      target.discard();
      player.removeEffect(MobEffects.INVISIBILITY);
      put(level, wall, Blocks.AIR.defaultBlockState(), changed);
    }
  }

  private static void verifyPickup(ServerPlayer player, Map<BlockPos, BlockState> changed) {
    var level = player.serverLevel();
    var wall = BlockPos.containing(player.getEyePosition()).south(3);
    put(level, wall, Blocks.STONE.defaultBlockState(), changed);
    var knife = gear("throwing_knife");
    var item = knife.getItem();
    player.getCooldowns().removeCooldown(item);
    player.setItemInHand(InteractionHand.MAIN_HAND, knife);
    knife.use(level, player, InteractionHand.MAIN_HAND);
    var projectiles =
        level.getEntitiesOfClass(ThrownKnife.class, player.getBoundingBox().inflate(3));
    require(projectiles.size() == 1 && knife.isEmpty(), "Throwing a knife spends one");
    var projectile = projectiles.getFirst();
    try {
      for (int i = 0; i < 6 && !projectile.embedded(); i++) level.tickNonPassenger(projectile);
      require(
          projectile.embedded() && !projectile.isRemoved(),
          "A block hit leaves a recoverable blade");
      var saved = projectile.saveWithoutId(new CompoundTag());
      var stored = java.util.Objects.requireNonNull(projectile.getType().create(level));
      stored.load(saved);
      require(
          stored instanceof ThrownKnife restored
              && restored.embedded()
              && restored.getItem().is(item),
          "Embedded state and item survive a save");
      var inventory = player.getInventory();
      var before = inventory.items.stream().map(ItemStack::copy).toList();
      try {
        for (int slot = 0; slot < before.size(); slot++)
          inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        projectile.playerTouch(player);
        require(!projectile.isRemoved(), "A full inventory leaves the knife in place");
      } finally {
        for (int slot = 0; slot < before.size(); slot++) inventory.setItem(slot, before.get(slot));
      }
      int count = inventory.countItem(item);
      projectile.playerTouch(player);
      projectile.playerTouch(player);
      require(
          projectile.isRemoved() && inventory.countItem(item) == count + 1,
          "Contact awards a lodged knife once");
      put(level, wall, Blocks.AIR.defaultBlockState(), changed);
      stored.tick();
      require(!((ThrownKnife) stored).embedded(), "A removed support releases the saved blade");
    } finally {
      projectile.discard();
    }
  }

  private static void verifyBlinkLimits(
      ServerPlayer player, BlockPos start, Map<BlockPos, BlockState> changed) {
    var level = player.serverLevel();
    for (int z = 1; z <= 25; z++) {
      for (int y = -1; y <= 3; y++)
        put(level, start.offset(0, y, z), Blocks.AIR.defaultBlockState(), changed);
    }
    int rank = 0;
    for (int reach : List.of(16, 20, 24)) {
      rank++;
      // From the middle of a block these walls are half a block inside and outside reach.
      var inside = start.south(reach).above();
      var outside = inside.south();
      put(level, outside, Blocks.STONE.defaultBlockState(), changed);
      var open = AimedBlink.aim(player, rank, 1);
      var expected = player.position().add(0, 0, reach);
      require(
          open.valid() && !open.supported() && open.point().distanceToSqr(expected) < 1e-8,
          "An out-of-range wall leaves a level air target exactly " + reach + " blocks away");
      put(level, inside.below(), Blocks.STONE.defaultBlockState(), changed);
      require(
          !AimedBlink.aim(player, rank, 1).valid()
              && !AimedBlink.blink(player, rank, open.point(), false),
          "Clear sight over a block cannot place the player's feet inside it");
      put(level, inside.below(), Blocks.AIR.defaultBlockState(), changed);
      put(level, inside, Blocks.STONE.defaultBlockState(), changed);
      put(level, inside.above(), Blocks.STONE.defaultBlockState(), changed);
      var target = AimedBlink.aim(player, rank, 1);
      require(
          target.valid()
              && !target.supported()
              && target.point().z > inside.getZ() - 1
              && target.point().z < inside.getZ(),
          "Blink must stop just before the wall at range " + reach);
      put(level, inside, Blocks.AIR.defaultBlockState(), changed);
      put(level, inside.above(), Blocks.AIR.defaultBlockState(), changed);
      put(level, outside, Blocks.AIR.defaultBlockState(), changed);
    }
  }

  static void verifySuspendedBlink(
      TestShipPlayerSession session, AimedBlink.Target target, Runnable confirmSkill) {
    var player = session.player;
    var level = player.serverLevel();
    var mode = player.gameMode.getGameModeForPlayer();
    var main = player.getMainHandItem();
    var off = player.getOffhandItem();
    var phial = gear("blink_phial_iii");
    var hook =
        BuiltInRegistries.ITEM
            .get(ResourceLocation.parse("endurance:iron_grappling_hook"))
            .getDefaultInstance();
    var ceiling = player.blockPosition().above(4);
    var previous = level.getBlockState(ceiling);
    level.setBlockAndUpdate(ceiling, Blocks.STONE.defaultBlockState());
    try {
      // Only Creative players can use the phial in this pack.
      player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
      player.setItemInHand(InteractionHand.MAIN_HAND, phial);
      player.setItemInHand(InteractionHand.OFF_HAND, hook);
      player.setXRot(-90);
      hook.use(level, player, InteractionHand.OFF_HAND);
      player.setXRot(0);
      player.setOnGround(false);
      phial.use(level, player, InteractionHand.MAIN_HAND);
      require(player.getUseItem() == phial, "A phial can aim before suspension");
      for (int i = 0; i < 4 && !Hooks.anchored(player); i++) Hooks.tick(player);
      require(Hooks.loadBearing(player), "A taut overhead hook supports the player");
      var anchor = Hooks.anchorIdentity(player);
      var position = player.position();
      session.receivePlayPayload(new BlinkPhial.Release(target.point(), false), "1");
      require(!player.isUsingItem(), "Hanging rejects the pending release and closes aim");
      var denied = phial.use(level, player, InteractionHand.MAIN_HAND);
      require(
          denied.getResult() == InteractionResult.FAIL
              && !player.isUsingItem()
              && !AimedBlink.aim(player, 3, 1).valid()
              && !AimedBlink.blink(player, 3, target.point(), false)
              && !AimedBlink.blink(player, 3)
              && !player.getCooldowns().isOnCooldown(phial.getItem()),
          "Hanging blocks phial use, preview and confirmation without spending cooldown");
      player.gameMode.changeGameModeForPlayer(mode);
      confirmSkill.run();
      require(
          player.position().equals(position)
              && anchor != null
              && Hooks.anchorIdentity(player) == anchor,
          "Neither Blink moves the player or releases the hook");
      hook.use(level, player, InteractionHand.OFF_HAND);
      require(AimedBlink.aim(player, 3, 1).valid(), "Releasing the hook allows Blink immediately");
    } finally {
      Hooks.release(player);
      player.stopUsingItem();
      player.setItemInHand(InteractionHand.MAIN_HAND, main);
      player.setItemInHand(InteractionHand.OFF_HAND, off);
      player.gameMode.changeGameModeForPlayer(mode);
      level.setBlockAndUpdate(ceiling, previous);
    }
  }

  private static void verifyBlink(
      TestShipPlayerSession session, Map<BlockPos, BlockState> changed) {
    var player = session.player;
    var level = player.serverLevel();
    var start = player.blockPosition();
    var landing = start.south(4);
    for (int z = 0; z <= 5; z++) {
      for (int y = -1; y <= 3; y++)
        put(level, start.offset(0, y, z), Blocks.AIR.defaultBlockState(), changed);
    }
    var origin = Vec3.atBottomCenterOf(start);
    player.absMoveTo(origin.x, origin.y, origin.z, 0, 0);
    player.setYHeadRot(45);
    player.setOnGround(false);
    verifyBlinkLimits(player, start, changed);
    player.fallDistance = 8;
    var clear = AimedBlink.aim(player, 1, 1);
    require(
        clear.valid()
            && !clear.supported()
            && AimedBlink.blink(player, 1, clear.point(), false)
            && player.position().distanceToSqr(origin.add(0, 0, 16)) < 1e-8,
        "Aiming into open air travels the full distance at the original height");
    session.acknowledgeTeleport();
    require(!player.onGround() && player.fallDistance == 8, "Open air preserves accumulated fall");
    player.absMoveTo(origin.x, origin.y, origin.z, 0, 0);
    put(level, landing.above(), Blocks.STONE.defaultBlockState(), changed);
    player.setXRot((float) Math.toDegrees(Math.atan2(player.getEyeHeight() - 1.9, 3.5)));
    var lip = AimedBlink.aim(player, 1, 1);
    require(
        lip.valid()
            && lip.supported()
            && lip.pose() == Pose.STANDING
            && Math.abs(lip.point().y - origin.y - 2) < 1e-6
            && lip.point().z > landing.getZ()
            && lip.point().z < landing.getZ() + 1,
        "Aiming just below a higher lip selects the walkable top");
    put(level, landing.above(2), Blocks.STONE.defaultBlockState(), changed);
    require(
        !AimedBlink.blink(player, 1, lip.point(), true) && player.position().equals(origin),
        "New cover on a ledge rejects the previous landing without moving the player");
    put(level, landing.above(2), Blocks.AIR.defaultBlockState(), changed);
    require(AimedBlink.blink(player, 1, lip.point(), true), "Blink over the clear lip");
    session.acknowledgeTeleport();
    require(
        player.position().distanceToSqr(lip.point()) < 1e-8
            && player.onGround()
            && player.fallDistance == 0,
        "Landing on the marked ledge stops the fall");
    player.absMoveTo(origin.x, origin.y, origin.z, 0, 0);
    player.setYHeadRot(45);
    player.setOnGround(false);
    player.fallDistance = 8;
    put(level, landing.above(2), Blocks.STONE.defaultBlockState(), changed);
    var air = AimedBlink.aim(player, 1, 1);
    require(
        air.valid()
            && !air.supported()
            && air.point().z < landing.getZ()
            && air.point().z > landing.getZ() - 1,
        "A fast turn targets the visible wall before the next head rotation tick");
    require(
        !AimedBlink.blink(player, 0, air.point(), false)
            && !AimedBlink.blink(player, 4, air.point(), false)
            && !AimedBlink.blink(player, 1, new Vec3(Double.NaN, 0, 0), false)
            && !AimedBlink.blink(player, 1, air.point(), true),
        "A bad rank, invalid coordinates or changed support cannot confirm a blink");
    put(level, landing.north(2).above(), Blocks.STONE.defaultBlockState(), changed);
    require(
        !AimedBlink.blink(player, 1, air.point(), false) && player.position().equals(origin),
        "New cover between preview and release cancels movement");
    put(level, landing.north(2).above(), Blocks.AIR.defaultBlockState(), changed);
    require(
        AimedBlink.blink(player, 1, air.point().add(.15, 0, 0), false)
            && player.position().distanceToSqr(air.point()) < 1e-8,
        "Small preview lag still lands on the server-selected point");
    session.acknowledgeTeleport();
    require(
        player.fallDistance == 8 && !player.onGround(), "An unsupported blink retains the fall");
    player.absMoveTo(origin.x, origin.y, origin.z, 0, 0);
    put(level, landing.above(2), Blocks.AIR.defaultBlockState(), changed);
    put(level, landing.below(), Blocks.STONE.defaultBlockState(), changed);
    float pitch = (float) Math.toDegrees(Math.atan2(player.getEyeHeight(), 4));
    player.setXRot(pitch);
    var low = AimedBlink.aim(player, 1, 1);
    require(
        low.supported() && low.pose() == Pose.SWIMMING, "A human crawls into a one-block space");
    put(level, landing.above(), Blocks.AIR.defaultBlockState(), changed);
    put(level, landing, Blocks.STONE_SLAB.defaultBlockState(), changed);
    put(level, landing.above(), Blocks.STONE.defaultBlockState(), changed);
    player.setXRot((float) Math.toDegrees(Math.atan2(player.getEyeHeight() - .5, 4)));
    require(
        !AimedBlink.aim(player, 1, 1).valid() && !AimedBlink.blink(player, 1),
        "A half-block gap is too low for a human");
    put(level, landing.above(), Blocks.AIR.defaultBlockState(), changed);
    put(level, landing.above(2), Blocks.STONE.defaultBlockState(), changed);
    var crouch = AimedBlink.aim(player, 1, 1);
    require(crouch.pose() == Pose.CROUCHING, "An exact 1.5-block gap fits a crouching human");
    put(level, landing.above(2), Blocks.AIR.defaultBlockState(), changed);
    put(level, landing.above(), Blocks.STONE.defaultBlockState(), changed);
    put(level, landing, Blocks.AIR.defaultBlockState(), changed);
    player.setXRot(pitch);
    require(AimedBlink.blink(player, 1, low.point(), true), "Blink into the reopened passage");
    session.acknowledgeTeleport();
    require(
        player.hasPose(Pose.SWIMMING) && player.onGround() && player.fallDistance == 0,
        "Landing on support ends the fall in a fitting pose");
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
    var smoke = load(level, "evasion:smoke_arrow", "medium_medium");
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
    charge(player, piercing, load(level, "evasion:smoke_arrow", "small_short"));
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
    var cartridge = load(level, "evasion:smoke_cartridge", "small_long");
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
    container.setItem(0, load(level, "evasion:smoke_bomb", "large_short").copyWithCount(2));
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
    components.putString("evasion:load", load);
    stack.put("components", components);
    return ItemStack.parse(level.registryAccess(), stack).orElseThrow();
  }

  private static void require(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
