package dev.aeroscapes.aquatic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Share Held Models brush geometry and poses while retaining the three archaeology materials. */
final class ArchaeologyBrushModels {
  private static final String NAMESPACE = "aeroscapes_reimagine:item/brush_palettes/";
  private static final List<String> TIERS = List.of("iron", "diamond", "netherite");

  private ArchaeologyBrushModels() {}

  static boolean supports(String id) {
    return TIERS.stream()
        .anyMatch(
            tier -> {
              String root = "betterarcheology:" + tier + "_brush";
              return id.equals(root) || id.startsWith(root + "_brushing_");
            });
  }

  static JsonObject model(String id) {
    String[] state = id.substring("betterarcheology:".length()).split("_brush(?:_brushing)?", 2);
    String suffix = state.length == 2 ? state[1] : "";
    String tier = state[0];
    JsonObject model = new JsonObject();
    model.addProperty("parent", "held_models:item/utility/brush" + suffix);
    model.addProperty("loader", "neoforge:obj");
    model.addProperty("model", "held_models:models/item/utility/brush.obj");
    model.addProperty("automatic_culling", false);
    model.addProperty("emissive_ambient", false);
    model.addProperty("flip_v", false);
    model.addProperty("mtl_override", "aeroscapes_reimagine:models/item/brush/" + tier + ".mtl");
    JsonObject textures = new JsonObject();
    textures.addProperty("particle", sprite(tier));
    model.add("textures", textures);
    return model;
  }

  private static String sprite(String tier) {
    return "held_models:item/utility_aeroscapes_" + tier;
  }

  static void addPalettes(Path assets, Map<Path, byte[]> output, JsonArray atlas)
      throws IOException {
    // Two wood and two copper fields share one utility atlas. Leave bristle colors intact.
    int[] key = {
      0x43291D, 0x603A22, 0x86512C, 0xAB7137, 0xD59C58,
      0x40251D, 0x633122, 0x89402A, 0xB25432, 0xDA8053,
      0x80341E, 0xB44827, 0xE26438, 0xFF9560, 0xFFC394,
      0x963C20, 0xC95932, 0xEC7647, 0xFFAA78, 0xFFD8AB
    };
    int[][] colors = {
      {
        0x1A0D00, 0x3B1E00, 0x472400, 0x542C00, 0x6B3700,
        0x585858, 0x727272, 0xA8A8A8, 0xD8D8D8, 0xFFFFFF
      },
      {
        0x07080E, 0x141623, 0x1B1D2E, 0x2B2D43, 0x363852,
        0x156F64, 0x20C5B5, 0x4AEDD9, 0xA1FBE8, 0xD5FFF6
      },
      {
        0x231012, 0x2F2122, 0x4A2940, 0x603432, 0x734543,
        0x684E1E, 0xA67A15, 0xE9B115, 0xF5DB52, 0xFDFF76
      }
    };
    JsonObject source = new JsonObject();
    source.addProperty("type", "minecraft:paletted_permutations");
    JsonArray textures = new JsonArray();
    textures.add("held_models:item/utility");
    source.add("textures", textures);
    source.addProperty("palette_key", writePalette(assets, output, "key", key));
    JsonObject permutations = new JsonObject();
    for (int index = 0; index < TIERS.size(); index++) {
      String tier = TIERS.get(index);
      int[] palette = new int[key.length];
      for (int i = 0; i < palette.length; i++) palette[i] = colors[index][i / 10 * 5 + i % 5];
      permutations.addProperty("aeroscapes_" + tier, writePalette(assets, output, tier, palette));
      EquipmentModels.text(
          output,
          assets.resolve("aeroscapes_reimagine/models/item/brush/" + tier + ".mtl"),
          "newmtl utility\nKa 0 0 0\nKd 1 1 1\nmap_Kd " + sprite(tier) + "\n");
    }
    source.add("permutations", permutations);
    atlas.add(source);
  }

  private static String writePalette(
      Path assets, Map<Path, byte[]> output, String name, int[] colors) throws IOException {
    BufferedImage image = new BufferedImage(colors.length, 1, BufferedImage.TYPE_INT_ARGB);
    for (int index = 0; index < colors.length; index++)
      image.setRGB(index, 0, 0xFF000000 | colors[index]);
    String id = NAMESPACE + name;
    output.put(assets.resolve(id.replace(":", "/textures/") + ".png"), EquipmentModels.png(image));
    return id;
  }
}
