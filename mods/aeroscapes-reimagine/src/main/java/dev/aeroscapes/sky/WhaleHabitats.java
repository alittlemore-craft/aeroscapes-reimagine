package dev.aeroscapes.sky;

import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

/** Bounded inspection of already loaded columns; an encounter never requests terrain. */
public final class WhaleHabitats {
  private static final int NETHER_HABITAT_DEPTH = 32;
  private static final ResourceKey<Biome> FLOODED_DELTAS =
      ResourceKey.create(Registries.BIOME, ResourceLocation.parse("betternether:flooded_deltas"));

  private WhaleHabitats() {}

  public static WhaleVariant at(ServerLevel level, BlockPos position) {
    return at(level, position, null);
  }

  /**
   * Selects the form from the ground below the whale. Over open void, where no ground lies below,
   * the ground the encountering player stands on supplies the habitat instead of the void biome.
   */
  public static WhaleVariant at(ServerLevel level, BlockPos position, BlockPos fallbackGround) {
    if (level.dimension() == Level.END) {
      var form = endAt(level, position, null);
      return form == null ? WhaleVariant.STONE : form;
    }
    if (!level.isLoaded(position)) return WhaleVariant.STONE;
    var surface = surfaceBelow(level, position);
    if (surface == null && fallbackGround != null && level.isLoaded(fallbackGround)) {
      var ground = level.getBlockState(fallbackGround);
      if (ground.canOcclude() || !ground.getFluidState().isEmpty()) surface = fallbackGround;
    }
    if (surface != null && lavaLake(level, surface)) return WhaleVariant.LAVA;
    if (position.getY() >= 320) return WhaleVariant.CLOUD;
    // High open sky is cold; over ground the biome below decides, so high islands keep their forms.
    if (position.getY() >= 256 && surface == null) return WhaleVariant.SNOW;
    var habitat = surface == null ? position : surface;
    var biome = level.getBiome(habitat);
    var form = WhaleVariant.forBiome(biome);
    if (form != null && !form.isEndForm() && !form.isNetherForm() && form.available(level))
      return form;
    var biomeId = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
    var state = level.getBlockState(habitat);
    var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    if (blockId.contains("basalt") || biomeId.contains("basalt")) return WhaleVariant.BASALT;
    if (blockId.contains("dripstone") || biomeId.contains("dripstone"))
      return WhaleVariant.DRIPSTONE;
    if (blockId.contains("chalk") && WhaleVariant.CHALK.available(level)) return WhaleVariant.CHALK;
    if (blockId.contains("granite") || biomeId.contains("granite")) return WhaleVariant.GRANITE;
    if (biomeId.contains("mushroom")
        || state.is(Blocks.MYCELIUM)
        || state.is(Blocks.RED_MUSHROOM_BLOCK)
        || state.is(Blocks.BROWN_MUSHROOM_BLOCK)) return WhaleVariant.FUNGAL;
    if (biome.is(BiomeTags.IS_OCEAN)) return WhaleVariant.REEF;
    if (biome.value().coldEnoughToSnow(habitat)) return WhaleVariant.SNOW;
    if (biome.is(BiomeTags.IS_BADLANDS) || biome.value().getBaseTemperature() >= 1.5F)
      return WhaleVariant.SANDSTONE;
    if (position.getY() < 32 || biomeId.contains("lush")) return WhaleVariant.MOSS;
    if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_JUNGLE)) return WhaleVariant.ROOTED;
    return WhaleVariant.STONE;
  }

  /** An outer island supplies its habitat even when a candidate is over its open edge. */
  public static @Nullable WhaleVariant endAt(
      ServerLevel level, BlockPos position, @Nullable BlockPos observer) {
    if (!level.isLoaded(position)) return null;
    var surface = surfaceBelow(level, position);
    if (surface == null && observer != null) {
      var ground = observer.below();
      if (!level.isLoaded(ground)) return null;
      surface = level.getBlockState(ground).canOcclude() ? ground : surfaceBelow(level, observer);
    }
    if (surface == null) return null;
    var form = WhaleVariant.forBiome(level.getBiome(surface));
    return form != null && form.isEndForm() && form.available(level) ? form : null;
  }

  /** The uninterrupted air column connects a Nether encounter to the habitat below it. */
  public static @Nullable WhaleVariant netherAt(ServerLevel level, BlockPos position) {
    int bottom = Math.max(level.getMinBuildHeight(), position.getY() - NETHER_HABITAT_DEPTH);
    if (position.getY() >= netherRoof(level) || !level.isLoaded(position)) return null;
    var cursor = position.mutable();
    for (; cursor.getY() >= bottom; cursor.move(0, -1, 0)) {
      var state = level.getBlockState(cursor);
      if (state.isAir()) continue;
      if (state.getFluidState().is(FluidTags.LAVA) && lavaLake(level, cursor))
        return WhaleVariant.LAVA;
      var biome = level.getBiome(cursor);
      var form = WhaleVariant.forBiome(biome);
      if (form != null && form.isNetherForm() && form.available(level)) return form;
      if (state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT)) return WhaleVariant.BASALT;
      if (state.is(Blocks.BLACKSTONE)
          && (biome.is(Biomes.BASALT_DELTAS) || biome.is(FLOODED_DELTAS)))
        return WhaleVariant.BASALT;
      return null;
    }
    return null;
  }

  static int netherRoof(ServerLevel level) {
    return level.getMinBuildHeight() + level.dimensionType().logicalHeight();
  }

  private static BlockPos surfaceBelow(ServerLevel level, BlockPos position) {
    var cursor = position.mutable().move(0, -8, 0);
    int bottom = Math.max(level.getMinBuildHeight(), position.getY() - 192);
    for (; cursor.getY() >= bottom; cursor.move(0, -1, 0)) {
      if (!level.isLoaded(cursor)) return null;
      var state = level.getBlockState(cursor);
      if (state.canOcclude() || !state.getFluidState().isEmpty()) return cursor.immutable();
    }
    return null;
  }

  public static boolean lavaLake(ServerLevel level, BlockPos center) {
    for (int x = -2; x <= 2; x++) {
      for (int z = -2; z <= 2; z++) {
        var position = center.offset(x, 0, z);
        if (!level.isLoaded(position)) return false;
        var fluid = level.getFluidState(position);
        if (!fluid.is(FluidTags.LAVA) || !fluid.isSource()) return false;
        if (!level.getBlockState(position.above()).isAir()) return false;
      }
    }
    return true;
  }
}
