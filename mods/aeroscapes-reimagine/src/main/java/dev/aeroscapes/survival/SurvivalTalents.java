package dev.aeroscapes.survival;

import dev.aeroscapes.progression.SurvivalProgression;
import dev.aeroscapes.progression.client.TalentClient;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.puffish.skillsmod.SkillsMod;
import net.puffish.skillsmod.api.Skill;

public final class SurvivalTalents {
  private static final ResourceLocation HEALTH_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_health");

  private static final ResourceLocation STAMINA_CAPACITY_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_stamina_capacity");
  private static final ResourceLocation STAMINA_RECOVERY_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_stamina_recovery");

  private static final ResourceLocation FIRM_GRIP_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_firm_grip");
  private static final ResourceLocation LIGHT_STEP_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_light_step");
  private static final ResourceLocation CLIMBER_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_climber");
  private static final String JUMP_MIGRATED = "aeroscapes_reimagine:endurance_jump_050";
  private static final ResourceLocation STAMINA_EFFICIENCY_MODIFIER =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "survival_stamina_efficiency");

  private record CapacityRanks(int first, int second, int third) {}

  private static final Map<Race, CapacityRanks> CAPACITY_RANKS =
      Map.of(
          Race.HUMAN, new CapacityRanks(150, 250, 350),
          Race.DWARF, new CapacityRanks(175, 275, 400),
          Race.ELF, new CapacityRanks(125, 175, 250),
          Race.GOBLIN, new CapacityRanks(100, 125, 175));

  private SurvivalTalents() {}

  private static int staminaCapacityBonus(Player player) {
    var ranks = CAPACITY_RANKS.get(race(player));
    return (hasTrailwise(player) ? 50 : 0)
        + (learned(player, "capacity_1") ? ranks.first() : 0)
        + (learned(player, "capacity_2") ? ranks.second() : 0)
        + (learned(player, "capacity_3") ? ranks.third() : 0);
  }

  public static double staminaCost(Player player) {
    return learned(player, "stamina_efficiency") ? 0.85 : 1;
  }

  public static int strength(Player player) {
    return ranks(player, "strength_1", "strength_2");
  }

  public static int poisonDuration(Player player, int duration) {
    if (duration <= 0) return duration;
    int percentage = 100 - 20 * ranks(player, "poison_1", "poison_2");
    return (int) Math.max(1L, ((long) duration * percentage + 99) / 100);
  }

  public static void refreshHealth(ServerPlayer player) {
    var health = player.getAttribute(Attributes.MAX_HEALTH);
    if (health == null) return;
    int bonus =
        Math.min(2 * ranks(player, "health_1", "health_2", "health_3"), healthLimit(race(player)));
    var existing = health.getModifier(HEALTH_MODIFIER);
    if (existing != null && existing.amount() == bonus) return;
    if (bonus > 0) {
      // The saved health is clamped on load before the first talent update.
      health.addOrReplacePermanentModifier(
          new AttributeModifier(HEALTH_MODIFIER, bonus, AttributeModifier.Operation.ADD_VALUE));
    } else if (existing != null) {
      health.removeModifier(HEALTH_MODIFIER);
    }
    if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
  }

  public static void refreshStamina(ServerPlayer player) {
    var capacity = player.getAttribute(StaminaReserve.MAX_STAMINA);
    boolean capacityChanged =
        updateStaminaModifier(
            capacity,
            STAMINA_CAPACITY_MODIFIER,
            staminaCapacityBonus(player),
            AttributeModifier.Operation.ADD_VALUE);
    updateStaminaModifier(
        player.getAttribute(StaminaReserve.RECOVERY),
        STAMINA_RECOVERY_MODIFIER,
        0.1 * ranks(player, "recovery_1", "recovery_2", "recovery_3"),
        AttributeModifier.Operation.ADD_VALUE);
    updateStaminaModifier(
        player.getAttribute(StaminaReserve.EXERTION_COST),
        STAMINA_EFFICIENCY_MODIFIER,
        staminaCost(player) - 1,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    updateStaminaModifier(
        player.getAttribute(StaminaReserve.HOOK_COST),
        FIRM_GRIP_MODIFIER,
        learned(player, "firm_grip") ? -0.1 : 0,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    updateStaminaModifier(
        player.getAttribute(StaminaReserve.MOVEMENT_COST),
        LIGHT_STEP_MODIFIER,
        learned(player, "light_step") ? -0.1 : 0,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    updateStaminaModifier(
        player.getAttribute(StaminaReserve.CLIMB_COST),
        CLIMBER_MODIFIER,
        learned(player, "climber") ? -0.1 : 0,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    migrateJumpCost(player);
    if (capacityChanged) {
      StaminaReserve stamina = StaminaReserve.get(player);
      double maximum = stamina.maxStamina();
      if (stamina.stamina() > maximum) stamina.setStamina(maximum);
    }
  }

  private static void migrateJumpCost(ServerPlayer player) {
    var data = player.getPersistentData();
    var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
    if (persisted.getBoolean(JUMP_MIGRATED)) return;
    // Earlier pack characters saved a zero base beneath a transient +5 modifier.
    var cost = player.getAttribute(StaminaReserve.JUMP_COST);
    if (cost == null) return;
    if (cost.getBaseValue() == 0 && RaceIdentity.race(player) != null) {
      cost.setBaseValue(StaminaReserve.JUMP_COST.value().getDefaultValue());
    }
    persisted.putBoolean(JUMP_MIGRATED, true);
    data.put(Player.PERSISTED_NBT_TAG, persisted);
  }

  private static boolean updateStaminaModifier(
      AttributeInstance attribute,
      ResourceLocation id,
      double amount,
      AttributeModifier.Operation operation) {
    if (attribute == null) return false;
    var current = attribute.getModifier(id);
    if (current == null
        ? amount == 0
        : current.amount() == amount && current.operation() == operation) return false;
    if (current != null) attribute.removeModifier(id);
    if (amount != 0) {
      attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
    }
    return true;
  }

  private static Race race(Player player) {
    Race race = RaceIdentity.race(player);
    return race == null ? Race.HUMAN : race;
  }

  private static int healthLimit(Race race) {
    return switch (race) {
      case HUMAN, DWARF -> 6;
      case ELF -> 4;
      case GOBLIN -> 2;
    };
  }

  public static boolean hasTrailwise(Player player) {
    return learned(player, "trailwise");
  }

  private static int ranks(Player player, String... nodes) {
    int rank = 0;
    for (String node : nodes) {
      if (learned(player, node)) rank++;
    }
    return rank;
  }

  private static boolean learned(Player player, String node) {
    if (!ModList.get().isLoaded("puffish_skills")) return false;
    if (player instanceof ServerPlayer server) {
      return SkillsMod.getInstance()
              .getSkillState(server, SurvivalProgression.CATEGORY, node)
              .orElse(Skill.State.LOCKED)
          == Skill.State.UNLOCKED;
    }
    return player.level().isClientSide()
        && player.isLocalPlayer()
        && TalentClient.learned(SurvivalProgression.CATEGORY, node);
  }
}
