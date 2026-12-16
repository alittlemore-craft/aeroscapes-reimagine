package dev.aeroscapes.aquatic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.joml.Vector3f;

/** Held equipment geometry and the provider net's explicit orientation. */
final class ToolModels {
  private static final String ROPE_CONNECTOR =
      """
      {"parent":"simulated:block/rope_connector/item","display":{
        "thirdperson_righthand":{"rotation":[75,45,0],"translation":[0,3.033814,1.992222],"scale":[0.375,0.375,0.375]},
        "thirdperson_lefthand":{"rotation":[75,45,0],"translation":[0,3.033814,1.992222],"scale":[0.375,0.375,0.375]},
        "firstperson_righthand":{"rotation":[0,45,0],"translation":[0,2.2,0],"scale":[0.4,0.4,0.4]},
        "firstperson_lefthand":{"rotation":[0,225,0],"translation":[0,2.2,0],"scale":[0.4,0.4,0.4]}}}
      """;

  private ToolModels() {}

  static JsonObject ropeConnectorDisplay() {
    return JsonParser.parseString(ROPE_CONNECTOR)
        .getAsJsonObject()
        .getAsJsonObject("display")
        .deepCopy();
  }

  static void addResources(Path repository, Map<Path, byte[]> output) throws IOException {
    Path assets =
        repository.resolve("pack/resourcepacks/aeroscapes-reimagine-refined-compat/assets");
    VanillaEquipmentModels.addResources(assets, output);
    var generated = NativeEquipmentModels.generate();
    VanillaEquipmentMesh.addResources(assets, output, generated.models());
    ReviewedEquipmentModels.addResources(assets, output, generated.models());
    UtilityEquipmentModels.addResources(assets, output, generated.models());
    CreateEquipmentModels.addResources(assets, output, generated.models());
    GalosphereEquipmentModels.addResources(assets, output, generated.models());
    KnifeEquipmentModels.addResources(assets, output);
    AquaticToolModels.addResources(assets, output);
    ConstructionEquipmentModels.addResources(assets, output);
    DieselEquipmentModels.addResources(assets, output);
    HeldItemModels.add(assets, output, generated.models());
    FieldEquipmentModels.addResources(assets, output);
    FieldUtilityHeldModels.addResources(assets, output);
    IronHeldModels.addResources(assets, output);
    HexHeldModels.addResources(assets, output);
    TheurgyHeldModels.addResources(assets, output);
    EngineeringBucketModels.addResources(assets, output);
    SteamContainerModels.addResources(assets, output);
    CannonWormModels.addResources(assets, output);
    FarmingEquipmentModels.addResources(assets, output);
    PaintingEquipmentModels.addResources(assets, output);
    MineColoniesEquipmentModels.addResources(assets, output);
    ForgedHeldModels.addResources(assets, output);
    CompanionHeldModels.addResources(assets, output);
    UtilityHeldModels.addResources(assets, output);
    PhotographyHeldModels.addResources(assets, output);
    McaHeldModels.addResources(assets, output);
    McaUtilityHeldModels.addResources(assets.resolve("mca"), output);
    ArchaeologyBrushModels.addPalettes(assets, output, generated.textures());
    EquipmentModels.text(
        output, assets.resolve("simulated/models/item/rope_connector.json"), ROPE_CONNECTOR);
    JsonObject atlas = new JsonObject();
    var highlight = new JsonObject();
    highlight.addProperty("type", "minecraft:single");
    highlight.addProperty("resource", "aeroscapes_reimagine:item/bucket_highlight");
    generated.textures().add(highlight);
    atlas.add("sources", generated.textures());
    EquipmentModels.text(output, assets.resolve("minecraft/atlases/blocks.json"), atlas.toString());
    JsonObject net =
        JsonParser.parseString(
                """
                {
                  "parent": "hapi:item/creature_net",
                  "display": {
                    "thirdperson_righthand": {"rotation": [65, 0, 180], "translation": [0, 0.4, 1.6], "scale": [0.8, 0.8, 0.8]},
                    "thirdperson_lefthand": {"rotation": [65, 0, 180], "translation": [0, 0.4, 1.6], "scale": [0.8, 0.8, 0.8]},
                    "firstperson_righthand": {"rotation": [90, -15, 180], "scale": [0.65, 0.65, 0.65]},
                    "firstperson_lefthand": {"rotation": [90, -15, 180], "scale": [0.65, 0.65, 0.65]}
                  }
                }
                """)
            .getAsJsonObject();
    HeldItemModels.anchorHeld(
        net.getAsJsonObject("display"), new Vector3f(8, 8.5f, 11), new Vector3f(0, -2, 2));
    EquipmentModels.text(
        output,
        assets.resolve("hapi/models/item/equipment/creature_net_held.json"),
        net.toString());
    EquipmentModels.text(
        output,
        assets.resolve("hapi/modefite_items_override/creature_net.json"),
        """
        {
          "model": {
            "type": "minecraft:select",
            "property": "minecraft:display_context",
            "cases": [{
              "when": ["firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand"],
              "model": {"type": "minecraft:model", "model": "hapi:item/equipment/creature_net_held"}
            }],
            "fallback": {"type": "minecraft:model", "model": "hapi:item/creature_net"}
          }
        }
        """);
  }

  static Map<String, JsonObject> models() throws IOException {
    return NativeEquipmentModels.models();
  }
}
