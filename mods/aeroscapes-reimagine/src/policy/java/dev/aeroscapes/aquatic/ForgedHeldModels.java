package dev.aeroscapes.aquatic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.joml.Vector3f;

/** Hand geometry for BetterEnd and BetterNether tools and forging hammers. */
final class ForgedHeldModels {
  private static final List<String> HANDS = IronHeldMesh.HANDS;
  private static final String WOOD = "minecraft:block/stripped_spruce_log";

  private ForgedHeldModels() {}

  static void addResources(Path assets, Map<Path, byte[]> output) throws IOException {
    for (String metal : List.of("thallasium", "terminite", "aeternium")) {
      boolean aeternium = metal.equals("aeternium");
      String block = "betterend:block/" + metal + "_block";
      String shaft = aeternium ? "minecraft:block/stripped_acacia_log" : WOOD;
      for (String kind : List.of("axe", "pickaxe", "hoe", "shovel", "sword")) {
        add(assets, output, metal + "_" + kind, tool(kind, block, block, shaft));
      }
    }
    add(assets, output, "thallasium_hammer", hammer("betterend:block/thallasium_block", false));
    add(assets, output, "terminite_hammer", hammer("betterend:block/terminite_block", false));
    add(assets, output, "aeternium_hammer", hammer("betterend:block/aeternium_block", true));
    for (String metal : List.of("iron", "golden", "diamond", "netherite")) {
      String block = metal.equals("golden") ? "gold" : metal;
      add(assets, output, metal + "_hammer", hammer("minecraft:block/" + block + "_block", false));
    }
    addNether(assets, output);
    ForgedHeadPaint.addResources(assets, output);
    for (var finish : Finish.values()) {
      output.put(
          assets.resolve("aeroscapes_reimagine/textures/item/equipment/" + finish.tile() + ".png"),
          finish.paint());
    }
    var cultist =
        tool(
            "axe",
            "minecraft:block/raw_gold_block",
            "minecraft:block/gold_block",
            "minecraft:block/stripped_dark_oak_log");
    var parts = cultist.getAsJsonArray("elements");
    edge(parts, 6.98, 1.35, 6.99, 9.02, 2.12, 9.01);
    edge(parts, 6.96, 10.4, 7.0, 9.04, 11.2, 9.0);
    add(assets, output, "luminous_nether", "gold_cultist_axe", cultist);
  }

  private static void addNether(Path assets, Map<Path, byte[]> output) throws IOException {
    String gold = "betternether:block/cincinnasite_forged";
    String ruby = "betternether:block/nether_ruby_block";
    String diamond = "minecraft:block/diamond_block";
    String dark = "minecraft:block/dark_prismarine";
    String shaft = "minecraft:block/blue_terracotta";
    for (String kind : List.of("axe", "pickaxe", "hoe", "shovel", "sword")) {
      add(assets, output, "betternether", "cincinnasite_" + kind, tool(kind, gold, gold, shaft));
      add(
          assets,
          output,
          "betternether",
          "cincinnasite_" + kind + "_diamond",
          tool(kind, gold, diamond, shaft));
      add(assets, output, "betternether", "nether_ruby_" + kind, tool(kind, ruby, ruby, shaft));
      add(assets, output, "betternether", "flaming_ruby_" + kind, tool(kind, ruby, dark, shaft));
    }
    add(assets, output, "betternether", "cincinnasite_shears", shears());
    output.put(
        assets.resolve("betternether/textures/item/equipment/cincinnasite_shears.png"),
        shearsTexture());
  }

  private static void add(Path assets, Map<Path, byte[]> output, String item, JsonObject mesh) {
    add(assets, output, "betterend", item, mesh);
  }

  static void add(
      Path assets,
      Map<Path, byte[]> output,
      String namespace,
      String item,
      JsonObject mesh,
      String... additionalContexts) {
    if (namespace.equals("betterend") || namespace.equals("betternether")) {
      if (!ForgedHeadPaint.apply(item, mesh)) Finish.apply(item, mesh);
    }
    Path root = assets.resolve(namespace);
    String held = "item/equipment/held/" + item;
    EquipmentModels.text(output, root.resolve("models/" + held + ".json"), mesh.toString());
    var contexts = new JsonArray();
    HANDS.forEach(contexts::add);
    for (String context : additionalContexts) contexts.add(context);
    var selected = new JsonObject();
    selected.add("when", contexts);
    selected.add("model", model(namespace, held));
    var cases = new JsonArray();
    cases.add(selected);
    var dispatch = new JsonObject();
    dispatch.addProperty("type", "minecraft:select");
    dispatch.addProperty("property", "minecraft:display_context");
    dispatch.add("cases", cases);
    dispatch.add("fallback", model(namespace, "item/" + item));
    var definition = new JsonObject();
    definition.add("model", dispatch);
    EquipmentModels.text(
        output, root.resolve("modefite_items_override/" + item + ".json"), definition.toString());
  }

  private static JsonObject model(String namespace, String path) {
    var model = new JsonObject();
    model.addProperty("type", "minecraft:model");
    model.addProperty("model", namespace + ":" + path);
    return model;
  }

  private enum Finish {
    AETERNIUM(0x11201f, 0x253937, 0x647b78, 0x94a7a4, 0xc8cecd, 0xe6f0eb),
    THALLASIUM(0x21495e, 0x326481, 0x378099, 0x54b0bf, 0x89ddd5, 0xcff9e2),
    CINCINNASITE(0x673416, 0x9a5418, 0xd08718, 0xfba616, 0xffbf52, 0xffdf95),
    IRON(0x43404a, 0x686473, 0x93919a, 0xbcbac1, 0xe0dfe5, 0xffffff),
    GOLDEN(0x824614, 0xad6620, 0xdd9623, 0xf7be29, 0xffe64e, 0xfff7ae),
    DIAMOND(0x104a51, 0x116568, 0x1b9696, 0x31c8c6, 0x66e7de, 0xc5fff8),
    NETHERITE(0x211b20, 0x30272c, 0x443a3b, 0x564749, 0x716164, 0x99868a);

    private final int[] tones;

    Finish(int... tones) {
      this.tones = tones;
    }

    String tile() {
      return "forge_" + name().toLowerCase(java.util.Locale.ROOT);
    }

    // Four strips share the same pixel scale across the head, bevel, collar and end face.
    byte[] paint() throws IOException {
      var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
      for (int y = 0; y < 16; y++) {
        for (int x = 0; x < 16; x++) {
          int glint = Math.floorMod(x + y, 9);
          int tone =
              switch (y / 4) {
                case 0 -> glint < 2 ? 4 : glint < 6 ? 3 : 2;
                case 1 -> glint == 6 ? 4 : 5;
                case 2 -> glint < 4 ? 0 : 1;
                default -> y == 12 || y == 15 ? 2 : glint < 3 ? 5 : 4;
              };
          if (this == CINCINNASITE && y < 4) {
            tone =
                switch (x % 8) {
                  case 0, 7 -> 2;
                  case 1, 6 -> y == 2 ? 3 : 4;
                  default -> y == 1 || y == 2 ? 3 : 4;
                };
          }
          image.setRGB(x, y, 0xff000000 | tones[tone]);
        }
      }
      var bytes = new ByteArrayOutputStream();
      ImageIO.write(image, "PNG", bytes);
      return bytes.toByteArray();
    }

    static void apply(String item, JsonObject model) {
      var textures = model.getAsJsonObject("textures");
      if (!textures.has("metal") || item.endsWith("_diamond")) return;
      boolean hammer = item.endsWith("_hammer");
      for (var finish : values()) {
        if (!item.startsWith(finish.name().toLowerCase(java.util.Locale.ROOT) + "_")) continue;
        String path = "aeroscapes_reimagine:item/equipment/" + finish.tile();
        textures.addProperty("metal", path);
        if (textures.has("edge")) textures.addProperty("edge", path);
        var elements = model.getAsJsonArray("elements");
        boolean swordGuard = item.equals("aeternium_sword");
        if (swordGuard) {
          textures.addProperty("inlay", "betterend:block/terminite_block");
          box(elements, "inlay", 7.14, 6.6, 6.58, 8.86, 8.17, 6.77, 5, 5, 7, 8);
          box(elements, "inlay", 7.14, 6.6, 9.23, 8.86, 8.17, 9.42, 5, 5, 7, 8);
        } else if (item.equals("thallasium_shovel")) {
          edge(elements, 6.9, -.12, 6.9, 9.1, 1.1, 9.1);
        }
        int index = 0;
        for (var element : elements) {
          var part = element.getAsJsonObject();
          var from = part.getAsJsonArray("from");
          var to = part.getAsJsonArray("to");
          var faces = part.getAsJsonObject("faces");
          int piece = index++;
          String key = faces.getAsJsonObject("north").get("texture").getAsString();
          if (!key.equals("#metal") && !key.equals("#edge")) continue;
          boolean bright = key.equals("#edge") || hammer && (piece == 6 || piece == 7);
          boolean dark =
              swordGuard && piece >= 2 && piece <= 4
                  || hammer && (piece == 2 || piece == 4 || piece == 5)
                  || !hammer
                      && (piece == 1 || from.get(1).getAsDouble() < 2)
                      && finish == AETERNIUM;
          for (String face : faces.keySet()) {
            boolean side = face.equals("east") || face.equals("west");
            boolean top = face.equals("up") || face.equals("down");
            int u = side ? 2 : 0;
            int v = top ? 2 : 1;
            float width = to.get(u).getAsFloat() - from.get(u).getAsFloat();
            float height = to.get(v).getAsFloat() - from.get(v).getAsFloat();
            int row = dark ? 8 : bright ? 4 : hammer && side ? 12 : 0;
            if (hammer && bright && side) row = 12;
            float left = from.get(u).getAsFloat();
            float right = left + width;
            if (face.equals("north") || face.equals("east")) {
              float tmp = left;
              left = right;
              right = tmp;
            }
            var uv = new JsonArray();
            uv.add(left);
            uv.add(row);
            uv.add(right);
            uv.add(row + Math.min(4, Math.max(1, height)));
            faces.getAsJsonObject(face).add("uv", uv);
          }
        }
        return;
      }
    }
  }

  private static JsonObject hammer(String metal, boolean aeternium) {
    var textures = new JsonObject();
    textures.addProperty("shaft", aeternium ? "minecraft:block/stripped_acacia_log" : WOOD);
    textures.addProperty("metal", metal);
    if (aeternium) textures.addProperty("inlay", "betterend:block/terminite_block");
    var elements = new JsonArray();
    box(elements, "shaft", 7.15, .4, 7.13, 8.85, 14.45, 8.87, 4, 2, 6, 15);
    box(elements, "shaft", 7.38, 16.7, 7.36, 8.62, 17.93, 8.64, 4, 4, 6, 6);
    box(elements, "metal", 6.5, 12.15, 6.45, 9.5, 13.25, 9.55, 5, 5, 9, 9);
    box(elements, "metal", 4.45, 13.2, 5.89, 11.55, 17.35, 10.11, 3, 3, 11, 9);
    box(elements, "metal", 3.70, 12.87, 5.63, 4.45, 17.68, 10.37, 4, 4, 9, 9);
    box(elements, "metal", 11.55, 12.87, 5.63, 12.30, 17.68, 10.37, 4, 4, 9, 9);
    box(elements, "metal", 3.07, 13.30, 6.07, 3.70, 17.25, 9.93, 3, 3, 8, 8);
    box(elements, "metal", 12.30, 13.30, 6.07, 12.93, 17.25, 9.93, 3, 3, 8, 8);
    if (aeternium) {
      box(elements, "inlay", 6.08, 14.03, 5.75, 9.92, 16.05, 5.91, 5, 5, 7, 8);
      box(elements, "inlay", 6.08, 14.03, 10.09, 9.92, 16.05, 10.25, 5, 5, 7, 8);
    }
    return mesh(textures, elements, toolDisplay("hammer", 5.15f, .58f, .77f), "metal");
  }

  private static JsonObject tool(String kind, String metal, String edge, String shaft) {
    var textures = new JsonObject();
    textures.addProperty("shaft", shaft);
    textures.addProperty("metal", metal);
    textures.addProperty("edge", edge);
    var elements = new JsonArray();
    boolean sword = kind.equals("sword");
    boolean upgraded = !metal.equals(edge);
    double socket =
        switch (kind) {
          case "sword" -> 7.55;
          case "shovel" -> 17.65;
          case "pickaxe" -> 18.28;
          default -> 16.8;
        };
    box(elements, "shaft", 7.12, .1, 7.12, 8.88, socket, 8.88, 5, 1, 7, 15);
    if (!sword && !shaft.equals(WOOD)) {
      if (kind.equals("shovel") && edge.equals("minecraft:block/diamond_block")) {
        edge(elements, 6.9, -.12, 6.9, 9.1, 1.1, 9.1);
      } else {
        metal(elements, 6.9, -.12, 6.9, 9.1, 1.1, 9.1);
      }
    }
    switch (kind) {
      case "axe" -> axe(elements, upgraded);
      case "pickaxe" -> {
        metal(elements, 6.35, 14.4, 6.6, 9.65, 17.9, 9.4);
        for (int side : new int[] {-1, 1}) {
          double inner = 8 + side * 1.3, outer = 8 + side * 6.1;
          rotated(
              elements,
              upgraded ? "edge" : "metal",
              Math.min(inner, outer),
              14.65,
              7.2,
              Math.max(inner, outer),
              17.1,
              8.8,
              "z",
              -side * 22.5,
              8,
              16.2,
              8);
          double tip = 8 + side * 7.9, shoulder = 8 + side * 5.75;
          rotated(
              elements,
              "edge",
              Math.min(shoulder, tip),
              15.2,
              7.45,
              Math.max(shoulder, tip),
              16.75,
              8.55,
              "z",
              -side * 22.5,
              8,
              16.2,
              8);
        }
      }
      case "hoe" -> {
        metal(elements, 6.6, 14.2, 6.6, 9.4, 17.45, 9.4);
        rotated(elements, "metal", 6.8, 15.1, 8.6, 9.2, 16.6, 11.55, "x", 22.5, 8, 15.8, 8.2);
        rotated(elements, "edge", 5.65, 15.26, 11.14, 10.35, 16.42, 15.6, "x", 22.5, 8, 15.8, 8.2);
        rotated(elements, "edge", 5.95, 15.43, 15.57, 10.05, 16.25, 16.53, "x", 22.5, 8, 15.8, 8.2);
      }
      case "shovel" -> {
        metal(elements, 6.82, 15.55, 6.7, 9.18, 18.6, 9.3);
        box(
            elements,
            upgraded ? "edge" : "metal",
            4.0,
            17.43,
            7.43,
            12.0,
            22.65,
            8.57,
            4,
            4,
            12,
            9);
        edge(elements, 4.68, 22.61, 7.59, 11.32, 23.71, 8.41);
        edge(elements, 6.05, 23.67, 7.69, 9.95, 24.45, 8.31);
      }
      case "sword" -> {
        if (edge.equals("minecraft:block/diamond_block")) {
          edge(elements, 6.58, -.35, 6.58, 9.42, 1.3, 9.42);
        } else {
          metal(elements, 6.58, -.35, 6.58, 9.42, 1.3, 9.42);
        }
        metal(elements, 5.1, 6.52, 6.75, 10.9, 8.26, 9.25);
        rotated(elements, "metal", 3.75, 6.85, 7.05, 6.2, 8.22, 8.95, "z", -22.5, 5.7, 7.6, 8);
        rotated(elements, "metal", 9.8, 6.85, 7.05, 12.25, 8.22, 8.95, "z", 22.5, 10.3, 7.6, 8);
        box(elements, upgraded ? "edge" : "metal", 6.65, 8.2, 7.37, 9.35, 21.62, 8.63, 5, 1, 8, 14);
        edge(elements, 5.84, 8.25, 7.73, 6.66, 21.15, 8.27);
        edge(elements, 9.34, 8.25, 7.73, 10.16, 21.15, 8.27);
        edge(elements, 6.74, 21.58, 7.58, 9.26, 22.82, 8.42);
        edge(elements, 7.29, 22.79, 7.72, 8.71, 23.82, 8.28);
      }
      default -> throw new IllegalArgumentException("Unsupported tool " + kind);
    }
    float farScale = sword ? .85f : kind.equals("hoe") ? .94f : .89f;
    return mesh(
        textures, elements, toolDisplay(kind, sword ? 4.08f : 5.2f, .59f, farScale), "metal");
  }

  private static void axe(JsonArray elements, boolean distinctBlade) {
    metal(elements, 6.07, 14.12, 6.48, 9.9, 17.64, 9.52);
    metal(elements, 9.5, 14.73, 6.86, 10.15, 17.13, 9.14);
    rotated(elements, "metal", 3.17, 14.25, 7.21, 7.1, 17.6, 8.79, "z", -22.5, 6.4, 16, 8);
    String blade = distinctBlade ? "edge" : "metal";
    box(elements, blade, 2.34, 11.95, 7.3, 5.24, 18.45, 8.7, 4, 3, 7, 10);
    edge(elements, 1.23, 12.35, 7.52, 2.38, 18.12, 8.48);
    edge(elements, .61, 13.12, 7.7, 1.27, 17.46, 8.3);
    edge(elements, 2.35, 11.25, 7.53, 4.25, 12.0, 8.47);
  }

  private static void rotated(
      JsonArray elements,
      String texture,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      String axis,
      double angle,
      double x,
      double y,
      double z) {
    box(elements, texture, x1, y1, z1, x2, y2, z2, 4, 4, 8, 8);
    var rotation = new JsonObject();
    rotation.addProperty("axis", axis);
    rotation.addProperty("angle", angle);
    rotation.add("origin", IronHeldMesh.vector(x, y, z));
    elements.get(elements.size() - 1).getAsJsonObject().add("rotation", rotation);
  }

  private static void metal(
      JsonArray elements, double x1, double y1, double z1, double x2, double y2, double z2) {
    box(
        elements,
        "metal",
        x1,
        y1,
        z1,
        x2,
        y2,
        z2,
        4,
        3,
        4 + Math.min(7, Math.max(1, (float) (x2 - x1))),
        3 + Math.min(11, Math.max(1, (float) (y2 - y1))));
  }

  private static void edge(
      JsonArray elements, double x1, double y1, double z1, double x2, double y2, double z2) {
    box(elements, "edge", x1, y1, z1, x2, y2, z2, 4, 4, 8, 8);
  }

  private static JsonObject toolDisplay(String kind, float gripY, float nearScale, float farScale) {
    Vector3f first =
        switch (kind) {
          case "axe" -> new Vector3f(15, -76, 5);
          case "hoe" -> new Vector3f(15, 180, 5);
          case "shovel" -> new Vector3f(0, -75, 10);
          case "sword", "pickaxe", "hammer" -> new Vector3f(15, 90, -3);
          default -> new Vector3f(-21, 22.5f, 0);
        };
    Vector3f third =
        switch (kind) {
          case "axe" -> new Vector3f(0, -74, 0);
          case "shovel", "sword" -> new Vector3f(0, -90, 0);
          case "pickaxe", "hammer" -> new Vector3f(0, 90, 0);
          case "hoe" -> new Vector3f(0, 180, 0);
          default -> new Vector3f(5, -25, 0);
        };
    var display = new JsonObject();
    for (String context : HANDS) {
      boolean near = context.startsWith("firstperson");
      float scale = near ? nearScale : farScale;
      var transform = new JsonObject();
      Vector3f angles = near ? first : third;
      // The asymmetric axe blade needs to face away from the holder in either hand.
      float yaw = kind.equals("axe") && context.endsWith("lefthand") ? angles.y + 180 : angles.y;
      transform.add("rotation", IronHeldMesh.vector(angles.x, yaw, angles.z));
      transform.add("scale", IronHeldMesh.vector(scale, scale, scale));
      display.add(context, transform);
    }
    HeldItemModels.anchorHeld(display, new Vector3f(8, gripY, 8), new Vector3f(0, -.25f, 1.5f));
    // Punchy's shovel pose turns the depth offset across the fist.
    if (kind.equals("shovel")) {
      for (String hand : List.of("thirdperson_righthand", "thirdperson_lefthand")) {
        var offset = display.getAsJsonObject(hand).getAsJsonArray("translation");
        offset.set(0, new com.google.gson.JsonPrimitive(-.23));
        offset.set(2, new com.google.gson.JsonPrimitive(2.12));
      }
    }
    return display;
  }

  private static JsonObject shears() {
    var textures = new JsonObject();
    textures.addProperty("material", "betternether:item/equipment/cincinnasite_shears");
    var elements = new JsonArray();
    for (int side : new int[] {-1, 1}) {
      double x = 8 + side * 2.2;
      double bladeZ = side < 0 ? 7.45 : 8.06;
      double skew = side * .12;
      shearPiece(elements, side, x - .81, 2.25, 7.37 + skew, x + .81, 5.93, 8.68 + skew, true);
      shearPiece(elements, side, x - .62, 1.62, 7.49 + skew, x + .62, 2.29, 8.55 + skew, true);
      shearPiece(elements, side, x - .65, 5.83, 7.47 + skew, x + .65, 6.71, 8.57 + skew, false);
      shearPiece(elements, side, x - .72, 6.65, bladeZ, x + .72, 10.68, bladeZ + .41, false);
      shearPiece(elements, side, x - .51, 10.58, bladeZ + .03, x + .52, 11.67, bladeZ + .38, false);
      shearPiece(elements, side, x - .31, 11.57, bladeZ + .06, x + .35, 12.6, bladeZ + .34, false);
    }
    box(elements, "material", 7.25, 7.20, 7.13, 8.75, 8.40, 8.87, 5, 1, 9, 5);
    var display = toolDisplay("shears", 4.1f, .58f, .79f);
    return mesh(textures, elements, display, "material");
  }

  private static void shearPiece(
      JsonArray elements,
      int side,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      boolean handle) {
    box(
        elements,
        "material",
        x1,
        y1,
        z1,
        x2,
        y2,
        z2,
        handle ? 0 : 5,
        handle ? 1.3f : .1f,
        handle ? .98f : 9,
        handle ? 4.1f : 5);
    var rotation = new JsonObject();
    rotation.addProperty("axis", "z");
    rotation.addProperty("angle", side * 22.5);
    rotation.add("origin", IronHeldMesh.vector(8 + side * 2.2f, 1.8f, 8));
    elements.get(elements.size() - 1).getAsJsonObject().add("rotation", rotation);
  }

  private static byte[] shearsTexture() throws IOException {
    int[] metal = {0xa4521a, 0xc87725, 0xe68b25, 0xf4ad32, 0xffce54, 0xffe791};
    int[] grip = {0x382220, 0x4a2925, 0x5d3628, 0x753f2a};
    var texture = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < texture.getHeight(); y++) {
      for (int x = 0; x < texture.getWidth(); x++) {
        // Match the two split blade/handle islands in the Refined Tools parent.
        boolean woodenGrip =
            ((x < 2 || x >= 6 && x < 8) && y >= 2 && y <= 8) || ((x >= 9 && x <= 12) && y < 5);
        int highlight = (y < 2 || (y > 8 && x % 5 < 2)) ? 3 : 0;
        int metalTone = highlight + (x + 2 * y) % 3;
        texture.setRGB(
            x, y, 0xff000000 | (woodenGrip ? grip[(x + 2 * y) % grip.length] : metal[metalTone]));
      }
    }
    var output = new ByteArrayOutputStream();
    ImageIO.write(texture, "PNG", output);
    return output.toByteArray();
  }

  static JsonObject mesh(
      JsonObject textures, JsonArray elements, JsonObject display, String particle) {
    textures.addProperty("particle", "#" + particle);
    var model = new JsonObject();
    model.add("textures", textures);
    model.add("elements", elements);
    model.add("display", display);
    model.addProperty("gui_light", "front");
    return model;
  }

  static void box(
      JsonArray elements,
      String texture,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      float u1,
      float v1,
      float u2,
      float v2) {
    var cube = new JsonObject();
    cube.add("from", IronHeldMesh.vector((float) x1, (float) y1, (float) z1));
    cube.add("to", IronHeldMesh.vector((float) x2, (float) y2, (float) z2));
    var faces = new JsonObject();
    for (String face : List.of("north", "east", "south", "west", "up", "down")) {
      var data = new JsonObject();
      data.addProperty("texture", "#" + texture);
      var uv = new JsonArray();
      uv.add(u1);
      uv.add(v1);
      uv.add(
          face.equals("east") || face.equals("west") ? Math.min(u2, u1 + (float) (z2 - z1)) : u2);
      uv.add(face.equals("up") || face.equals("down") ? Math.min(v2, v1 + (float) (z2 - z1)) : v2);
      data.add("uv", uv);
      faces.add(face, data);
    }
    cube.add("faces", faces);
    elements.add(cube);
  }
}
