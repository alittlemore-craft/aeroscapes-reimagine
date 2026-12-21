package dev.aeroscapes.regression;

import com.cyberday1.neoorigins.event.PlayerLifecycleEvents;
import com.herobrot.tieredneo.api.ModifierUtils;
import com.herobrot.tieredneo.api.TieredNeoAPI;
import dev.aeroscapes.equipment.combat.BerserkerTechniques;
import dev.aeroscapes.equipment.combat.GroundFootwork;
import dev.aeroscapes.equipment.combat.MartialArchery;
import dev.aeroscapes.equipment.combat.MartialTechnique;
import dev.aeroscapes.equipment.combat.MartialTechniques;
import dev.aeroscapes.equipment.combat.SwingTempo;
import dev.aeroscapes.magic.AbilityNetwork;
import dev.aeroscapes.magic.PreparedAbilities;
import dev.aeroscapes.progression.CombatDirection;
import dev.aeroscapes.progression.ProgressionBridge;
import dev.aeroscapes.progression.SurvivalProgression;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.ClassTraits;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import harmonised.pmmo.api.APIUtils;
import harmonised.pmmo.storage.Experience.XpLevel;
import io.github.alittlemorecraft.smoke_screens.AimedBlink;
import io.github.alittlemorecraft.smoke_screens.SmokeArrows;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.item.weapons.AutoloaderCrossbow;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.ArrowNockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.puffish.skillsmod.SkillsMod;
import net.puffish.skillsmod.api.Skill;

final class MartialClassRegression {
  private static final ResourceLocation COMBAT =
      ResourceLocation.parse(ProgressionBridge.COMBAT_CATEGORY);

  private static final ResourceLocation RANGER =
      ResourceLocation.parse(ProgressionBridge.RANGER_CATEGORY);

  private MartialClassRegression() {}

  static void verify(ServerLevel level) {
    var pos = Vec3.atBottomCenterOf(level.getSharedSpawnPos()).add(0, 32, 0);
    for (CharacterClass role : CharacterClass.selectable()) {
      try (var session =
          TestShipPlayerSession.create(level, UUID.randomUUID(), "MartialFixture", pos, null)) {
        ServerPlayer player = session.player;
        ProgressionRegression.listPlayer(level, player, true);
        try {
          PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
          double armor = player.getAttributeValue(Attributes.ARMOR);
          double mana = player.getAttributeValue(AttributeRegistry.MAX_MANA);
          require(
              RaceIdentity.choose(
                  player,
                  Race.HUMAN,
                  0,
                  role,
                  role.starters().getFirst(),
                  Profession.BLACKSMITH,
                  "material_repair"),
              "Initial class selection");
          close(
              player.getAttributeValue(Attributes.ARMOR),
              armor + (role == CharacterClass.WARRIOR ? 2 : 0),
              "Warrior armor");
          close(
              player.getAttributeValue(AttributeRegistry.MAX_MANA),
              mana + (role == CharacterClass.MAGE ? 20 : 0),
              "Mage mana capacity");
          if (role == CharacterClass.RANGER) {
            verifyAbilities(player);
            player.setNoGravity(true);
            verifyBowCancellations(session);
            verifySlowingShot(session);
            verifyMarkingShot(session);
            verifyQuickShot(session);
            verifyTripleShot(session);
            verifyTripleShotAmmo(session);
            verifyPoisonerBow(session);
            verifySmokeEquipment(session);
          }
          if (role == CharacterClass.WARRIOR) {
            verifyShieldShove(session);
            verifyLastStand(player);
            verifyOrdinaryBowProficiency(player);
          }
        } finally {
          ProgressionRegression.listPlayer(level, player, false);
        }
      }
    }
    verifyEscapes(level, pos);
    verifyDash(level, pos);
    verifyDisengage(level, pos, 5);
    verifyDisengage(level, pos, 3);
    verifySmokeArrow(level, pos);
    verifyUntrainedPoisonerBow(level, pos);
    verifyDuelistSidestep(level, pos);
    try (var evasion =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "EvasionFixture", pos.add(0, 32, 0), null)) {
      chooseFixtureRanger(level, evasion.player);
      EvasionEquipmentRegression.verify(evasion);
    }
  }

  private static Zombie opponent(ServerPlayer player, double x, double z) {
    var target = new Zombie(EntityType.ZOMBIE, player.serverLevel());
    target.setPos(player.position().add(x, 0.0, z));
    require(player.serverLevel().addFreshEntity(target), "Register combat fixture opponent");
    return target;
  }

  private static void verifyShieldShove(TestShipPlayerSession session) {
    ServerPlayer player = session.player;
    var clock = player.serverLevel().getServer().getWorldData().overworldData();
    long gameTime = clock.getGameTime();
    player.setYRot(0.0F);
    player.setNoGravity(true);
    for (int tick = 0; tick < 60; tick++) player.tick();
    player.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
    prepare(player, 0, MartialTechnique.SHIELD_SHOVE);
    PreparedAbilities.select(player, 0);
    PreparedAbilities.cast(player);
    require(cooldown(session, MartialTechnique.SHIELD_SHOVE) == 0, "No block means no shove");

    var first = opponent(player, 0.0, 1.5);
    var second = opponent(player, 1.1, 1.5);
    var behind = opponent(player, 0.0, -1.5);
    try {
      blockMelee(player, first);
      PreparedAbilities.sync(player, true);
      var shove =
          session.abilities().entries().stream()
              .filter(entry -> entry.id().equals(MartialTechnique.SHIELD_SHOVE.id()))
              .findFirst()
              .orElseThrow();
      require(
          shove.usable(),
          "A blocked attacker in reach opens Shield Shove: "
              + shove.reason()
              + " at distance "
              + player.distanceTo(first));
      PreparedAbilities.cast(player);
      require(first.getDeltaMovement().z > 0.4, "A real shield block opens a shove");
      require(second.getDeltaMovement().equals(Vec3.ZERO), "The first shove affects one attacker");
      require(cooldown(session, MartialTechnique.SHIELD_SHOVE) > 0, "Shove starts its cooldown");
      first.setDeltaMovement(Vec3.ZERO);
      setCombatTalent(player, "wide_shield_shove");
      clock.setGameTime(gameTime + MartialTechnique.SHIELD_SHOVE.cooldownTicks());
      PreparedAbilities.cast(player);
      require(
          first.getDeltaMovement().equals(Vec3.ZERO),
          "The same block cannot be used for another shove");
      blockMelee(player, first);
      PreparedAbilities.cast(player);
      require(
          first.getDeltaMovement().z > 0.4 && second.getDeltaMovement().z > 0.4,
          "Wider shove pushes the attacker and nearby enemies in front");
      require(behind.getDeltaMovement().equals(Vec3.ZERO), "Wider shove leaves enemies behind");
    } finally {
      clock.setGameTime(gameTime);
      first.discard();
      second.discard();
      behind.discard();
      player.setNoGravity(false);
      player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }
  }

  private static void blockMelee(ServerPlayer player, Zombie attacker) {
    player.invulnerableTime = 0;
    player.setDeltaMovement(Vec3.ZERO);
    player.startUsingItem(InteractionHand.OFF_HAND);
    for (int tick = 0; tick < 12 && !player.isBlocking(); tick++) player.doTick();
    require(player.isBlocking(), "Shield is raised before the incoming blow");
    float health = player.getHealth();
    int shieldDamage = player.getOffhandItem().getDamageValue();
    player.hurt(player.damageSources().mobAttack(attacker), 4.0F);
    player.stopUsingItem();
    close(player.getHealth(), health, "The fixture blocks a real melee hit");
    require(
        player.getOffhandItem().getDamageValue() > shieldDamage, "A real block wears the shield");
  }

  private static void verifyLastStand(ServerPlayer player) {
    setCombatTalent(player, "last_stand");
    player.setItemInHand(InteractionHand.MAIN_HAND, Items.IRON_AXE.getDefaultInstance());
    var attacker = opponent(player, 0.0, 1.5);
    var target = opponent(player, 0.0, 2.4);
    try {
      float startingHealth = player.getMaxHealth() * 0.45F;
      player.setHealth(startingHealth);
      player.invulnerableTime = 0;
      player.hurt(player.damageSources().fall(), 4.0F);
      require(!BerserkerTechniques.lastStandReady(player), "Falls cannot prime Last Stand");
      player.setHealth(startingHealth);
      player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 80, 1));
      player.invulnerableTime = 0;
      player.hurt(player.damageSources().mobAttack(attacker), 4.0F);
      require(!BerserkerTechniques.lastStandReady(player), "Absorbed hits do not lower health");
      player.removeEffect(MobEffects.ABSORPTION);
      player.invulnerableTime = 0;
      player.hurt(player.damageSources().mobAttack(attacker), 4.0F);
      require(BerserkerTechniques.lastStandReady(player), "Enemy hit crosses the health threshold");
      player.resetAttackStrengthTicker();
      player.attack(target);
      require(BerserkerTechniques.lastStandReady(player), "Early melee hit leaves the reply ready");
      target.invulnerableTime = 0;
      target.setHealth(target.getMaxHealth());
      for (int tick = 0; tick < 60 && player.getAttackStrengthScale(0.5F) < 1.0F; tick++)
        player.doTick();
      require(player.getAttackStrengthScale(0.5F) == 1.0F, "Fixture charges a heavy attack");
      player.attack(target);
      require(!BerserkerTechniques.lastStandReady(player), "A charged hit consumes the bonus");
    } finally {
      attacker.discard();
      target.discard();
    }
  }

  private static void setCombatTalent(ServerPlayer player, String skill) {
    SkillsMod.getInstance()
        .tryUnlockSkill(player, CombatDirection.categoryForNode(skill), skill, true);
    require(
        SkillsMod.getInstance()
                .getSkillState(player, CombatDirection.categoryForNode(skill), skill)
                .orElseThrow()
            == Skill.State.UNLOCKED,
        "Fixture unlocks " + skill);
  }

  private static void verifyEscapes(ServerLevel level, Vec3 position) {
    var blink = MartialTechnique.AIMED_BLINK;
    var slip = MartialTechnique.SLIPSTEP;
    for (CharacterClass role : CharacterClass.selectable()) {
      try (var session =
          TestShipPlayerSession.create(level, UUID.randomUUID(), "EscapeFixture", position, null)) {
        var player = session.player;
        ProgressionRegression.listPlayer(level, player, true);
        try {
          PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
          require(
              RaceIdentity.choose(
                  player,
                  Race.HUMAN,
                  0,
                  role,
                  role.starters().getFirst(),
                  Profession.BLACKSMITH,
                  "material_repair"),
              "Choose class for escape test");
          var skills = SkillsMod.getInstance();
          skills.setPoints(
              player, RANGER, ResourceLocation.parse("aeroscapes_reimagine:escapes"), 20, true);
          int rank = 0;
          for (String node :
              List.of(
                  "quick_recovery",
                  "disengage",
                  "aimed_blink",
                  "aimed_blink_ii",
                  "aimed_blink_iii",
                  "slipstep",
                  "side_slipstep")) {
            if (skills.getSkillState(player, RANGER, node).orElseThrow() != Skill.State.UNLOCKED)
              skills.tryUnlockSkill(player, RANGER, node, false);
            require(
                skills.getSkillState(player, RANGER, node).orElseThrow() == Skill.State.UNLOCKED,
                role + " can purchase " + node);
            if (node.startsWith("aimed_blink")) {
              rank++;
              PreparedAbilities.sync(player, true);
              var entry = techniqueEntry(session, blink);
              require(
                  entry.level() == rank && entry.cooldownDurationTicks() == 360 - rank * 40,
                  "Blink rank and recovery");
              require(
                  !MartialTechniques.learned(player, slip),
                  "Blink does not grant or require Slipstep");
            }
          }
          for (int wheel = 0; wheel < 3; wheel++) {
            PreparedAbilities.edit(player, wheel, 0, blink.id());
            PreparedAbilities.edit(player, wheel, 1, slip.id());
            PreparedAbilities.select(player, wheel, 0);
            var slots = PreparedAbilities.preparation(player).slots();
            require(
                slots.get(0).equals(blink.id()) && slots.get(1).equals(slip.id()),
                "Prepare both escapes on wheel " + wheel);
            PreparedAbilities.cast(player);
            require(
                cooldown(session, blink) == 0 && player.position().equals(position),
                "Untargeted cast cannot blink");
          }
          session.look(0, 0);
          var wall = BlockPos.containing(player.getEyePosition()).south(22);
          var previous = level.getBlockState(wall);
          var cap = level.getBlockState(wall.above());
          level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
          level.setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
          try {
            var target = AimedBlink.aim(player, 3, 1);
            var shorter = AimedBlink.aim(player, 2, 1);
            require(
                target.valid()
                    && !target.supported()
                    && target.point().z > wall.getZ() - 1
                    && target.point().z < wall.getZ()
                    && shorter.valid()
                    && !shorter.supported()
                    && shorter.point().distanceToSqr(position.add(0, 0, 20)) < 1e-8,
                "Rank II ends in air at its limit while rank III reaches the wall");
            var request = new AbilityNetwork.Blink(target.point(), false);
            if (role == CharacterClass.RANGER)
              EvasionEquipmentRegression.verifySuspendedBlink(
                  session,
                  target,
                  () -> {
                    session.receivePlayPayload(request, "6");
                    var denied = techniqueEntry(session, blink);
                    require(
                        denied.cooldownTicks() == 0
                            && denied.reason().equals("technique_unavailable"),
                        "Hanging disables prepared Blink without spending cooldown");
                  });
            session.receivePlayPayload(request, "6");
            PreparedAbilities.sync(player, true);
            require(
                player.position().distanceTo(position) > 20
                    && cooldown(session, blink) == 240
                    && cooldown(session, slip) == 0
                    && cooldown(session, MartialTechnique.DISENGAGE) == 0,
                "Aimed Blink III without a phial leaves both escapes ready");
          } finally {
            level.setBlockAndUpdate(wall.above(), cap);
            level.setBlockAndUpdate(wall, previous);
          }
        } finally {
          ProgressionRegression.listPlayer(level, player, false);
        }
      }
    }
  }

  private static void verifyDash(ServerLevel level, Vec3 position) {
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "DashFixture", position, null)) {
      chooseFixtureRanger(level, session.player);
      verifyDash(session);
    }
  }

  private static void verifyDash(TestShipPlayerSession session) {
    ServerPlayer player = session.player;
    var level = player.serverLevel();
    Vec3 start = player.position();
    var origin = player.blockPosition();
    var wallBase = origin.south(5);
    var wallTop = wallBase.above();
    var clock = level.getServer().getWorldData().overworldData();
    long gameTime = clock.getGameTime();
    require(level.isEmptyBlock(wallBase) && level.isEmptyBlock(wallTop), "Clear dash fixture");
    prepare(player, 0, MartialTechnique.DASH);
    prepare(player, 1, MartialTechnique.DISENGAGE);
    for (int index = -2; index <= 5; index++)
      level.setBlockAndUpdate(origin.south(index).below(), Blocks.STONE.defaultBlockState());
    level.setBlockAndUpdate(wallBase, Blocks.STONE.defaultBlockState());
    level.setBlockAndUpdate(wallTop, Blocks.STONE.defaultBlockState());
    try {
      player.setItemInHand(InteractionHand.MAIN_HAND, item("wetland_whimsy:dagger"));
      player.setOnGround(true);
      PreparedAbilities.select(player, 0);
      PreparedAbilities.cast(player);
      followFootwork(session, start);
      Vec3 stopped = player.position();
      close(stopped.x, start.x, "Dash follows facing");
      close(stopped.y, start.y, "Dash remains level at a full-height wall");
      require(
          stopped.z - start.z >= 4.0 && player.getBoundingBox().maxZ <= wallBase.getZ() + 0.0001,
          "Dash moves forward only as far as the wall allows");
      player.setOnGround(true);
      PreparedAbilities.select(player, 1);
      require(cooldown(session, MartialTechnique.DASH) > 0, "Dash starts its own cooldown");
      require(cooldown(session, MartialTechnique.DISENGAGE) == 0, "Dash leaves Disengage ready");
      PreparedAbilities.cast(player);
      require(
          cooldown(session, MartialTechnique.DISENGAGE) == 0,
          "Disengage cannot interrupt Dash's movement or spend its cooldown trying");
      clock.setGameTime(gameTime + GroundFootwork.DURATION);
      PreparedAbilities.cast(player);
      followFootwork(session, stopped);
      require(player.getZ() < stopped.z, "Disengage can retreat after Dash completes");
      require(
          cooldown(session, MartialTechnique.DASH) == 100 - GroundFootwork.DURATION
              && cooldown(session, MartialTechnique.DISENGAGE) == 100,
          "Successive techniques retain independent cooldown deadlines");
      require(MartialTechniques.dashAttack(player), "Dash prepares a light-weapon opening");
      var target = new Zombie(EntityType.ZOMBIE, level);
      target.setPos(player.position().add(0.85, 0, 0));
      require(level.addFreshEntity(target), "Spawn a Dash follow-up target");
      try {
        player.attack(target);
        require(
            target.getHealth() < target.getMaxHealth() && !MartialTechniques.dashAttack(player),
            "A native landed light-weapon hit consumes the Dash opening");
      } finally {
        target.discard();
      }
    } finally {
      clock.setGameTime(gameTime);
      level.removeBlock(wallTop, false);
      level.removeBlock(wallBase, false);
      for (int index = -2; index <= 5; index++)
        level.removeBlock(origin.south(index).below(), false);
    }
  }

  private static int cooldown(TestShipPlayerSession session, MartialTechnique technique) {
    return techniqueEntry(session, technique).cooldownTicks();
  }

  private static AbilityNetwork.Entry techniqueEntry(
      TestShipPlayerSession session, MartialTechnique technique) {
    return session.abilities().entries().stream()
        .filter(entry -> entry.id().equals(technique.id()))
        .findFirst()
        .orElseThrow();
  }

  private static void chooseFixtureRanger(ServerLevel level, ServerPlayer player) {
    ProgressionRegression.listPlayer(level, player, true);
    try {
      PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
      require(
          RaceIdentity.choose(
              player,
              Race.HUMAN,
              0,
              CharacterClass.RANGER,
              CharacterClass.RANGER.starters().getFirst(),
              Profession.BLACKSMITH,
              "material_repair"),
          "The fixture completes Ranger character creation");
    } finally {
      ProgressionRegression.listPlayer(level, player, false);
    }
  }

  private static void verifyDisengage(ServerLevel level, Vec3 requestedStart, int floorLength) {
    try (var session =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "DisengageFixture", requestedStart, null)) {
      ServerPlayer player = session.player;
      chooseFixtureRanger(level, player);
      Vec3 start = player.position();
      BlockPos origin = player.blockPosition();
      for (int index = 0; index <= floorLength; index++)
        level.setBlockAndUpdate(origin.north(index).below(), Blocks.STONE.defaultBlockState());
      try {
        prepare(player, 0, MartialTechnique.DISENGAGE);
        player.setOnGround(true);
        PreparedAbilities.select(player, 0);
        PreparedAbilities.cast(player);
        followFootwork(session, start);
        double retreat = start.z - player.getZ();
        close(player.getYRot(), 0.0, "Disengage preserves facing");
        close(player.getX(), start.x, "Disengage follows facing backwards");
        if (floorLength == 5) {
          close(retreat, 5.0, "Disengage covers five blocks on open ground");
          var attacker = new Zombie(EntityType.ZOMBIE, level);
          var arrow = new Arrow(EntityType.ARROW, level);
          var ranged = player.damageSources().arrow(arrow, attacker);
          var melee = player.damageSources().mobAttack(attacker);
          close(
              NeoForge.EVENT_BUS
                  .post(new LivingDamageEvent.Pre(player, new DamageContainer(ranged, 10.0F)))
                  .getNewDamage(),
              10.0,
              "A ranged hit preserves the Disengage protection");
          close(
              NeoForge.EVENT_BUS
                  .post(new LivingDamageEvent.Pre(player, new DamageContainer(melee, 10.0F)))
                  .getNewDamage(),
              5.0,
              "Disengage halves the first direct melee hit");
          close(
              NeoForge.EVENT_BUS
                  .post(new LivingDamageEvent.Pre(player, new DamageContainer(melee, 10.0F)))
                  .getNewDamage(),
              10.0,
              "The second melee hit deals normal damage");
        } else {
          require(retreat >= 3 && retreat < 4, "Disengage stops at an unsupported ledge");
        }
      } finally {
        for (int index = 0; index <= floorLength; index++)
          level.removeBlock(origin.north(index).below(), false);
      }
    }
  }

  private static void followFootwork(TestShipPlayerSession session, Vec3 start) {
    var player = session.player;
    require(player.position().equals(start), "Casting footwork does not jump to the endpoint");
    Vec3 travel = session.footworkTravel();
    for (int tick = 0; tick < GroundFootwork.DURATION; tick++) {
      Vec3 stride = GroundFootwork.motion(travel, tick);
      require(
          stride.lengthSqr() > 0 && stride.lengthSqr() < travel.lengthSqr(),
          "Each tick covers only part of the path");
      session.moveOnGround(player.position().add(stride));
    }
    close(player.position().distanceTo(start.add(travel)), 0.0, "All strides reach the endpoint");
  }

  private static void castBow(TestShipPlayerSession session, MartialTechnique technique) {
    session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
    require(
        session.player.isUsingItem()
            && techniqueEntry(session, technique).reason().equals(MartialArchery.DRAWING)
            && cooldown(session, technique) == 0
            && ownedArrows(session.player).isEmpty(),
        "Cast starts the native bow draw without launching or spending cooldown");
  }

  private static void bowTicks(ServerPlayer player, int ticks) {
    var clock = player.serverLevel().getServer().getWorldData().overworldData();
    for (int tick = 0; tick < ticks; tick++) {
      clock.setGameTime(clock.getGameTime() + 1);
      player.doTick();
    }
  }

  private static void verifyBowCancellations(TestShipPlayerSession session) {
    var player = session.player;
    var technique = MartialTechnique.SLOWING_SHOT;
    var bow = new ItemStack(Items.BOW);
    var another = bow.copy();
    session.selectHotbarSlot(0);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.getInventory().setItem(1, another);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);

    castBow(session, technique);
    bowTicks(player, 6);
    session.releaseUsingItem();
    require(
        player.isUsingItem() && ownedArrows(player).isEmpty(),
        "A native early release packet cannot interrupt or fire an ability draw");
    session.selectHotbarSlot(1);
    session.selectHotbarSlot(0);
    session.releaseUsingItem();
    bowTicks(player, BowItem.MAX_DRAW_DURATION);
    require(
        !player.isUsingItem()
            && cooldown(session, technique) == 0
            && player.getOffhandItem().getCount() == 2
            && bow.getDamageValue() == 0
            && another.getDamageValue() == 0
            && ownedArrows(player).isEmpty(),
        "Switching between identical bows cancels even when switched back on the same tick");
    require(
        session.abilities().loadout().active().slots().getFirst().equals(technique.id()),
        "Switching bows leaves the ability prepared");

    castBow(session, technique);
    bowTicks(player, 6);
    session.swapHands();
    session.swapHands();
    bowTicks(player, BowItem.MAX_DRAW_DURATION);
    require(
        !player.isUsingItem()
            && player.getMainHandItem() == bow
            && cooldown(session, technique) == 0
            && player.getOffhandItem().getCount() == 2
            && ownedArrows(player).isEmpty(),
        "The native hand swap also cancels the prepared draw without paying for a shot");

    player.gameMode.useItem(player, player.serverLevel(), bow, InteractionHand.MAIN_HAND);
    bowTicks(player, 6);
    session.releaseUsingItem();
    var manualShot = ownedArrows(player);
    require(
        manualShot.size() == 1
            && !manualShot.getFirst().isCritArrow()
            && player.getOffhandItem().getCount() == 1,
        "The same release packet still fires an ordinary, partially drawn bow");
    manualShot.forEach(AbstractArrow::discard);

    Consumer<ArrowNockEvent> refuseNock =
        event -> {
          if (event.getEntity() == player) event.setCanceled(true);
        };
    NeoForge.EVENT_BUS.addListener(ArrowNockEvent.class, refuseNock);
    try {
      session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
      require(!player.isUsingItem(), "Cast honors a native ArrowNockEvent refusal");
    } finally {
      NeoForge.EVENT_BUS.unregister(refuseNock);
    }

    Consumer<ArrowLooseEvent> refuseLoose =
        event -> {
          if (event.getEntity() == player) event.setCanceled(true);
        };
    NeoForge.EVENT_BUS.addListener(ArrowLooseEvent.class, refuseLoose);
    try {
      castBow(session, technique);
      bowTicks(player, BowItem.MAX_DRAW_DURATION);
      require(
          !player.isUsingItem()
              && cooldown(session, technique) == 0
              && player.getOffhandItem().getCount() == 1
              && bow.getDamageValue() == 1
              && ownedArrows(player).isEmpty(),
          "A native ArrowLooseEvent refusal clears the draw without ammo, wear or cooldown");
    } finally {
      NeoForge.EVENT_BUS.unregister(refuseLoose);
    }
  }

  private static void verifySlowingShot(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var bow = new ItemStack(Items.BOW);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    player.setYRot(0);
    player.setXRot(0);
    player.setDeltaMovement(Vec3.ZERO);
    var technique = MartialTechnique.SLOWING_SHOT;
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);
    castBow(session, technique);

    var target = new Zombie(EntityType.ZOMBIE, level);
    target.setPos(player.position().add(0, 0, 3.5));
    require(level.addFreshEntity(target), "Spawn a Slowing Shot target");
    try {
      bowTicks(player, BowItem.MAX_DRAW_DURATION - 1);
      require(
          player.isUsingItem() && player.getOffhandItem().getCount() == 2,
          "Slowing Shot waits through the ordinary draw with ammo intact");
      bowTicks(player, 1);
      require(
          !player.isUsingItem()
              && player.getOffhandItem().getCount() == 1
              && cooldown(session, technique) == technique.cooldownTicks(),
          "Slowing Shot ends the draw and charges one arrow and cooldown at release");
      var arrows =
          level.getEntitiesOfClass(
              AbstractArrow.class,
              player.getBoundingBox().inflate(4),
              arrow -> arrow.getOwner() == player);
      try {
        require(
            arrows.size() == 1 && arrows.getFirst().isCritArrow(),
            "Slowing Shot releases one native full-draw arrow");
        var arrow = arrows.getFirst();
        for (int tick = 0; tick < 4 && !arrow.isRemoved(); tick++) arrow.tick();
        var slowness = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        require(
            target.getHealth() < target.getMaxHealth()
                && slowness != null
                && slowness.getAmplifier() == 3
                && slowness.getDuration() == 80,
            "An ordinary arrow hit applies four seconds of Slowness IV");
      } finally {
        arrows.forEach(AbstractArrow::discard);
      }
    } finally {
      target.discard();
    }
  }

  private static void verifyMarkingShot(TestShipPlayerSession session) {
    var player = session.player;
    var technique = MartialTechnique.MARKING_SHOT;
    var bow = new ItemStack(Items.BOW);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);
    castBow(session, technique);
    var target = opponent(player, 0, 3.5);
    target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
    target.setHealth(100);
    try {
      bowTicks(player, BowItem.MAX_DRAW_DURATION);
      var markedArrow = ownedArrows(player).getFirst();
      for (int tick = 0; tick < 4 && !markedArrow.isRemoved(); tick++) markedArrow.tick();
      markedArrow.discard();
      require(
          techniqueEntry(session, technique).reason().equals(MartialTechniques.MARKED),
          "A Cast-launched Marking Shot marks its visible target");
      target.invulnerableTime = 0;
      var followUp = fullDraw(player, bow).getFirst();
      close(
          MartialArchery.impactDamage(followUp, target, 10),
          17.0,
          "An ordinary follow-up keeps the Marking Shot's damage bonus");
      for (int tick = 0; tick < 4 && !followUp.isRemoved(); tick++) followUp.tick();
      require(
          !techniqueEntry(session, technique).reason().equals(MartialTechniques.MARKED),
          "The native follow-up consumes the mark");
    } finally {
      target.discard();
      ownedArrows(player).forEach(AbstractArrow::discard);
    }
  }

  private static void verifyQuickShot(TestShipPlayerSession session) {
    var player = session.player;
    var technique = MartialTechnique.QUICK_SHOT;
    var bow = new ItemStack(Items.BOW);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    player.setItemInHand(InteractionHand.OFF_HAND, bow);
    player.getInventory().setItem(10, new ItemStack(Items.ARROW, 2));
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);
    castBow(session, technique);
    require(
        player.getUseItem() == bow && player.getUsedItemHand() == InteractionHand.OFF_HAND,
        "Quick Shot starts the real offhand draw when the main hand has no bow");
    bowTicks(player, 8);
    require(
        player.isUsingItem() && ownedArrows(player).isEmpty(),
        "Quick Shot still holds the bow at eight ticks");
    bowTicks(player, 1);
    var arrows = ownedArrows(player);
    require(
        arrows.size() == 1
            && arrows.getFirst().isCritArrow()
            && player.getInventory().getItem(10).getCount() == 1
            && cooldown(session, technique) == technique.cooldownTicks(),
        "Quick Shot fires at full power after nine ticks and spends one arrow");
    arrows.forEach(AbstractArrow::discard);
  }

  private static void verifyTripleShot(TestShipPlayerSession session) {
    ServerPlayer player = session.player;
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    var bow = new ItemStack(Items.BOW);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    player.getInventory().setItem(10, new ItemStack(Items.ARROW, 2));
    session.look(90, 0);
    player.setDeltaMovement(Vec3.ZERO);
    var technique = MartialTechnique.TRIPLE_SHOT;
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);
    castBow(session, technique);

    var target = new Zombie(EntityType.ZOMBIE, level);
    target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
    target.setHealth(100);
    target.setPos(player.position().add(0, 0, 5.5));
    require(level.addFreshEntity(target), "Spawn a Triple Shot target");
    var bounds = player.getBoundingBox().inflate(8);
    int previousCues = session.volleyLaunchPackets();
    try {
      bowTicks(player, 12);
      session.releaseUsingItem();
      require(
          player.isUsingItem()
              && player.getOffhandItem().getCount() == 2
              && player.getInventory().getItem(10).getCount() == 2
              && ownedArrows(player).isEmpty()
              && session.volleyLaunchPackets() == previousCues,
          "Early native release cannot fire or pay for the volley");

      session.look(0, 0);
      require(player.getYRot() == 0.0F, "The server received the new aim before release");
      bowTicks(player, BowItem.MAX_DRAW_DURATION - 12);
      long release = clock.getGameTime();
      require(
          player.getOffhandItem().isEmpty()
              && player.getInventory().getItem(10).getCount() == 1
              && cooldown(session, technique) == technique.cooldownTicks(),
          "A full draw pays for three arrows across the off hand and inventory");
      session.look(90, 0);
      int previousTrails = session.volleyTrailPackets();
      for (int elapsed = 0; elapsed <= 10; elapsed++) {
        clock.setGameTime(release + elapsed);
        MartialTechniques.tick(player);
        var arrows =
            level.getEntitiesOfClass(
                AbstractArrow.class, bounds, arrow -> arrow.getOwner() == player);
        if (elapsed % 5 != 0) {
          require(
              arrows.isEmpty() && session.volleyLaunchPackets() == previousCues,
              "No arrow or launch cue is sent between releases");
          continue;
        }
        require(
            arrows.size() == 1 && session.volleyLaunchPackets() == ++previousCues,
            "Every release spawns one arrow and delivers one visible cue to the archer");
        var arrow = arrows.getFirst();
        require(
            arrow.getDeltaMovement().z > 2.5 && Math.abs(arrow.getDeltaMovement().x) < 0.15,
            "Every arrow uses the release-time aim even after the player turns");
        float health = target.getHealth();
        arrow.tick();
        NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(arrow));
        if (elapsed == 0) {
          require(
              arrow.isCritArrow() && session.volleyTrailPackets() == previousTrails,
              "The native full draw already has its critical trail");
        } else {
          require(
              session.volleyTrailPackets() == ++previousTrails,
              "Each follow-up supplies its own short trail");
        }
        for (int tick = 1; tick < 4 && !arrow.isRemoved(); tick++) arrow.tick();
        require(
            target.getHealth() < health, "Each arrow damages the same target in quick succession");
        arrow.discard();
      }
    } finally {
      target.discard();
      level
          .getEntitiesOfClass(AbstractArrow.class, bounds, arrow -> arrow.getOwner() == player)
          .forEach(AbstractArrow::discard);
    }
  }

  private static void verifyTripleShotAmmo(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    long start = clock.getGameTime();
    var technique = MartialTechnique.TRIPLE_SHOT;
    var bow = Items.BOW.getDefaultInstance();
    bow.enchant(
        level
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.INFINITY),
        1);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setYRot(0);
    player.setXRot(0);
    player.setDeltaMovement(Vec3.ZERO);
    int launches = session.volleyLaunchPackets();
    try {
      clock.setGameTime(start + technique.cooldownTicks() + 1);
      player.getInventory().setItem(10, ItemStack.EMPTY);
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
      session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
      require(
          !player.isUsingItem() && cooldown(session, technique) == 0,
          "Infinity cannot replace a missing third arrow");
      var arrows = fullDraw(player, bow);
      require(
          arrows.size() == 1 && player.getOffhandItem().getCount() == 2,
          "Without three physical arrows an Infinity bow performs one native shot");
      arrows.forEach(AbstractArrow::discard);

      player.getInventory().setItem(10, new ItemStack(Items.ARROW, 3));
      for (var special : List.of(Items.TIPPED_ARROW.getDefaultInstance(), smokeAmmo())) {
        player.setItemInHand(InteractionHand.OFF_HAND, special);
        session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
        require(
            !player.isUsingItem() && cooldown(session, technique) == 0,
            "Selecting " + special + " blocks Triple Shot even with three ordinary arrows");
      }
      for (var special : List.of(Items.TIPPED_ARROW.getDefaultInstance(), smokeAmmo())) {
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        castBow(session, technique);
        bowTicks(player, 6);
        player.setItemInHand(InteractionHand.OFF_HAND, special);
        bowTicks(player, BowItem.MAX_DRAW_DURATION);
        require(
            !player.isUsingItem()
                && ownedArrows(player).isEmpty()
                && cooldown(session, technique) == 0
                && player.getInventory().getItem(10).getCount() == 3,
            "Switching to " + special + " cancels Triple Shot and keeps the ordinary arrows");
        arrows = fullDraw(player, bow);
        require(
            arrows.size() == 1
                && player.getInventory().getItem(10).getCount() == 3
                && session.volleyLaunchPackets() == launches,
            "Manual special ammunition still releases one native arrow");
        arrows.forEach(AbstractArrow::discard);
      }
      player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
      castBow(session, technique);
      bowTicks(player, BowItem.MAX_DRAW_DURATION);
      long release = clock.getGameTime();
      arrows = ownedArrows(player);
      require(
          arrows.size() == 1
              && session.volleyLaunchPackets() == launches + 1
              && player.getInventory().getItem(10).isEmpty(),
          "Automatic Triple Shot spends three physical arrows from an Infinity bow");
      arrows.forEach(AbstractArrow::discard);
      for (int tick = 1; tick <= 10; tick++) {
        clock.setGameTime(release + tick);
        MartialTechniques.tick(player);
      }
      require(
          session.volleyLaunchPackets() == launches + 3,
          "A paid Infinity volley still has exactly three release packets");
    } finally {
      ownedArrows(player).forEach(AbstractArrow::discard);
      MartialTechniques.reset(player);
      clock.setGameTime(start);
    }
  }

  private static void verifyUntrainedPoisonerBow(ServerLevel level, Vec3 position) {
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "PoisonerNovice", position, null)) {
      var player = session.player;
      chooseFixtureRanger(level, player);
      require(!learnHandling(player, "steady_aim"), "This Ranger starts with Bow Stride");
      var technique = MartialTechnique.POISONER_BOW_SHOT;
      for (String node :
          List.of("light_weapon_handling", "poisoner_prepared_hit", "poisoner_bow_shot"))
        setCombatTalent(player, node);
      prepare(player, 0, technique);
      PreparedAbilities.select(player, 0);
      player.setNoGravity(true);
      player.setItemInHand(InteractionHand.MAIN_HAND, Items.BOW.getDefaultInstance());
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
      var clock = level.getServer().getWorldData().overworldData();
      long start = clock.getGameTime();
      try {
        castBow(session, technique);
        bowTicks(player, BowItem.MAX_DRAW_DURATION);
        require(
            player.isUsingItem()
                && ownedArrows(player).isEmpty()
                && player.getOffhandItem().getCount() == 2
                && cooldown(session, technique) == 0,
            "An untrained Poisoner is still drawing at the trained release time");
        bowTicks(player, 10);
        var arrows = ownedArrows(player);
        require(
            arrows.size() == 1
                && arrows.getFirst().isCritArrow()
                && player.getOffhandItem().getCount() == 1
                && cooldown(session, technique) > 0,
            "An untrained Poisoner still fires one paid arrow with a longer draw");
      } finally {
        ownedArrows(player).forEach(AbstractArrow::discard);
        MartialTechniques.reset(player);
        clock.setGameTime(start);
      }
    }
  }

  private static void verifyPoisonerBow(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    long start = clock.getGameTime();
    var technique = MartialTechnique.POISONER_BOW_SHOT;
    var bow = Items.BOW.getDefaultInstance();
    bow.enchant(
        level
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.INFINITY),
        1);
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.getInventory().setItem(10, ItemStack.EMPTY);
    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    player.setDeltaMovement(Vec3.ZERO);
    session.look(0, 0);
    var provider = SkillsMod.getInstance();
    var points = ResourceLocation.parse("aeroscapes_reimagine:martial_fixture");
    provider.setPoints(player, RANGER, points, 20, true);
    for (String node :
        List.of("light_weapon_handling", "poisoner_prepared_hit", "poisoner_bow_shot")) {
      if (provider.getSkillState(player, RANGER, node).orElseThrow() != Skill.State.UNLOCKED)
        provider.tryUnlockSkill(player, RANGER, node, false);
      require(
          provider.getSkillState(player, RANGER, node).orElseThrow() == Skill.State.UNLOCKED,
          "Ranger can purchase " + node + " through its prerequisite path");
    }
    prepare(player, 0, technique);
    PreparedAbilities.select(player, 0);
    var block = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ() + 5);
    var originalBlock = level.getBlockState(block);
    try {
      session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
      require(
          !player.isUsingItem() && cooldown(session, technique) == 0,
          "Poisoner requires an ordinary physical arrow even with Infinity");

      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
      castBow(session, technique);
      bowTicks(player, 8);
      var replacement = bow.copy();
      player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
      bowTicks(player, 1);
      require(!player.isUsingItem(), "Changing to an identical bow ends the native draw");
      bowTicks(player, BowItem.MAX_DRAW_DURATION);
      require(
          ownedArrows(player).isEmpty()
              && player.getOffhandItem().getCount() == 2
              && cooldown(session, technique) == 0
              && replacement.getDamageValue() == bow.getDamageValue(),
          "Changing an identical bow spends no ammo, durability or cooldown");
      player.setItemInHand(InteractionHand.MAIN_HAND, bow);

      player.getInventory().setItem(10, new ItemStack(Items.ARROW));
      for (var special : List.of(Items.TIPPED_ARROW.getDefaultInstance(), smokeAmmo())) {
        player.setItemInHand(InteractionHand.OFF_HAND, special);
        session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
        require(
            !player.isUsingItem() && cooldown(session, technique) == 0,
            "Selected tipped or smoke ammunition stays on its own route");
      }
      player.getInventory().setItem(10, ItemStack.EMPTY);
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));

      Consumer<EntityJoinLevelEvent> rejectArrow =
          event -> {
            if (event.getEntity() instanceof AbstractArrow arrow && arrow.getOwner() == player)
              event.setCanceled(true);
          };
      NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, rejectArrow);
      try {
        castBow(session, technique);
        bowTicks(player, BowItem.MAX_DRAW_DURATION);
        require(
            player.getOffhandItem().getCount() == 2
                && cooldown(session, technique) == 0
                && ownedArrows(player).isEmpty(),
            "A canceled projectile spawn returns the reserved arrow and leaves cooldown ready");
      } finally {
        NeoForge.EVENT_BUS.unregister(rejectArrow);
      }

      verifyPoisonerArrowHits(session, technique, bow);

      clock.setGameTime(clock.getGameTime() + technique.cooldownTicks() + 1);
      level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
      var missed = firePoisonerBow(session, technique);
      require(player.getOffhandItem().isEmpty(), "A miss still spends its ordinary arrow");
      for (int tick = 0; tick < 14; tick++) missed.tick();
      missed.playerTouch(player);
      require(missed.isRemoved(), "An arrow lodged in a block can be recovered normally");
      int recoveredSlot =
          player.getInventory().findSlotMatchingItem(Items.ARROW.getDefaultInstance());
      require(recoveredSlot >= 0, "Pickup returns an ordinary arrow with native item components");
      var recovered = player.getInventory().removeItem(recoveredSlot, 1);
      player.setItemInHand(InteractionHand.OFF_HAND, recovered);
      level.setBlockAndUpdate(block, originalBlock);
      var target = poisonerTarget(player, 5.5);
      try {
        var ordinary = fullDraw(player, bow).getFirst();
        for (int tick = 0; tick < 5 && !ordinary.isRemoved(); tick++) ordinary.tick();
        require(
            target.getHealth() < target.getMaxHealth() && !target.hasEffect(MobEffects.POISON),
            "Firing a recovered arrow manually deals native damage with no poison");
      } finally {
        target.discard();
      }
    } finally {
      level.setBlockAndUpdate(block, originalBlock);
      ownedArrows(player).forEach(AbstractArrow::discard);
      MartialTechniques.reset(player);
      clock.setGameTime(start);
    }
  }

  private static void verifyPoisonerArrowHits(
      TestShipPlayerSession session, MartialTechnique technique, ItemStack bow) {
    var player = session.player;
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    var first = poisonerTarget(player, 5.5);
    var second = poisonerTarget(player, 8);
    try {
      var old = fullDraw(player, bow).getFirst();
      var piercingBow = bow.copy();
      piercingBow.enchant(
          level
              .registryAccess()
              .lookupOrThrow(Registries.ENCHANTMENT)
              .getOrThrow(Enchantments.PIERCING),
          1);
      player.setItemInHand(InteractionHand.MAIN_HAND, piercingBow);
      session.receivePlayPayload(new AbilityNetwork.Cast(), "6");
      require(player.isUsingItem(), "Poisoner starts its draw while an older arrow is in flight");
      for (int tick = 0; tick < 5 && !old.isRemoved(); tick++) old.tick();
      require(
          first.getHealth() < first.getMaxHealth() && !first.hasEffect(MobEffects.POISON),
          "An ordinary arrow already in flight stays ordinary after activation");
      first.invulnerableTime = 0;
      bowTicks(player, BowItem.MAX_DRAW_DURATION - 1);
      require(
          player.isUsingItem() && player.getOffhandItem().getCount() == 2,
          "Poisoner holds the native draw and spends nothing before full power");
      bowTicks(player, 1);
      var arrows = ownedArrows(player);
      require(
          arrows.size() == 1
              && arrows.getFirst().isCritArrow()
              && player.getOffhandItem().getCount() == 1
              && cooldown(session, technique) == technique.cooldownTicks(),
          "Poisoner automatically releases exactly one paid arrow even with Infinity");
      var arrow = arrows.getFirst();
      require(arrow.getPierceLevel() == 1, "Fixture bow grants native piercing");
      for (int tick = 0; tick < 5 && !arrow.isRemoved(); tick++) arrow.tick();
      var poison = first.getEffect(MobEffects.POISON);
      require(
          poison != null && poison.getAmplifier() == 0 && poison.getDuration() == 160,
          "Direct damage inflicts eight seconds of Poison I");
      require(
          second.getHealth() < second.getMaxHealth() && !second.hasEffect(MobEffects.POISON),
          "A projectile that hits two creatures can poison only the first");
    } finally {
      player.setItemInHand(InteractionHand.MAIN_HAND, bow);
      ownedArrows(player).forEach(AbstractArrow::discard);
      first.discard();
      second.discard();
    }

    clock.setGameTime(clock.getGameTime() + technique.cooldownTicks() + 1);
    var shield = poisonerTarget(player, 5.5);
    shield.setYRot(180);
    shield.setYHeadRot(180);
    shield.setYBodyRot(180);
    shield.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
    shield.startUsingItem(InteractionHand.OFF_HAND);
    for (int tick = 0; tick < 6; tick++) shield.tick();
    require(shield.isBlocking(), "The shield fixture is actively blocking");
    try {
      var arrow = firePoisonerBow(session, technique);
      for (int tick = 0; tick < 4 && !arrow.isRemoved(); tick++) arrow.tick();
      require(
          arrow.getDeltaMovement().z < 0
              && shield.getHealth() == shield.getMaxHealth()
              && !shield.hasEffect(MobEffects.POISON),
          "A fully blocked arrow bounces and cannot poison the shield holder");
      shield.stopUsingItem();
      arrow.setPos(shield.getX(), shield.getY() + 0.5, shield.getZ() - 2);
      arrow.setDeltaMovement(0, 0, 3);
      shield.invulnerableTime = 0;
      arrow.tick();
      require(
          shield.getHealth() < shield.getMaxHealth() && !shield.hasEffect(MobEffects.POISON),
          "A bounced arrow carries no poison to a later hit");
    } finally {
      ownedArrows(player).forEach(AbstractArrow::discard);
      shield.discard();
    }

    clock.setGameTime(clock.getGameTime() + technique.cooldownTicks() + 1);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
    var undead = opponent(player, 0, 5.5);
    try {
      var arrow = firePoisonerBow(session, technique);
      for (int tick = 0; tick < 5 && !arrow.isRemoved(); tick++) arrow.tick();
      require(
          undead.getHealth() < undead.getMaxHealth()
              && !undead.hasEffect(MobEffects.POISON)
              && player.getOffhandItem().isEmpty(),
          "An immune target still takes native arrow damage and the shot costs an arrow");
    } finally {
      ownedArrows(player).forEach(AbstractArrow::discard);
      undead.discard();
    }

    clock.setGameTime(clock.getGameTime() + technique.cooldownTicks() + 1);
    verifyPoisonerDeflection(session, technique);

    clock.setGameTime(clock.getGameTime() + technique.cooldownTicks() + 1);
    verifyPoisonerResistanceAfterReload(session, technique);
  }

  private static void verifyPoisonerDeflection(
      TestShipPlayerSession session, MartialTechnique technique) {
    var player = session.player;
    var level = player.serverLevel();
    var breeze = EntityType.BREEZE.create(level);
    require(breeze != null, "Create a Breeze for native arrow deflection");
    breeze.setNoAi(true);
    breeze.setNoGravity(true);
    breeze.setPos(player.position().add(0, 0, 5.5));
    require(level.addFreshEntity(breeze), "Register the Breeze");
    try {
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
      var arrow = firePoisonerBow(session, technique);
      for (int tick = 0; tick < 4 && arrow.getDeltaMovement().z > 0; tick++) arrow.tick();
      require(
          arrow.getDeltaMovement().z < 0
              && !arrow.isRemoved()
              && breeze.getHealth() == breeze.getMaxHealth(),
          "The Breeze reverses the shot through native projectile deflection");
      breeze.discard();
      var target = poisonerTarget(player, 5.5);
      try {
        arrow.setPos(target.getX(), target.getY() + 0.5, target.getZ() - 2);
        arrow.setDeltaMovement(0, 0, 3);
        arrow.tick();
        require(
            target.getHealth() < target.getMaxHealth() && !target.hasEffect(MobEffects.POISON),
            "A native deflection spends the payload before a later damaging hit");
      } finally {
        target.discard();
      }
    } finally {
      ownedArrows(player).forEach(AbstractArrow::discard);
      breeze.discard();
    }
  }

  private static void verifyPoisonerResistanceAfterReload(
      TestShipPlayerSession session, MartialTechnique technique) {
    var shooter = session.player;
    var level = shooter.serverLevel();
    var server = level.getServer();
    boolean previousPvp = server.isPvpAllowed();
    TestShipPlayerSession defender;
    ProgressionRegression.listPlayer(level, shooter, false);
    try {
      defender =
          TestShipPlayerSession.create(
              level,
              UUID.randomUUID(),
              "PoisonResistance",
              shooter.position().add(0, 0, 5.5),
              null);
    } finally {
      ProgressionRegression.listPlayer(level, shooter, true);
    }
    try (defender) {
      var target = defender.player;
      ProgressionRegression.listPlayer(level, target, true);
      server.setPvpAllowed(true);
      try {
        target.setNoGravity(true);
        PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(target));
        require(
            RaceIdentity.choose(
                target,
                Race.HUMAN,
                0,
                CharacterClass.WARRIOR,
                CharacterClass.WARRIOR.starters().getFirst(),
                Profession.BLACKSMITH,
                "material_repair"),
            "Choose the defender's character");
        var provider = SkillsMod.getInstance();
        var tree = SurvivalProgression.CATEGORY;
        provider.setPoints(
            target, tree, ResourceLocation.parse("aeroscapes_reimagine:poison_fixture"), 6, true);
        for (String talent : List.of("trailwise", "poison_1", "poison_2")) {
          provider.tryUnlockSkill(target, tree, talent, false);
          require(
              provider.getSkillState(target, tree, talent).orElseThrow() == Skill.State.UNLOCKED,
              "Defender buys " + talent);
        }
        for (int tick = 0; tick < 60; tick++) target.tick();
        target.setHealth(target.getMaxHealth());

        shooter.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
        var arrow = firePoisonerBow(session, technique);
        require(shooter.getOffhandItem().isEmpty(), "The paid shot spends its one ordinary arrow");
        var savedArrow = arrow.saveWithoutId(new CompoundTag());
        arrow.discard();
        MartialTechniques.reset(shooter);
        var restored = EntityType.ARROW.create(level);
        require(restored != null, "Create a native arrow to reload the paid shot");
        restored.load(savedArrow);
        require(level.addFreshEntity(restored), "Reload the arrow while still in flight");
        for (int tick = 0; tick < 4 && !restored.isRemoved(); tick++) restored.tick();

        var poison = target.getEffect(MobEffects.POISON);
        require(
            target.getHealth() < target.getMaxHealth()
                && poison != null
                && poison.getAmplifier() == 0
                && poison.getDuration() == 96,
            "The reloaded paid shot damages the defender and both Survival ranks shorten Poison I");
      } finally {
        ownedArrows(shooter).forEach(AbstractArrow::discard);
        server.setPvpAllowed(previousPvp);
        ProgressionRegression.listPlayer(level, target, false);
      }
    }
  }

  private static AbstractArrow firePoisonerBow(
      TestShipPlayerSession session, MartialTechnique technique) {
    castBow(session, technique);
    bowTicks(session.player, BowItem.MAX_DRAW_DURATION);
    var arrows = ownedArrows(session.player);
    require(
        arrows.size() == 1 && cooldown(session, technique) == technique.cooldownTicks(),
        "A launched Poisoner shot starts cooldown with one native arrow");
    return arrows.getFirst();
  }

  private static Pig poisonerTarget(ServerPlayer player, double distance) {
    var target = new Pig(EntityType.PIG, player.serverLevel());
    target.setNoAi(true);
    target.setNoGravity(true);
    target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
    target.setHealth(100);
    target.setPos(player.position().add(0, 0.8, distance));
    require(player.serverLevel().addFreshEntity(target), "Register a poison-vulnerable fixture");
    return target;
  }

  private static ItemStack smokeAmmo() {
    var arrow = Items.ARROW.getDefaultInstance();
    CustomData.update(
        DataComponents.CUSTOM_DATA, arrow, data -> data.putBoolean("evasion:smoke_arrow", true));
    return arrow;
  }

  private static List<AbstractArrow> fullDraw(ServerPlayer player, ItemStack bow) {
    return fullDraw(player, bow, InteractionHand.MAIN_HAND);
  }

  private static List<AbstractArrow> fullDraw(
      ServerPlayer player, ItemStack bow, InteractionHand hand) {
    player.startUsingItem(hand);
    Items.BOW.releaseUsing(
        bow, player.serverLevel(), player, bow.getUseDuration(player) - BowItem.MAX_DRAW_DURATION);
    player.stopUsingItem();
    return ownedArrows(player);
  }

  private static List<AbstractArrow> ownedArrows(ServerPlayer player) {
    return player
        .serverLevel()
        .getEntitiesOfClass(
            AbstractArrow.class,
            player.getBoundingBox().inflate(12),
            arrow -> arrow.getOwner() == player);
  }

  static ItemStack craftSmokeArrow(ServerLevel level) {
    var recipeId = ResourceLocation.parse("evasion:smoke_arrow");
    var packing =
        CraftingInput.of(
            2,
            2,
            List.of(
                new ItemStack(Items.ARROW),
                new ItemStack(Items.PAPER),
                new ItemStack(Items.GUNPOWDER),
                ItemStack.EMPTY));
    var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, packing, level);
    require(
        recipes.size() == 1 && recipes.getFirst().id().equals(recipeId),
        "Exactly one native crafting recipe uses one arrow, paper and gunpowder");
    var recipe = recipes.getFirst().value();
    var result = recipe.assemble(packing, level.registryAccess());
    require(
        recipeId.equals(BuiltInRegistries.ITEM.getKey(result.getItem())) && result.getCount() == 1,
        "Craft one registered Smoke Arrow");
    require(
        recipe.getRemainingItems(packing).stream().allMatch(ItemStack::isEmpty),
        "The Smoke Arrow recipe leaves no ingredient remainder");
    return result;
  }

  static void learnSmokeArrow(ServerPlayer player) {
    var provider = SkillsMod.getInstance();
    provider.setPoints(
        player, RANGER, ResourceLocation.parse("aeroscapes_reimagine:smoke_fixture"), 20, true);
    for (String node : List.of("steady_aim", "triple_shot", "smoke_arrow")) {
      if (provider.getSkillState(player, RANGER, node).orElseThrow() != Skill.State.UNLOCKED)
        provider.tryUnlockSkill(player, RANGER, node, false);
      require(
          provider.getSkillState(player, RANGER, node).orElseThrow() == Skill.State.UNLOCKED,
          "A Ranger can buy the Smoke Arrow prerequisite path: " + node);
    }
  }

  private static void verifySmokeEquipment(TestShipPlayerSession session) {
    var player = session.player;
    var level = player.serverLevel();
    var smoke = craftSmokeArrow(level);
    var bow = Items.BOW.getDefaultInstance();
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, smoke);
    require(player.getProjectile(bow) == smoke, "The ordinary bow selects the crafted arrow");
    require(
        fullDraw(player, bow).isEmpty() && smoke.getCount() == 1 && bow.getDamageValue() == 0,
        "A Ranger without the smoke talent does not spend the arrow or bow durability");
    learnSmokeArrow(player);
    bow.enchant(
        level
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.INFINITY),
        1);
    for (var hand : InteractionHand.values()) {
      var other =
          hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
      player.setItemInHand(hand, bow);
      player.setItemInHand(other, craftSmokeArrow(level));
      var arrows = fullDraw(player, bow, hand);
      require(
          arrows.size() == 1 && player.getItemInHand(other).isEmpty(),
          "A shot from either hand consumes its physical smoke ammo despite Infinity");
      require(
          arrows.getFirst().pickup == AbstractArrow.Pickup.DISALLOWED,
          "A spent smoke arrow cannot be picked up");
      arrows.forEach(AbstractArrow::discard);
    }
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    var ordinary = new ItemStack(Items.ARROW);
    player.setItemInHand(InteractionHand.OFF_HAND, ordinary);
    var arrows = fullDraw(player, bow);
    require(
        arrows.size() == 1 && ordinary.getCount() == 1, "Infinity still preserves ordinary arrows");
    arrows.forEach(AbstractArrow::discard);
  }

  private static void verifySmokeArrow(ServerLevel level, Vec3 position) {
    try (var archer =
            TestShipPlayerSession.create(level, UUID.randomUUID(), "SmokeArcher", position, null);
        var retreat =
            TestShipPlayerSession.create(
                level, UUID.randomUUID(), "SmokeRetreat", position.add(1.5, 0, 0), null)) {
      chooseFixtureRanger(level, archer.player);
      learnSmokeArrow(archer.player);
      chooseFixtureRanger(level, retreat.player);
      verifySmokePursuit(archer, retreat);
    }
  }

  private static void verifySmokePursuit(
      TestShipPlayerSession archer, TestShipPlayerSession retreat) {
    var player = archer.player;
    var covered = retreat.player;
    var level = player.serverLevel();
    var clock = level.getServer().getWorldData().overworldData();
    long start = clock.getGameTime();
    Vec3 position = player.position();
    long smokeEnd = start;
    Vec3 behindSmoke = covered.position();
    var origin = player.blockPosition();
    Map<BlockPos, BlockState> restored = new HashMap<>();
    var skeleton = new Skeleton(EntityType.SKELETON, level);
    var zombie = new Zombie(EntityType.ZOMBIE, level);
    var bounds = player.getBoundingBox().inflate(14);
    try {
      clock.setGameTime(start + 20);
      for (int x = -1; x <= 9; x++) {
        for (int z = -1; z <= 9; z++) {
          setStone(level, origin.offset(x, -1, z), restored);
          for (int y = 0; y <= 2; y++) {
            BlockPos block = origin.offset(x, y, z);
            BlockState previous = level.getBlockState(block);
            if (!previous.isAir()) {
              restored.putIfAbsent(block, previous);
              level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
            }
          }
        }
      }
      // The block catches the smoke arrow beside, rather than on, the mobs' sight lines.
      setStone(level, BlockPos.containing(player.getEyePosition().add(0, 0, 4)), restored);
      skeleton.setPos(position.add(1.25, 0, 8));
      // Keep the zombie's sight line in the cloud and its hitbox out of the arrow's lane.
      zombie.setPos(position.add(2.5, 0, 7));
      require(
          level.addFreshEntity(skeleton) && level.addFreshEntity(zombie), "Spawn pursuing mobs");
      skeleton.setItemInHand(InteractionHand.MAIN_HAND, Items.BOW.getDefaultInstance());
      skeleton.setTarget(covered);
      zombie.setTarget(covered);
      require(
          skeleton.getTarget() == covered && zombie.getTarget() == covered,
          "Both registered mobs target the initialized retreating player");
      require(skeleton.isHolding(Items.BOW), "The registered skeleton holds the fixture bow");
      // This fixture calls the goals directly before an entity tick sets ground contact.
      skeleton.setOnGround(true);
      zombie.setOnGround(true);
      var ranged = new RangedBowAttackGoal<>(skeleton, 1.0, 20, 15.0F);
      var melee = new MeleeAttackGoal(zombie, 1.0, true);
      require(
          skeleton.getSensing().hasLineOfSight(covered)
              && zombie.getSensing().hasLineOfSight(covered),
          "The retreating player is in clear sight before smoke forms");
      require(ranged.canUse(), "The armed skeleton starts its native ranged goal");
      require(melee.canUse(), "The grounded zombie can path to the retreating player");
      ranged.start();
      melee.start();
      ranged.tick();
      melee.tick();
      var oldPath = zombie.getNavigation().getPath();
      require(oldPath != null && !oldPath.isDone(), "The melee mob is already pursuing the player");
      skeleton.performRangedAttack(covered, 1);
      var inbound =
          level.getEntitiesOfClass(
              AbstractArrow.class, bounds, arrow -> arrow.getOwner() == skeleton);
      require(inbound.size() == 1, "One hostile arrow is already in flight");
      var hostileArrow = inbound.getFirst();
      skeleton.startUsingItem(InteractionHand.MAIN_HAND);
      double rangedAim = skeleton.getLookControl().getWantedX();
      double meleeAim = zombie.getLookControl().getWantedX();

      player.setItemInHand(InteractionHand.OFF_HAND, craftSmokeArrow(level));
      var bow = Items.BOW.getDefaultInstance();
      player.setItemInHand(InteractionHand.MAIN_HAND, bow);
      var outbound = fullDraw(player, bow);
      require(
          outbound.size() == 1 && player.getOffhandItem().isEmpty(),
          "Smoke spends one native arrow");
      var smoke = outbound.getFirst();
      for (int tick = 0; tick < 4 && !smoke.isRemoved(); tick++) smoke.tick();
      var archerSmoke = archer.takeSmokeCloud();
      var coveredSmoke = retreat.takeSmokeCloud();
      smokeEnd = archerSmoke.end();
      require(
          archerSmoke.equals(coveredSmoke) && smokeEnd - archerSmoke.start() == 160,
          "Both sessions receive the same eight-second cloud");

      covered.setPos(behindSmoke.add(0.5, 0, 0));
      require(
          skeleton.hasLineOfSight(covered) && zombie.hasLineOfSight(covered),
          "Solid blocks do not interrupt the covered player's route");
      require(
          !skeleton.getSensing().hasLineOfSight(covered)
              && !zombie.getSensing().hasLineOfSight(covered),
          "Smoke interrupts even cached visibility");
      ranged.tick();
      melee.tick();
      require(!skeleton.isUsingItem(), "An already aiming skeleton lowers its bow");
      close(skeleton.getLookControl().getWantedX(), rangedAim, "Skeleton keeps its last known aim");
      close(zombie.getLookControl().getWantedX(), meleeAim, "Zombie keeps its last known aim");
      require(zombie.getNavigation().getPath() == oldPath, "Melee keeps its last known path");
      var cloud = archerSmoke.center();
      Vec3 before = hostileArrow.position();
      for (int tick = 0;
          tick < 7 && hostileArrow.getZ() > cloud.z && !hostileArrow.isRemoved();
          tick++) {
        before = hostileArrow.position();
        hostileArrow.tick();
      }
      require(
          before.z > cloud.z
              && hostileArrow.getZ() < cloud.z
              && !hostileArrow.isRemoved()
              && SmokeArrows.coversSightLine(cloud, before, hostileArrow.position()),
          "A hostile arrow already in flight crosses the smoke");

      covered.setPos(behindSmoke.add(6, 0, 0));
      require(
          skeleton.getSensing().hasLineOfSight(covered)
              && zombie.getSensing().hasLineOfSight(covered),
          "A sight line outside the cloud stays open while smoke is active");
      covered.setPos(behindSmoke.add(0.5, 0, 0));
      clock.setGameTime(smokeEnd - 1);
      require(
          !skeleton.getSensing().hasLineOfSight(covered)
              && !zombie.getSensing().hasLineOfSight(covered),
          "Smoke still obscures sight on its last tick");
      clock.setGameTime(smokeEnd);
      require(
          skeleton.getSensing().hasLineOfSight(covered)
              && zombie.getSensing().hasLineOfSight(covered),
          "Sight returns when the smoke expires");
      ranged.tick();
      melee.tick();
      close(skeleton.getLookControl().getWantedX(), covered.getX(), "Skeleton resumes tracking");
      close(zombie.getLookControl().getWantedX(), covered.getX(), "Zombie resumes tracking");
    } finally {
      clock.setGameTime(smokeEnd);
      NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(() -> true, level));
      clock.setGameTime(start);
      level
          .getEntitiesOfClass(
              AbstractArrow.class,
              bounds,
              arrow -> arrow.getOwner() == player || arrow.getOwner() == skeleton)
          .forEach(AbstractArrow::discard);
      skeleton.discard();
      zombie.discard();
      restored.forEach((pos, previous) -> level.setBlockAndUpdate(pos, previous));
    }
  }

  private static void setStone(
      ServerLevel level, BlockPos pos, Map<BlockPos, BlockState> restored) {
    restored.putIfAbsent(pos, level.getBlockState(pos));
    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
  }

  private static void verifyDuelistSidestep(ServerLevel level, Vec3 position) {
    var clock = level.getServer().getWorldData().overworldData();
    long initial = clock.getGameTime();
    try (var session =
        TestShipPlayerSession.create(level, UUID.randomUUID(), "Duelist", position, null)) {
      var player = session.player;
      var origin = player.blockPosition();
      Map<BlockPos, BlockState> restored = new HashMap<>();
      var attacker = new Zombie(EntityType.ZOMBIE, level);
      ProgressionRegression.listPlayer(level, player, true);
      try {
        PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        var ranger = CharacterClass.RANGER;
        require(
            RaceIdentity.choose(
                player,
                Race.HUMAN,
                0,
                ranger,
                ranger.starters().getFirst(),
                Profession.BLACKSMITH,
                "material_repair"),
            "Choose the ordinary Ranger for the Duelist regression");
        for (int offset = -2; offset <= 2; offset++) {
          setStone(level, origin.offset(offset, -1, 0), restored);
        }
        for (int tick = 0; tick < 60; tick++) player.tick();
        attacker.setNoAi(true);
        attacker.setPos(position.add(0, 0, 1.8));
        require(level.addFreshEntity(attacker), "Spawn a real frontal Duelist opponent");
        var knife = item("farmersdelight:iron_knife");
        player.setItemInHand(InteractionHand.MAIN_HAND, knife);
        var parry = MartialTechnique.DUELIST_PARRY;
        prepare(player, 0, parry);
        PreparedAbilities.select(player, 0);
        setCombatTalent(player, "duelist_sidestep");

        float ordinary = duelistDamage(player, attacker);
        require(ordinary > 0, "A native frontal melee hit deals damage before parry");
        byte[] directions = {0, 1, -1, 1};
        for (int index = 0; index < directions.length; index++) {
          byte direction = directions[index];
          player.setPos(position);
          player.setYRot(0);
          player.setOnGround(true);
          player.setDeltaMovement(Vec3.ZERO);
          boolean obstructed = index == directions.length - 1;
          if (obstructed) {
            setStone(level, origin.east(), restored);
            setStone(level, origin.east().above(), restored);
          }
          if (direction == -1) {
            player.setItemInHand(InteractionHand.MAIN_HAND, Items.IRON_SWORD.getDefaultInstance());
            player.setItemInHand(InteractionHand.OFF_HAND, knife);
            player.doTick();
          } else {
            player.setItemInHand(InteractionHand.MAIN_HAND, knife);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.doTick();
          }
          session.moveOnGround(position);
          require(GroundFootwork.available(player), "The parry fixture starts on solid ground");
          require(GroundFootwork.learnedSidestep(player), "The Ranger sidestep talent is learned");
          verifyParryStep(session, attacker, ordinary, direction, obstructed);
          clock.setGameTime(clock.getGameTime() + parry.cooldownTicks() + 1);
        }
      } finally {
        MartialTechniques.reset(player);
        ProgressionRegression.listPlayer(level, player, false);
        attacker.discard();
        restored.forEach((pos, previous) -> level.setBlockAndUpdate(pos, previous));
      }
    } finally {
      clock.setGameTime(initial);
    }
  }

  private static void verifyParryStep(
      TestShipPlayerSession session,
      Zombie attacker,
      float ordinary,
      byte direction,
      boolean obstructed) {
    var player = session.player;
    var clock = player.serverLevel().getServer().getWorldData().overworldData();
    long now = clock.getGameTime();
    Vec3 start = player.position();
    var parry = MartialTechnique.DUELIST_PARRY;
    session.receivePlayPayload(new GroundFootwork.LateralInput(direction), "1");
    PreparedAbilities.cast(player);
    require(
        cooldown(session, parry) == parry.cooldownTicks(), "Parry keeps its activation cooldown");
    float attackerHealth = attacker.getHealth();
    close(
        duelistDamage(player, attacker), ordinary * 0.55F, "The frontal parry softens the attack");
    var reply = session.takePayload(SwingTempo.Window.class);
    require(
        reply.style() == SwingTempo.Style.PARRY && reply.target() == attacker.getId(),
        "Parry and sidestep leave the faster manual reply targeted at the attacker");
    MartialTechniques.tick(player);
    require(
        !session.hasFootwork() && player.position().equals(start),
        "The hit cannot teleport or immediately step the player");
    clock.setGameTime(now + 1);
    session.moveOnGround(start);
    MartialTechniques.tick(player);
    if (direction == 0 || obstructed) {
      require(
          !session.hasFootwork() && player.position().equals(start),
          "Neutral or blocked input keeps the parry in place");
    } else {
      followFootwork(session, start);
      close(
          player.getX() - start.x, direction * 1.5, "Sidestep follows the held lateral direction");
      close(player.getZ(), start.z, "Sidestep does not move in the facing direction");
      close(player.getYRot(), 0, "Sidestep preserves facing");
    }
    require(attacker.getHealth() == attackerHealth, "The reply never attacks automatically");
    PreparedAbilities.cast(player);
    require(
        cooldown(session, parry) == parry.cooldownTicks() - 1,
        "Sidestep never adds or refreshes the parry cooldown");
  }

  private static float duelistDamage(ServerPlayer player, Zombie attacker) {
    float health = player.getMaxHealth();
    player.setHealth(health);
    player.invulnerableTime = 0;
    require(player.hurt(player.damageSources().mobAttack(attacker), 4), "The melee hit lands");
    return health - player.getHealth();
  }

  private static void prepare(ServerPlayer player, int slot, MartialTechnique technique) {
    String node = ResourceLocation.parse(technique.id()).getPath();
    SkillsMod.getInstance()
        .tryUnlockSkill(player, CombatDirection.categoryForNode(node), node, true);
    PreparedAbilities.edit(player, slot, technique.id());
    require(
        PreparedAbilities.preparation(player).slots().get(slot).equals(technique.id()),
        "Prepare " + technique.id());
  }

  private static void verifyAbilities(ServerPlayer player) {
    var provider = SkillsMod.getInstance();
    provider.setPoints(
        player, COMBAT, ResourceLocation.parse("aeroscapes_reimagine:martial_fixture"), 6, true);
    provider.setPoints(
        player, RANGER, ResourceLocation.parse("aeroscapes_reimagine:martial_fixture"), 6, true);
    require(
        provider.getSkillState(player, RANGER, "bow_stride").orElseThrow() == Skill.State.UNLOCKED,
        "Chosen passive");
    for (String skill :
        List.of("quick_block", "shield_march", "steady_aim", "quick_recovery", "opening_strike")) {
      provider.tryUnlockSkill(player, CombatDirection.categoryForNode(skill), skill, false);
      require(
          provider
                  .getSkillState(player, CombatDirection.categoryForNode(skill), skill)
                  .orElseThrow()
              == Skill.State.UNLOCKED,
          "Ordinary cross-class purchase of " + skill);
    }
    verifyShieldSync(player);
    double walking = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
    for (var item : List.of(Items.SHIELD, Items.BOW)) {
      player.setItemInHand(InteractionHand.MAIN_HAND, item.getDefaultInstance());
      player.startUsingItem(InteractionHand.MAIN_HAND);
      ClassTraits.refresh(player);
      close(
          player.getAttributeValue(Attributes.MOVEMENT_SPEED),
          walking * 1.25,
          "Walking while using " + item);
      if (item == Items.SHIELD) {
        verifyBlockStartsOn(player, 8);
        player.stopUsingItem();
        provider.tryUnlockSkill(player, COMBAT, "shield_handling", false);
        require(
            provider.getSkillState(player, COMBAT, "shield_handling").orElseThrow()
                == Skill.State.UNLOCKED,
            "Shield Handling is available to this character");
        player.startUsingItem(InteractionHand.MAIN_HAND);
        verifyBlockStartsOn(player, 3);
      }
      player.stopUsingItem();
      ClassTraits.refresh(player);
      close(player.getAttributeValue(Attributes.MOVEMENT_SPEED), walking, "Stop using " + item);
    }
    verifyBow(player);
    verifyRangedProficiency(player);
    verifyMeleeProficiency(player);
    verifyKnife(player);
  }

  private static void verifyBlockStartsOn(ServerPlayer player, int delay) {
    for (int tick = 0; tick < delay; tick++) {
      require(!player.isBlocking(), "Shield blocked prematurely");
      player.doTick();
    }
    require(player.isBlocking(), "Shield should begin blocking on tick " + delay);
  }

  private static void verifyShieldSync(ServerPlayer player) {
    var attributes = player.getAttributes();
    for (var outgoing :
        List.of(attributes.getAttributesToSync(), attributes.getSyncableAttributes())) {
      var packet = new ClientboundUpdateAttributesPacket(player.getId(), outgoing);
      var snapshot =
          packet.getValues().stream()
              .filter(
                  value ->
                      value
                          .attribute()
                          .is(
                              ResourceLocation.parse(
                                  "aeroscapes_reimagine:shield_raise_reduction")))
              .findFirst()
              .orElseThrow();
      close(
          snapshot.base()
              + snapshot.modifiers().stream().mapToDouble(AttributeModifier::amount).sum(),
          2,
          "Both ongoing and initial tracking packets contain the off-class shield reward");
    }
    require(ClassTraits.shieldDelay(player, 5) == 5, "Empty hands have no block bonus");
    var mob = new Zombie(player.level());
    mob.setItemInHand(InteractionHand.MAIN_HAND, Items.SHIELD.getDefaultInstance());
    mob.startUsingItem(InteractionHand.MAIN_HAND);
    require(ClassTraits.shieldDelay(mob, 5) == 5, "A shield-bearing mob keeps the normal delay");
  }

  private static void verifyBow(ServerPlayer player) {
    player.setOnGround(true);
    player.setKnownMovement(Vec3.ZERO);
    close(ClassTraits.bowSpread(player, 1), 0.5, "Steady shot");
    player.setKnownMovement(new Vec3(0.14, 0, 0));
    close(ClassTraits.bowSpread(player, 1), 1, "Moving shot");
    player.setKnownMovement(Vec3.ZERO);
    player.setDeltaMovement(Vec3.ZERO);
    player.setOnGround(false);
    close(ClassTraits.bowSpread(player, 1), 1, "Airborne shot");
    var bow = Items.BOW.getDefaultInstance();
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    for (int draw : List.of(20, 12)) {
      Items.BOW.releaseUsing(bow, player.level(), player, bow.getUseDuration(player) - draw);
      var arrows =
          player
              .level()
              .getEntitiesOfClass(
                  AbstractArrow.class,
                  player.getBoundingBox().inflate(4),
                  arrow -> arrow.getOwner() == player);
      require(arrows.size() == 1, "One actual ranger bow shot");
      double expected =
          net.minecraft.world.item.BowItem.getPowerForTime(draw) * 3 * (draw == 20 ? 1.1 : 1);
      require(
          Math.abs(arrows.getFirst().getDeltaMovement().length() - expected) < 0.10,
          "Ranger launch speed at " + draw + " ticks");
      arrows.getFirst().discard();
    }
  }

  private static void verifyOrdinaryBowProficiency(ServerPlayer player) {
    var originalPosition = player.position();
    player.absMoveTo(player.getX(), player.level().getMaxBuildHeight() + 8.0, player.getZ(), 0, 0);
    player.setOnGround(true);
    player.setKnownMovement(Vec3.ZERO);
    player.setDeltaMovement(Vec3.ZERO);
    var bow = Items.BOW.getDefaultInstance();
    var reforged = bow.copy();
    var velocityTier = ResourceLocation.parse("aeroscapes_reimagine:bow_exceptional_velocity");
    ModifierUtils.applyTierToStack(
        reforged, velocityTier, TieredNeoAPI.getTierAttribute(velocityTier));
    Consumer<EntityEvent.EntityConstructing> seedArrow =
        event -> {
          if (event.getEntity() instanceof Arrow arrow) arrow.getRandom().setSeed(120L);
        };
    NeoForge.EVENT_BUS.addListener(EntityEvent.EntityConstructing.class, seedArrow);
    try {
      var early = ordinaryShot(player, bow, BowItem.MAX_DRAW_DURATION);
      require(!early.isCritArrow(), "A novice bow is not fully drawn after 20 ticks");
      double earlySpread = shotDeviation(player, early);
      early.discard();

      double noviceMovingSpread = movingShotDeviation(player, bow, 30);
      double noviceDrop = dropAtRange(player, bow, 30);
      double noviceReforgedSpeed = ordinaryShotSpeed(player, reforged, 30);
      var full = ordinaryShot(player, bow, 30);
      require(full.isCritArrow(), "A novice can fully draw the ordinary bow");
      double noviceSpeed = full.getDeltaMovement().length();
      close(noviceReforgedSpeed, noviceSpeed * 1.15, "Velocity reforge stacks before training");
      double noviceStillSpread = shotDeviation(player, full);
      require(
          earlySpread > noviceStillSpread * 1.4 && noviceMovingSpread > noviceStillSpread * 1.4,
          "Moving or releasing early worsens a novice's aim");

      var target = opponent(player, 0, 8);
      target.setNoAi(true);
      target.setNoGravity(true);
      try {
        APIUtils.setLevel("ranger", player, 2);
        APIUtils.setXp("ranger", player, XpLevel.getXpForNextLevel(2));
        ProgressionBridge.sync(player);
        require(!learnHandling(player, "steady_aim"), "First practice point has yet to be earned");
        long archery = APIUtils.getXp("archery", player);
        for (int tick = 0; tick < 12 && !full.isRemoved(); tick++) full.tick();
        require(target.getHealth() < target.getMaxHealth(), "A novice hits a target at 8 blocks");
        require(
            APIUtils.getLevel("ranger", player) == 3 && APIUtils.getXp("archery", player) > archery,
            "The real hit advances the novice's Ranger and Archery practice");
      } finally {
        full.discard();
        target.discard();
      }

      ProgressionBridge.sync(player);
      require(learnHandling(player, "steady_aim"), "A Warrior buys Steady Aim with practice");
      var trained = ordinaryShot(player, bow, BowItem.MAX_DRAW_DURATION);
      require(trained.isCritArrow(), "A trained bow is fully drawn after 20 ticks");
      double trainedSpeed = trained.getDeltaMovement().length();
      require(
          trainedSpeed > noviceSpeed * 1.25, "The trained bow launches arrows faster at full draw");
      double trainedStillSpread = shotDeviation(player, trained);
      trained.discard();
      close(
          ordinaryShotSpeed(player, reforged, BowItem.MAX_DRAW_DURATION),
          trainedSpeed * 1.15,
          "Velocity reforge stacks after training");
      double trainedMovingSpread = movingShotDeviation(player, bow, BowItem.MAX_DRAW_DURATION);
      double trainedDrop = dropAtRange(player, bow, BowItem.MAX_DRAW_DURATION);
      require(trainedDrop + 1.0 < noviceDrop, "Trained arrows drop less over the same 32 blocks");
      require(
          trainedStillSpread < trainedMovingSpread * 0.6
              && trainedMovingSpread < noviceMovingSpread * 0.55,
          "Steady Aim improves moving shots and retains the stationary aim bonus");
    } finally {
      NeoForge.EVENT_BUS.unregister(seedArrow);
      ownedArrows(player).forEach(AbstractArrow::discard);
      player.setPos(originalPosition);
    }
  }

  private static double dropAtRange(ServerPlayer player, ItemStack bow, int draw) {
    var arrow = ordinaryShot(player, bow, draw);
    var origin = arrow.position();
    double targetZ = origin.z + 32.0;
    try {
      for (int tick = 0; tick < 24 && !arrow.isRemoved(); tick++) {
        var before = arrow.position();
        arrow.tick();
        if (arrow.getZ() >= targetZ) {
          double fraction = (targetZ - before.z) / (arrow.getZ() - before.z);
          return origin.y - (before.y + fraction * (arrow.getY() - before.y));
        }
      }
      throw new IllegalStateException("The full draw did not reach the 32-block sample");
    } finally {
      arrow.discard();
    }
  }

  private static AbstractArrow ordinaryShot(ServerPlayer player, ItemStack bow, int draw) {
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
    player.startUsingItem(InteractionHand.MAIN_HAND);
    Items.BOW.releaseUsing(bow, player.level(), player, bow.getUseDuration(player) - draw);
    player.stopUsingItem();
    var arrows = ownedArrows(player);
    require(
        player.getOffhandItem().getCount() == 1 && arrows.size() == 1,
        "An ordinary bow shot consumes one arrow and launches it");
    return arrows.getFirst();
  }

  private static double ordinaryShotSpeed(ServerPlayer player, ItemStack bow, int draw) {
    var arrow = ordinaryShot(player, bow, draw);
    double speed = arrow.getDeltaMovement().length();
    arrow.discard();
    return speed;
  }

  private static double movingShotDeviation(ServerPlayer player, ItemStack bow, int draw) {
    player.setKnownMovement(new Vec3(0.14, 0, 0));
    try {
      var arrow = ordinaryShot(player, bow, draw);
      double spread = shotDeviation(player, arrow);
      arrow.discard();
      return spread;
    } finally {
      player.setKnownMovement(Vec3.ZERO);
    }
  }

  private static double shotDeviation(ServerPlayer player, AbstractArrow arrow) {
    var velocity = arrow.getDeltaMovement().subtract(player.getKnownMovement());
    return Math.hypot(velocity.x, velocity.y) / velocity.z;
  }

  private static void verifyRangedProficiency(ServerPlayer player) {
    var crossbow = Items.CROSSBOW.getDefaultInstance();
    var autoloader = item("irons_spellbooks:autoloader_crossbow");
    APIUtils.setLevel("ranger", player, 20);
    APIUtils.setLevel("archery", player, 0);
    ProgressionBridge.sync(player);
    require(
        !learnHandling(player, "crossbow_handling"),
        "Ranger points do not replace ranged practice");
    int slowCrossbow = CrossbowItem.getChargeDuration(crossbow, player);
    var quickCrossbow = crossbow.copy();
    quickCrossbow.enchant(
        player
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.QUICK_CHARGE),
        1);
    int noviceQuickCharge = slowCrossbow - CrossbowItem.getChargeDuration(quickCrossbow, player);
    int slowAutoloader = AutoloaderCrossbow.getChargeDuration(autoloader, player);
    double slowArrow = starlightShot(player);
    APIUtils.setLevel("archery", player, 2);
    require(
        slowCrossbow == CrossbowItem.getChargeDuration(crossbow, player),
        "Reaching the ranged level does not restore loading without a talent");
    require(learnHandling(player, "crossbow_handling"), "Buy crossbow handling");
    require(
        slowCrossbow > CrossbowItem.getChargeDuration(crossbow, player),
        "The corresponding talent restores the ordinary crossbow's loading time");
    require(
        noviceQuickCharge > 0
            && noviceQuickCharge
                == CrossbowItem.getChargeDuration(crossbow, player)
                    - CrossbowItem.getChargeDuration(quickCrossbow, player),
        "Quick Charge retains its normal contribution before and after training");
    require(
        slowAutoloader == AutoloaderCrossbow.getChargeDuration(autoloader, player),
        "The ordinary crossbow talent does not train the autoloader");
    APIUtils.setLevel("archery", player, 6);
    require(
        Math.abs(starlightShot(player) - slowArrow) < 0.1,
        "Practice prepares the Starlight talent");
    require(learnHandling(player, "starlight_bow_handling"), "Buy Starlight Bow handling");
    require(starlightShot(player) > slowArrow + 0.4, "Talent restores the Starlight Bow's draw");
    require(!learnHandling(player, "autoloader_handling"), "Autoloader requires its own practice");
    APIUtils.setLevel("archery", player, 10);
    require(
        slowAutoloader == AutoloaderCrossbow.getChargeDuration(autoloader, player),
        "Reaching the ranged level does not restore autoloading without a talent");
    require(learnHandling(player, "autoloader_handling"), "Buy autoloader handling");
    require(
        slowAutoloader > AutoloaderCrossbow.getChargeDuration(autoloader, player),
        "Talent restores the autoloader's native loading time");
  }

  private static boolean learnHandling(ServerPlayer player, String node) {
    var provider = SkillsMod.getInstance();
    provider.tryUnlockSkill(player, CombatDirection.categoryForNode(node), node, false);
    return provider.getSkillState(player, CombatDirection.categoryForNode(node), node).orElseThrow()
        == Skill.State.UNLOCKED;
  }

  private static void verifyMeleeProficiency(ServerPlayer player) {
    APIUtils.setLevel("combat", player, 25);
    ProgressionBridge.sync(player);
    var sword = new ItemStack(Items.DIAMOND_SWORD);
    sword.enchant(
        player
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.SHARPNESS),
        2);
    player.setItemInHand(InteractionHand.MAIN_HAND, sword);
    float untrained = player.getCurrentItemAttackStrengthDelay();
    require(learnHandling(player, "sword_handling"), "Buy sword handling");
    require(learnHandling(player, "advanced_sword_handling"), "Buy advanced sword handling");
    close(
        untrained,
        player.getCurrentItemAttackStrengthDelay() * 1.5,
        "Same enchanted sword gains full recovery after training");
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
  }

  private static double starlightShot(ServerPlayer player) {
    var bow = item("tide:starlight_bow");
    player.setItemInHand(InteractionHand.MAIN_HAND, bow);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
    ((BowItem) bow.getItem())
        .releaseUsing(bow, player.level(), player, bow.getUseDuration(player) - 20);
    var arrows =
        player
            .level()
            .getEntitiesOfClass(
                AbstractArrow.class,
                player.getBoundingBox().inflate(4),
                arrow -> arrow.getOwner() == player);
    require(arrows.size() == 1, "One actual Starlight Bow shot");
    var arrow = arrows.getFirst();
    double speed = arrow.getDeltaMovement().length();
    arrow.discard();
    return speed;
  }

  private static void verifyKnife(ServerPlayer player) {
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    ClassTraits.refresh(player);
    double baseline = player.getAttributeValue(Attributes.ATTACK_SPEED);
    var target = new Pig(EntityType.PIG, player.level());
    for (String id :
        List.of(
            "farmersdelight:flint_knife",
            "farmersdelight:iron_knife",
            "farmersdelight:golden_knife",
            "farmersdelight:diamond_knife",
            "farmersdelight:netherite_knife",
            "irons_spellbooks:amethyst_rapier",
            "wetland_whimsy:dagger")) {
      ItemStack weapon = item(id);
      player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
      ClassTraits.refresh(player);
      close(
          player.getAttributeValue(Attributes.ATTACK_SPEED),
          baseline * 1.1,
          "Quick recovery " + id);
      close(ClassTraits.openingDamage(player, target, weapon, 1, 10), 11.5, "Opening damage " + id);
      close(ClassTraits.openingDamage(player, target, weapon, 0.98F, 10), 10, "Uncharged " + id);
    }
    target.setHealth(target.getMaxHealth() - 1);
    close(
        ClassTraits.openingDamage(player, target, player.getMainHandItem(), 1, 10),
        10,
        "Injured target");
    player.setItemInHand(InteractionHand.MAIN_HAND, Items.WOODEN_SWORD.getDefaultInstance());
    ClassTraits.refresh(player);
    close(player.getAttributeValue(Attributes.ATTACK_SPEED), baseline, "Ordinary sword recovery");
  }

  private static ItemStack item(String id) {
    return BuiltInRegistries.ITEM
        .getOptional(ResourceLocation.parse(id))
        .orElseThrow()
        .getDefaultInstance();
  }

  private static void close(double actual, double expected, String message) {
    require(
        Math.abs(actual - expected) < 0.0001, message + ": " + actual + " expected " + expected);
  }

  private static void require(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }
}
