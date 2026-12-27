package dev.aeroscapes.sky;

import dev.ryanhcode.sable.Sable;
import io.github.alittlemorecraft.sky_fauna.FaunaEncounters;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.Whales;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/** Bounded placements in the player's forward view, within existing loaded sky. */
public final class WhaleEncounters {
  private static final int NETHER_ATTEMPTS = 12;
  private static final int NETHER_DISTANCE = 32;
  private static final int END_ATTEMPTS = 8;

  /**
   * Whale voice volume. Entity sounds reach 16 blocks times a volume of at least one, so natural
   * whales met 56-72 blocks away (and up to 24 blocks higher) stay audible; gain stays capped.
   */
  public static final float VOICE_VOLUME = 6.0F;

  private WhaleEncounters() {}

  public static void onLevelTick(LevelTickEvent.Post event) {
    if (!(event.getLevel() instanceof ServerLevel level)
        || !WhaleEncounterConfig.SPAWN_ENABLED.get()
        || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
        || !level.getServer().isSpawningAnimals()
        || level.getGameTime() % WhaleEncounterConfig.SPAWN_INTERVAL_TICKS.get() != 0
        || !supported(level)) return;
    var random = level.getRandom();
    for (ServerPlayer player : level.players()) {
      if (!player.isAlive() || player.isSpectator() || !eligible(level, player)) continue;
      var observer = Sable.HELPER.projectOutOfSubLevel(level, player.position());
      var vicinity =
          new net.minecraft.world.phys.AABB(observer, observer)
              .inflate(WhaleEncounterConfig.nearbyWhaleRadius());
      int cap = WhaleEncounterConfig.maxNearbyWhales();
      if (cap >= 0
          && level.getEntitiesOfClass(SkyWhale.class, vicinity, SkyWhale::countsAsEncounter).size()
              >= cap) continue;
      boolean overworld = level.dimension() == Level.OVERWORLD;
      boolean allowed =
          overworld
              ? WhaleWaters.allows(level.getSeed(), observer.x, observer.z, random)
              : WhaleEncounterConfig.spawnChance() >= 1.0
                  || random.nextDouble() < WhaleEncounterConfig.spawnChance();
      if (!allowed) continue;
      var whale = spawnNear(level, player, random);
      if (overworld && whale != null) WhalePods.afterNaturalEncounter(level, whale, random);
    }
  }

  private static boolean supported(ServerLevel level) {
    var dimension = level.dimension();
    return dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END;
  }

  private static boolean eligible(ServerLevel level, ServerPlayer player) {
    if (level.dimension() != Level.OVERWORLD || !WhaleEncounterConfig.restrictToOcean())
      return true;
    var at = BlockPos.containing(Sable.HELPER.projectOutOfSubLevel(level, player.position()));
    return level.isLoaded(at)
        && (level.getBiome(at).is(BiomeTags.IS_OCEAN)
            || WhaleEncounterConfig.spawnOverVoid()
                && level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ())
                    <= level.getMinBuildHeight());
  }

  public static double angle(double randomAngle, float playerYaw) {
    return FaunaEncounters.forwardAngle(randomAngle, playerYaw);
  }

  public static boolean trySpawnNear(ServerLevel level, ServerPlayer player, RandomSource random) {
    return spawnNear(level, player, random) != null;
  }

  public static @Nullable SkyWhale spawnNear(
      ServerLevel level, ServerPlayer player, RandomSource random) {
    boolean nether = level.dimension() == Level.NETHER;
    boolean end = level.dimension() == Level.END;
    if (player.isSpectator() || (!end && !nether && level.dimension() != Level.OVERWORLD))
      return null;
    var observer = Sable.HELPER.projectOutOfSubLevel(level, player.position());
    var aim =
        Sable.HELPER
            .projectOutOfSubLevel(
                level,
                player
                    .position()
                    .add(net.minecraft.world.phys.Vec3.directionFromRotation(0, player.getYRot())))
            .subtract(observer);
    float observerYaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
    int attempts = nether ? NETHER_ATTEMPTS : end ? END_ATTEMPTS : 4;
    var size = Whales.encounterSize(random);
    for (int attempt = 0; attempt < attempts; attempt++) {
      double angle = angle(random.nextDouble() * Math.TAU, observerYaw);
      int minimumDistance = WhaleEncounterConfig.spawnDistanceMin();
      // Shorter sight lines are common in caverns. The full body still has to clear the terrain.
      int distance =
          sample(
              random,
              nether ? Math.min(minimumDistance, NETHER_DISTANCE) : minimumDistance,
              WhaleEncounterConfig.spawnDistanceMax());
      int minimumHeight = WhaleEncounterConfig.spawnHeightMin();
      // A cavern may open down from the player's ledge as well as above it.
      int height =
          sample(
              random,
              nether ? -minimumHeight : minimumHeight,
              WhaleEncounterConfig.spawnHeightMax());
      double x = observer.x + Math.cos(angle) * distance;
      double y = observer.y + height;
      double z = observer.z + Math.sin(angle) * distance;
      var position = BlockPos.containing(x, y, z);
      if (!level.isLoaded(position)) continue;
      WhaleVariant variety;
      if (end) variety = WhaleHabitats.endAt(level, position, BlockPos.containing(observer));
      else if (nether) variety = WhaleHabitats.netherAt(level, position);
      else variety = WhaleHabitats.at(level, position, BlockPos.containing(observer).below());
      if (variety == null) continue;
      var whale = Whales.SKY_WHALE.get().create(level);
      if (whale == null) return null;
      float yaw = (float) Math.toDegrees(angle) - 90.0F;
      whale.setSizeClass(size);
      whale.moveTo(x, y, z, yaw, 0.0F);
      whale.yBodyRot = yaw;
      whale.yBodyRotO = yaw;
      if (!WhaleSpawnClearance.clear(level, whale, variety)) continue;
      if ((nether || end) && !visible(level, player, whale)) continue;
      if (!EventHooks.checkSpawnPosition(whale, level, MobSpawnType.NATURAL)) continue;
      EventHooks.finalizeMobSpawn(
          whale, level, level.getCurrentDifficultyAt(position), MobSpawnType.NATURAL, null);
      whale.setVariant(variety);
      if (WhaleEncounterConfig.forcePersistent()) whale.setPersistenceRequired();
      if (!level.addFreshEntity(whale)) return null;
      Whales.tryAddCalf(level, whale, random);
      return whale;
    }
    return null;
  }

  private static boolean visible(ServerLevel level, ServerPlayer player, SkyWhale whale) {
    var start = Sable.HELPER.projectOutOfSubLevel(level, player.getEyePosition());
    var end = whale.getBoundingBox().getCenter();
    // BlockGetter stops at the first non-null result, including an unloaded part of the view.
    return BlockGetter.traverseBlocks(
        start,
        end,
        level,
        (world, position) -> {
          if (!world.isLoaded(position)) return Boolean.FALSE;
          var shape = world.getBlockState(position).getCollisionShape(world, position);
          return shape.clip(start, end, position) == null ? null : Boolean.FALSE;
        },
        world -> Boolean.TRUE);
  }

  private static int sample(RandomSource random, int minimum, int maximum) {
    return minimum + (maximum > minimum ? random.nextInt(maximum - minimum + 1) : 0);
  }
}
