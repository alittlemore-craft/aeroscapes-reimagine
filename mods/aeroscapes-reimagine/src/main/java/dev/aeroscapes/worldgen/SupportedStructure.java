package dev.aeroscapes.worldgen;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Requires natural support beneath the actual native assembly of selected structures. */
public final class SupportedStructure extends Structure {
  public static final MapCodec<SupportedStructure> CODEC =
      RecordCodecBuilder.mapCodec(
          instance ->
              instance
                  .group(
                      Structure.DIRECT_CODEC.fieldOf("delegate").forGetter(value -> value.delegate),
                      StringRepresentable.fromEnum(TerrainCheck::values)
                          .optionalFieldOf("terrain_check", TerrainCheck.FLOOR)
                          .forGetter(value -> value.terrainCheck),
                      Codec.floatRange(0.0F, 1.0F)
                          .optionalFieldOf("placement_chance", 1.0F)
                          .forGetter(value -> value.placementChance))
                  .apply(instance, SupportedStructure::new));

  public enum TerrainCheck implements StringRepresentable {
    FLOOR,
    SURFACE,
    SURFACE_ROOT_FOOTPRINT,
    SURFACE_FOOTPRINT,
    FOUNDATION_SURFACE,
    TEMPLATE_SURFACE,
    DISCOVERY_SURFACE,
    DISCOVERY_SHELTER,
    DISCOVERY_SNOW_SHELTER,
    DISCOVERY_DRY_SHELTER,
    TEMPLATE_SEABED,
    GROUNDED_SURFACE,
    LEVEL_SITE,
    FORTIFIED_VILLAGE,
    CABIN_CAVERN,
    CAMP_SURFACE,
    WETLAND_VILLAGE,
    MARINE_SURFACE,
    CAVERN,
    ANCHORED_COMPLEX,
    ANCHORED_BURIED,
    WET_RUIN,
    ENCLOSED,
    ENCLOSED_FLOOR,
    CORE_ENCLOSED,
    RUINS_ENCLOSED,
    BURIED_COMPLEX,
    BURIED_ROOMS,
    BURIED_ARENA,
    PORTAL_ENCLOSED;

    @Override
    public String getSerializedName() {
      return name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  private static final DeferredRegister<StructureType<?>> TYPES =
      DeferredRegister.create(Registries.STRUCTURE_TYPE, "aeroscapes_reimagine");
  private static final DeferredHolder<StructureType<?>, StructureType<SupportedStructure>> TYPE =
      TYPES.register("supported", () -> () -> CODEC);
  private static final long PLACEMENT_CHANCE_SALT = 0x2c2d225c3bd23100L;
  private static final int SAMPLE_STEP = 4;
  public static final int ARENA_SHELL_DEPTH = 3;
  public static final int DISCOVERY_APPROACH_LENGTH = 3;
  private static final ResourceLocation SALT_ARENA =
      ResourceLocation.parse("galosphere:pink_salt_shrine/boss_arenas/boss_arena");
  private static final ResourceLocation SMALL_RUIN = ResourceLocation.parse("mvs:small_ruin");
  private static final ResourceLocation OCEAN_FORTRESS =
      ResourceLocation.parse("philipsruins:ocean_fortress");
  private static final ResourceLocation RARE_VILLAGE =
      ResourceLocation.parse("terralith:rare_village");
  private static final int CAMP_RELIEF = 16;
  public static final int WETLAND_STILT_DEPTH = 12;
  // The pinned surface definitions have start offsets <= 0, except coconut village's +1.
  private static final int SURFACE_START_ALLOWANCE = 1;

  private final Structure delegate;
  private final TerrainCheck terrainCheck;
  private final float placementChance;

  private SupportedStructure(Structure delegate, TerrainCheck terrainCheck, float placementChance) {
    super(
        new StructureSettings(
            delegate.biomes(),
            delegate.spawnOverrides(),
            delegate.step(),
            delegate.terrainAdaptation()));
    this.delegate = delegate;
    this.terrainCheck = terrainCheck;
    this.placementChance = placementChance;
  }

  /** Call once from the existing mod constructor with its injected mod event bus. */
  public static void register(IEventBus modBus) {
    TYPES.register(modBus);
  }

  @Override
  public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
    // Native climate eligibility is checked before relocation, using the scoped prefit context.
    return embedsUnderground()
        ? findGenerationPoint(context)
        : super.findValidGenerationPoint(context);
  }

  private boolean embedsUnderground() {
    return needsCavern()
        || terrainCheck == TerrainCheck.ENCLOSED
        || terrainCheck == TerrainCheck.ENCLOSED_FLOOR
        || terrainCheck == TerrainCheck.CORE_ENCLOSED
        || terrainCheck == TerrainCheck.RUINS_ENCLOSED
        || terrainCheck == TerrainCheck.BURIED_COMPLEX
        || terrainCheck == TerrainCheck.BURIED_ROOMS
        || terrainCheck == TerrainCheck.BURIED_ARENA
        || terrainCheck == TerrainCheck.PORTAL_ENCLOSED;
  }

  private boolean overlapsVillageCandidate(GenerationContext context) {
    if (terrainCheck != TerrainCheck.DISCOVERY_SURFACE
        && terrainCheck != TerrainCheck.SURFACE_FOOTPRINT) return false;
    var registries = context.registryAccess();
    var id = registries.registryOrThrow(Registries.STRUCTURE).getKey(this);
    // Small ruins also roll in a shared set. Reject just this entry so its peers can retry.
    if (!SMALL_RUIN.equals(id) && !OCEAN_FORTRESS.equals(id)) return false;
    var villages = registries.registryOrThrow(Registries.STRUCTURE_SET).getHolder(RARE_VILLAGE);
    if (villages.isEmpty()) return false;
    // Test the live random spread and its own village exclusion without accessing nearby chunks.
    var state =
        ChunkGeneratorStructureState.createForFlat(
            context.randomState(), context.seed(), context.biomeSource(), Stream.empty());
    var chunk = context.chunkPos();
    return state.hasStructureChunkInRange(villages.orElseThrow(), chunk.x, chunk.z, 3);
  }

  @Override
  protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
    if (overlapsVillageCandidate(context)) return Optional.empty();
    if (placementChance < 1.0F && placementDraw(context) >= placementChance)
      return Optional.empty();
    Optional<GenerationStub> nativeStub =
        terrainCheck == TerrainCheck.TEMPLATE_SEABED
            ? SeabedProjection.call(
                () ->
                    delegate.findValidGenerationPoint(
                        new GenerationContext(
                            context.registryAccess(),
                            context.chunkGenerator(),
                            context.biomeSource(),
                            context.randomState(),
                            context.structureTemplateManager(),
                            context.random(),
                            context.seed(),
                            context.chunkPos(),
                            context.heightAccessor(),
                            biome -> true)))
            : delegate.findValidGenerationPoint(
                embedsUnderground() ? StructureBiomeCompatibility.prefitContext(context) : context);
    if (nativeStub.isEmpty()) {
      return Optional.empty();
    }
    GenerationStub stub = nativeStub.orElseThrow();
    // The native consumer draws random child pieces. Evaluate it exactly once.
    StructurePiecesBuilder builder = stub.getPiecesBuilder();
    PiecesContainer pieces = builder.build();
    if (pieces.isEmpty()) {
      return Optional.empty();
    }
    BoundingBox assemblyBounds = builder.getBoundingBox();
    if (!embedsUnderground()
        && (context.heightAccessor().isOutsideBuildHeight(assemblyBounds.minY())
            || context.heightAccessor().isOutsideBuildHeight(assemblyBounds.maxY()))) {
      return Optional.empty();
    }
    if (terrainCheck == TerrainCheck.TEMPLATE_SURFACE
        || terrainCheck == TerrainCheck.TEMPLATE_SEABED) {
      if (!TemplateStructureSupport.accepts(
          context, delegate, pieces, terrainCheck == TerrainCheck.TEMPLATE_SEABED))
        return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (protectsDiscoveryFootings()) {
      if (!(context.chunkGenerator() instanceof NoiseBasedChunkGenerator)) return Optional.empty();
      var support = new TemplateStructureSupport(context);
      if (support.acceptsDiscovery(pieces, terrainCheck))
        return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
      if (terrainCheck == TerrainCheck.DISCOVERY_DRY_SHELTER)
        return fitDryShelter(context, stub, builder, pieces, support);
      return Optional.empty();
    }
    Map<Long, NoiseColumn> columns = new HashMap<>();
    if (terrainCheck == TerrainCheck.FOUNDATION_SURFACE) {
      StructureTerrain terrain = new StructureTerrain(context);
      if (!supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)
          || !supportedFoundations(pieces, terrain, 0, 0, 0)
          || !supportedSurfaceFootprint(pieces, 0, 0, 0, terrain))
        return fitSurface(context, stub, builder, pieces, columns, true);
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (embedsUnderground()) return fitAssembly(context, stub, builder, pieces, columns);
    if (terrainCheck == TerrainCheck.FORTIFIED_VILLAGE) {
      if (!supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)
          || !VillageTerrain.connected(context, pieces, builder)) return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (terrainCheck == TerrainCheck.CAMP_SURFACE) {
      StructureTerrain terrain = new StructureTerrain(context);
      if (!supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)
          || !supportedSurfaceFootprint(pieces, 0, 0, 0, terrain)
          || !supportedCamps(context, pieces, terrain)) return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (terrainCheck == TerrainCheck.WETLAND_VILLAGE) {
      if (!supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)
          || !wetlandVillageFootings(pieces, new StructureTerrain(context)))
        return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (terrainCheck == TerrainCheck.GROUNDED_SURFACE || terrainCheck == TerrainCheck.LEVEL_SITE)
      return fitSurface(context, stub, builder, pieces, columns, false);
    if (terrainCheck == TerrainCheck.ANCHORED_BURIED)
      return fitAnchoredBuried(context, stub, builder, pieces, columns);
    if (terrainCheck == TerrainCheck.ANCHORED_COMPLEX) {
      if (!supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)
          || !assemblySupport(context, pieces, 0, 0, 0, new StructureTerrain(context), false))
        return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (terrainCheck == TerrainCheck.WET_RUIN) {
      if (!wetRuin(context, pieces, columns)) return Optional.empty();
      return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
    }
    if (terrainCheck == TerrainCheck.MARINE_SURFACE)
      return supportedMarineSurface(context, pieces.pieces().getFirst(), columns)
          ? Optional.of(new GenerationStub(stub.position(), Either.right(builder)))
          : Optional.empty();
    int rootFloorY = pieces.pieces().getFirst().getBoundingBox().minY();
    boolean surface =
        terrainCheck == TerrainCheck.SURFACE
            || terrainCheck == TerrainCheck.SURFACE_ROOT_FOOTPRINT
            || terrainCheck == TerrainCheck.SURFACE_FOOTPRINT;
    if (surface && !supportedSurfaceRoot(context, pieces.pieces().getFirst(), columns)) {
      return Optional.empty();
    }
    if (terrainCheck == TerrainCheck.SURFACE_ROOT_FOOTPRINT) {
      StructurePiece root = pieces.pieces().getFirst();
      int floor =
          root.getBoundingBox().minY()
              + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
      if (!supportedRootFootprint(
          root.getBoundingBox(), floor, (x, z) -> column(context, x, z, columns)))
        return Optional.empty();
    }
    if (terrainCheck == TerrainCheck.SURFACE_FOOTPRINT
        && !supportedSurfaceFootprint(pieces, 0, 0, 0, new StructureTerrain(context)))
      return Optional.empty();
    for (StructurePiece piece : pieces.pieces()) {
      BoundingBox bounds = piece.getBoundingBox();
      if (surface) {
        // Child roofs, bridges and decorations need not sit on the root's ground plane.
        // Their complete bounds are still checked above.
        continue;
      }
      // Nova's support features may attach inside a room, above its floor. Their
      // exact X/Z must have a natural bed below the root, where the columns stop.
      int floorY =
          piece instanceof PoolElementStructurePiece poolPiece
                  && poolPiece.getElement() instanceof FeaturePoolElement
              ? rootFloorY
              : piece.getBoundingBox().minY();
      if (!supported(context, bounds, floorY, columns)) {
        return Optional.empty();
      }
    }
    // Returning the original lazy consumer would reroll its assembly when generate() asks again.
    return Optional.of(new GenerationStub(stub.position(), Either.right(builder)));
  }

  private static float placementDraw(GenerationContext context) {
    // The native assembly and weighted retry keep their own random streams.
    long seed = RandomSupport.mixStafford13(context.seed() ^ PLACEMENT_CHANCE_SALT);
    long candidate = RandomSupport.mixStafford13(seed ^ context.chunkPos().toLong());
    return (candidate >>> 40) * 0x1.0p-24F;
  }

  private static boolean supportedMarineSurface(
      GenerationContext context, StructurePiece root, Map<Long, NoiseColumn> columns) {
    IslandTerrain terrain = IslandTerrain.from(context.randomState());
    if (terrain == null) return false;
    BoundingBox bounds = root.getBoundingBox();
    BlockPos center = bounds.getCenter();
    IslandLayout.Basin basin = terrain.basin(center.getX(), center.getZ());
    if (basin == null) return false;
    int floor =
        bounds.minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    // The pinned galleon starts three blocks below WORLD_SURFACE_WG. Preserve its
    // draft and native assembly, but require water under its complete rotated hull.
    if (floor < basin.waterline() - 8 || floor > basin.waterline() + 1) return false;
    for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
      for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
        if (!basin.water(x, basin.waterline(), z)) return false;
        NoiseColumn column = column(context, x, z, columns);
        if (!column.getBlock(basin.waterline()).getFluidState().is(FluidTags.WATER)
            || !column.getBlock(floor - 4).getFluidState().is(FluidTags.WATER)) return false;
        for (int y = basin.waterline() + 1; y <= bounds.maxY(); y++)
          if (!column.getBlock(y).isAir()) return false;
        if (z == bounds.maxZ()) break;
      }
      if (x == bounds.maxX()) break;
    }
    return true;
  }

  private static boolean supportedRootFootprint(
      BoundingBox bounds, int floor, BiFunction<Integer, Integer, NoiseColumn> columns) {
    int samples = 0;
    int deepSupport = 0;
    for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
      for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
        NoiseColumn natural = columns.apply(x, z);
        boolean grounded = false;
        for (int depth = 1; depth <= 8; depth++)
          if (solidFloor(natural.getBlock(floor - depth))) {
            grounded = true;
            break;
          }
        if (!grounded) return false;
        samples++;
        if (solidFloor(natural.getBlock(floor - 4))) deepSupport++;
        if (z == bounds.maxZ()) break;
      }
      if (x == bounds.maxX()) break;
    }
    // Authored terraces can bridge small slopes and cave openings, but cannot
    // become a substitute island across empty columns or a predominantly hollow bed.
    return deepSupport * 10 >= samples * 9;
  }

  private static boolean supportedSurfaceRoot(
      GenerationContext context, StructurePiece root, Map<Long, NoiseColumn> columns) {
    int groundY =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece poolPiece
                ? poolPiece.getGroundLevelDelta()
                : 0);
    BlockPos center = root.getBoundingBox().getCenter();
    // Nature's Spirit's coconut village deliberately starts one block above
    // the heightmap. Permit only that bounded gap; a lower island must not
    // count as support for a root suspended far above it.
    int supportY =
        Math.max(
            groundY - SURFACE_START_ALLOWANCE,
            Math.min(
                groundY,
                context
                    .chunkGenerator()
                    .getBaseHeight(
                        center.getX(),
                        center.getZ(),
                        Heightmap.Types.OCEAN_FLOOR_WG,
                        context.heightAccessor(),
                        context.randomState())));
    return supported(
        context,
        new BoundingBox(
            center.getX(), supportY, center.getZ(), center.getX(), supportY, center.getZ()),
        supportY,
        columns);
  }

  private static boolean supportedSurfaceFootprint(
      PiecesContainer pieces, int dx, int dy, int dz, StructureTerrain terrain) {
    StructurePiece root = pieces.pieces().getFirst();
    int rootFloor =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    int totalTested = 0;
    int totalSupported = 0;
    for (StructurePiece piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece pool)
          || pool.getElement() instanceof FeaturePoolElement) continue;
      BoundingBox bounds = piece.getBoundingBox();
      int floor = bounds.minY() + pool.getGroundLevelDelta();
      if (Math.abs(floor - rootFloor) > 3 || bounds.getXSpan() < 8 || bounds.getZSpan() < 8)
        continue;
      int tested = 0;
      int supported = 0;
      for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
        for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
          tested++;
          for (int depth = 1; depth <= 12; depth++) {
            if (terrain.solid(x + dx, floor + dy - depth, z + dz)) {
              supported++;
              break;
            }
          }
          if (z == bounds.maxZ()) break;
        }
        if (x == bounds.maxX()) break;
      }
      if (supported * 3 < tested) return false;
      totalTested += tested;
      totalSupported += supported;
    }
    return totalTested == 0 || totalSupported * 5 >= totalTested * 3;
  }

  private record Foundation(BlockPos position, boolean supported) {}

  private static boolean wetlandVillageFootings(PiecesContainer pieces, StructureTerrain terrain) {
    for (StructurePiece piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece pool)
          || pool.getElement() instanceof FeaturePoolElement) continue;
      var box = piece.getBoundingBox();
      boolean terrainMatching =
          pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
      int top = box.minY() + (terrainMatching ? 2 : -1);
      for (int x = box.minX(); x <= box.maxX(); x++) {
        for (int z = box.minZ(); z <= box.maxZ(); z++) {
          boolean supported = false;
          for (int y = top; y >= box.minY() - WETLAND_STILT_DEPTH; y--) {
            if (terrain.foundationBed(x, y, z)) {
              supported = true;
              break;
            }
          }
          if (!supported) return false;
        }
      }
    }
    return true;
  }

  private static boolean supportedFoundations(
      PiecesContainer pieces, StructureTerrain terrain, int dx, int dy, int dz) {
    long foundations =
        pieces.pieces().stream()
            .filter(
                piece ->
                    piece instanceof PoolElementStructurePiece pool
                        && pool.getElement() instanceof FeaturePoolElement)
            .count();
    if (foundations == 0)
      throw new IllegalStateException("Foundation support requires native feature columns");
    int unsupported = 0;
    var columns = new java.util.ArrayList<Foundation>();
    for (StructurePiece piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece pool)
          || !(pool.getElement() instanceof FeaturePoolElement)) continue;
      BlockPos origin = pool.getPosition().offset(dx, dy, dz);
      boolean supported = false;
      for (int depth = 0; depth <= 12; depth++) {
        if (terrain.foundationBed(origin.getX(), origin.getY() - depth, origin.getZ())) {
          supported = true;
          break;
        }
      }
      // Small slope/cave gaps may remain beneath authored floors; entire wings may not.
      if (!supported && ++unsupported * 20 > foundations) return false;
      columns.add(new Foundation(pool.getPosition(), supported));
    }
    var root = pieces.pieces().getFirst();
    int rootFloor =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    for (var piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece pool)
          || pool.getElement() instanceof FeaturePoolElement) continue;
      var bounds = piece.getBoundingBox();
      if (bounds.minY() > rootFloor || bounds.getXSpan() < 8 || bounds.getZSpan() < 8) continue;
      int tested = 0;
      int supported = 0;
      for (var column : columns) {
        var position = column.position();
        if (position.getX() < bounds.minX()
            || position.getX() > bounds.maxX()
            || position.getZ() < bounds.minZ()
            || position.getZ() > bounds.maxZ()) continue;
        tested++;
        if (column.supported()) supported++;
      }
      if (supported * 10 < tested * 9) return false;
    }
    return true;
  }

  private Optional<GenerationStub> fitDryShelter(
      GenerationContext context,
      GenerationStub stub,
      StructurePiecesBuilder builder,
      PiecesContainer pieces,
      TemplateStructureSupport support) {
    BlockPos anchor = stub.position();
    BoundingBox bounds = builder.getBoundingBox();
    for (int radius = 8; radius <= 24; radius += 8) {
      for (int dx = -radius; dx <= radius; dx += 8) {
        for (int dz = -radius; dz <= radius; dz += 8) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
          int y =
              context
                  .chunkGenerator()
                  .getBaseHeight(
                      anchor.getX() + dx,
                      anchor.getZ() + dz,
                      Heightmap.Types.WORLD_SURFACE_WG,
                      context.heightAccessor(),
                      context.randomState());
          int dy = y - anchor.getY();
          if (Math.abs(dy) > 8
              || context.heightAccessor().isOutsideBuildHeight(bounds.minY() + dy)
              || context.heightAccessor().isOutsideBuildHeight(bounds.maxY() + dy)) continue;
          BlockPos relocated = anchor.offset(dx, dy, dz);
          if (!context
              .validBiome()
              .test(
                  context
                      .biomeSource()
                      .getNoiseBiome(
                          relocated.getX() >> 2,
                          relocated.getY() >> 2,
                          relocated.getZ() >> 2,
                          context.randomState().sampler()))) continue;
          for (StructurePiece piece : pieces.pieces()) movePiece(piece, dx, dy, dz);
          if (support.acceptsDiscovery(pieces, terrainCheck))
            return Optional.of(new GenerationStub(relocated, Either.right(builder)));
          for (StructurePiece piece : pieces.pieces()) movePiece(piece, -dx, -dy, -dz);
        }
      }
    }
    return Optional.empty();
  }

  private Optional<GenerationStub> fitSurface(
      GenerationContext context,
      GenerationStub stub,
      StructurePiecesBuilder builder,
      PiecesContainer pieces,
      Map<Long, NoiseColumn> columns,
      boolean foundations) {
    StructurePiece root = pieces.pieces().getFirst();
    int rootFloor =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    BlockPos center = root.getBoundingBox().getCenter();
    BoundingBox bounds = builder.getBoundingBox();
    StructureTerrain terrain = new StructureTerrain(context);
    int[][] offsets = {
      {0, 0},
      {8, 0},
      {0, 8},
      {-8, 0},
      {0, -8},
      {16, 0},
      {0, 16},
      {-16, 0},
      {0, -16},
      {16, 16},
      {-16, 16},
      {-16, -16},
      {16, -16},
      {32, 0},
      {0, 32},
      {-32, 0},
      {0, -32}
    };
    for (int[] offset : offsets) {
      int dx = offset[0];
      int dz = offset[1];
      int halo = foundations ? 0 : 12;
      if (bounds.minX() + dx - halo < context.chunkPos().getMinBlockX() - 128
          || bounds.maxX() + dx + halo > context.chunkPos().getMaxBlockX() + 128
          || bounds.minZ() + dz - halo < context.chunkPos().getMinBlockZ() - 128
          || bounds.maxZ() + dz + halo > context.chunkPos().getMaxBlockZ() + 128) continue;
      int targetFloor =
          context
              .chunkGenerator()
              .getBaseHeight(
                  center.getX() + dx,
                  center.getZ() + dz,
                  Heightmap.Types.WORLD_SURFACE_WG,
                  context.heightAccessor(),
                  context.randomState());
      int dy = targetFloor - rootFloor;
      if (Math.abs(dy) > 12
          || context.heightAccessor().isOutsideBuildHeight(bounds.minY() + dy)
          || context.heightAccessor().isOutsideBuildHeight(bounds.maxY() + dy)) continue;
      NoiseColumn natural = column(context, center.getX() + dx, center.getZ() + dz, columns);
      if (!solidFloor(natural.getBlock(targetFloor - 1))) continue;
      if (foundations && !supportedFoundations(pieces, terrain, dx, dy, dz)) continue;
      if (terrainCheck == TerrainCheck.LEVEL_SITE) {
        if (!levelSite(bounds.moved(dx, dy, dz), terrain)) continue;
      } else if (!supportedSurfaceFootprint(pieces, dx, dy, dz, terrain)) continue;
      BlockPos target = stub.position().offset(dx, dy, dz);
      if (!context
          .validBiome()
          .test(
              context
                  .biomeSource()
                  .getNoiseBiome(
                      target.getX() >> 2,
                      target.getY() >> 2,
                      target.getZ() >> 2,
                      context.randomState().sampler()))) continue;
      for (StructurePiece piece : pieces.pieces()) movePiece(piece, dx, dy, dz);
      return Optional.of(
          new GenerationStub(stub.position().offset(dx, dy, dz), Either.right(builder)));
    }
    return Optional.empty();
  }

  // These rigid templates replace their entire ground layer, including the yard.
  private static boolean levelSite(BoundingBox box, StructureTerrain terrain) {
    int base = box.minY();
    for (int x = box.minX() - 1; x <= box.maxX() + 1; x++) {
      for (int z = box.minZ() - 1; z <= box.maxZ() + 1; z++) {
        if (!terrain.solid(x, base - 2, z)) return false;
        for (int y = base + 2; y <= box.maxY() + 2; y++) if (terrain.solid(x, y, z)) return false;
      }
    }
    return true;
  }

  private static boolean supportedCamps(
      GenerationContext context, PiecesContainer pieces, StructureTerrain terrain) {
    var root = pieces.pieces().getFirst();
    int rootFloor =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    // Moving the assembly would shift the rigid props independently of projected terrain.
    for (var piece : pieces.pieces()) {
      if (!(piece instanceof PoolElementStructurePiece camp)
          || camp.getElement().getProjection() != StructureTemplatePool.Projection.TERRAIN_MATCHING)
        continue;
      BoundingBox bounds = camp.getBoundingBox();
      int floor = bounds.minY() + camp.getGroundLevelDelta();
      if (Math.abs(floor - rootFloor) > CAMP_RELIEF) return false;
      for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
        for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
          int height =
              context
                  .chunkGenerator()
                  .getBaseHeight(
                      x,
                      z,
                      Heightmap.Types.WORLD_SURFACE_WG,
                      context.heightAccessor(),
                      context.randomState());
          if (Math.abs(height - rootFloor) > CAMP_RELIEF
              || Math.abs(height - floor) > CAMP_RELIEF
              || !terrain.solid(x, height - 1, z)) return false;
          if (z == bounds.maxZ()) break;
        }
        if (x == bounds.maxX()) break;
      }
    }
    return true;
  }

  private static Optional<GenerationStub> fitAnchoredBuried(
      GenerationContext context,
      GenerationStub stub,
      StructurePiecesBuilder builder,
      PiecesContainer pieces,
      Map<Long, NoiseColumn> columns) {
    StructurePiece root = pieces.pieces().getFirst();
    int rootFloor =
        root.getBoundingBox().minY()
            + (root instanceof PoolElementStructurePiece pool ? pool.getGroundLevelDelta() : 0);
    BlockPos center = root.getBoundingBox().getCenter();
    BoundingBox bounds = builder.getBoundingBox();
    StructureTerrain terrain = new StructureTerrain(context);
    // The entrance and its overlapping stair shaft remain open. Only the shared
    // exterior roof below the entrance contributes to underground burial.
    List<BlockPos> roof =
        exteriorRoof(pieces).stream()
            .filter(position -> position.getY() < root.getBoundingBox().minY())
            .toList();
    if (roof.isEmpty()) return Optional.empty();
    // Wide assemblies may fit only near the edge of their native reference window.
    for (int radius = 0; radius <= 128; radius += 8) {
      for (int dx = -radius; dx <= radius; dx += 8) {
        for (int dz = -radius; dz <= radius; dz += 8) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
          if (bounds.minX() + dx < context.chunkPos().getMinBlockX() - 128
              || bounds.maxX() + dx > context.chunkPos().getMaxBlockX() + 128
              || bounds.minZ() + dz < context.chunkPos().getMinBlockZ() - 128
              || bounds.maxZ() + dz > context.chunkPos().getMaxBlockZ() + 128) continue;
          int targetFloor =
              context
                  .chunkGenerator()
                  .getBaseHeight(
                      center.getX() + dx,
                      center.getZ() + dz,
                      Heightmap.Types.WORLD_SURFACE_WG,
                      context.heightAccessor(),
                      context.randomState());
          int dy = targetFloor - rootFloor;
          if (Math.abs(dy) > 12
              || context.heightAccessor().isOutsideBuildHeight(bounds.minY() + dy)
              || context.heightAccessor().isOutsideBuildHeight(bounds.maxY() + dy)) continue;
          NoiseColumn natural = column(context, center.getX() + dx, center.getZ() + dz, columns);
          if (!solidFloor(natural.getBlock(targetFloor - 1))
              || !solidFloor(natural.getBlock(targetFloor - 4))
              || !assemblySupport(context, pieces, dx, dy, dz, terrain, true)
              || !buriedRoof(roof, dx, dy, dz, terrain)) continue;
          BlockPos target = stub.position().offset(dx, dy, dz);
          if (!context
              .validBiome()
              .test(
                  context
                      .biomeSource()
                      .getNoiseBiome(
                          target.getX() >> 2,
                          target.getY() >> 2,
                          target.getZ() >> 2,
                          context.randomState().sampler()))) continue;
          for (StructurePiece piece : pieces.pieces()) movePiece(piece, dx, dy, dz);
          return Optional.of(new GenerationStub(target, Either.right(builder)));
        }
      }
    }
    return Optional.empty();
  }

  @Override
  public BoundingBox adjustBoundingBox(BoundingBox bounds) {
    return needsCavern() ? bounds.inflatedBy(12) : super.adjustBoundingBox(bounds);
  }

  private int referenceHalo() {
    if (needsCavern()) return 12;
    // Carvers in a neighboring chunk must see the start even outside the room itself.
    return protectsArena() ? ARENA_SHELL_DEPTH : 0;
  }

  public boolean needsCavern() {
    return terrainCheck == TerrainCheck.CAVERN || terrainCheck == TerrainCheck.CABIN_CAVERN;
  }

  public CityCavern cavern(List<BoundingBox> bounds) {
    return new CityCavern(bounds, terrainCheck == TerrainCheck.CABIN_CAVERN);
  }

  public boolean protectsArena() {
    return terrainCheck == TerrainCheck.BURIED_ARENA;
  }

  public boolean protectsRoomFloors() {
    // Rigid camps and outposts also need the natural floor preserved through CARVERS.
    return terrainCheck == TerrainCheck.BURIED_ROOMS || terrainCheck == TerrainCheck.LEVEL_SITE;
  }

  public boolean protectsDiscoveryFootings() {
    return terrainCheck == TerrainCheck.DISCOVERY_SURFACE
        || terrainCheck == TerrainCheck.DISCOVERY_SHELTER
        || terrainCheck == TerrainCheck.DISCOVERY_SNOW_SHELTER
        || terrainCheck == TerrainCheck.DISCOVERY_DRY_SHELTER;
  }

  public static boolean hasLargeRoomFloor(StructurePiece piece) {
    BoundingBox bounds = piece.getBoundingBox();
    return bounds.getXSpan() >= 8 && bounds.getZSpan() >= 8 && bounds.getYSpan() >= 5;
  }

  public static boolean isSaltArena(StructurePiece piece) {
    return piece instanceof PoolElementStructurePiece pool
        && pool.getElement() instanceof SinglePoolElement single
        && single.template.left().filter(SALT_ARENA::equals).isPresent();
  }

  private Optional<GenerationStub> fitAssembly(
      GenerationContext context,
      GenerationStub stub,
      StructurePiecesBuilder builder,
      PiecesContainer pieces,
      Map<Long, NoiseColumn> columns) {
    Optional<StructurePiece> core =
        terrainCheck == TerrainCheck.PORTAL_ENCLOSED
            ? pieces.pieces().stream()
                .filter(piece -> piece instanceof StrongholdPieces.PortalRoom)
                .findFirst()
            : Optional.of(pieces.pieces().getFirst());
    if (core.isEmpty()) return Optional.empty();
    StructureTerrain terrain = new StructureTerrain(context);
    BoundingBox coreBounds = core.orElseThrow().getBoundingBox();
    BoundingBox bounds = builder.getBoundingBox();
    List<BlockPos> roof =
        terrainCheck == TerrainCheck.BURIED_COMPLEX
                || terrainCheck == TerrainCheck.BURIED_ROOMS
                || protectsArena()
            ? exteriorRoof(pieces)
            : List.of();
    List<BlockPos> floors =
        terrainCheck == TerrainCheck.BURIED_ROOMS ? exteriorRoomFloors(pieces) : List.of();
    List<BoundingBox> arenas =
        protectsArena()
            ? pieces.pieces().stream()
                .filter(SupportedStructure::isSaltArena)
                .map(StructurePiece::getBoundingBox)
                .toList()
            : List.of();
    int halo = referenceHalo();
    int[][] offsets = {
      {0, 0},
      {16, 0},
      {0, 16},
      {-16, 0},
      {0, -16},
      {16, 16},
      {-16, 16},
      {-16, -16},
      {16, -16},
      {32, 0},
      {0, 32},
      {-32, 0},
      {0, -32}
    };
    for (int[] horizontal : offsets) {
      int dx = horizontal[0];
      int dz = horizontal[1];
      // Native structure references look only eight chunks around their owning start.
      if (bounds.minX() + dx - halo < context.chunkPos().getMinBlockX() - 128
          || bounds.maxX() + dx + halo > context.chunkPos().getMaxBlockX() + 128
          || bounds.minZ() + dz - halo < context.chunkPos().getMinBlockZ() - 128
          || bounds.maxZ() + dz + halo > context.chunkPos().getMaxBlockZ() + 128) continue;
      BlockPos center = coreBounds.getCenter().offset(dx, 0, dz);
      NoiseColumn coreColumn = column(context, center.getX(), center.getZ(), columns);
      int lowest = context.heightAccessor().getMinBuildHeight() + 5 - bounds.minY();
      int highest =
          context.heightAccessor().getMaxBuildHeight() - (needsCavern() ? 20 : 2) - bounds.maxY();
      for (int offset = highest; offset >= lowest; offset -= SAMPLE_STEP) {
        int floor = coreBounds.minY() + offset;
        if (!solidFloor(coreColumn.getBlock(floor - 1))
            || !solidFloor(coreColumn.getBlock(floor - 4))) continue;
        if (!roof.isEmpty() && !buriedRoof(roof, dx, offset, dz, terrain)) continue;
        if (!assemblySupport(context, pieces, dx, offset, dz, terrain, true)) continue;
        if (!supportedRoomFloors(floors, dx, offset, dz, terrain)
            || !seatedArenas(arenas, dx, offset, dz, terrain)) continue;
        if (terrainCheck == TerrainCheck.ENCLOSED_FLOOR
            && !continuousFloor(coreBounds, dx, offset, dz, terrain)) continue;
        if (terrainCheck == TerrainCheck.RUINS_ENCLOSED
            && !suitableRuinSlabs(pieces, dx, offset, dz, terrain)) continue;
        if (needsCavern()
            && !cavernRoof(
                pieces, dx, offset, dz, terrain, IslandTerrain.from(context.randomState())))
          continue;
        for (StructurePiece piece : pieces.pieces()) {
          movePiece(piece, dx, offset, dz);
          if (terrainCheck == TerrainCheck.PORTAL_ENCLOSED
              && piece instanceof StrongholdPieces.StrongholdPiece)
            ((CompleteStrongholdPiece) piece).aeroscapesReimagine$completeShell();
        }
        return Optional.of(
            new GenerationStub(stub.position().offset(dx, offset, dz), Either.right(builder)));
      }
    }
    return Optional.empty();
  }

  private static List<BlockPos> exteriorRoomFloors(PiecesContainer pieces) {
    var floor = new java.util.LinkedHashSet<BlockPos>();
    for (StructurePiece piece : pieces.pieces()) {
      if (!hasLargeRoomFloor(piece)) continue;
      BoundingBox bounds = piece.getBoundingBox();
      for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
        for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
          var below = new BlockPos(x, bounds.minY() - 1, z);
          if (pieces.pieces().stream().noneMatch(other -> other.getBoundingBox().isInside(below)))
            floor.add(below);
          if (z == bounds.maxZ()) break;
        }
        if (x == bounds.maxX()) break;
      }
    }
    return List.copyOf(floor);
  }

  private static boolean supportedRoomFloors(
      List<BlockPos> floors, int dx, int dy, int dz, StructureTerrain terrain) {
    for (BlockPos point : floors) {
      int x = point.getX() + dx;
      int y = point.getY() + dy;
      int z = point.getZ() + dz;
      if (!terrain.solid(x, y, z) || !terrain.solid(x, y - 3, z)) return false;
    }
    return true;
  }

  private static boolean seatedArenas(
      List<BoundingBox> arenas, int dx, int dy, int dz, StructureTerrain terrain) {
    for (BoundingBox arena : arenas) {
      int minX = arena.minX() + dx;
      int maxX = arena.maxX() + dx;
      int minY = arena.minY() + dy;
      int maxY = arena.maxY() + dy;
      int minZ = arena.minZ() + dz;
      int maxZ = arena.maxZ() + dz;
      for (int margin = 1; margin <= ARENA_SHELL_DEPTH; margin++) {
        for (int x = minX; x <= maxX; x++) {
          for (int z = minZ; z <= maxZ; z++) {
            if (!terrain.solid(x, minY - margin, z) || !terrain.solid(x, maxY + margin, z))
              return false;
          }
        }
        for (int y = minY; y <= maxY; y++) {
          for (int x = minX; x <= maxX; x++) {
            if (!terrain.solid(x, y, minZ - margin) || !terrain.solid(x, y, maxZ + margin))
              return false;
          }
          for (int z = minZ; z <= maxZ; z++) {
            if (!terrain.solid(minX - margin, y, z) || !terrain.solid(maxX + margin, y, z))
              return false;
          }
        }
      }
    }
    return true;
  }

  private static boolean continuousFloor(
      BoundingBox bounds, int dx, int dy, int dz, StructureTerrain terrain) {
    int y = bounds.minY() + dy - 1;
    for (int x = bounds.minX() + dx; x <= bounds.maxX() + dx; x++)
      for (int z = bounds.minZ() + dz; z <= bounds.maxZ() + dz; z++) {
        if (!terrain.solid(x, y, z)) return false;
      }
    return true;
  }

  private static boolean suitableRuinSlabs(
      PiecesContainer pieces, int dx, int dy, int dz, StructureTerrain terrain) {
    StructurePiece root = pieces.pieces().getFirst();
    for (StructurePiece piece : pieces.pieces()) {
      BoundingBox bounds = piece.getBoundingBox();
      // The forgotten ruins' rigid river and house templates include level stone slabs.
      if (bounds.getXSpan() < 8 || bounds.getZSpan() < 8) continue;
      int floor = bounds.minY() + dy;
      int unsupported = 0;
      int open = 0;
      for (int ix = 0; ix < 3; ix++) {
        for (int iz = 0; iz < 3; iz++) {
          int x = bounds.minX() + (bounds.getXSpan() - 1) * ix / 2 + dx;
          int z = bounds.minZ() + (bounds.getZSpan() - 1) * iz / 2 + dz;
          if (!terrain.solid(x, floor - 1, z)
              && !terrain.solid(x, floor - 2, z)
              && ++unsupported > 1) return false;
          if (!terrain.solid(x, floor + 1, z) && !terrain.solid(x, floor + 2, z)) open++;
        }
      }
      // The templates omit open space, so their floor can be grounded while the paths
      // and even the central landmark remain completely entombed in natural stone.
      if (open < (piece == root ? 3 : 1)) return false;
    }
    return true;
  }

  private boolean cavernRoof(
      PiecesContainer pieces,
      int dx,
      int dy,
      int dz,
      StructureTerrain terrain,
      IslandTerrain islands) {
    var shifted =
        pieces.pieces().stream().map(piece -> piece.getBoundingBox().moved(dx, dy, dz)).toList();
    CityCavern cavern = cavern(shifted);
    if (terrainCheck == TerrainCheck.CABIN_CAVERN) {
      var room = shifted.getFirst();
      for (int x = room.minX() - 3; x <= room.maxX() + 3; x++) {
        for (int z = room.minZ() - 3; z <= room.maxZ() + 3; z++) {
          if (!terrain.solid(x, room.minY() - 1, z)
              || !terrain.solid(x, room.maxY() + 6, z)
              || !terrain.solid(x, room.maxY() + 8, z)) return false;
        }
      }
    }
    int tested = 0;
    int covered = 0;
    for (int index = 0; index < shifted.size(); index++) {
      StructurePiece piece = pieces.pieces().get(index);
      if (piece instanceof PoolElementStructurePiece pool
          && pool.getElement() instanceof FeaturePoolElement) continue;
      BlockPos center = shifted.get(index).getCenter();
      int roof = (int) Math.ceil(cavern.ceiling(center.getX(), center.getZ()));
      boolean solid =
          terrain.solid(center.getX(), roof + 2, center.getZ())
              && terrain.solid(center.getX(), roof + 6, center.getZ());
      if (tested == 0 && !solid) return false;
      tested++;
      if (solid) covered++;
    }
    if (tested == 0 || covered * 5 < tested * 3) return false;
    return islands == null
        || cavernSeparatesBasins(
            cavern, BoundingBox.encapsulatingBoxes(shifted).orElseThrow().inflatedBy(12), islands);
  }

  private static boolean cavernSeparatesBasins(
      CityCavern cavern, BoundingBox bounds, IslandTerrain islands) {
    // Template AIR bypasses aquifers. Check every affected column of either local fluid liner.
    for (int cellX = Math.floorDiv(bounds.minX(), 1024);
        cellX <= Math.floorDiv(bounds.maxX(), 1024);
        cellX++) {
      for (int cellZ = Math.floorDiv(bounds.minZ(), 1024);
          cellZ <= Math.floorDiv(bounds.maxZ(), 1024);
          cellZ++) {
        var column = islands.column(cellX * 1024 + 512, cellZ * 1024 + 512);
        for (var basin : new IslandLayout.Basin[] {column.basin(), column.lavaIsland()}) {
          if (basin == null) continue;
          int extentX = (int) Math.ceil(basin.radiusX() * 1.56 + 45);
          int extentZ = (int) Math.ceil(basin.radiusZ() * 1.56 + 45);
          for (int x = Math.max(bounds.minX(), basin.centerX() - extentX);
              x <= Math.min(bounds.maxX(), basin.centerX() + extentX);
              x++) {
            for (int z = Math.max(bounds.minZ(), basin.centerZ() - extentZ);
                z <= Math.min(bounds.maxZ(), basin.centerZ() + extentZ);
                z++) {
              if (!cavern.separatesBasin(basin, x, z)) return false;
            }
          }
        }
      }
    }
    return true;
  }

  private static List<BlockPos> exteriorRoof(PiecesContainer pieces) {
    Map<Long, BlockPos> roof = new HashMap<>();
    for (StructurePiece piece : pieces.pieces()) {
      if (piece instanceof PoolElementStructurePiece pool
          && pool.getElement() instanceof FeaturePoolElement) continue;
      BoundingBox bounds = piece.getBoundingBox();
      // One shared four-block grid weights large rooms by area, rather than
      // counting tiny decorations as nine samples each. Only the highest roof
      // at each X/Z is external; floors and stacked-room interiors are separate.
      for (int x = Math.floorDiv(bounds.minX() + SAMPLE_STEP - 1, SAMPLE_STEP) * SAMPLE_STEP;
          x <= bounds.maxX();
          x += SAMPLE_STEP)
        for (int z = Math.floorDiv(bounds.minZ() + SAMPLE_STEP - 1, SAMPLE_STEP) * SAMPLE_STEP;
            z <= bounds.maxZ();
            z += SAMPLE_STEP) {
          long key = ChunkPos.asLong(x, z);
          BlockPos prior = roof.get(key);
          if (prior == null || prior.getY() < bounds.maxY())
            roof.put(key, new BlockPos(x, bounds.maxY(), z));
        }
    }
    return List.copyOf(roof.values());
  }

  private static boolean buriedRoof(
      List<BlockPos> roof, int dx, int dy, int dz, StructureTerrain terrain) {
    int covered = 0;
    int remaining = roof.size();
    for (BlockPos point : roof) {
      if (terrain.solid(point.getX() + dx, point.getY() + dy + 2, point.getZ() + dz)
          && terrain.solid(point.getX() + dx, point.getY() + dy + 6, point.getZ() + dz)) covered++;
      remaining--;
      if ((covered + remaining) * 4 < roof.size() * 3) return false;
    }
    return covered * 4 >= roof.size() * 3;
  }

  static void movePiece(StructurePiece piece, int dx, int dy, int dz) {
    piece.move(dx, dy, dz);
    // Native move() leaves jigsaw terrain junctions at their former coordinates.
    if (piece instanceof PoolElementStructurePiece pool)
      pool.getJunctions()
          .replaceAll(
              junction ->
                  new net.minecraft.world.level.levelgen.structure.pools.JigsawJunction(
                      junction.getSourceX() + dx,
                      junction.getSourceGroundY() + dy,
                      junction.getSourceZ() + dz,
                      junction.getDeltaY(),
                      junction.getDestProjection()));
  }

  private static boolean assemblySupport(
      GenerationContext context,
      PiecesContainer pieces,
      int dx,
      int dy,
      int dz,
      StructureTerrain terrain,
      boolean underground) {
    int tested = 0;
    int supported = 0;
    int covered = 0;
    for (StructurePiece piece : pieces.pieces()) {
      if (piece instanceof PoolElementStructurePiece pool
          && pool.getElement() instanceof FeaturePoolElement) continue;
      BoundingBox bounds = piece.getBoundingBox();
      int pieceTested = 0;
      int pieceSupported = 0;
      for (int ix = 0; ix < 3; ix++)
        for (int iz = 0; iz < 3; iz++) {
          int x = bounds.minX() + (bounds.getXSpan() - 1) * ix / 2 + dx;
          int z = bounds.minZ() + (bounds.getZSpan() - 1) * iz / 2 + dz;

          int floor = bounds.minY() + dy;
          // A room stacked above another room need not have natural stone in that room.
          boolean internal = false;
          for (StructurePiece other : pieces.pieces()) {
            if (other == piece) continue;
            BoundingBox below = other.getBoundingBox();
            if (below.isInside(new BlockPos(x - dx, bounds.minY() - 1, z - dz))) {
              internal = true;
              break;
            }
          }
          if (internal) continue;
          tested++;
          pieceTested++;
          boolean floorSupport = false;
          for (int depth = 1; depth <= 5; depth++)
            if (terrain.solid(x, floor - depth, z)) {
              floorSupport = true;
              break;
            }
          if (floorSupport) {
            supported++;
            pieceSupported++;
          }
          if (terrain.solid(x, bounds.maxY() + dy + 2, z)) covered++;
        }
      if (bounds.getXSpan() >= 8
          && bounds.getZSpan() >= 8
          && pieceTested > 0
          && pieceSupported * 3 < pieceTested) return false;
    }
    return tested > 0 && supported * 5 >= tested * 3 && (!underground || covered * 5 >= tested * 2);
  }

  private static boolean wetRuin(
      GenerationContext context, PiecesContainer pieces, Map<Long, NoiseColumn> columns) {
    IslandTerrain terrain = IslandTerrain.from(context.randomState());
    if (terrain == null) return false;
    int wet = 0;
    int tested = 0;
    for (StructurePiece piece : pieces.pieces()) {
      if (piece instanceof PoolElementStructurePiece pool
          && pool.getElement() instanceof FeaturePoolElement) continue;
      BoundingBox bounds = piece.getBoundingBox();
      BlockPos center = bounds.getCenter();
      IslandLayout.Basin basin = terrain.basin(center.getX(), center.getZ());
      if (basin == null || bounds.maxY() > basin.waterline() + 8) return false;
      tested++;
      NoiseColumn natural = column(context, center.getX(), center.getZ(), columns);
      // Native conduit children attach below their ground plane, inside the seabed.
      // Verify the surrounding ocean water, not air/water inside an unplaced room.
      if (natural.getBlock(basin.waterline() - 1).getFluidState().is(FluidTags.WATER)) wet++;
    }
    return tested > 0 && wet * 4 >= tested * 3;
  }

  private static boolean supported(
      GenerationContext context, BoundingBox bounds, int floorY, Map<Long, NoiseColumn> columns) {
    int upperY = floorY - 1;
    int lowerY = floorY - 4;
    if (context.heightAccessor().isOutsideBuildHeight(lowerY)
        || context.heightAccessor().isOutsideBuildHeight(bounds.maxY())) {
      return false;
    }
    return solidPlane(context, bounds, upperY, columns)
        && solidPlane(context, bounds, lowerY, columns);
  }

  private static boolean solidPlane(
      GenerationContext context, BoundingBox bounds, int y, Map<Long, NoiseColumn> columns) {
    // Every actual rotated piece contributes its own rectangle. Always include both edges,
    // even when its width or depth is not divisible by the sampling step.
    for (int x = bounds.minX(); ; x = Math.min(x + SAMPLE_STEP, bounds.maxX())) {
      for (int z = bounds.minZ(); ; z = Math.min(z + SAMPLE_STEP, bounds.maxZ())) {
        // Pack block X/Z as two integers; this does not convert them to chunk coordinates.
        NoiseColumn column = column(context, x, z, columns);
        if (!solidFloor(column.getBlock(y))) {
          return false;
        }
        if (z == bounds.maxZ()) {
          break;
        }
      }
      if (x == bounds.maxX()) {
        break;
      }
    }
    return true;
  }

  private static NoiseColumn column(
      GenerationContext context, int x, int z, Map<Long, NoiseColumn> columns) {
    long key = ChunkPos.asLong(x, z);
    NoiseColumn column = columns.get(key);
    if (column == null) {
      column =
          context
              .chunkGenerator()
              .getBaseColumn(x, z, context.heightAccessor(), context.randomState());
      columns.put(key, column);
    }
    return column;
  }

  private static boolean solidFloor(BlockState state) {
    return state.getFluidState().isEmpty()
        && Block.isFaceFull(
            state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), Direction.UP);
  }

  @Override
  public void afterPlace(
      WorldGenLevel level,
      StructureManager structureManager,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox bounds,
      ChunkPos chunk,
      PiecesContainer pieces) {
    delegate.afterPlace(level, structureManager, generator, random, bounds, chunk, pieces);
    if (terrainCheck == TerrainCheck.LEVEL_SITE) {
      for (var piece : pieces.pieces()) supportLowSpots(level, bounds, piece.getBoundingBox());
    }
  }

  // Lush cave patches can cross chunk borders after the cabin's surface_structures step.
  static void finishCabins(WorldGenRegion level, ChunkAccess chunk) {
    for (var entry : chunk.getAllReferences().entrySet()) {
      if (!(entry.getKey() instanceof SupportedStructure structure)
          || structure.terrainCheck != TerrainCheck.CABIN_CAVERN) continue;
      for (long key : entry.getValue()) {
        var origin = new ChunkPos(key);
        var source = level.getChunk(origin.x, origin.z, ChunkStatus.STRUCTURE_STARTS, false);
        if (source == null) continue;
        var start = source.getStartForStructure(structure);
        if (start == null || !start.isValid()) continue;
        finishCabin(level, chunk.getPos(), start.getPieces().getFirst().getBoundingBox());
      }
    }
  }

  private static void finishCabin(WorldGenRegion level, ChunkPos chunk, BoundingBox room) {
    for (int x = Math.max(room.minX() - 1, chunk.getMinBlockX());
        x <= Math.min(room.maxX() + 1, chunk.getMaxBlockX());
        x++) {
      for (int z = Math.max(room.minZ() - 1, chunk.getMinBlockZ());
          z <= Math.min(room.maxZ() + 1, chunk.getMaxBlockZ());
          z++) {
        var feet = new BlockPos(x, room.minY(), z);
        var ground = feet.below();
        var floor = level.getBlockState(ground);
        if (!floor.hasBlockEntity() && !solidFloor(floor))
          level.setBlock(ground, Blocks.CLAY.defaultBlockState(), Block.UPDATE_CLIENTS);
        boolean inside = room.isInside(feet);
        // Clear entire plant stems so cutting the route cannot leave floating leaves or vines.
        for (int y = room.minY(); y <= room.maxY() + 4; y++) {
          var point = new BlockPos(x, y, z);
          var state = level.getBlockState(point);
          if (state.isAir() || state.hasBlockEntity()) continue;
          boolean overRoof = inside && y > room.maxY() && y <= room.maxY() + 2;
          boolean approach = !inside && y <= room.minY() + 1;
          if (overRoof
              || (approach
                  && !state.is(Blocks.MOSS_CARPET)
                  && (!state.getFluidState().isEmpty()
                      || !state.getCollisionShape(level, point).isEmpty()))
              || state.is(Blocks.BIG_DRIPLEAF)
              || state.is(Blocks.BIG_DRIPLEAF_STEM)
              || state.is(Blocks.SMALL_DRIPLEAF)
              || (inside && state.is(BlockTags.CAVE_VINES)))
            level.setBlock(point, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
      }
    }
  }

  // A gentle slope may leave a one-block step over the protected natural bed.
  private static void supportLowSpots(WorldGenLevel level, BoundingBox chunk, BoundingBox site) {
    int y = site.minY() - 1;
    for (int x = Math.max(site.minX(), chunk.minX());
        x <= Math.min(site.maxX(), chunk.maxX());
        x++) {
      for (int z = Math.max(site.minZ(), chunk.minZ());
          z <= Math.min(site.maxZ(), chunk.maxZ());
          z++) {
        BlockPos gap = new BlockPos(x, y, z);
        if (!level.isEmptyBlock(gap) || level.isEmptyBlock(gap.above())) continue;
        BlockState bed = level.getBlockState(gap.below());
        if (!solidFloor(bed)) continue;
        Block block =
            bed.is(BlockTags.SAND) || bed.is(Blocks.SANDSTONE) ? Blocks.SANDSTONE : Blocks.DIRT;
        level.setBlock(gap, block.defaultBlockState(), Block.UPDATE_CLIENTS);
      }
    }
  }

  @Override
  public StructureType<?> type() {
    return TYPE.get();
  }
}
