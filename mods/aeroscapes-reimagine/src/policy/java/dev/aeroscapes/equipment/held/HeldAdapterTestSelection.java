package dev.aeroscapes.equipment.held;

import io.github.alittlemorecraft.held_models.HeldModelsConfig.Category;
import io.github.alittlemorecraft.held_models.HeldModelsMod;
import io.github.alittlemorecraft.held_models.ItemModelResources;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.loading.LoadingModList;

final class HeldAdapterTestSelection {
  private HeldAdapterTestSelection() {}

  static void initialize() {
    LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  static void enable(String... ids) {
    var enabled =
        Arrays.stream(ids)
            .map(ResourceLocation::parse)
            .collect(
                Collectors.toUnmodifiableMap(
                    id -> id, ignored -> Category.INSTRUMENTS_AND_OTHER_ITEMS));
    HeldModelsMod.registerPackItems(packs -> enabled, () -> true);
    var location =
        new PackLocationInfo(
            "mod/held_models:models", Component.empty(), PackSource.BUILT_IN, Optional.empty());
    ItemModelResources.prepare(
        PackType.CLIENT_RESOURCES, List.of(new PathPackResources(location, Path.of("."))));
  }
}
