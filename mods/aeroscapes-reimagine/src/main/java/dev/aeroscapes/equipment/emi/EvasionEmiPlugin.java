package dev.aeroscapes.equipment.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@EmiEntrypoint
public final class EvasionEmiPlugin implements EmiPlugin {
  @Override
  public void register(EmiRegistry registry) {
    guide(registry, "revealing_device", "revealing_device", "revealing_powder");
    guide(registry, "generator", "smoke_generator", "advanced_smoke_generator", "smoke_medium");
  }

  private static void guide(EmiRegistry registry, String topic, String... items) {
    var stacks =
        Arrays.stream(items)
            .map(item -> ResourceLocation.fromNamespaceAndPath("evasion", item))
            .filter(BuiltInRegistries.ITEM::containsKey)
            .map(BuiltInRegistries.ITEM::get)
            .<EmiIngredient>map(EmiStack::of)
            .toList();
    if (stacks.size() != items.length) return;
    String key = "aeroscapes_reimagine.emi.evasion." + topic;
    registry.addRecipe(
        new EmiInfoRecipe(
            stacks,
            List.of(Component.translatable(key + ".use"), Component.translatable(key + ".cost")),
            ResourceLocation.fromNamespaceAndPath(
                "aeroscapes_reimagine", "/info/evasion/" + topic)));
  }
}
