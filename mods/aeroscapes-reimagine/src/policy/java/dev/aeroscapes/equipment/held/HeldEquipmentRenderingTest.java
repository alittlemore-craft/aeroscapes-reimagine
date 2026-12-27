package dev.aeroscapes.equipment.held;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.alittlemorecraft.held_models.BucketHeldRendering;
import io.github.alittlemorecraft.held_models.compat.HeldEquipmentRendering;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Exercises the custom-renderer pass actually consumed by NeoForge's item renderer. */
public final class HeldEquipmentRenderingTest {
  private HeldEquipmentRenderingTest() {}

  public static void main(String[] arguments) {
    for (var context : ItemDisplayContext.values())
      require(
          BucketHeldRendering.contextHeld(context) == context.name().endsWith("_HAND"),
          "Only hand contexts replace native inventory geometry: " + context);
    BakedQuad housing = quad(),
        scaleA = quad(),
        scaleB = quad(),
        scaleC = quad(),
        scaleD = quad(),
        heldHousing = quad();
    AtomicInteger transforms = new AtomicInteger();
    BakedModel original = fixture(List.of(housing, scaleA, scaleB, scaleC, scaleD), transforms);
    BakedModel template = fixture(List.of(housing), new AtomicInteger());
    BakedModel sculpted = fixture(List.of(heldHousing), new AtomicInteger());
    BakedModel missing = fixture(List.of(quad()), new AtomicInteger());
    require(
        HeldEquipmentRendering.altimeter(original, template, missing, missing) == original
            && HeldEquipmentRendering.altimeter(original, missing, sculpted, missing) == original,
        "Keep the native instrument if the optional model pack is absent or incomplete");
    BakedModel replacement =
        HeldEquipmentRendering.altimeter(original, template, sculpted, missing);
    var quads = replacement.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null);
    require(
        quads.equals(List.of(scaleA, scaleB, scaleC, scaleD, heldHousing)),
        "Replace the static housing while preserving every moving scale quad");
    require(
        replacement.getRenderPasses(null, false).equals(List.of(replacement)),
        "NeoForge must render the wrapper rather than its unmodified delegate");
    require(
        replacement.applyTransform(
                    ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, new PoseStack(), false)
                == replacement
            && transforms.get() == 1,
        "Apply the native transform once without discarding the held pass");
    require(
        HeldEquipmentRendering.altimeter(ItemDisplayContext.GUI, original) == original,
        "The GUI keeps its complete native instrument model");
    HeldAdapterTestSelection.initialize();
    HeldAdapterTestSelection.enable("minecraft:paper", "irons_spellbooks:pyrium_staff");
    sandpaper();
    pyriumShaft();
    System.out.println(
        "Held custom renderers: contexts, moving scales, render passes and transforms passed");
  }

  @SuppressWarnings("deprecation") // Reproduce the pinned 1.21.1 native renderer/model contract.
  private static void sandpaper() {
    BakedModel icon = fixture(List.of(quad()), new AtomicInteger());
    BakedModel body = fixture(List.of(quad()), new AtomicInteger());
    var perspectives =
        com.google.common.collect.ImmutableMap.<ItemDisplayContext, BakedModel>builder();
    for (var context : ItemDisplayContext.values())
      if (BucketHeldRendering.contextHeld(context)) perspectives.put(context, body);
    var separate =
        new net.neoforged.neoforge.client.model.SeparateTransformsModel.Baked(
            false,
            true,
            false,
            null,
            net.minecraft.client.renderer.block.model.ItemOverrides.EMPTY,
            icon,
            perspectives.build());
    var nativeModel =
        new com.simibubi.create.foundation.item.render.CustomRenderedItemModel(separate);
    for (var context : ItemDisplayContext.values()) {
      PoseStack outer = new PoseStack();
      nativeModel.applyTransform(context, outer, false);
      var matrix = new org.joml.Matrix4f(outer.last().pose());
      BakedModel inner =
          HeldEquipmentRendering.innerModel(
              new ItemStack(Items.PAPER), context, nativeModel.getOriginalModel());
      BakedModel rendered = inner.applyTransform(ItemDisplayContext.NONE, new PoseStack(), false);
      require(
          rendered == (BucketHeldRendering.contextHeld(context) ? body : icon),
          "Create's inner NONE render selects the held sheet only in hands: " + context);
      require(
          outer.last().pose().equals(matrix),
          "Body selection does not apply a second outer hand transform");
      require(nativeModel.isCustomRenderer(), "Keep Create's polishing renderer and item overlay");
    }
  }

  @SuppressWarnings("deprecation") // Iron's still reads the native model's transform table.
  private static void pyriumShaft() {
    var vector = new org.joml.Vector3f(1.0f);
    var nativeHand = new ItemTransform(vector, vector, vector);
    var nativeTransforms =
        new ItemTransforms(
            nativeHand,
            nativeHand,
            nativeHand,
            nativeHand,
            ItemTransform.NO_TRANSFORM,
            ItemTransform.NO_TRANSFORM,
            ItemTransform.NO_TRANSFORM,
            ItemTransform.NO_TRANSFORM,
            com.google.common.collect.ImmutableMap.of());
    AtomicInteger applied = new AtomicInteger();
    BakedModel original = fixture(List.of(quad()), applied, nativeTransforms);
    BakedModel shaft = fixture(List.of(quad()), new AtomicInteger());
    BakedModel routed = HeldEquipmentRendering.pyriumShaft(original, shaft);

    for (var context : ItemDisplayContext.values()) {
      PoseStack expected = new PoseStack();
      PoseStack actual = new PoseStack();
      boolean leftHand = context.name().endsWith("LEFT_HAND");
      original.applyTransform(context, expected, leftHand);
      BakedModel rendered = routed.applyTransform(context, actual, leftHand);
      require(
          rendered == (BucketHeldRendering.contextHeld(context) ? shaft : original),
          "Pyrium Staff selects physical shaft only in hands: " + context);
      require(actual.last().pose().equals(expected.last().pose()), "Keep native grip: " + context);
      require(
          routed.getTransforms().getTransform(context) == nativeTransforms.getTransform(context),
          "The orb and head retain the provider transform: " + context);
    }
    require(applied.get() == 2 * ItemDisplayContext.values().length, "Apply each transform once");
  }

  private static BakedQuad quad() {
    return new BakedQuad(new int[32], -1, Direction.SOUTH, null, true);
  }

  private static BakedModel fixture(List<BakedQuad> quads, AtomicInteger transforms) {
    return fixture(quads, transforms, ItemTransforms.NO_TRANSFORMS);
  }

  private static BakedModel fixture(
      List<BakedQuad> quads, AtomicInteger transforms, ItemTransforms display) {
    return (BakedModel)
        Proxy.newProxyInstance(
            HeldEquipmentRenderingTest.class.getClassLoader(),
            new Class<?>[] {BakedModel.class},
            (proxy, method, arguments) ->
                switch (method.getName()) {
                  case "getQuads" -> quads;
                  case "getTransforms" -> display;
                  case "applyTransform" -> {
                    transforms.incrementAndGet();
                    display
                        .getTransform((ItemDisplayContext) arguments[0])
                        .apply((boolean) arguments[2], (PoseStack) arguments[1]);
                    yield proxy;
                  }
                  case "getRenderPasses" -> List.of(proxy);
                  case "equals" -> proxy == arguments[0];
                  case "hashCode" -> System.identityHashCode(proxy);
                  default -> throw new AssertionError("Unexpected model call " + method.getName());
                });
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
