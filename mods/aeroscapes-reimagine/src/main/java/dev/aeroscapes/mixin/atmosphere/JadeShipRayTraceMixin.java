package dev.aeroscapes.mixin.atmosphere;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.LevelPoseProviderExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "snownee.jade.overlay.RayTracing", remap = false)
@SuppressWarnings("PMD.UnusedPrivateMethod")
abstract class JadeShipRayTraceMixin {
  @WrapMethod(method = "rayTrace")
  private HitResult aeroscapes$useRenderPose(
      Entity viewer, double blockReach, double entityReach, Operation<HitResult> original) {
    var provider = (LevelPoseProviderExtension) viewer.level();
    float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    provider.sable$pushPoseSupplier(ship -> ((ClientSubLevel) ship).renderPose(partialTick));
    try {
      return original.call(viewer, blockReach, entityReach);
    } finally {
      provider.sable$popPoseSupplier();
    }
  }

  @WrapOperation(
      method = "rayTrace",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/Entity;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 aeroscapes$shipEye(Entity viewer, float partialTick, Operation<Vec3> original) {
    return Sable.HELPER.getEyePositionInterpolated(viewer, partialTick);
  }

  @WrapOperation(
      method = "rayTrace",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/phys/HitResult;getLocation()Lnet/minecraft/world/phys/Vec3;"),
      require = 2,
      allow = 2)
  private Vec3 aeroscapes$projectCrosshair(HitResult hit, Operation<Vec3> original, Entity viewer) {
    Vec3 location = original.call(hit);
    if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
      return aeroscapes$projectBlock(viewer.level(), block, location);
    }
    return Sable.HELPER.projectOutOfSubLevel(viewer.level(), location);
  }

  @WrapOperation(
      method = "rayTrace",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/phys/BlockHitResult;getLocation()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 aeroscapes$projectBlockDistance(
      BlockHitResult hit, Operation<Vec3> original, Entity viewer) {
    return aeroscapes$projectBlock(viewer.level(), hit, original.call(hit));
  }

  @WrapOperation(
      method = "rayTrace",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/phys/EntityHitResult;getLocation()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 aeroscapes$projectEntityDistance(
      EntityHitResult hit, Operation<Vec3> original, Entity viewer) {
    return Sable.HELPER.projectOutOfSubLevel(viewer.level(), original.call(hit));
  }

  @Unique
  private static Vec3 aeroscapes$projectBlock(Level level, BlockHitResult hit, Vec3 location) {
    // Jade still needs the plot block position to read its state and block entity.
    var ship = Sable.HELPER.getContaining(level, hit.getBlockPos());
    return ship == null
        ? location
        : ((LevelPoseProviderExtension) level).sable$getPose(ship).transformPosition(location);
  }
}
