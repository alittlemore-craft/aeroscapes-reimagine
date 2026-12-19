package dev.aeroscapes.equipment.held;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.alittlemorecraft.held_models.HeldModelsMod;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** A rigid tool's model-space grip follows the same animated frame as the visible palm. */
public final class HeldEquipmentGrip {
  private static final String MODEL_PACK = "file/aeroscapes-reimagine-refined-compat";
  private static final String HELD_MODELS = "models/item/equipment/held";
  private static final Set<String> PROVIDERS = Set.of("hexcasting", "hybrid_aquatic", "mca");
  private static Set<ResourceLocation> separateModels = Set.of();

  private HeldEquipmentGrip() {}

  public static boolean raisedCarry(ResourceLocation item) {
    return switch (item.getNamespace()) {
      case "agricraft" -> item.getPath().equals("journal");
      case "quark" -> item.getPath().equals("bottled_cloud");
      case "irons_spellbooks" -> item.getPath().equals("cinderous_soulcaller");
      default -> false;
    };
  }

  public static void anchorShoulder(Matrix4f frame, float projectionY) {
    // The raised carry offset also lifts the shoulder during a punch. Keep the pivot
    // below the view before Punchy shares the same pixel-space frame with the grip.
    if (projectionY > 0 && frame.m32() < 0) {
      frame.m31(Math.max(frame.m31(), -frame.m32() / projectionY + 1));
    }
  }

  public static boolean usesPalm(ResourceLocation id) {
    return HeldModelsMod.isEnabled(id) && hasPalmGrip(id);
  }

  public static boolean hasPalmGrip(ResourceLocation id) {
    if (handTool(id)) return true;
    return switch (id.getNamespace()) {
      case "minecraft" -> id.getPath().equals("brush");
      case "littletiles" -> id.getPath().equals("paint_brush") || id.getPath().equals("bag");
      case "betterarcheology" ->
          switch (id.getPath()) {
            case "iron_brush", "diamond_brush", "netherite_brush" -> true;
            default -> false;
          };
      case "spawn" -> id.getPath().equals("casting_net");
      case "nutritionalbalance" -> id.getPath().equals("lunchbox");
      default -> false;
    };
  }

  private static boolean handTool(ResourceLocation item) {
    return switch (item.getNamespace()) {
      case "littletiles" ->
          switch (item.getPath()) {
            case "measure_tape", "hammer", "chisel", "wrench" -> true;
            default -> false;
          };
      case "overgeared" -> item.getPath().equals("knappable_rock");
      case "agricraft" ->
          switch (item.getPath()) {
            case "clipper", "iron_rake", "wooden_rake", "trowel" -> true;
            default -> false;
          };
      case "rsgauges" -> item.getPath().equals("switchlink_pearl");
      case "irons_spellbooks" -> item.getPath().equals("cinderous_soulcaller");
      case "createdieselgenerators" -> item.getPath().equals("lighter");
      default -> false;
    };
  }

  public static ItemDisplayContext punchyDisplay(
      ResourceLocation item, ItemDisplayContext original, boolean left, boolean atPalm) {
    if (!HeldModelsMod.isEnabled(item)) return original;
    return punchyDisplay(item, original, left, atPalm, separateModels.contains(item));
  }

  public static ItemDisplayContext punchyDisplay(
      ResourceLocation item,
      ItemDisplayContext original,
      boolean left,
      boolean atPalm,
      boolean refined) {
    // Punchy normally requests the third-person model even from the player's own camera.
    boolean separate = studyScroll(item) || refined && separateRefinedDisplay(item);
    if (!separate && (!atPalm || handTool(item))) return original;
    return left
        ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
        : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
  }

  static void reloadModels(ResourceManager manager) {
    var active = new HashSet<ResourceLocation>();
    var replaced = new HashSet<ResourceLocation>();
    var models =
        manager.listResources(
            HELD_MODELS,
            id -> id.getPath().endsWith(".json") && PROVIDERS.contains(id.getNamespace()));
    models.forEach(
        (id, mesh) -> {
          String name = id.getPath().substring(HELD_MODELS.length() + 1, id.getPath().length() - 5);
          var item = hexStackId(id.withPath(name));
          if (item.getNamespace().equals("hybrid_aquatic") && name.equals("ominous_conch_tooting"))
            item = item.withPath("ominous_conch");
          if (!separateRefinedDisplay(item)) return;
          var wrapper = id.withPath("models/item/" + name + ".json");
          if (MODEL_PACK.equals(mesh.sourcePackId())
              && manager
                  .getResource(wrapper)
                  .filter(resource -> MODEL_PACK.equals(resource.sourcePackId()))
                  .isPresent()) active.add(item);
          else replaced.add(item);
        });
    active.removeAll(replaced);
    // Hex carriers such as the battery also have a selector at the registered item ID.
    active.removeIf(
        item -> {
          var selectors =
              manager.getResourceStack(item.withPath("models/item/" + item.getPath() + ".json"));
          return selectors.size() > 1 && !MODEL_PACK.equals(selectors.getLast().sourcePackId());
        });
    separateModels = Set.copyOf(active);
  }

  static boolean separateRefinedDisplay(ResourceLocation item) {
    return separateHexDisplay(item)
        || item.getNamespace().equals("hybrid_aquatic") && item.getPath().equals("ominous_conch")
        || item.getNamespace().equals("mca")
            && (item.getPath().equals("staff_of_life") || item.getPath().equals("scythe"));
  }

  static boolean separateHexDisplay(ResourceLocation item) {
    return item.getNamespace().equals("hexcasting")
        && (item.getPath().startsWith("staff/") || smallHexItem(item));
  }

  private static boolean studyScroll(ResourceLocation item) {
    return item.getNamespace().equals("aeroscapes_reimagine")
        && (item.getPath().equals("deep_breath_scroll")
            || item.getPath().equals("distraction_throw_scroll"));
  }

  public static ResourceLocation hexStackId(ResourceLocation model) {
    if (!model.getNamespace().equals("hexcasting")) return model;
    String name = model.getPath();
    if (name.startsWith("phial_")) return model.withPath("battery");
    if (name.startsWith("staff/quenched_")) return model.withPath("staff/quenched");
    for (String carrier : List.of("cypher", "trinket", "artifact", "focus"))
      if (name.startsWith(carrier + "_")) return model.withPath(carrier);
    return model;
  }

  private static boolean smallHexItem(ResourceLocation item) {
    return switch (item.getPath()) {
      case "battery", "cypher", "trinket", "artifact", "focus" ->
          item.getNamespace().equals("hexcasting");
      default -> false;
    };
  }

  /** Align the authored first-person model with Punchy's grip. */
  public static PoseStack smallItemGrip(ResourceLocation item, PoseStack base) {
    return HeldModelsMod.isEnabled(item)
        ? smallItemGrip(item, base, separateModels.contains(item))
        : base;
  }

  public static PoseStack smallItemGrip(ResourceLocation item, PoseStack base, boolean separate) {
    boolean scroll = studyScroll(item);
    if (!scroll && (!separate || !smallHexItem(item))) return base;
    var result = new PoseStack();
    result.mulPose(base.last().pose());
    result.translate(0, (scroll ? -2.1f : -2.5f) / 16, scroll ? 0 : 1f / 16);
    return result;
  }

  public static PoseStack palm(
      ResourceLocation item, Matrix4fc root, Matrix4fc arm, boolean left, boolean slim) {
    var pose = palm(root, arm, left, slim);
    if (!handTool(item)) return pose;
    // Seat short handles on the fist while leaving the working end above it.
    float side = left ? 1 : -1;
    switch (item.getPath()) {
      case "hammer" -> {
        pose.translate(side * .6f / 16, 1.38f / 16, -2.6f / 16);
        pose.mulPose(Axis.ZP.rotationDegrees(-30 * side));
        pose.scale(.92f, .92f, .92f);
      }
      case "measure_tape" -> pose.translate(side * .35f / 16, .5f / 16, -1.65f / 16);
      case "knappable_rock" -> pose.translate(side * .55f / 16, .55f / 16, -2.8f / 16);
      case "switchlink_pearl" -> pose.translate(side * .7f / 16, .75f / 16, -3.24f / 16);
      case "lighter" -> pose.translate(side * .35f / 16, 1.25f / 16, -2.1f / 16);
      case "cinderous_soulcaller" -> pose.translate(0, 2.35f / 16, 0);
      case "chisel", "wrench", "clipper", "iron_rake", "wooden_rake", "trowel" ->
          pose.translate(0, 1.4f / 16, 0);
      default -> {}
    }
    return pose;
  }

  public static PoseStack palm(Matrix4fc root, Matrix4fc arm, boolean left, boolean slim) {
    Matrix4f frame = new Matrix4f(arm);
    // Punchy's cached bone frame stores translation in pixels, like ModelPartMixin.
    frame.m30(frame.m30() / 16);
    frame.m31(frame.m31() / 16);
    frame.m32(frame.m32() / 16);
    PoseStack pose = new PoseStack();
    pose.mulPose(new Matrix4f(root));
    if (slim) pose.translate((left ? 1f : -1f) * .5f / 16, 0, 0);
    pose.mulPose(frame);
    pose.translate((left ? 1f : -1f) * (slim ? .5f : 1f) / 16, .5f, 0);
    pose.mulPose(Axis.XP.rotationDegrees(-90));
    pose.mulPose(Axis.YP.rotationDegrees(180));
    return pose;
  }
}
