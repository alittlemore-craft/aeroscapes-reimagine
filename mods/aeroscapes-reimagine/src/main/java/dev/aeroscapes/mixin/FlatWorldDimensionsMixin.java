package dev.aeroscapes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.aeroscapes.worldgen.IslandTerrain;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldDimensions.class)
abstract class FlatWorldDimensionsMixin {
  @Shadow
  public abstract ChunkGenerator overworld();

  // During creation and reload, bake normally prefers the island datapack over the selected stem.
  @ModifyExpressionValue(
      method = "lambda$bake$5",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/core/Registry;getOptional(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private Optional<LevelStem> aeroscapes$keepFlatOverworld(
      Optional<LevelStem> override, @Local(argsOnly = true) ResourceKey<LevelStem> dimension) {
    if (dimension.equals(LevelStem.OVERWORLD)
        && overworld() instanceof FlatLevelSource
        && override.isPresent()
        && override.get().generator() instanceof NoiseBasedChunkGenerator noise
        && IslandTerrain.supports(noise)) {
      return Optional.empty();
    }
    return override;
  }
}
