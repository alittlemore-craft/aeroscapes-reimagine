package dev.aeroscapes.seedmap;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Dedicated server reference for the Overworld structure layer. */
@Mod("start_survey")
public final class StartSurvey {
  private static final Path OUTPUT = Path.of("seed-map-survey");
  private static final String STARTS =
      "seed x z structure pieces minX minY minZ maxX maxY maxZ anchorX anchorY anchorZ facing";
  private static final String PIECES = "seed x z structure piece minX minY minZ maxX maxY maxZ";
  private static final String CHECKS = "seed x z equal memory server";

  public StartSurvey() {
    NeoForge.EVENT_BUS.addListener(this::measure);
  }

  private void measure(ServerStartedEvent event) {
    if (!event.getServer().isDedicatedServer()) return;
    try {
      Files.createDirectory(OUTPUT);
      run(event.getServer().overworld());
    } catch (IOException | RuntimeException ex) {
      LogUtils.getLogger().error("Start survey failed", ex);
      return;
    }
    LogUtils.getLogger().info("Start survey finished");
  }

  private static PrintWriter output(String name, String header) throws IOException {
    var out = new PrintWriter(Files.newBufferedWriter(OUTPUT.resolve(name + ".tsv")));
    out.println(header.replace(' ', '\t'));
    return out;
  }

  private static void row(PrintWriter out, Object... args) {
    StringJoiner line = new StringJoiner("\t");
    for (Object v : args) line.add(v.toString());
    out.println(line);
  }

  private static void checkWrites(PrintWriter... files) throws IOException {
    for (var file : files)
      if (file.checkError()) throw new IOException("Failed to write survey output");
  }

  private static void exportTags(Registry<?> registry, String name) throws IOException {
    try (var file = output(name, "tag members")) {
      for (var tag : registry.getTags().toList()) {
        var members =
            tag.getSecond().stream().map(StartSurvey::id).collect(Collectors.joining(","));
        row(file, tag.getFirst().location(), members);
      }
      checkWrites(file);
    }
  }

  private static String id(Holder<?> holder) {
    return holder.unwrapKey().orElseThrow().location().toString();
  }

  private static String box(BoundingBox b) {
    return b.minX() + "\t" + b.minY() + "\t" + b.minZ() + "\t" + b.maxX() + "\t" + b.maxY() + "\t"
        + b.maxZ();
  }

  private static String type(Structure s) {
    return BuiltInRegistries.STRUCTURE_TYPE.getKey(s.type()).toString();
  }

  private static List<String> report(
      ServerLevel level, ChunkAccess chunk, PrintWriter out, PrintWriter first) {
    var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
    var found = new ArrayList<String>();
    for (var entry : chunk.getAllStarts().entrySet()) {
      var start = entry.getValue();
      if (!start.isValid()) continue;
      var pos = start.getChunkPos();
      if (!pos.equals(chunk.getPos())) throw new IllegalStateException("Wrong start chunk " + pos);
      var id = structures.getKey(entry.getKey()).toString();
      var piece = start.getPieces().getFirst();
      var anchor = piece.getLocatorPosition();
      int facing = -1;
      if (type(entry.getKey()).equals("aeroscapes_reimagine:island_stop")) {
        var nbt = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
        if (!nbt.contains("anchor") || !nbt.contains("facing"))
          throw new IllegalStateException(nbt.toString());
        anchor = BlockPos.of(nbt.getLong("anchor"));
        facing = nbt.getInt("facing");
      }
      var bounds = box(start.getBoundingBox());
      var pieceCount = start.getPieces().size();
      if (out != null) {
        row(
            out,
            level.getSeed(),
            pos.x,
            pos.z,
            id,
            pieceCount,
            bounds,
            anchor.getX(),
            anchor.getY(),
            anchor.getZ(),
            facing);
        row(
            first,
            level.getSeed(),
            pos.x,
            pos.z,
            id,
            BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.getType()),
            box(piece.getBoundingBox()));
      }
      found.add(
          id
              + "="
              + pieceCount
              + "/"
              + bounds.replace('\t', ',')
              + "/"
              + anchor.toShortString()
              + "/"
              + facing);
    }
    Collections.sort(found);
    return found;
  }

  private static void exportRegistries(ServerLevel level, List<Holder<StructureSet>> sets)
      throws IOException {
    var registries = level.registryAccess();
    var structures = registries.registryOrThrow(Registries.STRUCTURE);
    var biomes = registries.registryOrThrow(Registries.BIOME);
    var ops = RegistryOps.create(JsonOps.INSTANCE, registries);

    var all = registries.registryOrThrow(Registries.STRUCTURE_SET);
    exportTags(all, "set_tags");
    exportTags(structures, "structure_tags");
    exportTags(biomes, "biome_tags");
    try (var setOut = output("sets", "set json");
        var allOut = output("sets_all", "set json");
        var structOut = output("structures", "structure type tag biomes json");
        var biomeOut =
            output(
                "biomes",
                "biome temperature precipitation cave underground beach ocean forest taiga")) {
      for (var holder : all.holders().toList()) {
        row(
            allOut,
            id(holder),
            StructureSet.DIRECT_CODEC.encodeStart(ops, holder.value()).getOrThrow());
      }
      var seen = new HashSet<Structure>();
      for (var holder : sets) {
        row(
            setOut,
            id(holder),
            StructureSet.DIRECT_CODEC.encodeStart(ops, holder.value()).getOrThrow());
        for (var member : holder.value().structures()) {
          var s = member.structure().value();
          if (!seen.add(s)) continue;
          var json = Structure.DIRECT_CODEC.encodeStart(ops, s).getOrThrow();
          var key = s.biomes().unwrapKey().map(k -> k.location().toString()).orElse("");
          var list =
              s.biomes().stream().map(StartSurvey::id).sorted().collect(Collectors.joining(","));
          row(structOut, structures.getKey(s), type(s), key, list, json);
        }
      }
      for (var h : biomes.holders().toList()) {
        row(
            biomeOut,
            id(h),
            h.value().getBaseTemperature(),
            h.value().hasPrecipitation(),
            h.is(Tags.Biomes.IS_CAVE),
            h.is(Tags.Biomes.IS_UNDERGROUND),
            h.is(BiomeTags.IS_BEACH),
            h.is(BiomeTags.IS_OCEAN),
            h.is(BiomeTags.IS_FOREST),
            h.is(BiomeTags.IS_TAIGA));
      }
      checkWrites(setOut, allOut, structOut, biomeOut);
    }
  }

  private static ChunkAccess generate(ServerLevel level, ChunkPos pos) {
    // Match ChunkStatusTasks.generateStructureStarts without retaining every chunk.
    var registries = level.registryAccess();
    var source = level.getChunkSource();
    var chunk =
        new ProtoChunk(
            pos, UpgradeData.EMPTY, level, registries.registryOrThrow(Registries.BIOME), null);
    source
        .getGenerator()
        .createStructures(
            registries,
            source.getGeneratorState(),
            level.structureManager(),
            chunk,
            level.getStructureManager());
    return chunk;
  }

  // Visit actual generator candidates beyond the central square. This gives
  // sparse sets coverage even when no placement falls near the origin.
  private static void selectTargets(ServerLevel level, Path input) throws IOException {
    int count = Integer.getInteger("survey.jigsawTargets", 0);
    if (count == 0) return;
    if (count < 1 || count > 64) throw new IOException("Expected 1..64 targets per set");
    int radius = Math.max(64, Integer.getInteger("survey.radius", 64));
    var wanted = new HashSet<String>();
    for (String line : Files.readAllLines(OUTPUT.resolve("jigsaw.tsv"))) {
      if (line.startsWith("set\t")) wanted.add(line.substring(4));
    }
    var state = level.getChunkSource().getGeneratorState();
    var seen = new LinkedHashSet<ChunkPos>();
    for (var holder : state.possibleStructureSets()) {
      if (!wanted.contains(id(holder))) continue;
      if (!(holder.value().placement() instanceof RandomSpreadStructurePlacement spread))
        throw new IOException("Unexpected Jigsaw placement: " + id(holder));
      int found = 0;
      for (int r = 0; r < 128 && found < count; r++) {
        for (int i = -r; i <= r && found < count; i++)
          for (int j = -r; j <= r && found < count; j++) {
            if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
            var p =
                spread.getPotentialStructureChunk(
                    level.getSeed(), i * spread.spacing(), j * spread.spacing());
            if (p.x >= -radius && p.x < radius && p.z >= -radius && p.z < radius) continue;
            if (spread.isStructureChunk(state, p.x, p.z)) {
              seen.add(p);
              found++;
            }
          }
      }
      if (found < count) throw new IOException("Insufficient candidates for " + id(holder));
    }
    Files.write(input, seen.stream().map(p -> p.x + "\t" + p.z).toList());
  }

  private static void checkTargets(ServerLevel level) throws IOException {
    var input = Path.of("survey-targets.tsv");
    if (Files.notExists(input)) selectTargets(level, input);
    if (Files.notExists(input)) return;
    var positions = new LinkedHashSet<ChunkPos>();
    for (var line : Files.readAllLines(input)) {
      var fields = line.split("\t", -1);
      if (fields.length != 2)
        throw new IOException("Expected chunk X and Z in " + input + ": " + line);
      var pos = new ChunkPos(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]));
      if (!positions.add(pos)) throw new IOException("Duplicate chunk in " + input + ": " + pos);
    }
    var seed = level.getSeed();
    var source = level.getChunkSource();
    var state = source.getGeneratorState();
    int mismatches = 0, valid = 0;
    try (var candidates = output("extra_candidates", "seed x z set");
        var starts = output("extra_starts", STARTS);
        var pieces = output("extra_first_pieces", PIECES);
        var checks = output("extra_checks", CHECKS)) {
      for (var pos : positions) {
        for (var h : state.possibleStructureSets()) {
          if (h.value().placement().isStructureChunk(state, pos.x, pos.z))
            row(candidates, seed, pos.x, pos.z, id(h));
        }
        var found = report(level, generate(level, pos), null, null);
        var actual =
            report(
                level,
                source.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, true),
                starts,
                pieces);
        boolean ok = found.equals(actual);
        row(checks, seed, pos.x, pos.z, ok, found, actual);
        valid += actual.size();
        if (!ok) mismatches++;
      }
      checkWrites(candidates, starts, pieces, checks);
    }
    var summary =
        String.format(
            Locale.ROOT,
            "seed=%d valid=%d checks=%d mismatches=%d",
            seed,
            valid,
            positions.size(),
            mismatches);
    if (mismatches != 0) throw new IllegalStateException("Target comparison failed: " + summary);
    Files.writeString(OUTPUT.resolve("extra-summary.txt"), summary + "\n");
  }

  private static void run(ServerLevel level) throws IOException {
    long startedNanos = System.nanoTime();
    int radius = Integer.parseInt(System.getProperty("survey.radius", "64"));
    if (radius < 1 || radius > 256)
      throw new IllegalArgumentException("survey.radius must be in 1..256");
    if (!level.getServer().getWorldData().worldGenOptions().generateStructures())
      throw new IllegalStateException("generate-structures disabled");
    var seed = level.getSeed();
    var source = level.getChunkSource();
    var state = source.getGeneratorState();
    state.ensureStructuresGenerated();
    var sets = state.possibleStructureSets();
    exportRegistries(level, sets);
    Discoveries.export(level, OUTPUT);
    JigsawProfile.export(level, OUTPUT);
    try (var rings = output("rings", "seed x z set")) {
      for (var holder : sets) {
        if (holder.value().placement() instanceof ConcentricRingsStructurePlacement placement) {
          var positions = state.getRingPositionsFor(placement);
          if (positions == null) throw new IllegalStateException("Missing rings for " + id(holder));
          for (var pos : positions) row(rings, seed, pos.x, pos.z, id(holder));
        }
      }
      checkWrites(rings);
    }
    int candidateCount = 0,
        validStarts = 0,
        checks = 0,
        mismatches = 0,
        rejected = 0,
        processedChunks = 0;
    var samples = new LinkedHashMap<ChunkPos, List<String>>();
    var sampledIds = new HashSet<String>();
    int emptySamples = 0;
    try (var candidates = output("candidates", "seed x z set");
        var failed = output("rejected", "seed x z set reason");
        var starts = output("starts", STARTS);
        var pieces = output("first_pieces", PIECES);
        var comparisons = output("checks", CHECKS)) {
      for (int z = -radius; z < radius; ++z) {
        for (int x = -radius; x < radius; ++x) {
          var pos = new ChunkPos(x, z);
          boolean candidate = false;
          for (var h : sets) {
            var p = h.value().placement();
            if (p.isStructureChunk(state, x, z)) {
              row(candidates, seed, x, z, id(h));
              candidate = true;
              candidateCount++;
            } else if (p instanceof RandomSpreadStructurePlacement r
                && pos.equals(r.getPotentialStructureChunk(seed, x, z))) {
              row(
                  failed,
                  seed,
                  x,
                  z,
                  id(h),
                  p.applyAdditionalChunkRestrictions(x, z, seed) ? "interaction" : "frequency");
              rejected++;
            }
          }
          // Check a sparse sample of otherwise empty chunks to detect placement bypasses.
          if (!candidate && ((31 * x + z) & 1023) != 0) continue;
          var found = report(level, generate(level, pos), starts, pieces);
          if (!candidate && !found.isEmpty())
            throw new IllegalStateException("Skipped " + pos + " " + found);
          validStarts += found.size();
          processedChunks++;
          if (found.isEmpty()) {
            if (emptySamples < 3 && (candidate || (x == 0 && z == 0 && samples.isEmpty()))) {
              samples.put(pos, found);
              emptySamples++;
            }
          } else if (sampledIds.size() < 12 && sampledIds.add(found.getFirst().split("=", 2)[0]))
            samples.put(pos, found);
        }
        if (((z + radius + 1) & 15) == 0) {
          checkWrites(candidates, failed, starts, pieces);
          LogUtils.getLogger()
              .info(
                  "Start survey rows {}/{} candidates={} valid={} time={}ms",
                  z + radius + 1,
                  radius * 2,
                  candidateCount,
                  validStarts,
                  (System.nanoTime() - startedNanos) / 1000000);
        }
      }
      // Verify samples against the normal server chunk pipeline, including rejected candidates.
      for (var e : samples.entrySet()) {
        var pos = e.getKey();
        var actual =
            report(
                level,
                source.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, true),
                null,
                null);
        boolean ok = e.getValue().equals(actual);
        row(comparisons, seed, pos.x, pos.z, ok, e.getValue(), actual);
        checks++;
        if (!ok) mismatches++;
      }
      checkWrites(candidates, failed, starts, pieces, comparisons);
    }
    String summary =
        String.format(
            Locale.ROOT,
            "seed=%d radius=%d sets=%d candidates=%d rejected=%d generated=%d valid=%d checks=%d"
                + " mismatches=%d elapsedMs=%d",
            seed,
            radius,
            sets.size(),
            candidateCount,
            rejected,
            processedChunks,
            validStarts,
            checks,
            mismatches,
            (System.nanoTime() - startedNanos) / 1_000_000);
    if (mismatches != 0) throw new IllegalStateException("Server comparison failed: " + summary);
    checkTargets(level);
    Files.writeString(OUTPUT.resolve("survey-summary.txt"), summary + "\n");
    LogUtils.getLogger().info("Start survey {}", summary);
  }
}
