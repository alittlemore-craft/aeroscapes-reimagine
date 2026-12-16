package dev.aeroscapes.mixin.atmosphere;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.aeroscapes.atmosphere.ArmoryCompatibility;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import traben.entity_model_features.models.IEMFModel;

@Mixin(HumanoidArmorLayer.class)
abstract class ArmoryArmorLayerMixin {
  @Unique private final Map<ResourceLocation, Boolean> aeroscapes$armoryResources = new HashMap<>();

  @Unique
  private final Map<HumanoidModel<?>, HumanoidModel<?>> aeroscapes$nativeModels = new HashMap<>();

  @WrapOperation(
      method =
          "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;getArmorModelHook(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/client/model/HumanoidModel;)Lnet/minecraft/client/model/Model;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private Model aeroscapes$matchArmorUv(
      HumanoidArmorLayer<?, ?, ?> renderer,
      LivingEntity entity,
      ItemStack stack,
      EquipmentSlot slot,
      HumanoidModel<?> selected,
      Operation<Model> original) {
    // Mob renderers can also bake the player layers, including MineColonies pirate hats.
    if (!(stack.getItem() instanceof ArmorItem item)
        || !(selected instanceof IEMFModel emf)
        || !emf.emf$isEMFModel()) {
      return original.call(renderer, entity, stack, slot, selected);
    }

    var root = emf.emf$getEMFRootModel();
    var directory = root.directoryContext;
    if (directory == null
        || !aeroscapes$fromArmory(ResourceLocation.parse(directory.getFinalFileLocation()))) {
      return original.call(renderer, entity, stack, slot, selected);
    }

    // The legacy CEM is shared by the whole slot. Its UVs only fit the redesigned atlas.
    boolean inner = slot == EquipmentSlot.LEGS;
    var layers = item.getMaterial().value().layers();
    if (!layers.isEmpty()
        && layers.stream()
            .allMatch(
                layer ->
                    aeroscapes$fromArmory(
                        ClientHooks.getArmorTexture(entity, stack, layer, inner, slot)))) {
      return original.call(renderer, entity, stack, slot, selected);
    }

    var nativeModel =
        aeroscapes$nativeModels.computeIfAbsent(
            selected, ignored -> new HumanoidArmorModel<>(root.vanillaRoot));
    ClientHooks.copyModelProperties(selected, nativeModel);
    return original.call(renderer, entity, stack, slot, nativeModel);
  }

  @Unique
  private boolean aeroscapes$fromArmory(ResourceLocation resource) {
    return aeroscapes$armoryResources.computeIfAbsent(
        resource,
        id -> ArmoryCompatibility.supplies(Minecraft.getInstance().getResourceManager(), id));
  }
}
