package dev.aeroscapes.mixin.ecology;

import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.mehdinoui.fungidelight.client.renderer.FDMCowRenderer", remap = false)
abstract class FungiCowModelMixin {
  // Fungi Delight supplies both the cow skin and a separate mushroom layer.
  // Fresh Animations' mooshroom mesh reads extra faces from its own texture.
  @Redirect(
      method = "<init>",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;bakeLayer(Lnet/minecraft/client/model/geom/ModelLayerLocation;)Lnet/minecraft/client/model/geom/ModelPart;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static ModelPart aeroscapes$fungiCow(
      EntityRendererProvider.Context context, ModelLayerLocation layer) {
    return layer.equals(ModelLayers.MOOSHROOM)
        ? CowModel.createBodyLayer().bakeRoot()
        : context.bakeLayer(layer);
  }
}
