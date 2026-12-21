package dev.aeroscapes.progression;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.aeroscapes.magic.MagicPractice;
import dev.aeroscapes.magic.MagicPracticeProgress;
import dev.aeroscapes.magic.MagicTalents;
import dev.aeroscapes.races.ClassProgression;
import dev.aeroscapes.races.RaceIdentity;
import dev.aeroscapes.survival.SurvivalPractice;
import harmonised.pmmo.api.APIUtils;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.puffish.skillsmod.SkillsMod;

/**
 * Turns Project MMO practice levels into Pufferfish's Skills talent points.
 *
 * <p>Points are recomputed from the current levels and written as one named point source, so a
 * repeated or missed change can neither duplicate nor lose points. Respec penalties use a separate
 * source. Project MMO's admin commands change levels without its level-up event, so a
 * once-per-second comparison catches every route instead of a perk.
 */
public final class ProgressionBridge {
  public static final String WARRIOR_PRACTICE = "combat";
  public static final String RANGER_PRACTICE = "ranger";
  public static final List<String> COMBAT_SKILLS = List.of(WARRIOR_PRACTICE);
  public static final int LEVELS_PER_POINT = 5;
  public static final int CLASS_PRACTICE_MAX_LEVEL = 50;
  public static final int COMBAT_POINT_CAP = 21;
  public static final int RANGER_POINT_CAP = 59;
  public static final String COMBAT_CATEGORY = "aeroscapes_reimagine:combat";
  public static final String RANGER_CATEGORY = "aeroscapes_reimagine:ranger";
  public static final String MAGIC_CATEGORY = "aeroscapes_reimagine:magic";
  private static final ResourceLocation COMBAT = ResourceLocation.parse(COMBAT_CATEGORY);
  private static final ResourceLocation RANGER = ResourceLocation.parse(RANGER_CATEGORY);
  private static final ResourceLocation MAGIC = ResourceLocation.parse(MAGIC_CATEGORY);
  private static final ResourceLocation SUBCLASS_CREDIT =
      ResourceLocation.parse("aeroscapes_reimagine:subclass_starter");
  static final String POINT_SOURCE = "aeroscapes_reimagine:skill_levels";
  public static final ResourceLocation PRACTICE_POINTS = ResourceLocation.parse(POINT_SOURCE);
  private static final int CHECK_INTERVAL_TICKS = 20;

  private ProgressionBridge() {}

  public static void register() {
    MagicPractice.register();
    NeoForge.EVENT_BUS.addListener(RefundPenalty::clonePlayer);
    NeoForge.EVENT_BUS.addListener(ProgressionBridge::syncOnLogin);
    NeoForge.EVENT_BUS.addListener(ProgressionBridge::refreshAfterPractice);
    PracticeActions.register();
    SurvivalPractice.register();
    NeoForge.EVENT_BUS.addListener(SurvivalProgression::clonePlayer);
  }

  public static int classPracticePoints(long practiceLevel, int cap) {
    int level = Math.clamp(practiceLevel, 0, CLASS_PRACTICE_MAX_LEVEL);
    if (level < 13) return (level + 2) / LEVELS_PER_POINT;
    return 3 + (level - 13) * (cap - 3) / (CLASS_PRACTICE_MAX_LEVEL - 13);
  }

  /** Reconciles each category with the practice that funds it. */
  public static void sync(ServerPlayer player) {
    if (!categoriesAvailable()) return;
    Map<String, Long> levels = APIUtils.getAllLevels(player);
    TalentPoolMigration.splitProfessions(player, levels);
    var counts = new HashMap<String, Integer>();
    var paid = RaceIdentity.identityGrantOverlaps(player);
    for (var grant : RaceIdentity.identityGrants(player)) {
      if (!paid.contains(grant)) counts.merge(grant.pool(), 1, Integer::sum);
    }
    syncClass(player, COMBAT, levels, COMBAT_POINT_CAP, counts.getOrDefault(WARRIOR_PRACTICE, 0));
    syncClass(player, RANGER, levels, RANGER_POINT_CAP, counts.getOrDefault(RANGER_PRACTICE, 0));
    int magicGrants = counts.getOrDefault("magic", 0);
    setIdentityPoints(player, MAGIC, magicGrants);
    int studied =
        SkillsMod.getInstance().getPoints(player, MAGIC, TalentRefunds.STUDY_SOURCE).orElse(0);
    setPoints(player, MAGIC, practicePoints(player, "magic", magicGrants + studied));
    RefundPenalty.sync(player, WARRIOR_PRACTICE);
    RefundPenalty.sync(player, RANGER_PRACTICE);
    RefundPenalty.sync(player, "magic");
    setPoints(
        player,
        SurvivalProgression.CATEGORY,
        SurvivalProgression.pointsAtLevel(
            levels.getOrDefault(SurvivalProgression.SKILL, 0L),
            SurvivalProgression.legacyCredit(player)));
    RefundPenalty.sync(player, SurvivalProgression.SKILL);
    for (var tree : ProfessionDiscipline.values()) {
      String skill = tree.skill();
      int grants = counts.getOrDefault(skill, 0);
      setIdentityPoints(player, tree.category(), grants);
      setPoints(
          player,
          tree.category(),
          Math.min(tree.cap() - grants, tree.earned(levels.getOrDefault(skill, 0L), false)));
      RefundPenalty.sync(player, skill);
    }
  }

  private static void syncClass(
      ServerPlayer player,
      ResourceLocation category,
      Map<String, Long> levels,
      int cap,
      int grants) {
    var skills = SkillsMod.getInstance();
    if (skills.getPoints(player, category, SUBCLASS_CREDIT).orElse(0) != 0)
      skills.setPoints(player, category, SUBCLASS_CREDIT, 0, true);
    setIdentityPoints(player, category, grants);
    setPoints(
        player, category, classPoints(levels.getOrDefault(category.getPath(), 0L), cap, grants));
  }

  private static void setIdentityPoints(ServerPlayer player, ResourceLocation category, int count) {
    var skills = SkillsMod.getInstance();
    if (skills.getPoints(player, category, TalentRefunds.IDENTITY_SOURCE).orElse(0) != count)
      skills.setPoints(player, category, TalentRefunds.IDENTITY_SOURCE, count, true);
  }

  public static boolean categoriesAvailable() {
    if (!ModList.get().isLoaded("pmmo") || !ModList.get().isLoaded("puffish_skills")) return false;
    var skills = SkillsMod.getInstance();
    return skills.hasCategory(COMBAT)
        && skills.hasCategory(RANGER)
        && skills.hasCategory(MAGIC)
        && skills.hasCategory(SurvivalProgression.CATEGORY)
        && Arrays.stream(ProfessionDiscipline.values())
            .allMatch(tree -> skills.hasCategory(tree.category()));
  }

  /** Reconciles persisted points even after a reload or another writer replaced the source. */
  public static void refresh(ServerPlayer player) {
    sync(player);
  }

  public static int practicePoints(ServerPlayer player, String pool, int freeGrantCost) {
    if (pool.equals("magic")) {
      return MagicPracticeProgress.points(
          MagicPractice.credit(player), MagicTalents.pointCap() - freeGrantCost);
    }
    long level = APIUtils.getAllLevels(player).getOrDefault(pool, 0L);
    return levelPoints(player, pool, level, freeGrantCost);
  }

  private static int classPoints(long practiceLevel, int cap, int freeGrantCost) {
    return Math.min(cap - freeGrantCost, classPracticePoints(practiceLevel, cap));
  }

  public static boolean hasPracticeNotice(String skill) {
    return WARRIOR_PRACTICE.equals(skill)
        || RANGER_PRACTICE.equals(skill)
        || "magic".equals(skill)
        || SurvivalProgression.SKILL.equals(skill)
        || ProfessionDiscipline.bySkill(skill).isPresent();
  }

  public static void practiceLevelEarned(
      ServerPlayer player, String skill, long previousLevel, long level) {
    if (level <= previousLevel
        || "magic".equals(skill)
        || !hasPracticeNotice(skill)
        || !categoriesAvailable()) return;
    var category = ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", skill);
    int grants =
        SkillsMod.getInstance()
            .getPoints(player, category, TalentRefunds.IDENTITY_SOURCE)
            .orElse(0);
    int earned =
        levelPoints(player, skill, level, grants)
            - levelPoints(player, skill, previousLevel, grants);
    sendPracticeNotice(player, skill, level, earned);
  }

  public static void magicPracticeEarned(ServerPlayer player, long previous, long credit) {
    if (!categoriesAvailable()) return;
    var skills = SkillsMod.getInstance();
    int cap =
        MagicTalents.pointCap()
            - skills.getPoints(player, MAGIC, TalentRefunds.IDENTITY_SOURCE).orElse(0)
            - skills.getPoints(player, MAGIC, TalentRefunds.STUDY_SOURCE).orElse(0);
    int earned =
        MagicPracticeProgress.points(credit, cap) - MagicPracticeProgress.points(previous, cap);
    sendPracticeNotice(player, "magic", MagicPracticeProgress.level(credit), earned);
  }

  private static int levelPoints(ServerPlayer player, String skill, long level, int grants) {
    if (WARRIOR_PRACTICE.equals(skill)) return classPoints(level, COMBAT_POINT_CAP, grants);
    if (RANGER_PRACTICE.equals(skill)) return classPoints(level, RANGER_POINT_CAP, grants);
    if (SurvivalProgression.SKILL.equals(skill))
      return SurvivalProgression.pointsAtLevel(level, SurvivalProgression.legacyCredit(player));
    var tree = ProfessionDiscipline.bySkill(skill).orElseThrow();
    return Math.min(tree.cap() - grants, tree.earned(level, false));
  }

  private static void sendPracticeNotice(
      ServerPlayer player, String skill, long level, int earned) {
    if (earned > 0 && player.connection != null)
      PacketDistributor.sendToPlayer(player, new SkillPointNoticePayload(skill, level, earned));
  }

  public static long nextMagicPointXp(ServerPlayer player, long magicCredit) {
    var skills = SkillsMod.getInstance();
    int free =
        skills.getPoints(player, MAGIC, TalentRefunds.IDENTITY_SOURCE).orElse(0)
            + skills.getPoints(player, MAGIC, TalentRefunds.STUDY_SOURCE).orElse(0);
    long next = MagicPracticeProgress.nextPointXp(magicCredit, MagicTalents.pointCap() - free);
    int recovery = RefundPenalty.untilNext(player, "magic");
    return recovery > 0 && (next == 0 || magicCredit + recovery < next)
        ? magicCredit + recovery
        : next;
  }

  public static int storedPoints(ServerPlayer player, String category)
      throws CommandSyntaxException {
    return run(player, "puffish_skills points get @s " + category + " " + POINT_SOURCE);
  }

  private static void setPoints(ServerPlayer player, ResourceLocation category, int count) {
    var skills = SkillsMod.getInstance();
    int stored =
        skills
            .getPoints(player, category, PRACTICE_POINTS)
            .orElseThrow(
                () -> new IllegalStateException("Talent category " + category + " is unavailable"));
    // The practice HUD owns award feedback. Silent writes still synchronize the native tree.
    if (stored != count) skills.setPoints(player, category, PRACTICE_POINTS, count, true);
  }

  private static int run(ServerPlayer player, String command) throws CommandSyntaxException {
    CommandSourceStack source =
        player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
    return player.server.getCommands().getDispatcher().execute(command, source);
  }

  private static void syncOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      sync(player);
      if (!RaceIdentity.grantPending(player)) ClassProgression.restore(player);
    }
  }

  private static void refreshAfterPractice(PlayerTickEvent.Post event) {
    if (event.getEntity() instanceof ServerPlayer player
        && player.tickCount % CHECK_INTERVAL_TICKS == 0) {
      refresh(player);
    }
  }
}
