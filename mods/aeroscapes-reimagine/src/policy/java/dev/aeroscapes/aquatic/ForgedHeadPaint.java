package dev.aeroscapes.aquatic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Separates the blade, socket and end grain so a glint never wraps around a joint. */
enum ForgedHeadPaint {
  TERMINITE(0x004649, 0x00675f, 0x009889, 0x18c8b5, 0x6ff5df, 0xdcfffd),
  RUBY(0x460018, 0x77001e, 0xaa001f, 0xdb052a, 0xff5478, 0xffb3bf),
  FLAME(0x07162f, 0x0a293d, 0x06445a, 0x02627a, 0x0096aa, 0x4eb9d4),
  CINCINNASITE_GOLD(0x753517, 0xa64f15, 0xd68016, 0xffac20, 0xffca56, 0xffe998),
  CINCINNASITE_CYAN(0x044641, 0x00675a, 0x00957c, 0x1fc99d, 0x4cfbd5, 0xb6fff2);

  private static final String TEXTURE = "aeroscapes_reimagine:item/equipment/forge_";
  private final int[] colors;

  ForgedHeadPaint(int... colors) {
    this.colors = colors;
  }

  private enum Tile {
    FLANK,
    EDGE,
    SHADOW,
    TOP,
    SOCKET,
    END
  }

  static void addResources(Path assets, Map<Path, byte[]> output) throws IOException {
    Path dir = assets.resolve("aeroscapes_reimagine/textures/item/equipment");
    for (var paint : values()) {
      var image = new BufferedImage(16, 32, BufferedImage.TYPE_INT_RGB);
      for (Tile tile : Tile.values())
        for (int x = 0; x < 8; x++)
          for (int y = 0; y < 8; y++)
            image.setRGB(
                tile.ordinal() % 2 * 8 + x,
                tile.ordinal() / 2 * 8 + y,
                paint.colors[paint.shade(tile, x, y)]);
      output.put(
          dir.resolve("forge_" + paint.name().toLowerCase(Locale.ROOT) + ".png"),
          EquipmentModels.png(image));
    }
    output.put(dir.resolve("forge_cincinnasite_blade.png"), EquipmentModels.png(inlay(false)));
    output.put(dir.resolve("forge_cincinnasite_spine.png"), EquipmentModels.png(inlay(true)));
  }

  private int shade(Tile tile, int x, int y) {
    if (this == CINCINNASITE_GOLD || this == CINCINNASITE_CYAN) {
      int sum = x + y;
      int rim = Math.min(Math.min(x, 7 - x), Math.min(y, 7 - y));
      return switch (tile) {
        case FLANK -> sum < 6 ? 2 : sum < 9 ? 4 : sum < 12 ? 3 : 1;
        case EDGE -> x < 2 ? 5 : sum < 8 ? 3 : 4;
        case SHADOW -> x > y ? 2 : 1;
        case TOP -> sum > 7 ? 3 : 4;
        case SOCKET, END -> rim == 0 ? 0 : rim == 1 ? 3 : sum < 7 ? 5 : 4;
      };
    }
    if (this == RUBY && (tile == Tile.FLANK || tile == Tile.SOCKET))
      return x >= 1 && x <= 2 && y >= 1 && y <= 2 ? 5 : y < 3 ? 3 : y < 6 ? 2 : 1;
    if ((tile == Tile.SOCKET || tile == Tile.END) && y >= 1 && y < 4 && x >= 2 && x < 4) return 5;
    int base = y == 7 ? 1 : y >= 5 ? 2 : y == 0 ? 4 : 3;
    return switch (tile) {
      case FLANK -> base + (x + y >= 6 && x + y < 9 && y < 5 ? 1 : 0);
      case EDGE -> y < 5 ? 4 : 3;
      case SHADOW -> y > 2 ? 1 : 2;
      case TOP -> x + y > 3 && x + y < 9 ? 4 : 3;
      case SOCKET -> y > 2 ? base - 1 : 3;
      case END -> x == 0 || x == 7 || y == 0 || y == 7 ? 3 : 4;
    };
  }

  private static BufferedImage inlay(boolean sword) {
    var image = new BufferedImage(sword ? 8 : 16, 16, BufferedImage.TYPE_INT_RGB);
    for (int i = 0; i < image.getWidth(); i++) {
      for (int j = 0; j < image.getHeight(); j++) {
        boolean gold;
        int shade;
        if (sword) {
          int width = j >= 12 ? 3 : 2;
          gold = j > 0 && i >= 4 - width && i < 4 + width;
          shade = (i + j) % 11 < 2 ? 5 : i <= 3 ? 4 : i < 7 ? 3 : 2;
        } else {
          int x = (2 * i + 1) * 10 / 32, y = (2 * j + 1) * 7 / 32;
          int d = Math.min(x, 9 - x);
          gold = y >= 3 && d >= 1 || y >= 2 && d >= 3;
          int sum = x + y;
          if (gold) shade = sum == 6 || sum == 7 ? 5 : x < 5 ? 3 : x < 7 ? 4 : 2;
          else shade = sum == 3 || sum == 4 ? 5 : sum < 8 ? 4 : 3;
        }
        image.setRGB(i, j, (gold ? CINCINNASITE_GOLD : CINCINNASITE_CYAN).colors[shade]);
      }
    }
    return image;
  }

  static boolean apply(String item, JsonObject mesh) {
    ForgedHeadPaint metal;
    if (item.startsWith("terminite_")) metal = TERMINITE;
    else if (item.startsWith("nether_ruby_") || item.startsWith("flaming_ruby_")) metal = RUBY;
    else if (item.startsWith("cincinnasite_") && item.endsWith("_diamond"))
      metal = CINCINNASITE_GOLD;
    else return false;
    ForgedHeadPaint edge =
        item.startsWith("flaming_")
            ? FLAME
            : metal == CINCINNASITE_GOLD ? CINCINNASITE_CYAN : metal;
    var textures = mesh.getAsJsonObject("textures");
    textures.addProperty("metal", TEXTURE + metal.name().toLowerCase(Locale.ROOT));
    if (textures.has("edge"))
      textures.addProperty("edge", TEXTURE + edge.name().toLowerCase(Locale.ROOT));
    String base = item.replace("_diamond", "");
    String kind = base.substring(base.lastIndexOf('_') + 1);
    if (metal == CINCINNASITE_GOLD && (kind.equals("shovel") || kind.equals("sword")))
      textures.addProperty(
          "inlay", TEXTURE + (kind.equals("shovel") ? "cincinnasite_blade" : "cincinnasite_spine"));
    var elements = mesh.getAsJsonArray("elements");
    for (int index = 0; index < elements.size(); index++) {
      var part = elements.get(index).getAsJsonObject();
      var faces = part.getAsJsonObject("faces");
      String key = faces.getAsJsonObject("south").get("texture").getAsString();
      if (!key.equals("#edge") && !key.equals("#metal")) continue;
      for (var entry : faces.entrySet())
        metal.map(
            kind,
            index,
            part,
            entry.getKey(),
            entry.getValue().getAsJsonObject(),
            key.equals("#edge"));
    }
    return true;
  }

  private void map(
      String kind, int piece, JsonObject part, String side, JsonObject face, boolean edge) {
    boolean broad = side.equals("north") || side.equals("south");
    boolean end = side.equals("east") || side.equals("west");
    boolean reverse = side.equals("north") || side.equals("east");
    boolean upgraded = this == CINCINNASITE_GOLD;
    Tile tile = side.equals("up") ? Tile.TOP : side.equals("down") ? Tile.SHADOW : Tile.FLANK;
    if (kind.equals("hammer")) {
      if (piece == 2 || piece == 4 || piece == 5) tile = Tile.SHADOW;
      if (piece >= 6) tile = end ? Tile.END : Tile.EDGE;
    } else if (this == RUBY && piece <= 2) {
      tile = broad ? Tile.SOCKET : side.equals("up") ? Tile.TOP : Tile.SHADOW;
    } else if (upgraded
        && broad
        && (kind.equals("shovel") && piece == 3 || kind.equals("sword") && piece == 5)) {
      face.addProperty("texture", "#inlay");
      coordinates(face, reverse, 0, 0, 16, 16);
      return;
    } else {
      var from = part.getAsJsonArray("from");
      switch (kind) {
        case "pickaxe" -> {
          if (part.getAsJsonArray("to").get(0).getAsDouble() < 2.5
              || from.get(0).getAsDouble() > 13.5) tile = Tile.EDGE;
          else if (upgraded && (piece == 3 || piece == 5)) face.addProperty("texture", "#metal");
        }
        case "sword" -> {
          if (piece >= 6) tile = Tile.EDGE;
          if (piece == 5 && this == RUBY && broad) {
            coordinates(face, reverse, 0, 0, 8, 3);
            return;
          }
        }
        case "axe" -> {
          if (edge && upgraded && piece == 5) {
            if (end) face.addProperty("texture", "#metal");
          } else if (edge) tile = Tile.EDGE;
          if (upgraded && piece == 2) {
            if (broad) {
              face.addProperty("texture", "#edge");
              tile = Tile.SOCKET;
            } else if (!side.equals("east")) tile = Tile.EDGE;
          }
        }
        case "shovel", "hoe" -> {
          if (edge && (from.get(2).getAsDouble() > 15 || from.get(1).getAsDouble() > 22))
            tile = Tile.EDGE;
          else if (upgraded && kind.equals("hoe") && edge && end)
            face.addProperty("texture", "#metal");
          if (upgraded && kind.equals("hoe") && piece == 1) face.addProperty("texture", "#edge");
        }
        default -> throw new IllegalArgumentException(kind);
      }
      if (this == TERMINITE && piece == 1 && broad) tile = Tile.SOCKET;
    }
    coordinates(face, reverse, tile.ordinal() % 2 * 8, tile.ordinal() / 2 * 4, 8, 4);
  }

  private static void coordinates(JsonObject face, boolean reverse, int x, int y, int w, int h) {
    JsonArray uv = new JsonArray();
    uv.add(reverse ? x + w : x);
    uv.add(y);
    uv.add(reverse ? x : x + w);
    uv.add(y + h);
    face.add("uv", uv);
  }
}
