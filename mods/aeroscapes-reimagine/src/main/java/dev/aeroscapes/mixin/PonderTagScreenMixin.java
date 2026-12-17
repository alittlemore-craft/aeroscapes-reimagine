package dev.aeroscapes.mixin;

import net.createmod.ponder.foundation.ui.PonderTagScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = PonderTagScreen.class, remap = false)
abstract class PonderTagScreenMixin {
  // Ponder 1.0.82 puts buttons at Z 420 before scaling their item models. Give the entire
  // styled tooltip the same head start, keeping its background, border and text together.
  @ModifyArg(
      method = "renderWindowForeground",
      at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
      index = 2)
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private float aeroscapes$raiseTagTooltip(float depth) {
    return depth + 420.0F;
  }
}
