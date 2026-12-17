package dev.aeroscapes.progression.client;

import dev.aeroscapes.mixin.progression.ProjectMmoSalvageAccess;
import harmonised.pmmo.client.gui.TutorialOverlayGUI;
import harmonised.pmmo.config.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin("pmmo")
public final class SalvageJadePlugin implements IWailaPlugin {
  @Override
  public void registerClient(IWailaClientRegistration registration) {
    registration.registerBlockComponent(new SalvageHint(), Block.class);
    NeoForge.EVENT_BUS.addListener(SalvageHint::hideTutorial);
  }

  private static final class SalvageHint implements IBlockComponentProvider {
    private static final ResourceLocation ID =
        ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "salvage");
    private final ProjectMmoSalvageAccess tutorial =
        (ProjectMmoSalvageAccess) new TutorialOverlayGUI();

    private static void hideTutorial(RenderGuiLayerEvent.Pre event) {
      if (event.getLayer() instanceof TutorialOverlayGUI) event.setCanceled(true);
    }

    @Override
    public ResourceLocation getUid() {
      return ID;
    }

    @Override
    public boolean isRequired() {
      // Project MMO already owns the salvage tips toggle.
      return true;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor block, IPluginConfig config) {
      if (!block.showDetails()
          || !Config.SALVAGE_HIGHLIGHTS.get()
          || block.getBlock()
              != BuiltInRegistries.BLOCK.get(Config.server().general().salvageBlock())) return;

      var player = block.getPlayer();
      var stack = player.getMainHandItem();
      if (stack.isEmpty()) stack = player.getOffhandItem();
      if (stack.isEmpty()) return;
      var client = Minecraft.getInstance();
      // The native overlay normally initializes this field in its first render.
      tutorial.aeroscapes$setClient(client);
      var details = tutorial.aeroscapes$salvageData(stack);
      if (details.isEmpty()) return;
      tooltip.add(
          Component.translatable(
              "aeroscapes_reimagine.salvage.hint",
              client.options.keyShift.getTranslatedKeyMessage(),
              client.options.keyUse.getTranslatedKeyMessage()));
      if (player.isCrouching()) details.forEach(tooltip::add);
    }
  }
}
