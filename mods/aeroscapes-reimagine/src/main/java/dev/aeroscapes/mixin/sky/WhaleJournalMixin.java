package dev.aeroscapes.mixin.sky;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerAdvancementManager.class)
abstract class WhaleJournalMixin {
  @Shadow @Final private HolderLookup.Provider registries;

  // Dropping an advancement on reload would discard earned progress on the next player save.
  @Inject(
      method =
          "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
      at = @At("HEAD"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private void aeroscapes$filterWhales(
      Map<ResourceLocation, JsonElement> entries,
      ResourceManager manager,
      ProfilerFiller profiler,
      CallbackInfo callback) {
    for (var form : WhaleVariant.values()) {
      if (form.available(registries)) continue;
      aeroscapes$hide(entries, "whale_" + form.id(), "whale");
      if (form == WhaleVariant.CHALK) aeroscapes$hide(entries, "all_whales", form.id());
    }
  }

  @Unique
  private static void aeroscapes$hide(
      Map<ResourceLocation, JsonElement> entries, String name, String criterion) {
    var id = ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "sky_journal/" + name);
    if (!(entries.get(id) instanceof JsonObject goal)
        || !(goal.get("criteria") instanceof JsonObject criteria)
        || !criteria.has(criterion)) return;
    // Exposure checks the saved form, which intentionally survives a missing habitat.
    var locked = new JsonObject();
    locked.addProperty("trigger", "minecraft:impossible");
    criteria.add(criterion, locked);
    if (goal.get("display") instanceof JsonObject display) {
      display.addProperty("hidden", true);
      if (display.get("icon") instanceof JsonObject icon
          && icon.has("id")
          && icon.get("id").getAsString().startsWith("betterend:"))
        icon.addProperty("id", "minecraft:end_stone");
    }
  }
}
