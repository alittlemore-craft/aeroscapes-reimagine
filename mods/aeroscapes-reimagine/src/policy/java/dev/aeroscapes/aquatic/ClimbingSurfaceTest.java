package dev.aeroscapes.aquatic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.aeroscapes.aquatic.VanillaEquipmentModelTest.Face;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;

/** Check the complete assembly, including child models that share a depth buffer. */
public final class ClimbingSurfaceTest {
  private final Path assets;

  private ClimbingSurfaceTest(Path assets) {
    this.assets = assets;
  }

  public static void main(String[] args) throws IOException {
    new ClimbingSurfaceTest(Path.of(args[0])).verify();
  }

  private void verify() throws IOException {
    Path mounted = assets.resolve("assets/endurance/models/rope");
    Set<String> gear =
        new HashSet<>(
            List.of(
                "climbing_pick",
                "reinforced_climbing_pick",
                "safety_tether",
                "reinforced_safety_tether"));
    try (var files = Files.list(mounted)) {
      for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
        String name = file.getFileName().toString().replace(".json", "");
        gear.add(name);
        check("mounted " + name, read(file));
      }
    }
    pickDirection(block("endurance:item/equipment/flat_pick"), new Vector3f(1, -1, 0));
    for (String name : gear) {
      var held =
          read(assets.resolve("models/assets/held_models/models/item/endurance/" + name + ".json"));
      check("held " + name, held);
      if (name.endsWith("climbing_pick")) pickDirection(held, new Vector3f(1, 0, 0));
      icon("endurance", name);
    }
    for (String name : List.of("smoke_generator", "advanced_smoke_generator", "revealing_device")) {
      check(name, block("evasion:block/" + name));
      blockItem("evasion", name);
    }
    for (String name :
        List.of(
            "whale_bone_block",
            "cracked_whale_bone_block",
            "whale_meat_block",
            "whale_blubber_block",
            "jelly_light")) {
      blockItem("sky_fauna", name);
    }
  }

  private static void pickDirection(JsonObject model, Vector3f beak) {
    // The long point runs down-right in the sprite and along +X in the solid model.
    var display = new JsonObject();
    display.add("display", model.get("display"));
    var transforms = BlockModel.fromString(display.toString()).getTransforms();
    for (var context :
        List.of(
            ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
            ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
      boolean left =
          context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
              || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
      var pose = new PoseStack();
      transforms.getTransform(context).apply(left, pose);
      var direction = pose.last().pose().transformDirection(new Vector3f(beak)).normalize();
      if (!(direction.z < -.7F))
        throw new AssertionError("Reversed pick in " + context + ": " + direction);
    }
  }

  private void blockItem(String mod, String name) throws IOException {
    String item = mod + "/models/item/" + name + ".json";
    String parent = mod + ":block/" + name;
    var model = read(assets.resolve("assets/" + item));
    if (!parent.equals(model.get("parent").getAsString())
        || model.has("loader")
        || model.has("elements")
        || Files.exists(assets.resolve("models/assets/" + item)))
      throw new AssertionError("Expected the placed model in the inventory: " + parent);
    block(parent);
  }

  private void icon(String mod, String name) throws IOException {
    String item = mod + "/models/item/" + name + ".json";
    JsonObject flat = read(assets.resolve("assets/" + item));
    JsonObject wrapper = read(assets.resolve("models/assets/" + item));
    String sprite = mod + ":item/" + name;
    for (JsonObject model : List.of(flat, wrapper.getAsJsonObject("base"))) {
      String parent = model.get("parent").getAsString();
      boolean tool = name.equals("climbing_pick") || name.equals("reinforced_climbing_pick");
      String grip = tool ? "flat_pick" : "flat_generated";
      if (!parent.equals("endurance:item/equipment/" + grip)
          || model.has("display")
          || !sprite.equals(model.getAsJsonObject("textures").get("layer0").getAsString())
          || !Files.isRegularFile(
              assets.resolve("assets/" + mod + "/textures/item/" + name + ".png")))
        throw new AssertionError("Missing standalone icon for " + sprite);
    }
  }

  private void check(String name, JsonObject model) throws IOException {
    List<Face> faces = new ArrayList<>();
    append(model, faces, new HashSet<>());
    if (faces.isEmpty()) throw new AssertionError("Empty assembly " + name);
    VanillaEquipmentModelTest.noOverlaps(name, faces);
    System.out.println(name + " checked " + faces.size() + " faces");
  }

  private void append(JsonObject model, List<Face> faces, Set<String> parents) throws IOException {
    if (model.has("children")) {
      for (var part : model.getAsJsonObject("children").entrySet()) {
        append(part.getValue().getAsJsonObject(), faces, parents);
      }
    } else if (model.has("elements")) {
      faces.addAll(VanillaEquipmentModelTest.bakeCuboids(model));
    } else {
      String parent = model.get("parent").getAsString();
      if (!parents.add(parent)) throw new AssertionError("Cyclic block model " + parent);
      append(block(parent), faces, parents);
      parents.remove(parent);
    }
  }

  private JsonObject block(String id) throws IOException {
    return read(assets.resolve("assets/" + id.replace(":", "/models/") + ".json"));
  }

  private static JsonObject read(Path path) throws IOException {
    return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
  }
}
