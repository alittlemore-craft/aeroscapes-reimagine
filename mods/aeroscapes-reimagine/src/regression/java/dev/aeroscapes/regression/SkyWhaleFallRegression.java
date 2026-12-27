package dev.aeroscapes.regression;

import com.chaosthedude.explorerscompass.util.StructureUtils;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.aeroscapes.fossilregression.FossilFootprint;
import dev.aeroscapes.sky.SkyWhaleFallFeature;
import io.github.alittlemorecraft.sky_fauna.FaunaMaterials;
import io.github.alittlemorecraft.sky_fauna.SkyWhaleFallShape;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Generates natural FULL terrain, finds whale-fall sites by their whale bones, checks the modest
 * yield and both surface and underside forms, and dumps blocks around each site for renders.
 */
final class SkyWhaleFallRegression {
  private static final Block WHALE_BONE = FaunaMaterials.WHALE_BONE_BLOCK.get();
  private static final Block CRACKED = FaunaMaterials.CRACKED_WHALE_BONE_BLOCK.get();
  private static final ResourceLocation GIANT =
      ResourceLocation.parse("sky_fauna:giant_whale_fossil");
  private static final long PORTAL_SEED = 328990995504325370L;
  private static final BlockPos PORTAL_STAIR = new BlockPos(-733, 198, 611);
  private static final ChunkPos SECOND_WHALE = new ChunkPos(-47, 55);

  private SkyWhaleFallRegression() {}

  static void verify(ServerLevel level, int radiusChunks, Path report) throws IOException {
    if (Boolean.getBoolean("aeroscapes.regression.fossils")) {
      verifyFossils(level, report);
      return;
    }
    var giant =
        level
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .getHolder(GIANT)
            .orElseThrow()
            .value();
    var center = new ChunkPos(level.getSharedSpawnPos());
    long started = System.nanoTime();
    for (int x = -radiusChunks; x <= radiusChunks; x++) {
      for (int z = -radiusChunks; z <= radiusChunks; z++) {
        level.getChunk(center.x + x, center.z + z, ChunkStatus.FULL, true);
      }
    }
    long generation = System.nanoTime() - started;
    List<BlockPos> found = new ArrayList<>();
    var cursor = new BlockPos.MutableBlockPos();
    for (int x = -radiusChunks; x <= radiusChunks; x++) {
      for (int z = -radiusChunks; z <= radiusChunks; z++) {
        var chunk = level.getChunk(center.x + x, center.z + z);
        for (int index = 0; index < chunk.getSectionsCount(); index++) {
          var section = chunk.getSection(index);
          if (!section.maybeHas(
              state -> state.is(WHALE_BONE) || state.is(CRACKED) || state.is(Blocks.BONE_BLOCK)))
            continue;
          int minimumY = chunk.getMinBuildHeight() + index * 16;
          for (int y = 0; y < 16; y++) {
            for (int bx = 0; bx < 16; bx++) {
              for (int bz = 0; bz < 16; bz++) {
                var state = section.getBlockState(bx, y, bz);
                if (state.is(WHALE_BONE) || state.is(CRACKED) || state.is(Blocks.BONE_BLOCK)) {
                  cursor.set(
                      chunk.getPos().getMinBlockX() + bx,
                      minimumY + y,
                      chunk.getPos().getMinBlockZ() + bz);
                  // The independent giant structure has a different yield from the modest feature.
                  if (!level.structureManager().getStructureAt(cursor, giant).isValid())
                    found.add(cursor.immutable());
                }
              }
            }
          }
        }
      }
    }
    int naturalBones =
        (int)
            found.stream()
                .filter(position -> !level.getBlockState(position).is(Blocks.BONE_BLOCK))
                .count();
    // Acceptance of the real planner on every inner chunk of the saved terrain; a few accepted
    // plans are then written so renders show each form even when natural sites are rare.
    int probes = 0;
    int surfacePlans = 0;
    int undersidePlans = 0;
    List<SkyWhaleFallFeature.Plan> samples = new ArrayList<>();
    for (int x = -radiusChunks + 2; x <= radiusChunks - 2; x++) {
      for (int z = -radiusChunks + 2; z <= radiusChunks - 2; z++) {
        var chunk = new ChunkPos(center.x + x, center.z + z);
        probes++;
        for (var site : SkyWhaleFallFeature.Site.values()) {
          var plan =
              SkyWhaleFallFeature.plan(
                  level, chunk, RandomSource.create(level.getSeed() ^ chunk.toLong()), site);
          if (plan == null) continue;
          if (site == SkyWhaleFallFeature.Site.SURFACE) surfacePlans++;
          else undersidePlans++;
          long kept = samples.stream().filter(sample -> sample.site() == site).count();
          if (kept < 3
              && samples.stream()
                  .noneMatch(
                      sample ->
                          sample.positions().getFirst().distManhattan(plan.positions().getFirst())
                              < 160)) {
            samples.add(plan);
          }
        }
      }
    }
    for (var sample : samples) {
      for (int index = 0; index < sample.positions().size(); index++) {
        level.setBlock(sample.positions().get(index), sample.states().get(index), 2);
      }
      found.addAll(
          sample.positions().stream()
              .filter(
                  position ->
                      level.getBlockState(position).is(WHALE_BONE)
                          || level.getBlockState(position).is(CRACKED)
                          || level.getBlockState(position).is(Blocks.BONE_BLOCK))
              .toList());
    }
    // One site per connected group of bones (gaps up to three blocks, as in the tail).
    List<List<BlockPos>> sites = new ArrayList<>();
    var remaining = new java.util.HashSet<>(found);
    while (!remaining.isEmpty()) {
      var start = remaining.iterator().next();
      remaining.remove(start);
      List<BlockPos> site = new ArrayList<>();
      var queue = new java.util.ArrayDeque<BlockPos>();
      queue.add(start);
      while (!queue.isEmpty()) {
        var position = queue.poll();
        site.add(position);
        for (var other :
            BlockPos.betweenClosed(position.offset(-3, -3, -3), position.offset(3, 3, 3))) {
          if (remaining.remove(other)) queue.add(other.immutable());
        }
      }
      if (site.stream()
          .anyMatch(
              position ->
                  level.getBlockState(position).is(WHALE_BONE)
                      || level.getBlockState(position).is(CRACKED))) {
        sites.add(site);
      }
    }
    var json = new JsonObject();
    var entries = new JsonArray();
    int surface = 0;
    int underside = 0;
    List<String> excessive = new ArrayList<>();
    for (var site : sites) {
      int intact = 0;
      int cracked = 0;
      long sumX = 0;
      long sumY = 0;
      long sumZ = 0;
      for (var position : site) {
        if (level.getBlockState(position).is(WHALE_BONE)) intact++;
        else if (level.getBlockState(position).is(CRACKED)) cracked++;
        sumX += position.getX();
        sumY += position.getY();
        sumZ += position.getZ();
      }
      var middle =
          new BlockPos(
              (int) (sumX / site.size()), (int) (sumY / site.size()), (int) (sumZ / site.size()));
      boolean hanging = hangsBelowIsland(level, site);
      if (hanging) underside++;
      else surface++;
      if (intact > SkyWhaleFallShape.MAXIMUM_INTACT_BONE
          || cracked > SkyWhaleFallShape.MAXIMUM_CRACKED_BONE) {
        excessive.add(middle + ": " + intact + "/" + cracked);
      }
      var entry = new JsonObject();
      entry.addProperty("x", middle.getX());
      entry.addProperty("y", middle.getY());
      entry.addProperty("z", middle.getZ());
      entry.addProperty("site", hanging ? "underside" : "surface");
      entry.addProperty("intact", intact);
      entry.addProperty("cracked", cracked);
      entry.add("blocks", dump(level, middle));
      entries.add(entry);
    }
    json.add("sites", entries);
    json.addProperty("natural_whale_bones", naturalBones);
    json.addProperty("probes", probes);
    json.addProperty("surface_plans", surfacePlans);
    json.addProperty("underside_plans", undersidePlans);
    json.addProperty("chunks", (2 * radiusChunks + 1) * (2 * radiusChunks + 1));
    json.addProperty("generation_ms", generation / 1_000_000);
    json.addProperty("feature_attempts", SkyWhaleFallFeature.ATTEMPTS.sum());
    json.addProperty("feature_ms", SkyWhaleFallFeature.NANOS.sum() / 1_000_000.0);
    Files.writeString(report, new GsonBuilder().create().toJson(json) + "\n");
    require(excessive.isEmpty(), "Whale-fall yield stays modest per skeleton: " + excessive);
    require(surfacePlans > 0, "Natural islands can host a surface whale fall");
    require(undersidePlans > 0, "Island undersides can host a hanging whale fall");
    System.out.println(
        "Sky whale fall regression passed: surface="
            + surface
            + " underside="
            + underside
            + " surface_plans="
            + surfacePlans
            + " underside_plans="
            + undersidePlans
            + " probes="
            + probes
            + " natural_bones="
            + naturalBones
            + " attempts="
            + SkyWhaleFallFeature.ATTEMPTS.sum()
            + " feature_ms="
            + SkyWhaleFallFeature.NANOS.sum() / 1_000_000.0
            + " generation_ms="
            + generation / 1_000_000);
  }

  private static void verifyFossils(ServerLevel level, Path report) throws IOException {
    var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
    var state = level.getChunkSource().getGeneratorState();
    var compass = StructureUtils.getAllowedStructureKeys(level);
    var spawn = level.getSharedSpawnPos();
    var json = new JsonObject();
    json.addProperty("seed", level.getSeed());
    json.addProperty("spawn", spawn.toShortString());
    var control = Boolean.getBoolean("aeroscapes.regression.fossilControl");
    var ancientId = ResourceLocation.parse("sky_fauna:ancient_whale_fossil");
    for (var id :
        List.of(
            ancientId,
            GIANT,
            ResourceLocation.parse("sky_fauna:giant_sky_ray_fossil"),
            ResourceLocation.parse("sky_fauna:long_necked_flyer_fossil"))) {
      boolean whale = GIANT.equals(id);
      boolean ancient = ancientId.equals(id);
      if (control && !whale && !ancient) continue;
      var holder = registry.getHolder(id).orElseThrow();
      var type = holder.value();
      var dimensions = StructureUtils.getGeneratingDimensionKeys(level, type);
      var placements = state.getPlacementsForStructure(holder);
      var result = new JsonObject();
      json.add(id.toString(), result);
      result.addProperty("biomes", type.biomes().size());
      result.addProperty("placements", placements.size());
      result.addProperty("compass_listed", compass.contains(id));
      result.addProperty("compass_dimensions", dimensions.size());
      if (ancient) {
        // The pack replaces the standalone jigsaw with surface and underside whale-fall features.
        require(
            type.biomes().size() == 0 && dimensions.isEmpty() && placements.isEmpty(),
            "Standalone fossil unexpectedly enabled in the pack: " + id + " " + result);
        var features = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        for (var site : List.of("surface", "underside")) {
          var key = ResourceLocation.parse("aeroscapes_reimagine:sky_whale_fall_" + site);
          require(features.containsKey(key), "Missing pack whale-fall feature " + key);
        }
        continue;
      }
      require(compass.contains(id), "Explorer's Compass hides " + id);
      var group = StructureUtils.getTypeForStructure(level, type);
      require(id.equals(group), "Unexpected Explorer's Compass group for " + id + ": " + group);
      require(
          dimensions.contains(level.dimension().location()),
          "Explorer's Compass lacks the overworld for " + id + ": " + dimensions);
      require(
          placements.size() == 1 && placements.getFirst() instanceof RandomSpreadStructurePlacement,
          "Expected a single random spread for " + id);
      var placement = (RandomSpreadStructurePlacement) placements.getFirst();
      require(
          whale
              ? placement.spacing() == 16 && placement.separation() == 8
              : placement.spacing() == 24 && placement.separation() == 12,
          "Unexpected spacing for " + id);
      result.addProperty("spacing", placement.spacing());
      var starts = new JsonArray();
      boolean secondWhaleSampled = false;
      result.add("natural_starts", starts);
      int radius = Integer.getInteger("aeroscapes.regression.fossilRadius", 96);
      var centre = new ChunkPos(spawn);
      int candidates = 0;
      int step = placement.spacing();
      for (int x = centre.x - radius; x <= centre.x + radius + step; x += step) {
        for (int z = centre.z - radius; z <= centre.z + radius + step; z += step) {
          var pos = placement.getPotentialStructureChunk(state.getLevelSeed(), x, z);
          if (Math.abs(pos.x - centre.x) > radius || Math.abs(pos.z - centre.z) > radius) continue;
          candidates++;
          var chunk = level.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, true);
          var start = chunk.getStartForStructure(type);
          if (start != null && start.isValid()) {
            starts.add(pos.toString());
            if (whale && SECOND_WHALE.equals(pos)) secondWhaleSampled = true;
          }
        }
      }
      result.addProperty("sample_radius_chunks", radius);
      result.addProperty("candidates", candidates);
      var found =
          level
              .getChunkSource()
              .getGenerator()
              .findNearestMapStructure(level, HolderSet.direct(holder), spawn, 100, false);
      require(found != null && holder.equals(found.getSecond()), "Cannot locate " + id);
      var pos = found.getFirst();
      result.addProperty("located", pos.toShortString());
      var start = level.getChunk(pos).getStartForStructure(type);
      require(start != null && start.isValid(), "Missing natural start for " + id);
      var tag =
          start
              .getPieces()
              .getFirst()
              .createTag(StructurePieceSerializationContext.fromLevel(level));
      require(
          whale || id.getPath().equals(tag.getString("species")),
          "Wrong skeleton species at " + pos);
      var bounds = start.getBoundingBox();
      for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
        for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) level.getChunk(x, z);
      }
      var footprint = whale ? null : FossilFootprint.nonWhale(level, start);
      int intact = 0, cracked = 0;
      var bones = new java.util.HashSet<BlockPos>();
      var anchored = new java.util.ArrayDeque<BlockPos>();
      for (var p :
          BlockPos.betweenClosed(
              bounds.minX(),
              bounds.minY(),
              bounds.minZ(),
              bounds.maxX(),
              bounds.maxY(),
              bounds.maxZ())) {
        if (!whale && !footprint.contains(p)) continue;
        var block = level.getBlockState(p);
        if (block.is(WHALE_BONE)) intact++;
        else if (block.is(CRACKED)) cracked++;
        else if (block.is(Blocks.BONE_BLOCK)) {
          bones.add(p.immutable());
          var below = level.getBlockState(p.below());
          if (!below.is(Blocks.BONE_BLOCK) && below.isFaceSturdy(level, p.below(), Direction.UP))
            anchored.add(p.immutable());
        }
      }
      result.addProperty("bones", bones.size());
      result.addProperty("intact", intact);
      result.addProperty("cracked", cracked);
      while (!anchored.isEmpty()) {
        var p = anchored.remove();
        if (bones.remove(p))
          for (var direction : Direction.values()) anchored.add(p.relative(direction));
      }
      result.addProperty("unsupported_ordinary_bones", bones.size());
      Files.writeString(report, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
      if (whale && level.getSeed() == PORTAL_SEED) {
        require(
            start.getChunkPos().equals(new ChunkPos(-46, 37)) && secondWhaleSampled,
            "Missing portal whale or its independent control in the sample: " + starts);
        verifyPortalSample(level, start, result);
        Files.writeString(
            report, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
      } else {
        require(
            whale ? intact == 16 && cracked == 40 : intact == 0 && cracked == 0,
            "Wrong supply of whale bone at " + id + " " + pos);
      }
      require(
          result.get("bones").getAsInt() > 200 && (whale || bones.isEmpty()),
          "Missing or suspended bones at " + id + " " + pos);
      System.out.println(
          "Natural skeleton "
              + id
              + " seed="
              + level.getSeed()
              + " pos="
              + pos
              + " starts="
              + starts.size()
              + "/"
              + candidates
              + " intact="
              + intact
              + " cracked="
              + cracked);
    }
    System.out.println("Sky fauna fossil regression passed: seed=" + level.getSeed());
  }

  private static void verifyPortalSample(
      ServerLevel level, StructureStart whale, JsonObject result) {
    var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
    var portal =
        registry.getHolder(ResourceLocation.parse("minecraft:ruined_portal")).orElseThrow();
    var start = level.structureManager().getStructureWithPieceAt(PORTAL_STAIR, portal.value());
    require(start.isValid(), "Missing ruined portal at " + PORTAL_STAIR);
    var piece = start.getPieces().getFirst();
    var tag = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
    require(
        "minecraft:ruined_portal/portal_1".equals(tag.getString("Template"))
            && piece.getBoundingBox().isInside(PORTAL_STAIR)
            && level.getBlockState(PORTAL_STAIR).is(Blocks.STONE_BRICK_STAIRS)
            && level.getBlockState(PORTAL_STAIR.below()).is(Blocks.GOLD_BLOCK),
        "Unexpected portal blocks at " + PORTAL_STAIR);
    var expected = whaleTemplate(level, whale);
    require(expected.remove(PORTAL_STAIR) == CRACKED, "Portal must cover one cracked bone");
    verifyPlacedBones(level, whale, expected);
    result.addProperty("portal_stair_over_cracked_bone", PORTAL_STAIR.toShortString());

    var other =
        level.getChunk(SECOND_WHALE.x, SECOND_WHALE.z).getStartForStructure(whale.getStructure());
    require(other != null && other.isValid(), "Missing second natural whale " + SECOND_WHALE);
    var complete = verifyPlacedBones(level, other, whaleTemplate(level, other));
    var control = new JsonObject();
    control.addProperty("chunk", other.getChunkPos().toString());
    control.addProperty("intact", Collections.frequency(complete.values(), WHALE_BONE));
    control.addProperty("cracked", Collections.frequency(complete.values(), CRACKED));
    result.add("unobstructed_whale", control);
  }

  // Replay the actual piece on flat stone without changing either naturally generated skeleton.
  private static Map<BlockPos, Block> whaleTemplate(ServerLevel level, StructureStart start) {
    var blocks = FossilFootprint.template(level, start);
    blocks.values().removeIf(block -> block != WHALE_BONE && block != CRACKED);
    require(
        Collections.frequency(blocks.values(), WHALE_BONE) == 16
            && Collections.frequency(blocks.values(), CRACKED) == 40,
        "Wrong whale template yield at " + start.getChunkPos());
    return blocks;
  }

  private static Map<BlockPos, Block> verifyPlacedBones(
      ServerLevel level, StructureStart start, Map<BlockPos, Block> expected) {
    var bounds = start.getBoundingBox();
    for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
      for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) level.getChunk(x, z);
    }
    var actual = new HashMap<BlockPos, Block>();
    BlockPos.betweenClosedStream(bounds)
        .forEach(
            pos -> {
              var block = level.getBlockState(pos).getBlock();
              if (block == WHALE_BONE || block == CRACKED) actual.put(pos.immutable(), block);
            });
    expected.forEach(
        (pos, block) ->
            require(
                actual.get(pos) == block,
                "Expected " + block + " at " + pos + ", found " + level.getBlockState(pos)));
    require(actual.size() == expected.size(), "Extra valuable bones at " + start.getChunkPos());
    return actual;
  }

  /** A hanging skeleton touches rock from below more often than it rests on ground. */
  private static boolean hangsBelowIsland(ServerLevel level, List<BlockPos> site) {
    int hanging = 0;
    int resting = 0;
    for (var position : site) {
      if (ground(level.getBlockState(position.above()))) hanging++;
      if (ground(level.getBlockState(position.below()))) resting++;
    }
    return hanging > resting;
  }

  private static boolean ground(net.minecraft.world.level.block.state.BlockState state) {
    return state.is(net.minecraft.tags.BlockTags.DIRT)
        || state.is(net.minecraft.tags.BlockTags.SAND)
        || state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);
  }

  /** Block names in a box around the site, for deterministic renders outside Minecraft. */
  private static JsonObject dump(ServerLevel level, BlockPos middle) {
    int half = 26;
    int down = 14;
    int up = 14;
    var palette = new JsonArray();
    var indices = new java.util.LinkedHashMap<String, Integer>();
    var cells = new StringBuilder();
    for (int y = middle.getY() - down; y <= middle.getY() + up; y++) {
      for (int z = middle.getZ() - half; z <= middle.getZ() + half; z++) {
        for (int x = middle.getX() - half; x <= middle.getX() + half; x++) {
          var state = level.getBlockState(new BlockPos(x, y, z));
          String name =
              state.isAir() ? "air" : BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
          Integer index = indices.get(name);
          if (index == null) {
            index = indices.size();
            indices.put(name, index);
            palette.add(name);
          }
          cells.append(Integer.toString(index, 36)).append(',');
        }
      }
    }
    var result = new JsonObject();
    result.addProperty("size_x", 2 * half + 1);
    result.addProperty("size_y", down + up + 1);
    result.addProperty("size_z", 2 * half + 1);
    result.add("palette", palette);
    result.addProperty("cells", cells.toString());
    return result;
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
