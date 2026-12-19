package dev.aeroscapes.progression;

import harmonised.pmmo.api.APIUtils;
import harmonised.pmmo.storage.Experience;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.puffish.skillsmod.SkillsMod;

public final class SurvivalProgression {
  public static final String SKILL = "survival";
  public static final ResourceLocation CATEGORY =
      ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", SKILL);
  public static final int POINT_CAP = 64;
  private static final int CORE_POINT_CAP = 51;
  private static final int SPECIALIZATION_POINTS = 9;
  private static final int SPECIALIZATION_START = 26;
  private static final int FIRST_MASTERY_LEVEL = 47;
  public static final int MAX_LEVEL = 50;
  private static final String LEGACY_CREDIT = "aeroscapes_reimagine_survival_legacy_credit";

  private SurvivalProgression() {}

  public static int pointsAtLevel(long level, int credit) {
    int core = ProgressionBridge.classPracticePoints(level, CORE_POINT_CAP);
    int boundedLevel = Math.clamp(level, 0, MAX_LEVEL);
    int mastery = Math.max(0, boundedLevel - FIRST_MASTERY_LEVEL + 1);
    int specialization =
        SPECIALIZATION_POINTS
            * Math.max(0, boundedLevel - SPECIALIZATION_START)
            / (MAX_LEVEL - SPECIALIZATION_START);
    return Math.min(POINT_CAP, core + mastery + specialization + credit);
  }

  public static int legacyCredit(ServerPlayer player) {
    return Math.clamp(player.getPersistentData().getInt(LEGACY_CREDIT), 0, POINT_CAP);
  }

  public static void setLegacyCredit(ServerPlayer player, int points) {
    player.getPersistentData().putInt(LEGACY_CREDIT, Math.clamp(points, 0, POINT_CAP));
  }

  static void clonePlayer(PlayerEvent.Clone event) {
    if (event.getOriginal() instanceof ServerPlayer original
        && event.getEntity() instanceof ServerPlayer player
        && original.getPersistentData().contains(LEGACY_CREDIT, Tag.TAG_INT)) {
      setLegacyCredit(player, legacyCredit(original));
    }
  }

  public static void awardPractice(ServerPlayer player, long amount) {
    if (amount <= 0 || !available(player)) return;
    long remaining = xpToCap(player);
    if (remaining == 0) {
      RefundPenalty.practice(player, SKILL, amount);
      return;
    }
    APIUtils.addXp(SKILL, player, Math.min(amount, remaining));
    if (amount > remaining && xpToCap(player) == 0) {
      RefundPenalty.practice(player, SKILL, amount - remaining);
    }
  }

  private static boolean available(ServerPlayer player) {
    return PracticeActions.personal(player)
        && ModList.get().isLoaded("pmmo")
        && ModList.get().isLoaded("puffish_skills")
        && SkillsMod.getInstance() != null
        && SkillsMod.getInstance().hasCategory(CATEGORY);
  }

  private static long xpToCap(ServerPlayer player) {
    long level = Math.clamp(APIUtils.getLevel(SKILL, player), 0, MAX_LEVEL);
    int credit = legacyCredit(player);
    long remaining = -APIUtils.getXp(SKILL, player) + 1;
    for (long current = level; current < MAX_LEVEL; current++) {
      if (pointsAtLevel(current, credit) == POINT_CAP) break;
      remaining += Experience.XpLevel.getXpForNextLevel(current);
      if (pointsAtLevel(current + 1, credit) == POINT_CAP) return Math.max(1, remaining);
    }
    return 0;
  }
}
