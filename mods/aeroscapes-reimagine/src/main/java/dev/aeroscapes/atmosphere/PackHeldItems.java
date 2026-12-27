package dev.aeroscapes.atmosphere;

import io.github.alittlemorecraft.held_models.HeldModelsConfig.Category;
import io.github.alittlemorecraft.held_models.HeldModelsMod;
import io.github.alittlemorecraft.held_models.ItemModelResources;
import io.github.alittlemorecraft.held_models.ProviderItems;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;

final class PackHeldItems {
  private static final String MODELS = "file/aeroscapes-reimagine-refined-compat";
  private static final String ATMOSPHERE = "file/aeroscapes-reimagine-atmosphere";
  private static final String ID = "aeroscapes_reimagine";

  private PackHeldItems() {}

  static Map<ResourceLocation, Category> discover(List<PackResources> packs) {
    var items = new HashMap<ResourceLocation, Category>();
    for (var path : List.of("field_repair_kit", "identity_seal", "knotted_thread", "poison_dart")) {
      var item = ResourceLocation.fromNamespaceAndPath(ID, path);
      if (BuiltInRegistries.ITEM.containsKey(item)) {
        items.put(
            item,
            path.equals("poison_dart")
                ? Category.WEAPONS_AND_AMMUNITION
                : Category.INSTRUMENTS_AND_OTHER_ITEMS);
      }
    }
    return items;
  }

  static List<PackResources> select(List<PackResources> packs) {
    boolean hasLeaves =
        packs.stream().anyMatch(pack -> NetherLeafSprites.BETTER_LEAVES.equals(pack.packId()));
    return packs.stream()
        .map(
            pack ->
                switch (pack.packId()) {
                  case MODELS -> ItemModelResources.selectModels(pack, PackHeldItems::hiddenModel);
                  case ATMOSPHERE ->
                      ItemModelResources.hideResources(
                          pack,
                          id ->
                              hiddenModel(id)
                                  || !hasLeaves && NetherLeafSprites.isSupportedBlockstate(id));
                  default -> pack;
                })
        .toList();
  }

  private static boolean hiddenModel(ResourceLocation resource) {
    if (resource.getNamespace().equals("minecraft")) {
      // Retained generator inputs must not replace vanilla when the built-in models are off.
      if (resource.getPath().equals("atlases/blocks.json")) return true;
      if (resource.getPath().equals("models/item/tooting_goat_horn.json"))
        return !HeldModelsMod.isEnabled(ResourceLocation.withDefaultNamespace("goat_horn"));
    } else if (!resource.getNamespace().equals(ID)) return false;
    var item = ProviderItems.modelOwner(resource, BuiltInRegistries.ITEM::containsKey);
    return item != null && !HeldModelsMod.isEnabled(item);
  }
}
