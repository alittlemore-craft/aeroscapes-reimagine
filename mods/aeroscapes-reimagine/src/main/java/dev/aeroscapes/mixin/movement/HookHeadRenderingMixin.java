package dev.aeroscapes.mixin.movement;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.yori3o.yo_hooks.common.client.render.LegacyHookRenderer;
import io.github.alittlemorecraft.held_models.compat.HeldEquipmentRendering;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LegacyHookRenderer.class, remap = false)
abstract class HookHeadRenderingMixin {
  @WrapOperation(
      method =
          "render(Lcom/yori3o/yo_hooks/common/entity/HookEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"),
      require = 1,
      allow = 1)
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private void aeroscapes$drawHookHead(
      ItemRenderer renderer,
      ItemStack stack,
      ItemDisplayContext context,
      int light,
      int overlay,
      PoseStack pose,
      MultiBufferSource buffers,
      Level level,
      int seed,
      Operation<Void> original) {
    var mesh = HeldEquipmentRendering.hookHead(stack);
    if (mesh == null) {
      original.call(renderer, stack, context, light, overlay, pose, buffers, level, seed);
      return;
    }
    // The mesh already defines the GROUND transform that aligns its stem with the tether.
    renderer.render(stack, context, false, pose, buffers, light, overlay, mesh);
  }
}
