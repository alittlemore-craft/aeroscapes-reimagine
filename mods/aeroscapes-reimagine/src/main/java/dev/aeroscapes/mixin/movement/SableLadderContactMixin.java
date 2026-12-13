package dev.aeroscapes.mixin.movement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.Sable;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class SableLadderContactMixin {
  @WrapOperation(
      method = "onClimbable",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/neoforged/neoforge/common/CommonHooks;isLivingOnLadder(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod") // MixinExtras calls this from onClimbable.
  private Optional<BlockPos> aeroscapes$checkTrackedLadder(
      BlockState state,
      Level level,
      BlockPos pos,
      LivingEntity entity,
      Operation<Optional<BlockPos>> original) {
    var nativeContact = original.call(state, level, pos, entity);
    if (nativeContact.isPresent() || !(entity instanceof Player) || entity.isSpectator())
      return nativeContact;
    return aeroscapes$findRung(level, entity);
  }

  @ModifyExpressionValue(
      method = "handleRelativeFrictionAndCalculateMovement",
      at =
          @At(
              value = "FIELD",
              target = "Lnet/minecraft/world/entity/LivingEntity;horizontalCollision:Z"))
  @SuppressWarnings("PMD.UnusedPrivateMethod") // MixinExtras intercepts the collision flag read.
  private boolean aeroscapes$pressingAgainstRung(
      boolean nativeCollision, @Local(argsOnly = true) Vec3 input) {
    if (nativeCollision || input.horizontalDistanceSqr() < 1.0E-7) return nativeCollision;
    if (!((Object) this instanceof Player player) || player.isSpectator()) return false;
    var level = player.level();
    var contact = aeroscapes$findRung(level, player);
    if (contact.isEmpty()) return false;
    var rung = contact.get();
    var ship = Sable.HELPER.getContaining(level, rung);
    if (ship == null) return false;
    var outward = level.getBlockState(rung).getValue(LadderBlock.FACING);
    var movement = input.yRot((float) -Math.toRadians(player.getYRot()));
    var local = ship.logicalPose().transformNormalInverse(movement);
    return local.x * outward.getStepX() + local.z * outward.getStepZ() < -0.05;
  }

  @Unique
  private static Optional<BlockPos> aeroscapes$findRung(Level level, LivingEntity entity) {
    var ship = Sable.HELPER.getTrackingSubLevel(entity);
    if (ship == null && entity.getLastClimbablePos().isPresent()) {
      ship = Sable.HELPER.getContaining(level, entity.getLastClimbablePos().get());
    }
    if (ship == null || ship.isRemoved()) return Optional.empty();

    // Ship motion can leave the player's foot centre beside a rung their body still touches.
    var foot = ship.logicalPose().transformPositionInverse(entity.position());
    var feetBlock = BlockPos.containing(foot.x, foot.y + 0.02, foot.z);
    double radius = entity.getBbWidth() / 2 + 0.025;
    var contact =
        new AABB(
            foot.x - radius,
            foot.y + 0.02,
            foot.z - radius,
            foot.x + radius,
            foot.y + 0.07,
            foot.z + radius);
    for (var candidate :
        BlockPos.betweenClosed(
            BlockPos.containing(contact.minX, contact.minY, contact.minZ),
            BlockPos.containing(contact.maxX, contact.maxY, contact.maxZ))) {
      if (!ship.getPlot().contains(candidate.getX(), candidate.getZ())) continue;
      var rung = level.getBlockState(candidate);
      if (rung.getBlock() instanceof LadderBlock && rung.isLadder(level, candidate, entity)) {
        if (candidate.equals(feetBlock)) return Optional.of(candidate.immutable());
        var shape = rung.getShape(level, candidate);
        if (!shape.isEmpty() && shape.bounds().move(candidate).intersects(contact))
          return Optional.of(candidate.immutable());
      }
    }
    return Optional.empty();
  }
}
