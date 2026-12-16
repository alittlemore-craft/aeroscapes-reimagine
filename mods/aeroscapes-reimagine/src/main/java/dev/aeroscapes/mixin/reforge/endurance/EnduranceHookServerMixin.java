package dev.aeroscapes.mixin.reforge.endurance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.aeroscapes.equipment.tools.ToolReforges;
import dev.aeroscapes.movement.EnduranceHookReforge;
import dev.aeroscapes.movement.HookReforgeBonuses;
import io.github.alittlemorecraft.endurance.hook.HookItem;
import io.github.alittlemorecraft.endurance.hook.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Hooks.class, remap = false)
abstract class EnduranceHookServerMixin {
  @WrapOperation(
      method = "contact",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static void aeroscapes$wearOnContact(
      ItemStack stack,
      int amount,
      LivingEntity player,
      EquipmentSlot slot,
      Operation<Void> original) {
    int wear = ToolReforges.modifyWear(player, amount, HookReforgeBonuses.of(stack).wearSaving());
    original.call(stack, wear, player, slot);
  }

  @ModifyExpressionValue(
      method = "updateAnchor",
      at =
          @At(
              value = "INVOKE",
              target = "Lio/github/alittlemorecraft/endurance/hook/HookSwing;reelStep(ZZD)D"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static double aeroscapes$payOut(
      double speed, @Local(argsOnly = true) ServerPlayer player) {
    var hook = EnduranceHookReforge.deployment(player);
    return hook == null ? speed : EnduranceHookReforge.payOut(speed, hook.aeroscapes$stack());
  }

  @Inject(
      method = "use",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lio/github/alittlemorecraft/endurance/hook/Hooks;send(Lnet/minecraft/server/level/ServerPlayer;Lio/github/alittlemorecraft/endurance/hook/Hooks$Deployment;)V"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static void aeroscapes$castHunger(
      ServerPlayer player, InteractionHand hand, CallbackInfo callback) {
    EnduranceHookReforge.exhaust(
        player, player.getItemInHand(hand), EnduranceHookReforge.HUNGER_SCALE / 1.5F);
  }

  @Inject(method = "jump", at = @At("HEAD"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static void aeroscapes$jumpHunger(
      CallbackInfo callback, @Local(argsOnly = true) ServerPlayer player) {
    var hook = EnduranceHookReforge.deployment(player);
    if (hook != null) {
      EnduranceHookReforge.exhaust(
          player, hook.aeroscapes$stack(), EnduranceHookReforge.HUNGER_SCALE / 3.0F);
    }
  }

  @WrapOperation(
      method = "updateAnchor",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lio/github/alittlemorecraft/endurance/hook/HookSwing;lengthAfterReel(DDD)D"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static double aeroscapes$windHunger(
      double length,
      double maximum,
      double step,
      Operation<Double> original,
      @Local(argsOnly = true) ServerPlayer player) {
    double wound = original.call(length, maximum, step);
    if (wound < length) {
      var hook = EnduranceHookReforge.deployment(player);
      if (hook != null && hook.aeroscapes$stack().getItem() instanceof HookItem item) {
        var stack = hook.aeroscapes$stack();
        float amount =
            EnduranceHookReforge.HUNGER_SCALE / 75.0F
                + item.agilityLevel(stack, player.level()) * 0.0065F;
        EnduranceHookReforge.exhaust(player, stack, amount);
      }
    }
    return wound;
  }

  @WrapOperation(
      method = "prepareTravel",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lio/github/alittlemorecraft/endurance/hook/HookSwing;prepareTravel(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;DDZZ)Lnet/minecraft/world/phys/Vec3;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private static Vec3 aeroscapes$stabilize(
      Vec3 incoming,
      Vec3 playerFromPivot,
      double radius,
      double reelStep,
      boolean airborne,
      boolean stabilize,
      Operation<Vec3> original,
      @Local(argsOnly = true) Player player,
      @Local(argsOnly = true, ordinal = 0) double length) {
    Vec3 adjusted = original.call(incoming, playerFromPivot, radius, reelStep, airborne, stabilize);
    return EnduranceHookReforge.stabilize(
        player, adjusted, incoming, playerFromPivot, radius, length);
  }
}
