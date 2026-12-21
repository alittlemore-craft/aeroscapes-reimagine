package dev.aeroscapes.magic.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Preparation selection never casts; only the server commits the selected slot. */
public final class AbilityWheel {
  private static boolean active;
  private static int wheel;

  private AbilityWheel() {}

  public static boolean active() {
    return active;
  }

  public static void open() {
    var game = Minecraft.getInstance();
    if (active || game.screen != null || game.options.hideGui) return;
    wheel = AbilityClient.activeWheel();
    active = true;
    game.mouseHandler.releaseMouse();
  }

  public static void release() {
    if (!active) return;
    int slot = hovered();
    cancel(true);
    if (slot >= 0 || wheel != AbilityClient.activeWheel()) AbilityClient.select(wheel, slot);
  }

  static void showWheel(int index) {
    wheel = index;
  }

  public static void cancel(boolean restoreMouse) {
    boolean owned = active;
    active = false;
    var game = Minecraft.getInstance();
    if (owned
        && restoreMouse
        && game.isWindowActive()
        && game.player != null
        && game.level != null
        && game.screen == null
        && game.getOverlay() == null) game.mouseHandler.grabMouse();
  }

  private static int hovered() {
    var game = Minecraft.getInstance();
    double x =
        game.mouseHandler.xpos()
            * game.getWindow().getGuiScaledWidth()
            / game.getWindow().getScreenWidth();
    double y =
        game.mouseHandler.ypos()
            * game.getWindow().getGuiScaledHeight()
            / game.getWindow().getScreenHeight();
    return AbilityWheelGeometry.sector(
        x - game.getWindow().getGuiScaledWidth() / 2.0,
        y - game.getWindow().getGuiScaledHeight() / 2.0);
  }

  static void render(GuiGraphics graphics, float partialTick) {
    if (!active) return;
    var game = Minecraft.getInstance();
    int centerX = game.getWindow().getGuiScaledWidth() / 2;
    int centerY = game.getWindow().getGuiScaledHeight() / 2;
    int selected = hovered();
    for (int y = -76; y < 76; y += 2) {
      int run = -76;
      int previous = 0;
      for (int x = -76; x <= 76; x += 2) {
        int radius = x * x + y * y;
        int sector = AbilityWheelGeometry.sector(x, y);
        int color =
            radius > 76 * 76 || radius < 30 * 30
                ? 0
                : radius > 73 * 73 || radius < 33 * 33
                    ? 0xffb99a6c
                    : sector == selected ? 0xee53647b : 0xee1b2b3d;
        if (color != previous || x == 76) {
          if (previous != 0)
            graphics.fill(centerX + run, centerY + y, centerX + x, centerY + y + 2, previous);
          run = x;
          previous = color;
        }
      }
    }
    for (int boundary = 0; boundary < AbilityClient.SLOT_COUNT; boundary++) {
      double angle = boundary * Math.PI / 4 + Math.PI / 8;
      for (int radius = 33; radius <= 75; radius++) {
        int x = centerX + (int) Math.round(Math.sin(angle) * radius);
        int y = centerY - (int) Math.round(Math.cos(angle) * radius);
        graphics.fill(x, y, x + 1, y + 1, 0xff627b96);
      }
    }
    graphics.drawCenteredString(
        game.font,
        AbilityClient.text("wheel_number", wheel + 1),
        centerX,
        centerY - 10,
        AbilityWidgets.GOLD);
    int remembered = AbilityClient.selectedSlot(wheel);
    graphics.drawCenteredString(
        game.font,
        Integer.toString((selected < 0 ? remembered : selected) + 1),
        centerX,
        centerY + 2,
        AbilityWidgets.GOLD);
    for (int slot = 0; slot < AbilityClient.SLOT_COUNT; slot++) {
      double angle = slot * Math.PI / 4;
      double outwardX = Math.sin(angle);
      double outwardY = -Math.cos(angle);
      int x = centerX + (int) Math.round(outwardX * 53);
      int y = centerY + (int) Math.round(outwardY * 53);
      String id = AbilityClient.slot(wheel, slot);
      AbilityClient.icon(graphics, id, x - 9, y - 9, 18);
      double progress = AbilityClient.cooldownProgress(AbilityClient.entry(id), partialTick);
      if (progress < 1) AbilityWidgets.cooldownRing(graphics, x, y, 15, progress);

      // Keep the digit clockwise of the ring within its own wedge.
      String number = Integer.toString(slot + 1);
      int numberX = centerX + (int) Math.round(outwardX * 63 - outwardY * 19);
      int numberY = centerY + (int) Math.round(outwardY * 63 + outwardX * 19);
      graphics.drawString(
          game.font,
          number,
          numberX - game.font.width(number) / 2,
          numberY - game.font.lineHeight / 2,
          slot == selected ? AbilityWidgets.GOLD : AbilityWidgets.MUTED,
          false);
    }
    String id = selected < 0 ? "" : AbilityClient.slot(wheel, selected);
    Component name =
        id.isEmpty()
            ? AbilityClient.text(selected < 0 ? "wheel_hint" : "empty")
            : AbilityClient.name(id);
    var entry = AbilityClient.entry(id);
    var lines = entry == null ? List.<Component>of() : AbilityClient.statusLines(entry);
    int lineHeight = game.font.lineHeight + 1;
    int height = 13 + lines.size() * lineHeight;
    // Keep the entire caption clear of the bottom HUD, including the mana bar.
    int y = centerY + 86;
    if (y + height > graphics.guiHeight() - 68) y = centerY - 82 - height;
    graphics.drawCenteredString(game.font, name, centerX, y, AbilityWidgets.GOLD);
    y += 13;
    for (var line : lines) {
      graphics.drawCenteredString(game.font, line, centerX, y, AbilityWidgets.TEXT);
      y += lineHeight;
    }
  }
}
