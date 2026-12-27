package dev.aeroscapes.regression;

import com.mojang.logging.LogUtils;
import dev.aeroscapes.sky.WhaleCompanionGoal;
import dev.aeroscapes.sky.WhaleEncounterConfig;
import dev.aeroscapes.sky.WhaleEncounters;
import dev.aeroscapes.sky.WhaleHabitats;
import dev.aeroscapes.sky.WhalePods;
import dev.aeroscapes.sky.WhaleSpawnClearance;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleAnatomy;
import io.github.alittlemorecraft.sky_fauna.WhaleSize;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.Whales;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.Logger;

/**
 * Separates placement correctness from the native probabilistic opportunity and population gate.
 */
public final class WhaleEncounterRegression {
  private static final Logger LOGGER = LogUtils.getLogger();

  private WhaleEncounterRegression() {}

  public static void verify(ServerLevel level) {
    var center = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 80);
    for (int x = -6; x <= 6; x++) {
      for (int z = -6; z <= 6; z++) {
        level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z);
      }
    }
    var floor = center.below(4);
    var previous = level.getBlockState(floor);
    long originalTime = level.getGameTime();
    try (var session =
        TestShipPlayerSession.create(
            level,
            UUID.fromString("a7960ec7-d5e3-4224-aab2-902fc67240e7"),
            "WhaleEncounter",
            Vec3.atCenterOf(center),
            null)) {
      session.player.setGameMode(GameType.SURVIVAL);
      WhalePhotographyRegression.forms(session.player);
      level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
      session.player.setYRot(0);
      require(
          WhaleEncounters.trySpawnNear(level, session.player, RandomSource.create(42)),
          "A lower island no longer excludes otherwise clear loaded sky");
      var whale = adults(level, center).getFirst();
      require(whale.getZ() > session.player.getZ(), "Whale appears in the forward view");
      require(WhaleSpawnClearance.clear(level, whale), "Placement clears the complete body");
      require(
          whale.distanceTo(session.player) >= 56,
          "Large whales no longer materialize within the former close ring");
      verifyLifecycle(level, session.player, whale);
      verifyRetreat(level, session.player, whale);
      for (var entity : whales(level, center)) entity.discard();

      level.getServer().getWorldData().overworldData().setGameTime(1);
      WhaleEncounters.onLevelTick(new LevelTickEvent.Post(() -> true, level));
      require(whales(level, center).isEmpty(), "Native interval gate remains active");
      level.getServer().getWorldData().overworldData().setGameTime(0);
      level.getRandom().setSeed(917);
      for (int opportunity = 0; opportunity < 40; opportunity++) {
        WhaleEncounters.onLevelTick(new LevelTickEvent.Post(() -> true, level));
      }
      var natural = adults(level, center);
      require(
          natural.stream()
                  .filter(entity -> !entity.getPersistentData().hasUUID(WhalePods.LEADER))
                  .count()
              == WhaleEncounterConfig.maxNearbyWhales(),
          "Regional chance produces an encounter while the nearby cap stays bounded");
      require(natural.size() <= 3, "A pod adds at most two adult companions");
      verifyCalves(level, center);
      for (var entity : whales(level, center)) entity.discard();
      verifyPods(level, session.player);
      verifyHabitats(level, center);
      session.player.setGameMode(GameType.SPECTATOR);
      for (int opportunity = 0; opportunity < 40; opportunity++) {
        WhaleEncounters.onLevelTick(new LevelTickEvent.Post(() -> true, level));
      }
      require(whales(level, center).isEmpty(), "Spectators do not receive natural whale spawns");
      session.player.setGameMode(GameType.SURVIVAL);
      var unloaded = new BlockPos(1_000_000, center.getY(), 1_000_000);
      require(!level.isLoaded(unloaded), "Far placement fixture starts unloaded");
      var untracked =
          new net.neoforged.neoforge.common.util.FakePlayer(
              level,
              new com.mojang.authlib.GameProfile(
                  UUID.fromString("51b06a8b-40ca-4afd-94ea-73344128b269"), "WhaleUnloaded"));
      untracked.absMoveTo(unloaded.getX(), unloaded.getY(), unloaded.getZ());
      require(
          !WhaleEncounters.trySpawnNear(level, untracked, RandomSource.create(42))
              && !level.isLoaded(unloaded),
          "Failed placements do not request chunks");
      for (int x = -4; x <= 4; x++) {
        for (int z = -4; z <= 4; z++) {
          require(
              !level.isLoaded(unloaded.offset(x * 16, 0, z * 16)),
              "The entire rejected placement area remains unloaded");
        }
      }
    } finally {
      for (var entity : whales(level, center)) entity.discard();
      level.setBlockAndUpdate(floor, previous);
      level.getServer().getWorldData().overworldData().setGameTime(originalTime);
    }
  }

  public static void verifyEnd(ServerLevel level) {
    require(level != null && level.dimension() == Level.END, "Expected the native End");
    verifyEndHabitat(level, "betterend:crystal_mountains", WhaleVariant.END_CRYSTAL);
    verifyEndHabitat(level, "betterend:foggy_mushroomland", WhaleVariant.END_FUNGAL);
    verifyEndHabitat(level, "betterend:ice_starfield", WhaleVariant.ICE_STARFIELD);
    verifyEndHabitat(level, "betterend:umbrella_jungle", WhaleVariant.UMBRELLA);
    verifyEndHabitat(level, "betterend:amber_land", WhaleVariant.AMBER);
    LOGGER.info("End whale regression passed: seed={}", level.getSeed());
  }

  private static void verifyEndHabitat(ServerLevel level, String id, WhaleVariant expected) {
    if (!expected.available(level)) return;
    var habitat = ResourceKey.create(Registries.BIOME, ResourceLocation.parse(id));
    var origin = findEndObserver(level, habitat, expected);
    loadAround(level, origin, 6);
    var data = level.getServer().getWorldData().overworldData();
    long originalTime = data.getGameTime();
    try (var session =
        TestShipPlayerSession.create(
            level,
            UUID.fromString("cf9b8dd1-19e8-4d99-99bd-574b171c24d1"),
            "EndWhales",
            Vec3.atBottomCenterOf(origin),
            null)) {
      var player = session.player;
      player.setGameMode(GameType.SURVIVAL);
      if (expected == WhaleVariant.END_CRYSTAL) WhalePhotographyRegression.forms(player);
      var event = new LevelTickEvent.Post(() -> true, level);
      data.setGameTime(1);
      WhaleEncounters.onLevelTick(event);
      require(whales(level, origin).isEmpty(), "End uses the native spawn interval");

      data.setGameTime(0);
      level.getRandom().setSeed(917);
      SkyWhale target = null;
      for (int opportunity = 0; opportunity < 180 && target == null; opportunity++) {
        player.setYRot(opportunity * 137 % 360);
        WhaleEncounters.onLevelTick(event);
        verifyCalves(level, origin);
        for (var whale : adults(level, origin)) {
          var form = whale.getVariant();
          require(
              form == WhaleHabitats.endAt(level, whale.blockPosition(), player.blockPosition()),
              "A natural End whale matches the loaded island habitat");
          require(WhaleSpawnClearance.clear(level, whale), "End whale clears its whole body");
          require(
              !whale.getPersistentData().hasUUID(WhalePods.LEADER),
              "An End encounter does not add pod companions");
          if (form == expected) target = whale;
          else discardFamily(level, whale);
        }
      }
      require(target != null, "Native scheduler did not place " + expected + " near " + origin);
      for (int opportunity = 0; opportunity < 40; opportunity++) WhaleEncounters.onLevelTick(event);
      require(
          adults(level, origin).size() == WhaleEncounterConfig.maxNearbyWhales(),
          "End encounters respect the native nearby population cap");

      var restored = Whales.SKY_WHALE.get().create(level);
      require(restored != null, "Native End whale can be restored");
      restored.load(target.saveWithoutId(new CompoundTag()));
      require(
          restored.getVariant() == expected
              && restored.getUUID().equals(target.getUUID())
              && restored.position().equals(target.position()),
          "End encounter keeps form, identity and position through native NBT");
      LOGGER.info(
          "End whale encounter: seed={} habitat={} observer={} whale={} form={}",
          level.getSeed(),
          id,
          origin,
          target.blockPosition(),
          expected.id());
    } finally {
      for (var whale : whales(level, origin)) whale.discard();
      data.setGameTime(originalTime);
    }
  }

  private static BlockPos findEndObserver(
      ServerLevel level, ResourceKey<Biome> habitat, WhaleVariant expected) {
    var chunks = level.getChunkSource();
    var source = chunks.getGenerator().getBiomeSource();
    var sampler = chunks.randomState().sampler();
    var random = RandomSource.create(79119L);
    int inspected = 0;
    // Probe one elevation at separated chunk centers, then inspect only matching terrain.
    for (int sample = 0; sample < 8192 && inspected < 12; sample++) {
      int cx = random.nextInt(1500) - 750;
      int cz = random.nextInt(1500) - 750;
      if (cx * cx + cz * cz < 82 * 82) continue;
      if (!source.getNoiseBiome(cx * 4 + 2, 16, cz * 4 + 2, sampler).is(habitat)) continue;
      inspected++;
      level.getChunk(cx, cz);
      // Ice stars can supply the only surface. A pre-decoration height would miss them.
      for (int dx = 0; dx < 16; dx += 2) {
        for (int dz = 0; dz < 16; dz += 2) {
          int x = cx * 16 + dx;
          int z = cz * 16 + dz;
          int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
          if (surface <= level.getMinBuildHeight() || surface + 70 >= level.getMaxBuildHeight())
            continue;
          var observer = new BlockPos(x, surface + 27, z);
          if (level.getBiome(observer.below(28)).is(habitat)
              && WhaleHabitats.endAt(level, observer, null) == expected) return observer;
        }
      }
    }
    throw new IllegalStateException(
        "No finished ground for "
            + habitat.location()
            + " in "
            + inspected
            + " matching chunks, seed="
            + level.getSeed());
  }

  public static void verifyNether(ServerLevel level) {
    require(level != null && level.dimension() == Level.NETHER, "Expected ordinary Nether level");
    Set<BlockPos> inspected = new HashSet<>();
    Set<BlockPos> lakes = new HashSet<>();
    for (int location = 0; location < 12; location++) {
      var site = findLavaSite(level, inspected, lakes);
      inspected.add(site.shore());
      if (verifyLavaSite(level, site)) return;
    }
    throw new IllegalStateException(
        "Native scheduler did not spawn a lava whale from any of " + inspected);
  }

  private static boolean verifyLavaSite(ServerLevel level, LavaSite site) {
    loadAround(level, site.shore(), 6);
    var data = level.getServer().getWorldData().overworldData();
    long originalTime = data.getGameTime();
    try (var session =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "NetherWhales", Vec3.atBottomCenterOf(site.shore()), null)) {
      var player = session.player;
      player.setGameMode(GameType.SURVIVAL);
      player.setYRot(site.yaw());
      data.setGameTime(1);
      var event = new LevelTickEvent.Post(() -> true, level);
      WhaleEncounters.onLevelTick(event);
      require(whales(level, site.shore()).isEmpty(), "Nether uses the native spawn interval");

      data.setGameTime(0);
      level.getRandom().setSeed(917);
      SkyWhale lava = null;
      for (int opportunity = 0; opportunity < 180 && lava == null; opportunity++) {
        WhaleEncounters.onLevelTick(event);
        verifyCalves(level, site.shore());
        for (var whale : adults(level, site.shore())) {
          var form = whale.getVariant();
          require(
              form == WhaleHabitats.netherAt(level, whale.blockPosition()),
              "A natural Nether whale matches its generated habitat");
          require(WhaleSpawnClearance.clear(level, whale), "Natural whale clears its full body");
          require(
              level
                      .clip(
                          new ClipContext(
                              player.getEyePosition(),
                              whale.getBoundingBox().getCenter(),
                              ClipContext.Block.COLLIDER,
                              ClipContext.Fluid.NONE,
                              player))
                      .getType()
                  == HitResult.Type.MISS,
              "A natural whale is visible from the shore");
          require(
              !whale.getPersistentData().hasUUID(WhalePods.LEADER),
              "A Nether encounter does not add pod companions");
          if (form == WhaleVariant.LAVA) lava = whale;
          else discardFamily(level, whale);
        }
      }
      if (lava == null) {
        LOGGER.info("No scheduled lava whale from shore {}", site.shore());
        return false;
      }
      for (int opportunity = 0; opportunity < 40; opportunity++) WhaleEncounters.onLevelTick(event);
      require(
          adults(level, site.shore()).size() == WhaleEncounterConfig.maxNearbyWhales(),
          "Nether encounters respect the nearby population cap");

      var restored = Whales.SKY_WHALE.get().create(level);
      require(restored != null, "Native Nether whale can be restored");
      restored.load(lava.saveWithoutId(new CompoundTag()));
      require(
          restored.getVariant() == WhaleVariant.LAVA
              && restored.getUUID().equals(lava.getUUID())
              && restored.position().equals(lava.position()),
          "The scheduled encounter keeps its identity, position and form through native NBT");
      LOGGER.info(
          "Nether whale regression passed: seed={} shore={} heading={} whale={} form=lava",
          level.getSeed(),
          site.shore(),
          site.yaw(),
          lava.blockPosition());
      WhalePhotographyRegression.forms(player);
      return true;
    } finally {
      for (var whale : whales(level, site.shore())) whale.discard();
      data.setGameTime(originalTime);
    }
  }

  private static LavaSite findLavaSite(
      ServerLevel level, Set<BlockPos> inspected, Set<BlockPos> lakes) {
    int surface = level.getChunkSource().getGenerator().getSeaLevel() - 1;
    var probe = Whales.SKY_WHALE.get().create(level);
    require(probe != null, "Native whale geometry is available");
    int fullLakes = 0;
    // Read the actual finished lava surface, including provider changes.
    for (int radius = 0; radius <= 14; radius++) {
      for (int x = -radius; x <= radius; x++) {
        for (int z = -radius; z <= radius; z++) {
          if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
          var chunk = level.getChunk(x, z);
          for (int dx = 2; dx < 16; dx += 4) {
            for (int dz = 2; dz < 16; dz += 4) {
              var lake = new BlockPos((x << 4) + dx, surface, (z << 4) + dz);
              if (!chunk.getBlockState(lake).is(Blocks.LAVA)
                  || !chunk.getBlockState(lake.above(12)).isAir()) continue;
              // A narrow opening can have many banks but only one viable approach.
              if (lakes.stream().anyMatch(previous -> previous.distSqr(lake) < 24 * 24)) continue;
              loadAround(level, lake, 2);
              if (!WhaleHabitats.lavaLake(level, lake)) continue;
              fullLakes++;
              var found = findLavaShore(level, lake, probe, inspected);
              if (found != null) {
                LOGGER.info(
                    "Nether natural lake {} after checking {} finished lakes", lake, fullLakes);
                lakes.add(lake);
                return found;
              }
            }
          }
        }
      }
    }
    throw new IllegalStateException(
        "No usable natural lava bank for seed "
            + level.getSeed()
            + " at sea floor "
            + surface
            + " after checking "
            + fullLakes
            + " finished lakes");
  }

  private static LavaSite findLavaShore(
      ServerLevel level, BlockPos lake, SkyWhale probe, Set<BlockPos> inspected) {
    for (Direction direction : Direction.Plane.HORIZONTAL) {
      float yaw = direction.getOpposite().toYRot();
      for (int height : new int[] {12, 16, 20, 24}) {
        var anchor = lake.above(height);
        if (WhaleHabitats.netherAt(level, anchor) != WhaleVariant.LAVA) continue;
        probe.moveTo(lake.getX() + 0.5, anchor.getY(), lake.getZ() + 0.5, yaw, 0);
        probe.yBodyRot = yaw;
        if (!WhaleSpawnClearance.clear(level, probe, WhaleVariant.LAVA)) continue;
        var found = findLavaBank(level, lake, direction, probe, inspected);
        if (found != null) return found;
      }
    }
    return null;
  }

  private static LavaSite findLavaBank(
      ServerLevel level,
      BlockPos lake,
      Direction direction,
      SkyWhale probe,
      Set<BlockPos> inspected) {
    var yMin = Math.max(lake.getY() + 1, probe.getBlockY() - WhaleEncounterConfig.spawnHeightMax());
    var yMax = probe.getBlockY() + WhaleEncounterConfig.spawnHeightMin();
    for (int distance : new int[] {36, 48, 60, 68}) {
      var bank = lake.relative(direction, distance);
      for (int offset : new int[] {0, -8, 8, -16, 16}) {
        var shore = bank.relative(direction.getClockWise(), offset);
        level.getChunk(shore.getX() >> 4, shore.getZ() >> 4);
        for (int y = yMin; y <= yMax; y++) {
          var feet = shore.atY(y);
          if (!inspected.contains(feet)
              && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
              && level.getBlockState(feet).isAir()
              && level.getBlockState(feet.above()).isAir()
              && level
                      .clip(
                          new ClipContext(
                              Vec3.atBottomCenterOf(feet).add(0, 1.62, 0),
                              probe.getBoundingBox().getCenter(),
                              ClipContext.Block.COLLIDER,
                              ClipContext.Fluid.NONE,
                              probe))
                      .getType()
                  == HitResult.Type.MISS) {
            LOGGER.info("Nether lava whale geometry witness at {}", probe.blockPosition());
            double dx = probe.getX() - feet.getX() - 0.5;
            double dz = probe.getZ() - feet.getZ() - 0.5;
            return new LavaSite(feet, (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f);
          }
        }
      }
    }
    return null;
  }

  private static void loadAround(ServerLevel level, BlockPos center, int radius) {
    for (int x = -radius; x <= radius; x++) {
      for (int z = -radius; z <= radius; z++) {
        level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z);
      }
    }
  }

  private record LavaSite(BlockPos shore, float yaw) {}

  private static void verifyLifecycle(
      ServerLevel level, net.minecraft.server.level.ServerPlayer player, SkyWhale whale) {
    var origin = whale.position();
    whale.moveTo(player.getX() + 100, player.getY(), player.getZ());
    whale.checkDespawn();
    require(!whale.isRemoved(), "Crossing the old 80-block boundary retains a whale");
    whale.moveTo(player.getX() + 160, player.getY(), player.getZ());
    for (int tick = 0; tick < 100; tick++) whale.checkDespawn();
    whale.setVariant(WhaleVariant.BASALT);
    var saved = whale.saveWithoutId(new net.minecraft.nbt.CompoundTag());
    var restored = Whales.SKY_WHALE.get().create(level);
    require(restored != null, "Native restored whale exists");
    for (var size : WhaleSize.values()) {
      var sample = Whales.SKY_WHALE.get().create(level);
      require(sample != null, "Missing sample whale");
      sample.setSizeClass(size);
      restored.load(sample.saveWithoutId(new CompoundTag()));
      require(
          restored.sizeClass() == size && Math.abs(restored.getScale() - size.factor()) < .0001,
          "Age class and physical scale survive reloading " + size);
    }
    var legacy = saved.copy();
    legacy.remove("WhaleSize");
    restored.load(legacy);
    require(
        restored.sizeClass() == WhaleSize.ADULT && restored.getScale() == 1F,
        "Older whales remain adults");
    restored.load(saved);
    require(
        restored.getVariant() == WhaleVariant.BASALT, "Ecological form survives native save/load");
    for (var form : WhaleVariant.values()) {
      whale.setVariant(form);
      restored.load(whale.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
      require(
          restored.getVariant() == (form.available(level) ? form : WhaleVariant.STONE)
              && restored
                  .saveWithoutId(new CompoundTag())
                  .getString(SkyWhale.VARIANT_TAG)
                  .equals(form.id()),
          "Saved identity survives even when the habitat is unavailable: " + form.id());
      require(
          !WhaleAnatomy.clearance(form, Vec3.ZERO, 0, 1).isEmpty(),
          "Every saved form has ecological appearance bounds");
    }
    require(
        restored.getEntityData().getNonDefaultValues() != null,
        "Variant data enters native entity synchronization");
    require(
        restored.saveWithoutId(new CompoundTag()).getInt("WhaleDistantTicks") == 100,
        "Only active distant ticks accrue through save/load");
    restored.moveTo(player.getX(), player.getY(), player.getZ());
    restored.checkDespawn();
    require(
        restored.saveWithoutId(new CompoundTag()).getInt("WhaleDistantTicks") == 0,
        "Returning near a whale resets distant grace");
    restored.moveTo(player.getX() + 160, player.getY(), player.getZ());
    for (int tick = 0; tick < SkyWhale.DISTANT_GRACE_TICKS - 1; tick++) restored.checkDespawn();
    require(!restored.isRemoved(), "Distant whale remains throughout its two-minute grace");
    restored.checkDespawn();
    require(restored.isRemoved(), "Continuously distant ticking whale eventually leaves");
    whale.moveTo(origin.x, origin.y, origin.z);
    whale.checkDespawn();
  }

  private static void verifyRetreat(
      ServerLevel level, net.minecraft.server.level.ServerPlayer player, SkyWhale whale) {
    double start = whale.distanceToSqr(player);
    float playerHealth = player.getHealth();
    require(
        whale.hurt(level.damageSources().playerAttack(player), 1),
        "The native whale accepts an ordinary direct hit");
    require(whale.isRetreating(), "A struck whale starts a brief retreat");
    for (int tick = 0; tick < 110; tick++) {
      require(
          level.isPositionEntityTicking(whale.blockPosition()),
          "Retreat outside simulation at " + whale.position());
      whale.tickCount++;
      whale.aiStep();
      require(whale.getTarget() == null, "A whale never acquires the attacker as a target");
    }
    require(
        !whale.isRetreating() && whale.distanceToSqr(player) > start,
        "After moving away, the whale resumes ordinary flight");
    require(player.getHealth() == playerHealth, "Retreat did not injure the observer");
  }

  private static void verifyPods(
      ServerLevel level, net.minecraft.server.level.ServerPlayer player) {
    for (int x = -10; x <= 10; x++) {
      for (int z = -10; z <= 10; z++) {
        level.getChunk((player.getBlockX() >> 4) + x, (player.getBlockZ() >> 4) + z);
      }
    }
    var leader = WhaleEncounters.spawnNear(level, player, RandomSource.create(42));
    require(leader != null, "Pod leader uses ordinary encounter placement");
    int companions = WhalePods.addCompanions(level, leader, RandomSource.create(7), 2);
    require(companions >= 1, "Open sky admits pod companions");
    var pod =
        level.getEntitiesOfClass(SkyWhale.class, leader.getBoundingBox().inflate(64)).stream()
            .filter(entity -> entity != leader && entity.sizeClass() != WhaleSize.CALF)
            .toList();
    require(pod.size() == companions, "Every placed companion is present");
    for (var companion : pod) {
      require(WhaleSpawnClearance.clear(level, companion), "Companions clear their whole body");
      require(companion.getVariant() == leader.getVariant(), "A pod shares one ecological form");
      require(WhalePods.leader(level, companion) == leader, "Companions know their leader");
      require(
          companion.distanceTo(leader) >= WhalePods.MINIMUM_SIDE - 1.0,
          "Companions keep a whale's width apart");
    }
    var companion = pod.getFirst();
    companion.moveTo(leader.getX() + 70, leader.getY(), leader.getZ());
    var goal = new WhaleCompanionGoal(companion);
    require(goal.canUse(), "A distant companion returns to its leader");
    goal.start();
    goal.tick();
    require(
        companion.escortTarget() != null && companion.escortTarget().x < companion.getX(),
        "The companion steers back toward its leader");
    companion.moveTo(leader.getX() + 20, leader.getY(), leader.getZ());
    require(!goal.canContinueToUse(), "A close companion leaves wandering to native drift");
    discardFamily(level, leader);
    require(!new WhaleCompanionGoal(companion).canUse(), "Without a leader, no following");
    for (var entity : pod) entity.discard();
  }

  private static void verifyHabitats(ServerLevel level, BlockPos center) {
    var position = center.below(40);
    var previous =
        new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
    try {
      for (int x = -2; x <= 2; x++) {
        for (int z = -2; z <= 2; z++) {
          var block = position.offset(x, 0, z);
          previous.put(block, level.getBlockState(block));
          previous.put(block.above(), level.getBlockState(block.above()));
          level.setBlockAndUpdate(block, Blocks.LAVA.defaultBlockState());
          level.setBlockAndUpdate(block.above(), Blocks.AIR.defaultBlockState());
        }
      }
      require(WhaleHabitats.lavaLake(level, position), "A real source-lava lake is recognized");
      require(
          WhaleHabitats.at(level, position.above(20)) == WhaleVariant.LAVA,
          "Lava ecology requires the lake below its placement");
      level.setBlockAndUpdate(position.offset(2, 0, 2), Blocks.STONE.defaultBlockState());
      require(!WhaleHabitats.lavaLake(level, position), "A partial patch is not a lava lake");
      require(
          WhaleHabitats.at(level, center.atY(330)) == WhaleVariant.CLOUD,
          "Highest sky has cloud ecology");
    } finally {
      previous.forEach(level::setBlockAndUpdate);
    }
  }

  private static void verifyCalves(ServerLevel level, BlockPos center) {
    var parents = new HashSet<UUID>();
    for (var calf : whales(level, center)) {
      if (calf.sizeClass() != WhaleSize.CALF) continue;
      var id = calf.saveWithoutId(new CompoundTag()).getUUID("WhaleParent");
      require(
          parents.add(id)
              && level.getEntity(id) instanceof SkyWhale parent
              && parent.sizeClass() == WhaleSize.ADULT
              && parent.getVariant() == calf.getVariant()
              && !calf.getBoundingBox().intersects(parent.getBoundingBox()),
          "Each calf has a separate, matching adult");
      require(WhaleSpawnClearance.clear(level, calf), "Calf clears terrain and ships");
    }
  }

  private static void discardFamily(ServerLevel level, SkyWhale parent) {
    for (var whale : whales(level, parent.blockPosition())) {
      if (whale.sizeClass() == WhaleSize.CALF
          && whale.saveWithoutId(new CompoundTag()).getUUID("WhaleParent").equals(parent.getUUID()))
        whale.discard();
    }
    parent.discard();
  }

  private static java.util.List<SkyWhale> adults(ServerLevel level, BlockPos center) {
    return whales(level, center).stream()
        .filter(whale -> whale.sizeClass() != WhaleSize.CALF)
        .toList();
  }

  private static java.util.List<SkyWhale> whales(ServerLevel level, BlockPos center) {
    return level.getEntitiesOfClass(SkyWhale.class, new AABB(center).inflate(112));
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
