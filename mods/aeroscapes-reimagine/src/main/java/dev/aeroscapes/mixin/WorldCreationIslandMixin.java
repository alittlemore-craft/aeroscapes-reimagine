package dev.aeroscapes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.aeroscapes.worldgen.client.StartingLocationControl;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.PresetEditorManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
abstract class WorldCreationIslandMixin {
  @Shadow @Final private Button customizeTypeButton;

  @Inject(
      method = "<init>",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/gui/screens/worldselection/SwitchGrid$Builder;build(Ljava/util/function/Consumer;)Lnet/minecraft/client/gui/screens/worldselection/SwitchGrid;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private void aeroscapes$addStartingLocation(
      CreateWorldScreen screen, CallbackInfo callback, @Local GridLayout.RowHelper row) {
    WorldCreationUiState state = screen.getUiState();
    aeroscapes$showFlatEditor(state);
    state.addListener(this::aeroscapes$showFlatEditor);
    StartingLocationControl.add(state, row);
  }

  private void aeroscapes$showFlatEditor(WorldCreationUiState state) {
    customizeTypeButton.visible =
        state.getSettings().selectedDimensions().overworld() instanceof FlatLevelSource;
  }

  // WoVer's editor configures the Nether and End. Only expose the vanilla layer editor.
  @ModifyExpressionValue(
      method = "openPresetEditor",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/gui/screens/worldselection/WorldCreationUiState;getPresetEditor()Lnet/minecraft/client/gui/screens/worldselection/PresetEditor;"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private PresetEditor aeroscapes$flatEditor(PresetEditor original) {
    return customizeTypeButton.visible ? PresetEditorManager.get(WorldPresets.FLAT) : original;
  }
}
