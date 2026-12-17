package dev.aeroscapes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Properties;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.server.dedicated.Settings;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(DedicatedServerProperties.class)
abstract class FlatServerPresetMixin extends Settings<DedicatedServerProperties> {
  protected FlatServerPresetMixin(Properties properties) {
    super(properties);
  }

  // Run after WoVer forces the default. Preserve vanilla parsing of custom generator-settings.
  @ModifyArg(
      method = "<init>",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/server/dedicated/DedicatedServerProperties$WorldDimensionData;<init>(Lcom/google/gson/JsonObject;Ljava/lang/String;)V"),
      index = 1,
      order = 1100)
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private String aeroscapes$explicitFlatPreset(String defaultPreset) {
    return switch (properties.getProperty("level-type", "")) {
      case "flat", "minecraft:flat", "wover:superflat" ->
          "{}".equals(properties.getProperty("generator-settings"))
              ? "wover:superflat"
              : "minecraft:flat";
      default -> defaultPreset;
    };
  }

  @ModifyReturnValue(method = "createDimensions", at = @At("RETURN"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private WorldDimensions aeroscapes$keepBetterXDimensions(
      WorldDimensions selected, RegistryAccess registries) {
    if (!(selected.overworld() instanceof FlatLevelSource flat)) return selected;
    var preset =
        registries
            .registryOrThrow(Registries.WORLD_PRESET)
            .get(ResourceLocation.parse("wover:superflat"));
    return preset == null
        ? selected
        : preset.createWorldDimensions().replaceOverworldGenerator(registries, flat);
  }
}
