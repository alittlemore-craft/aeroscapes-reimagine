package dev.aeroscapes.mixin.minecolonies;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(
    targets = {
      "com.minecolonies.core.client.render.mobs.barbarians.RendererBarbarian",
      "com.minecolonies.core.client.render.mobs.barbarians.RendererChiefBarbarian",
      "com.minecolonies.core.client.render.mobs.pirates.RendererPirate",
      "com.minecolonies.core.client.render.mobs.pirates.RendererArcherPirate",
      "com.minecolonies.core.client.render.mobs.pirates.RendererChiefPirate",
      "com.minecolonies.core.client.render.mobs.drownedpirates.RendererDrownedPirate",
      "com.minecolonies.core.client.render.mobs.drownedpirates.RendererDrownedArcherPirate",
      "com.minecolonies.core.client.render.mobs.drownedpirates.RendererDrownedChiefPirate"
    },
    remap = false)
abstract class MineColoniesRaiderBodyMixin {
  // The raiders have 64x32 skins. Inflating the body to the armor size also makes
  // it intersect the equipment baked separately by the renderer's superclass.
  @Redirect(
      method = "<init>",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;bakeLayer(Lnet/minecraft/client/model/geom/ModelLayerLocation;)Lnet/minecraft/client/model/geom/ModelPart;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static ModelPart aeroscapes$raiderBody(
      EntityRendererProvider.Context context, ModelLayerLocation layer) {
    if (!layer.equals(ModelLayers.PLAYER_INNER_ARMOR)
        && !layer.equals(ModelLayers.PLAYER_OUTER_ARMOR)) return context.bakeLayer(layer);
    return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0F), 64, 32)
        .bakeRoot();
  }
}
