package dev.aeroscapes.mixin.progression;

import harmonised.pmmo.client.gui.TutorialOverlayGUI;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = TutorialOverlayGUI.class, remap = false)
public interface ProjectMmoSalvageAccess {
  @Accessor("mc")
  void aeroscapes$setClient(Minecraft client);

  @Invoker("gatherSalvageData")
  List<MutableComponent> aeroscapes$salvageData(ItemStack stack);
}
