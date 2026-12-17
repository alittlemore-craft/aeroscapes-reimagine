package dev.aeroscapes.aquatic;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.aeroscapes.aquatic.EquipmentObjMesh.P;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Vector3f;

/** Held geometry for MineColonies tools and weapons that ship with sprite models. */
final class MineColoniesEquipmentModels {
  private static final String MODEL_DIRECTORY = "models/item/minecolonies_equipment/";
  private static final String ITEM_DIRECTORY = "minecolonies/models/item/";
  private static final List<String> HAMMERS = List.of("iron", "gold", "diamond");
  private static final List<String> SCEPTERS =
      List.of("scepterpermission", "scepterguard", "scepterlumberjack", "scepterbeekeeper");

  private MineColoniesEquipmentModels() {}

  static void addResources(Path assets, Map<Path, byte[]> output) {
    Map<String, String> textures = new LinkedHashMap<>();
    for (String material : List.of("iron", "gold", "diamond", "grip", "copper", "netherite")) {
      textures.put(material, "aeroscapes_reimagine:item/equipment/" + material);
    }
    textures.put("wood", "minecraft:block/stripped_spruce_log");
    textures.put("green", "minecraft:block/lime_terracotta");
    textures.put("mint", "minecraft:block/prismarine_bricks");
    textures.put("yellow", "minecraft:block/yellow_wool");
    textures.put("red", "minecraft:block/red_terracotta");
    textures.put("dark", "minecraft:block/black_terracotta");
    textures.put("binding", "minecraft:block/brown_terracotta");
    textures.put("board", "minecraft:block/stripped_dark_oak_log");
    textures.put("paper", "minecraft:block/quartz_block_bottom");
    textures.put("pages", "minecraft:block/sandstone_top");
    textures.put("ink", "minecraft:block/light_blue_terracotta");
    StringBuilder materials = new StringBuilder();
    textures.forEach(
        (material, texture) ->
            materials
                .append("newmtl ")
                .append(material)
                .append("\nKa 0 0 0\nKd 1 1 1\nmap_Kd ")
                .append(texture)
                .append("\n\n"));
    EquipmentModels.text(
        output,
        assets.resolve("aeroscapes_reimagine/" + MODEL_DIRECTORY + "equipment.mtl"),
        materials.toString());

    for (String tier : HAMMERS) {
      String id = "assistanthammer_" + tier;
      add(assets, output, id, "assistanthammer/" + tier, hammer(tier), 5, .60f, .88f);
    }
    for (String id : SCEPTERS) {
      add(assets, output, id, id, scepter(id), 5, .60f, .85f);
    }
    add(assets, output, "banner_rally_guards", "banner_rally_guards", banner(), 6, .58f, .86f);
    add(assets, output, "scan_analyzer", "scan_analyzer", analyzer(), 4, .60f, .86f);
    add(assets, output, "chiefsword", "chiefsword", chiefSword(), 5, .55f, .85f);
    add(assets, output, "iron_scimitar", "iron_scimitar", scimitar(), 5, .55f, .85f);
    add(
        assets,
        output,
        "clipboard",
        "clipboard",
        clipboard(),
        "minecraft:item/generated",
        HeldItemModels.closedBookDisplay(3.2f, 12.8f, 5, 8, .83f));
    for (String id : List.of("questlog", "colonymap")) {
      add(
          assets,
          output,
          id,
          id,
          colonyBook(id.equals("colonymap")),
          "minecraft:item/generated",
          HeldItemModels.closedBookDisplay(3.8f, 12.2f, 5, 8, .9f));
    }
  }

  private static void add(
      Path assets,
      Map<Path, byte[]> output,
      String id,
      String icon,
      EquipmentObjMesh mesh,
      float gripY,
      float scaleFirst,
      float scaleThird) {
    JsonObject display = new JsonObject();
    boolean hammer = id.startsWith("assistanthammer_");
    for (String perspective : List.of("firstperson", "thirdperson")) {
      boolean first = perspective.equals("firstperson");
      JsonObject poses = new JsonObject();
      int pitch = first ? 15 : (hammer ? -22 : -14);
      for (String side : List.of("righthand", "lefthand")) {
        String context = perspective + "_" + side;
        JsonObject transform = new JsonObject();
        transform.add("rotation", IronHeldMesh.vector(pitch, first ? 68 : 78, first ? 8 : 0));
        float scale = first ? scaleFirst : scaleThird;
        transform.add("scale", IronHeldMesh.vector(scale, scale, scale));
        poses.add(context, transform);
      }
      HeldItemModels.anchorHeld(
          poses,
          new Vector3f(8, gripY, 8),
          first ? new Vector3f(0, .5f, hammer ? -2.5f : -.9f) : new Vector3f(0, -1.2f, 1.3f));
      poses.entrySet().forEach(pose -> display.add(pose.getKey(), pose.getValue()));
    }
    add(assets, output, id, icon, mesh, "minecraft:item/handheld", display);
  }

  private static void add(
      Path assets,
      Map<Path, byte[]> output,
      String id,
      String icon,
      EquipmentObjMesh mesh,
      String nativeParent,
      JsonObject display) {
    String layer = "minecolonies:item/" + icon;
    String held = "minecolonies:item/equipment/held/" + id;
    JsonObject textures = new JsonObject();
    textures.addProperty("layer0", layer);
    textures.addProperty("particle", "#layer0");

    JsonObject base = new JsonObject();
    base.addProperty("parent", nativeParent);
    base.add("textures", textures.deepCopy());

    JsonObject wrapper = new JsonObject();
    wrapper.addProperty("loader", "neoforge:separate_transforms");
    wrapper.addProperty("gui_light", "front");
    wrapper.add("base", base);
    wrapper.add("textures", textures.deepCopy());

    JsonObject model = new JsonObject();
    model.addProperty("loader", "neoforge:obj");
    model.addProperty("model", "aeroscapes_reimagine:" + MODEL_DIRECTORY + id + ".obj");
    model.addProperty("automatic_culling", false);
    model.addProperty("flip_v", false);
    model.addProperty("ambientocclusion", false);
    model.addProperty("render_type", "minecraft:cutout");
    model.add("textures", textures);

    JsonObject hands = new JsonObject();
    for (var pose : display.entrySet()) {
      JsonObject parent = new JsonObject();
      parent.addProperty("parent", held);
      hands.add(pose.getKey(), parent);
    }
    model.add("display", display);
    wrapper.add("perspectives", hands);
    var gson = new GsonBuilder().setPrettyPrinting().create();
    EquipmentModels.text(
        output, assets.resolve(ITEM_DIRECTORY + id + ".json"), gson.toJson(wrapper) + "\n");
    EquipmentModels.text(
        output,
        assets.resolve(ITEM_DIRECTORY + "equipment/held/" + id + ".json"),
        gson.toJson(model) + "\n");
    EquipmentModels.text(
        output,
        assets.resolve("aeroscapes_reimagine/" + MODEL_DIRECTORY + id + ".obj"),
        mesh.obj());
  }

  private static EquipmentObjMesh clipboard() {
    var mesh = new EquipmentObjMesh();
    mesh.group("board_and_page");
    mesh.box("board", 3, 2, 7.55, 13, 14, 8.15);
    mesh.box("paper", 3.75, 2.6, 8.15, 12.25, 13, 8.28);
    mesh.group("clip_and_spring");
    mesh.box("iron", 6.2, 12.65, 8.2, 9.8, 13.55, 8.74);
    mesh.box("iron", 6.55, 13.55, 8.15, 7.09, 14.35, 8.74);
    mesh.box("iron", 8.91, 13.55, 8.15, 9.45, 14.35, 8.74);
    mesh.box("iron", 7.09, 13.88, 8.15, 8.91, 14.35, 8.74);
    return mesh;
  }

  private static EquipmentObjMesh colonyBook(boolean atlas) {
    var mesh = new EquipmentObjMesh();
    mesh.group("leather_covers_spine_and_pages");
    mesh.box("binding", 3.6, 2.6, 6.85, 12.4, 13.4, 7.3);
    mesh.box("binding", 3.6, 2.6, 8.79, 12.4, 13.4, 9.24);
    mesh.box("binding", 3.6, 2.6, 7.3, 4.25, 13.4, 8.79);
    mesh.box("pages", 4.25, 2.9, 7.3, 12.05, 13.1, 8.79);
    mesh.box("board", 3.58, 4.5, 6.81, 4.72, 5.1, 9.27);
    mesh.box("board", 3.58, 10.85, 6.81, 4.72, 11.45, 9.27);
    mesh.group("ribbon_bookmarks");
    mesh.box("red", 7.3, 2.17, 7.6, 7.72, 3.14, 7.74);
    mesh.box("red", 10.1, 1.91, 8.1, 10.55, 3.14, 8.24);
    mesh.group("cover_mark");
    if (atlas) {
      mesh.plate(
          "ink",
          "ink",
          List.of(
              new P(6.2, 7.5, 9.27),
              new P(6.2, 9.9, 9.27),
              new P(7.15, 10.85, 9.27),
              new P(10, 10.85, 9.27),
              new P(10.95, 9.9, 9.27),
              new P(10.95, 7.5, 9.27),
              new P(10, 6.55, 9.27),
              new P(7.15, 6.55, 9.27)),
          .1);
      mesh.box("mint", 7.06, 8.05, 9.32, 8.2, 9.97, 9.38);
      mesh.box("mint", 8.2, 9.04, 9.32, 8.93, 9.97, 9.38);
      mesh.box("mint", 9.5, 7.35, 9.32, 10.3, 8.25, 9.38);
    } else {
      for (double y : new double[] {6.7, 8.5, 10.3}) {
        mesh.box("copper", 6.25, y, 9.22, 6.8, y + .46, 9.35);
        mesh.box("copper", 7.35, y, 9.22, 10.5, y + .34, 9.35);
      }
    }
    return mesh;
  }

  private static EquipmentObjMesh hammer(String tier) {
    var mesh = new EquipmentObjMesh();
    mesh.region(tier, .18, .2, .44, .8);
    mesh.group("haft_and_grip");
    mesh.box("wood", 7.1, 1, 7.1, 8.9, 15, 8.9);
    mesh.box("grip", 6.9, 2, 6.9, 9.1, 8, 9.1);
    mesh.box(tier, 6.9, .5, 6.9, 9.1, 1.6, 9.1);
    mesh.box(tier, 6.6, 12.5, 6.6, 9.4, 14.2, 9.4);
    mesh.box("netherite", 6.4, 13.2, 6.4, 9.6, 14.1, 9.6);
    mesh.group("striking_faces");
    mesh.plate(
        tier,
        tier,
        outline(3.5, 14, 12.5, 14, 13.7, 15, 13.7, 17.5, 12.5, 18.5, 3.5, 18.5, 2.3, 17.5, 2.3, 15),
        3.4);
    mesh.box("netherite", 2.15, 14.45, 6.1, 3.3, 18.05, 9.9);
    mesh.box("netherite", 12.7, 14.45, 6.1, 13.85, 18.05, 9.9);
    mesh.region(tier, .1, .1, .35, .32);
    mesh.box(tier, 1.5, 14.25, 5.95, 2.45, 18.25, 10.05);
    mesh.box(tier, 13.55, 14.25, 5.95, 14.5, 18.25, 10.05);
    return mesh;
  }

  private static EquipmentObjMesh scepter(String id) {
    var mesh = new EquipmentObjMesh();
    mesh.group("shaft_and_socket");
    mesh.box("wood", 7.35, 1, 7.35, 8.65, 14.5, 8.65);
    mesh.box("grip", 7.15, 1.4, 7.15, 8.85, 5.7, 8.85);
    mesh.box("gold", 7.05, 11.8, 7.05, 8.95, 12.65, 8.95);
    mesh.box("gold", 6.8, 13, 6.8, 9.2, 14.7, 9.2);
    mesh.group("working_head");
    switch (id) {
      case "scepterpermission" ->
          mesh.shell(
              "mint",
              new P[][] {
                EquipmentObjMesh.octagonalRing(8, 14, 8, 1.3, 1.15),
                EquipmentObjMesh.octagonalRing(8, 15.4, 8, 2.5, 1.85),
                EquipmentObjMesh.octagonalRing(8, 18.2, 8, 2.5, 1.85),
                EquipmentObjMesh.octagonalRing(8, 19.3, 8, 1.6, 1.25)
              });
      case "scepterguard" -> {
        mesh.plate(
            "gold",
            "copper",
            outline(5.5, 14.6, 5.4, 17.6, 6.5, 19.2, 9.5, 19.2, 10.6, 17.6, 10.5, 14.6, 8, 13.5),
            1.8);
        mesh.plate(
            "green",
            "gold",
            outline(6.2, 15, 6.1, 17.5, 7, 18.5, 9, 18.5, 9.9, 17.5, 9.8, 15, 8, 14.2),
            2.2);
      }
      case "scepterlumberjack" -> {
        mesh.plate(
            "wood",
            "wood",
            outline(6.6, 13.9, 5, 15.5, 5, 18.3, 6, 19.5, 10, 19.5, 11, 18.3, 11, 15.5, 9.4, 13.9),
            2.1);
        mesh.box("wood", 6.7, 16.2, 6.75, 9.3, 18.75, 9.25);
      }
      case "scepterbeekeeper" -> {
        mesh.box("gold", 5.9, 14.3, 6.3, 10.1, 15.45, 9.7);
        mesh.box("dark", 5.75, 15.45, 6.15, 10.25, 16.15, 9.85);
        mesh.box("yellow", 5.55, 16.15, 5.95, 10.45, 17.25, 10.05);
        mesh.box("dark", 5.75, 17.25, 6.15, 10.25, 17.95, 9.85);
        mesh.box("gold", 5.9, 17.95, 6.3, 10.1, 19.05, 9.7);
      }
      default -> throw new IllegalArgumentException(id);
    }
    return mesh;
  }

  private static EquipmentObjMesh banner() {
    var mesh = new EquipmentObjMesh();
    mesh.group("pole_and_crossbar");
    mesh.box("wood", 7.35, 1, 7.35, 8.65, 22, 8.65);
    mesh.box("grip", 7.05, 2, 7.05, 8.95, 8, 8.95);
    mesh.box("copper", 7.0, .5, 7.0, 9.0, 1.5, 9.0);
    mesh.box("copper", 7.0, 21, 7.0, 9.0, 22.5, 9.0);
    mesh.box("wood", 2.8, 19.9, 7.1, 13.2, 21, 8.9);
    mesh.box("copper", 2.4, 19.75, 6.95, 3.3, 21.15, 9.05);
    mesh.box("copper", 12.7, 19.75, 6.95, 13.6, 21.15, 9.05);
    mesh.group("rally_standard");
    mesh.plate("yellow", "gold", outline(3.5, 20, 12.5, 20, 12.5, 12.1, 8, 10.5, 3.5, 12.1), .62);
    for (double side : new double[] {-1, 1}) {
      double z = 8 + side * .37;
      mesh.beam("iron", new P(6.0, 13.7, z), new P(10.0, 18.6, z), .35, 4);
      mesh.beam("dark", new P(5.4, 15.6, z), new P(7.8, 13.6, z), .28, 4);
    }
    return mesh;
  }

  private static EquipmentObjMesh analyzer() {
    var mesh = new EquipmentObjMesh();
    mesh.group("handle_and_body");
    mesh.box("grip", 6.9, 1, 6.9, 9.1, 7.6, 9.1);
    mesh.box("copper", 6.75, .6, 6.75, 9.25, 1.7, 9.25);
    mesh.box("dark", 4, 7.1, 6.05, 12, 13.5, 9.95);
    mesh.box("iron", 3.8, 6.6, 5.9, 12.2, 8.25, 10.1);
    mesh.group("red_cowl_and_indicator");
    mesh.plate(
        "red",
        "red",
        outline(3, 12.7, 8, 17.3, 13, 12.7, 11.85, 12.05, 8, 15.65, 4.15, 12.05),
        4.5);
    mesh.box("diamond", 5.05, 9, 5.6, 7.9, 12.15, 10.4);
    mesh.box("copper", 9.5, 9.05, 5.7, 11.05, 10.8, 10.3);
    return mesh;
  }

  private static EquipmentObjMesh chiefSword() {
    var mesh = new EquipmentObjMesh();
    mesh.group("wrapped_hilt");
    mesh.box("grip", 7.05, 1.7, 7.05, 8.95, 7.6, 8.95);
    mesh.box("netherite", 6.7, .9, 6.7, 9.3, 2.1, 9.3);
    mesh.box("diamond", 7, 4.1, 6.85, 9, 4.8, 9.15);
    mesh.plate(
        "netherite",
        "dark",
        outline(3.5, 7.4, 4, 8.9, 6, 8.3, 10, 8.3, 12, 8.9, 12.5, 7.4, 10, 6.8, 6, 6.8),
        2.05);
    mesh.box("gold", 3.4, 7.4, 7.25, 4.55, 8.7, 8.75);
    mesh.box("gold", 11.45, 7.4, 7.25, 12.6, 8.7, 8.75);
    mesh.group("dark_blade");
    mesh.plate(
        "netherite", "dark", outline(6.1, 8, 9.9, 8, 10.3, 22.25, 8, 26.45, 5.7, 22.25), 1.35);
    mesh.plate(
        "dark", "netherite", outline(7.35, 8.6, 8.65, 8.6, 8.62, 21.7, 8, 24.65, 7.38, 21.7), 1.48);
    return mesh;
  }

  private static EquipmentObjMesh scimitar() {
    var mesh = new EquipmentObjMesh();
    mesh.group("swept_guard_and_grip");
    mesh.box("grip", 7.15, 1.1, 7.15, 8.85, 7.7, 8.85);
    mesh.box("gold", 6.9, .7, 6.9, 9.1, 2.05, 9.1);
    mesh.plate(
        "iron",
        "dark",
        outline(
            4.8, 8.6, 5.35, 9.65, 7.05, 8.1, 8.8, 8, 10.9, 7.1, 10.4, 6.15, 8.15, 7.0, 6.8, 7.15),
        1.55);
    mesh.group("curved_iron_blade");
    mesh.plate(
        "iron",
        "dark",
        outline(
            6.5, 7.65, 9.35, 7.95, 9.55, 13, 10.7, 17.75, 12.35, 21.15, 13.75, 24.0, 10.15, 22.35,
            7.9, 19.55, 6.7, 16, 6.1, 12),
        1.15);
    mesh.plate(
        "iron",
        "iron",
        outline(
            6.55, 8.15, 6.7, 12, 7.25, 15.85, 8.4, 19.24, 10.6, 22, 12.8, 23.3, 10.2, 22.55, 7.95,
            19.75, 6.53, 16, 6.0, 12),
        1.22);
    return mesh;
  }

  private static List<P> outline(double... coordinates) {
    var points = new java.util.ArrayList<P>();
    for (int index = 0; index < coordinates.length; index += 2) {
      points.add(new P(coordinates[index], coordinates[index + 1], 8));
    }
    return points;
  }
}
