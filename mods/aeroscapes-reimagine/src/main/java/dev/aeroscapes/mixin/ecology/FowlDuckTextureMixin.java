package dev.aeroscapes.mixin.ecology;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "aqario.fowlplay.common.entity.variant.DuckVariant", remap = false)
abstract class FowlDuckTextureMixin {
  @Shadow
  public abstract ResourceLocation texture(boolean baby, boolean domestic);

  // Fowl Play 1.2.3 requests pekin__duck.png for bred ducks but ships only the parents' coats.
  @ModifyReturnValue(method = "texture", at = @At("RETURN"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private ResourceLocation aeroscapes$inheritedCoat(
      ResourceLocation selected, boolean baby, boolean domestic) {
    if (domestic && Minecraft.getInstance().getResourceManager().getResource(selected).isEmpty())
      return texture(false, false);
    return selected;
  }
}
