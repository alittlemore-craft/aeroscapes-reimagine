package dev.aeroscapes.mixin;

import java.util.Arrays;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "org.betterx.wover.generator.impl.preset.PresetRegistryImpl", remap = false)
abstract class WoverIslandPresetTagsMixin {
  @Unique
  private static final ResourceLocation AEROSCAPES_ISLAND = ResourceLocation.parse("wover:normal");

  @Unique
  private static final ResourceLocation AEROSCAPES_FLAT = ResourceLocation.parse("wover:superflat");

  @ModifyArg(
      method =
          "bootstrapWorldPresetTags(Lorg/betterx/wover/tag/api/event/context/TagBootstrapContext;)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lorg/betterx/wover/tag/api/event/context/TagBootstrapContext;add(Lnet/minecraft/tags/TagKey;[Lnet/minecraft/resources/ResourceKey;)V"),
      index = 1)
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static ResourceKey<?>[] aeroscapes$supportedPresets(ResourceKey<?>[] presets) {
    return Arrays.stream(presets)
        .filter(
            preset ->
                preset.location().equals(AEROSCAPES_ISLAND)
                    || preset.location().equals(AEROSCAPES_FLAT))
        .toArray(ResourceKey<?>[]::new);
  }
}
