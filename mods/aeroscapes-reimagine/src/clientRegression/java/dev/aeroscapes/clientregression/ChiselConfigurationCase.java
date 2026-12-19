package dev.aeroscapes.clientregression;

import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import team.creative.littletiles.client.LittleTilesClient;

final class ChiselConfigurationCase {
  private ChiselConfigurationCase() {}

  static void add(ClientTest test) {
    test.fixture("chisel");
    var chisel = BuiltInRegistries.ITEM.get(ResourceLocation.parse("littletiles:chisel"));
    test.step(
        "Equip the chisel",
        () -> test.command("item replace entity @s weapon.mainhand with littletiles:chisel"));
    test.await("The chisel is in hand", () -> test.game.player.getMainHandItem().is(chisel));
    test.step(
        "Configure the chisel", () -> KeyMapping.click(LittleTilesClient.KEY_CONFIGURE.getKey()));
    test.await(
        "CreativeCore opened the chisel settings",
        () ->
            test.screen(
                "team.creative.creativecore.common.gui.integration.ContainerScreenIntegration"));
    test.step("Save the configuration", () -> test.game.screen.onClose());
    test.await(
        "Return to the world with the chisel",
        () -> test.game.screen == null && test.game.player.getMainHandItem().is(chisel));
  }
}
