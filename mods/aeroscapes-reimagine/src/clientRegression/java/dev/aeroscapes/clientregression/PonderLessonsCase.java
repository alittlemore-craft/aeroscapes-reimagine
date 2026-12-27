package dev.aeroscapes.clientregression;

import static dev.aeroscapes.clientregression.ClientTest.require;

import com.sun.jna.NativeLong;
import com.sun.jna.platform.unix.X11;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.RecipeScreen;
import dev.emi.emi.screen.WidgetGroup;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.createmod.ponder.enums.PonderKeybinds;
import net.createmod.ponder.foundation.PonderIndex;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.PonderTooltipHandler;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class PonderLessonsCase {
  private record Entry(String id, String lesson, int captions, int skip) {
    Item item() {
      return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }
  }

  private final ClientTest test;
  private final Set<String> viewed = new HashSet<>();
  private ItemStack hovered = ItemStack.EMPTY;
  private final Consumer<ItemStack> tooltip = stack -> hovered = stack;
  private CompletableFuture<Void> reloading;
  private boolean pendingFrame;

  private PonderLessonsCase(ClientTest test) {
    this.test = test;
  }

  static void add(ClientTest test) {
    EvasionDeckClientCase.createWorld(test, "ponder-lessons");
    new PonderLessonsCase(test).schedule(true, true, true, true);
  }

  private void schedule(boolean evasion, boolean endurance, boolean create, boolean emi) {
    var game = test.game;
    var entries = new ArrayList<Entry>();
    if (evasion) {
      entries.add(new Entry("evasion:revealing_device", "revealing_device", 4, 0));
      entries.add(new Entry("evasion:revealing_powder", "revealing_device", 4, 0));
      if (create) {
        entries.add(new Entry("evasion:smoke_generator", "smoke_generator", 6, 0));
        entries.add(
            new Entry("evasion:advanced_smoke_generator", "advanced_smoke_generator", 6, 0));
      }
    }
    if (endurance) {
      for (var id : List.of("climbing_rope", "iron_anchor", "sliding_ring")) {
        entries.add(new Entry("endurance:" + id, "rope_tension", 7, 3));
      }
      for (var tier : List.of("", "reinforced_")) {
        entries.add(new Entry("endurance:" + tier + "climbing_pick", "climbing_picks", 5, 0));
        entries.add(new Entry("endurance:" + tier + "safety_tether", "safety_tether", 5, 0));
        entries.add(new Entry("endurance:" + tier + "zipline_trolley", "zipline_trolley", 6, 0));
      }
      entries.add(new Entry("endurance:stopper_ring", "stopper_ring", 5, 0));
      entries.add(new Entry("endurance:copper_stopper_ring", "stopper_ring", 5, 0));
    }
    test.step(
        "Verify private display and loaded providers",
        () -> {
          privateDisplay();
          var mods = ModList.get();
          require(mods.isLoaded("evasion") == evasion, "Unexpected Evasion installation");
          require(mods.isLoaded("endurance") == endurance, "Unexpected Endurance installation");
          require(mods.isLoaded("create") == create, "Unexpected Create installation");
          require(mods.isLoaded("emi") == emi, "Unexpected EMI installation");
          provider("ponder", "1.0.82+mc1.21.1");
          provider("flywheel", "1.0.6");
          require(List.of("ru_ru", "en_us").contains(language()), "Unsupported test language");
          ClientRegression.LOG.info("Ponder lesson language {}", language());
          test.command("gamemode survival");
        });
    for (int i = 0; i < entries.size(); i++) {
      var command = "item replace entity @s inventory." + i + " with " + entries.get(i).id();
      test.step(command, () -> test.command(command));
    }
    test.await(
        "Receive all survival inventory stacks",
        () -> {
          if (game.gameMode.getPlayerMode() != GameType.SURVIVAL) return false;
          for (int i = 0; i < entries.size(); i++) {
            if (!game.player.getInventory().getItem(9 + i).is(entries.get(i).item())) return false;
          }
          return true;
        });
    test.step(
        "Check initial Ponder registrations", () -> registrations(entries, evasion && create));
    test.step(
        "Index a lesson item without hovering over it",
        () -> {
          var stack = new ItemStack(entries.getFirst().item());
          var indexed = new ArrayList<Component>();
          CompletableFuture.runAsync(() -> PonderTooltipHandler.addToTooltip(indexed, stack))
              .join();
          require(indexed.isEmpty(), "Background indexing rendered a Ponder progress bar");
        });
    test.step("Reload client resources", () -> reloading = game.reloadResourcePacks());
    test.await(
        "Retain Ponder registrations after reload",
        180,
        () -> {
          if (!reloading.isDone() || game.getOverlay() != null) return false;
          reloading.join();
          registrations(entries, evasion && create);
          PonderTooltipHandler.registerHoveredPonderStackCallback(tooltip);
          return true;
        });
    for (var entry : entries) open(entry, false);
    if (emi) for (var entry : entries) open(entry, true);
    test.step(
        "Stop tracking Ponder tooltips",
        () -> PonderTooltipHandler.removeHoveredPonderStackCallback(tooltip));
    if (emi && endurance) reforge();
  }

  private static void provider(String id, String version) {
    var providers =
        ModList.get().getMods().stream().filter(mod -> mod.getModId().equals(id)).toList();
    require(
        providers.size() == 1 && providers.getFirst().getVersion().toString().equals(version),
        "Expected one " + id + " " + version + ", got " + providers);
  }

  private static void registrations(List<Entry> entries, boolean generators) {
    var scenes = PonderIndex.getSceneAccess();
    for (var entry : entries) {
      var id = ResourceLocation.parse(entry.id());
      require(scenes.doScenesExistForId(id), "Missing Ponder entry " + id);
      int expected = entry.lesson().equals("zipline_trolley") ? 2 : entry.skip() + 1;
      long count =
          scenes.getRegisteredEntries().stream().filter(e -> e.getKey().equals(id)).count();
      require(count == expected, "Unexpected Ponder scene count for " + id + ": " + count);
    }
    for (var id : List.of("evasion:smoke_generator", "evasion:advanced_smoke_generator")) {
      require(
          scenes.doScenesExistForId(ResourceLocation.parse(id)) == generators,
          "Unexpected scene availability for " + id);
    }
  }

  private void open(Entry entry, boolean emi) {
    String label = (emi ? "EMI " : "inventory ") + entry.id();
    var game = test.game;
    test.step(
        "Open " + label,
        () -> {
          if (game.screen == null) KeyMapping.click(game.options.keyInventory.getKey());
        });
    test.await("Survival inventory visible", () -> test.screen(InventoryScreen.class));
    if (emi) {
      test.await("Find " + label, 45, () -> Sidebar.search(entry.item()));
      test.await("Locate " + label, () -> Sidebar.hover(this, entry.item()));
    } else {
      test.step(
          "Locate " + label,
          () -> {
            var inventory = (InventoryScreen) game.screen;
            var slot =
                inventory.getMenu().slots.stream()
                    .filter(s -> s.getItem().is(entry.item()))
                    .findFirst()
                    .orElseThrow();
            hover(inventory.getGuiLeft() + slot.x + 8, inventory.getGuiTop() + slot.y + 8);
          });
    }
    test.await(
        "Ponder tooltip on " + label,
        () -> {
          if (hovered.is(entry.item())) return true;
          // A narrower EMI search can move a result after the first pointer event.
          if (emi) Sidebar.hover(this, entry.item());
          return false;
        });
    capture((emi ? "emi-" : "inventory-") + entry.id().split(":")[1]);
    test.step("Hold the configured Ponder key", () -> press(true));
    test.await("Open lesson from " + label, 25, () -> game.screen instanceof PonderUI);
    test.step(
        "Release Ponder and check subject",
        () -> {
          press(false);
          require(ui().getSubject().is(entry.item()), "Wrong subject for " + label);
          ui().setComfyReadingEnabled(false);
        });
    if (!emi && entry.id().equals("endurance:climbing_rope")) {
      lesson(new Entry(entry.id(), "rope_cast", 7, 0));
      next();
      lesson(new Entry(entry.id(), "rope_piton", 7, 0));
      next();
      lesson(new Entry(entry.id(), "rope_redirect", 5, 0));
      next();
    } else for (int i = 0; i < entry.skip(); i++) next();
    lesson(entry);
    if (entry.lesson().equals("zipline_trolley")) {
      next();
      lesson(new Entry(entry.id(), "rope_tension", 7, 0));
    }
    test.step("Close lesson", () -> test.key(GLFW.GLFW_KEY_ESCAPE));
    test.await("Leave Ponder", () -> game.screen == null || test.screen(InventoryScreen.class));
  }

  private void next() {
    test.step("Next lesson", () -> require(ui().mouseScrolled(0, 0, 0, 1), "Missing next lesson"));
  }

  private void reforge() {
    var game = test.game;
    test.step(
        "Open inventory for EMI",
        () -> {
          if (game.screen == null) KeyMapping.click(game.options.keyInventory.getKey());
        });
    test.await("Inventory before reforging", () -> test.screen(InventoryScreen.class));
    var pick =
        ResourceLocation.parse(
            "aeroscapes_reimagine:/reforging/endurance/reinforced_climbing_pick");
    var ring = ResourceLocation.parse("aeroscapes_reimagine:/reforging/endurance/stopper_ring");
    test.await(
        "Find the reinforced pick reforge in EMI",
        90,
        () -> {
          var manager = EmiApi.getRecipeManager();
          var recipe = manager.getRecipe(pick);
          if (recipe == null) return false;
          require(manager.getRecipe(ring) == null, "A stopper without grades has a reforge recipe");
          EmiApi.displayRecipe(recipe);
          return true;
        });
    test.await("Open the recipe page", () -> test.screen(RecipeScreen.class));
    for (int grade = 0; grade < 6; grade++) {
      int row = grade;
      test.step(
          "Select grade " + row,
          () -> {
            var screen = (RecipeScreen) game.screen;
            var group = recipeGroup(screen, pick);
            int x = group.x() + 10, y = group.y() + 40 + row * 12;
            hover(x, y);
            require(screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT), "Missing grade " + row);
            screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
            hover(group.x() + 8, group.y() + 8);
          });
      capture("reforge-pick-" + row);
    }
    test.step(
        "Hover the legendary result",
        () -> {
          var group = recipeGroup((RecipeScreen) game.screen, pick);
          hover(group.x() + 120, group.y() + 43);
        });
    // The X11 motion is delivered after the current render frame.
    int[] settled = {0};
    test.await(
        "Show the hovered pick",
        () -> {
          var group = recipeGroup((RecipeScreen) game.screen, pick);
          var window = game.getWindow();
          double x =
              game.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
          double y =
              game.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
          return Math.abs(x - group.x() - 120) < 2
              && Math.abs(y - group.y() - 43) < 2
              && ++settled[0] >= 6;
        });
    capture("reforge-pick-legendary-tooltip");
    test.step("Return to inventory", () -> game.screen.onClose());
    test.await("Leave EMI", () -> game.screen == null || test.screen(InventoryScreen.class));
  }

  private static WidgetGroup recipeGroup(RecipeScreen screen, ResourceLocation recipe) {
    try {
      var field = RecipeScreen.class.getDeclaredField("currentPage");
      field.setAccessible(true);
      for (var group : (List<?>) field.get(screen)) {
        if (group instanceof WidgetGroup page
            && page.recipe != null
            && recipe.equals(page.recipe.getId())) return page;
      }
      throw new AssertionError("Missing visible EMI recipe " + recipe);
    } catch (ReflectiveOperationException error) {
      throw new IllegalStateException(error);
    }
  }

  private PonderUI ui() {
    return (PonderUI) test.game.screen;
  }

  private String language() {
    return test.game.getLanguageManager().getSelected();
  }

  private void lesson(Entry entry) {
    var id = ResourceLocation.parse(entry.id()).withPath(entry.lesson());
    test.await("Play " + id, () -> ui().getActiveScene().getCurrentTime() > 8);
    test.step(
        "Check " + id + " captions",
        () -> {
          var scene = ui().getActiveScene();
          require(id.equals(scene.getId()), "Unexpected lesson " + scene.getId());
          require(scene.getKeyframeCount() == entry.captions(), "Missing steps for " + id);
          for (int i = 0; i <= entry.captions(); i++) {
            caption(scene, i == 0 ? "header" : "text_" + i);
          }
        });
    if (!viewed.add(entry.lesson())) return;
    var frames =
        entry.id().startsWith("endurance:")
            ? new GearFrames(test, "lesson-" + entry.lesson())
            : null;
    for (int i = 0; i < entry.captions(); i++) {
      int frame = i;
      test.await(
          "Play " + id + " step " + (i + 1),
          40,
          () -> {
            var scene = ui().getActiveScene();
            return id.equals(scene.getId())
                && scene.getCurrentTime() >= scene.getKeyframeTime(frame) + 28;
          });
      capture(entry.lesson() + "-" + (i + 1));
    }
    test.await("Complete " + id, 40, () -> ui().getActiveScene().isFinished());
    if (frames != null) frames.finish();
  }

  private void caption(PonderScene scene, String suffix) {
    var id = scene.getId();
    String key = id.getNamespace() + ".ponder." + id.getPath() + "." + suffix;
    String text = scene.getString(suffix);
    require(!text.isBlank() && !text.equals(key) && text.equals(I18n.get(key)), "Missing " + key);
    require(
        text.matches(".*[А-Яа-яЁё].*") == language().equals("ru_ru"), "Wrong language for " + key);
  }

  private void capture(String name) {
    test.step(
        "Capture " + name,
        () -> {
          pendingFrame = true;
          NeoForge.EVENT_BUS.addListener(
              RenderFrameEvent.Post.class,
              new Consumer<RenderFrameEvent.Post>() {
                @Override
                public void accept(RenderFrameEvent.Post event) {
                  NeoForge.EVENT_BUS.unregister(this);
                  var game = test.game;
                  try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                    var directory =
                        game.gameDirectory.toPath().resolve("lessons").resolve(language());
                    Files.createDirectories(directory);
                    image.writeToFile(directory.resolve(name + ".png"));
                    pendingFrame = false;
                  } catch (IOException error) {
                    throw new UncheckedIOException(error);
                  }
                }
              });
        });
    test.await("Wait for rendered frame", () -> !pendingFrame);
  }

  private void hover(int x, int y) {
    var window = test.game.getWindow();
    hovered = ItemStack.EMPTY;
    int pixelX = (int) ((x + .5) * window.getScreenWidth() / window.getGuiScaledWidth());
    int pixelY = (int) ((y + .5) * window.getScreenHeight() / window.getGuiScaledHeight());
    input(
        display -> {
          GLFW.glfwFocusWindow(window.getWindow());
          require(
              X11.XTest.INSTANCE.XTestFakeMotionEvent(
                      display, 0, window.getX() + pixelX, window.getY() + pixelY, new NativeLong(0))
                  != 0,
              "Cannot move the pointer on the disposable display");
        });
    ClientRegression.LOG.info(
        "Ponder hover at {}, {} in {} x {}",
        pixelX,
        pixelY,
        window.getScreenWidth(),
        window.getScreenHeight());
  }

  private static final class Sidebar {
    static boolean search(Item item) {
      if (EmiApi.getIndexStacks().stream().noneMatch(stack -> stack.getItemStack().is(item)))
        return false;
      EmiApi.setSearchText(item.getDescription().getString());
      return true;
    }

    static boolean hover(PonderLessonsCase scenario, Item item) {
      var panel = EmiScreenManager.getSearchPanel();
      if (panel == null || panel.space == null) return false;
      var stacks = panel.space.getPage(panel.page);
      for (int i = 0; i < stacks.size(); i++) {
        if (!(stacks.get(i) instanceof EmiStack stack) || !stack.getItemStack().is(item)) continue;
        int x = panel.space.getRawX(i) + 9;
        int y = panel.space.getRawY(i) + 9;
        var interaction = EmiScreenManager.getHoveredStack(x, y, false, true);
        if (!(interaction instanceof EmiScreenManager.SidebarEmiStackInteraction)
            || !(interaction.getStack() instanceof EmiStack result)
            || !result.getItemStack().is(item)) continue;
        scenario.hover(x, y);
        return true;
      }
      return false;
    }
  }

  private String privateDisplay() {
    var display = System.getenv("DISPLAY");
    var authority = System.getenv("XAUTHORITY");
    var runtime = Path.of(System.getenv("XDG_RUNTIME_DIR"));
    require(
        display != null
            && display.matches(":[0-9]+")
            && authority != null
            && authority.contains("/xvfb-run.")
            && runtime
                .getParent()
                .equals(test.game.gameDirectory.toPath().toAbsolutePath().normalize())
            && runtime.getFileName().toString().startsWith("client-runtime-")
            && "null".equals(System.getenv("ALSOFT_DRIVERS"))
            && System.getenv("WAYLAND_DISPLAY") == null,
        "Ponder input requires the project runner's private Xvfb");
    return display;
  }

  // Ponder polls the native GLFW key state, so a Minecraft key callback alone cannot hold it.
  private void press(boolean pressed) {
    input(
        display ->
            PonderKeybinds.register(
                mapping -> {
                  int scan = GLFW.glfwGetKeyScancode(mapping.getKey().getValue());
                  require(
                      scan > 0
                          && X11.XTest.INSTANCE.XTestFakeKeyEvent(
                                  display, scan, pressed, new NativeLong(0))
                              != 0,
                      "Cannot change the Ponder key state");
                }));
  }

  private void input(Consumer<X11.Display> action) {
    var display = X11.INSTANCE.XOpenDisplay(privateDisplay());
    require(display != null, "Cannot connect to the disposable display");
    try {
      action.accept(display);
      X11.INSTANCE.XSync(display, false);
    } finally {
      X11.INSTANCE.XCloseDisplay(display);
    }
  }
}
