package io.github.alittlemorecraft.held_models;

import io.github.alittlemorecraft.held_models.HeldModelsConfig.Category;
import io.github.alittlemorecraft.held_models.HeldModelsConfig.Choice;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

public final class ItemModelResourcesTest {
  private static final ResourceLocation COMPASS = ResourceLocation.withDefaultNamespace("compass");
  private static final ResourceLocation BOW = ResourceLocation.withDefaultNamespace("bow");
  private static final ResourceLocation COPPER_BUCKET =
      ResourceLocation.parse("provider:copper_bucket");
  private static final ResourceLocation ABSENT_BUCKET =
      ResourceLocation.parse("provider:bronze_bucket");
  private static final String COMPASS_FRAME = "minecraft:models/item/compass_18.json";
  private static final String UNRELATED = "minecraft:sounds.json";
  private static final String REFINED_PICKAXE = "minecraft:items/iron_pickaxe.json";
  private static final String REFINED_TOTEM = "minecraft:models/item/held_totem.json";

  private ItemModelResourcesTest() {}

  public static void main(String[] arguments) throws IOException {
    var master = new AtomicBoolean(true);
    HeldModelsMod.registerPackItems(packs -> Map.of(COPPER_BUCKET, Category.BUCKETS), master::get);
    for (boolean enabled : new boolean[] {true, false, true}) {
      master.set(enabled);
      resources(enabled, true);
    }
    resources(false, false);
    woodenEquipment();
    verifyPreferences();
    System.out.println("Held Models resource layering, category exceptions and lifecycle passed");
  }

  public static PackResources refinedToolsFixture() {
    return new MemoryPack(
        "file/Refined Tools 3.0.zip", Map.of(REFINED_PICKAXE, "refined", REFINED_TOTEM, "refined"));
  }

  private static void resources(boolean enabled, boolean withRefinedTools) throws IOException {
    var builtIn =
        new MemoryPack(
            "mod/held_models:models", Map.of(COMPASS_FRAME, "held", UNRELATED, "untouched"));
    var provider = new MemoryPack("provider", Map.of(COMPASS_FRAME, "native"));
    var refined = (MemoryPack) refinedToolsFixture();
    List<PackResources> packs =
        withRefinedTools ? List.of(provider, refined, builtIn) : List.of(provider, builtIn);
    require(
        ItemModelResources.prepare(PackType.SERVER_DATA, packs) == packs,
        "Server data remains untouched");
    var selected = ItemModelResources.prepare(PackType.CLIENT_RESOURCES, packs);
    require(
        ItemModelResources.refinedToolsActive() == withRefinedTools,
        "Recognize the active upstream resource pack");
    require(ItemModelResources.enabled() == enabled, "Apply master on a full client reload");
    require(ItemModelResources.active(COMPASS) == enabled, "Compass geometry follows master");
    require(ItemModelResources.active(COPPER_BUCKET) == enabled, "Pack geometry follows master");
    require(
        HeldModelsConfig.supportedItems().containsKey(COPPER_BUCKET), "Pack item remains editable");
    try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, selected)) {
      require(
          manager
              .listPacks()
              .map(PackResources::packId)
              .toList()
              .equals(packs.stream().map(PackResources::packId).toList()),
          "Preserve pack order");
      var frame = ResourceLocation.parse(COMPASS_FRAME);
      require(
          manager.getResource(ResourceLocation.parse(REFINED_PICKAXE)).isPresent() == enabled,
          "Expose the upstream model definition only when models are active");
      require(
          read(manager, frame).equals(enabled ? "held" : "native"),
          "Resolve compass state from the underlying pack when disabled");
      require(
          manager.listResourceStacks("models", frame::equals).get(frame).size()
              == (enabled ? 2 : 1),
          "Discovery agrees with direct lookup");
      require(
          read(manager, ResourceLocation.parse(UNRELATED)).equals("untouched"),
          "Preserve unrelated assets");
    }
    require(provider.closes == 1 && builtIn.closes == 1, "Close original packs exactly once");
    require(refined.closes == (withRefinedTools ? 1 : 0), "Close the upstream pack exactly once");
  }

  private static void woodenEquipment() throws IOException {
    var tools =
        List.of("wooden_axe", "wooden_hoe", "wooden_pickaxe", "wooden_shovel", "wooden_sword");
    var models = new HashMap<String, String>();
    var definitions = new HashMap<String, String>();
    definitions.put(REFINED_PICKAXE, "refined");
    definitions.put(REFINED_TOTEM, "refined");
    for (String tool : tools) {
      models.put("minecraft:models/item/" + tool + ".json", "held");
      definitions.put("minecraft:items/" + tool + ".json", "refined");
    }
    for (boolean enabled : List.of(true, false)) {
      HeldModelsMod.registerPackItems(packs -> Map.of(), () -> enabled);
      var selected =
          ItemModelResources.prepare(
              PackType.CLIENT_RESOURCES,
              List.of(
                  new MemoryPack("file/Refined Tools 3.0.zip", definitions),
                  new MemoryPack("mod/held_models:models", models)));
      try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, selected)) {
        var listed = manager.listResources("items", id -> true);
        for (String tool : tools) {
          var definition = ResourceLocation.withDefaultNamespace("items/" + tool + ".json");
          var model = ResourceLocation.withDefaultNamespace("models/item/" + tool + ".json");
          require(
              manager.getResource(definition).isEmpty() && !listed.containsKey(definition),
              "A Refined Tools definition would override the hand model for " + tool);
          require(manager.getResource(model).isPresent() == enabled, "Toggle " + tool);
          require(
              HeldModelsConfig.supportedItems().get(ResourceLocation.withDefaultNamespace(tool))
                  == (tool.equals("wooden_sword")
                      ? Category.WEAPONS_AND_AMMUNITION
                      : Category.TOOLS),
              "Keep the original setting for " + tool);
        }
        require(
            listed.containsKey(ResourceLocation.parse(REFINED_PICKAXE)) == enabled,
            "Keep the iron pickaxe on Refined Tools");
      }
    }
  }

  private static void verifyPreferences() {
    var before =
        HeldModelsConfig.Preferences.defaults()
            .withItem(BOW, Category.WEAPONS_AND_AMMUNITION, Choice.OFF)
            .withItem(COPPER_BUCKET, Category.BUCKETS, Choice.OFF)
            .withItem(ABSENT_BUCKET, Category.BUCKETS, Choice.OFF);
    var all = before.withAll(Category.BUCKETS, true);
    require(
        all.enabled(COPPER_BUCKET, Category.BUCKETS),
        "Same-default bulk action applies to all buckets");
    require(
        all.choice(ABSENT_BUCKET) == Choice.USE_CATEGORY,
        "Bulk action clears absent provider exceptions");
    require(all.choice(BOW) == Choice.OFF, "Bulk action preserves other categories");
    require(
        all.restoreCategory(Category.BUCKETS, before).equals(before),
        "Undo restores the category and its item exceptions");
    var one =
        all.withAll(Category.WEAPONS_AND_AMMUNITION, false)
            .withItem(BOW, Category.WEAPONS_AND_AMMUNITION, Choice.ON);
    require(
        one.enabled(BOW, Category.WEAPONS_AND_AMMUNITION),
        "Enabled item overrides a disabled category");
  }

  private static String read(MultiPackResourceManager manager, ResourceLocation id)
      throws IOException {
    try (var stream = manager.getResource(id).orElseThrow().open()) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static final class MemoryPack extends AbstractPackResources {
    private final Map<ResourceLocation, String> resources;
    private int closes;

    private MemoryPack(String id, Map<String, String> resources) {
      super(new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty()));
      this.resources = new java.util.LinkedHashMap<>();
      resources.forEach((key, value) -> this.resources.put(ResourceLocation.parse(key), value));
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
      return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
      String content = resources.get(id);
      return content == null
          ? null
          : () -> new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
      resources.forEach(
          (id, value) -> {
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(path))
              output.accept(id, getResource(type, id));
          });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
      var namespaces = new HashSet<String>();
      resources.keySet().forEach(id -> namespaces.add(id.getNamespace()));
      return namespaces;
    }

    @Override
    public void close() {
      closes++;
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
