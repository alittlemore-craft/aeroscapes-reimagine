package dev.aeroscapes.clientregression;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(value = "aeroscapes_client_regression", dist = Dist.CLIENT)
public final class ClientRegression {
  static final Logger LOG = LogUtils.getLogger();
  private static final String PREFIX = "aeroscapes.clientRegression.";
  private static final List<Scenario> SCENARIOS =
      List.of(
          new Scenario("1.5.0", "ledge", LedgeClientCase::add, Scope.EXPLICIT),
          new Scenario("1.5.0", "ledge-rescue", LedgeRescueCase::add, Scope.EXPLICIT),
          new Scenario("1.5.0", "moving-ledge", MovingDeckLedgeCase::add, Scope.EXPLICIT),
          new Scenario("1.5.0", "chisel", ChiselConfigurationCase::add, Scope.EXPLICIT),
          new Scenario("1.6.0", "sky-fauna", SkyFaunaClientCase::add, Scope.EXPLICIT),
          new Scenario("1.6.0", "sky-fauna-tail", SkyFaunaClientCase::tail, Scope.EXPLICIT),
          new Scenario("1.6.0", "sky-fauna-motion", SkyFaunaClientCase::motion, Scope.EXPLICIT),
          new Scenario("1.6.0", "climbing-gear", ClimbingGearClientCase::add, Scope.EXPLICIT),
          new Scenario("1.6.0", "ponder-lessons", PonderLessonsCase::add, Scope.EXPLICIT),
          new Scenario(
              "1.6.0", "evasion-generator", EvasionGeneratorClientCase::add, Scope.EXPLICIT),
          new Scenario("1.4.5", "evasion-deck", EvasionDeckClientCase::add, Scope.EXPLICIT),
          new Scenario("1.4.5", "evasion-crouch", EvasionDeckClientCase::addCrouch, Scope.EXPLICIT),
          new Scenario("1.4.2", "weather", WeatherClientCase::add, Scope.EXPLICIT),
          new Scenario("1.4.2", "weavers-plushies", WeaversPlushiesClientCase::add, Scope.EXPLICIT),
          new Scenario("1.4.1", BrandedStartupCase.NAME, BrandedStartupCase::add, Scope.EXPLICIT),
          new Scenario("1.4.0", "glider-stamina", GliderStaminaClientCase::add, Scope.RELEASE),
          new Scenario(
              "1.3.1", "visual-compatibility", VisualCompatibilityCase::add, Scope.EXPLICIT),
          new Scenario("1.1.1", "jade-harvest-tools", JadeHarvestToolsCase::add, Scope.RELEASE),
          new Scenario("1.1.1", "workshop-tabs", WorkshopTabsCase::add, Scope.RELEASE),
          new Scenario(
              "1.1.0",
              "hook-and-livestock-rendering",
              test -> HookAndLivestockRenderingCase.add(test),
              Scope.RELEASE),
          new Scenario(
              "1.0.0", "smoke-pursuit-network", SmokeNetworkClientCase::add, Scope.EXPLICIT),
          new Scenario(
              "1.0.0", "moving-ship-tracking", MovingShipTrackingClientCase::add, Scope.RELEASE),
          new Scenario(
              "0.18.0", "sable-client-lighting", SableLightingClientCase::add, Scope.RELEASE),
          new Scenario("0.17.0", "survival-talents", SurvivalTalentClientCase::add, Scope.RELEASE),
          new Scenario("0.15.0", "rescue-journal", RescueClientCase::add, Scope.RELEASE),
          new Scenario("0.15.0", "resident-errand", ResidentScenario::add, Scope.RELEASE),
          new Scenario(
              "0.15.0", "keeper-trade", KeeperClientScenario::addNoDestination, Scope.MILESTONE),
          new Scenario(
              "0.15.0", "keeper-waypoint", KeeperClientScenario::addDestination, Scope.RELEASE),
          new Scenario(
              "1.0.2", "curios-slot-animation", CuriosSlotAnimationCase::add, Scope.RELEASE),
          new Scenario("0.15.0", "freight-journal", FreightClientCase::add, Scope.RELEASE),
          new Scenario(
              "0.15.0",
              "keeper-waypoint-persistence",
              KeeperClientScenario::addPersistence,
              Scope.REPLAY),
          new Scenario(
              "0.15.0",
              "keeper-waypoint-observer",
              KeeperClientScenario::addObserver,
              Scope.REPLAY));

  private final ArrayDeque<Scenario> selected = new ArrayDeque<>();
  private final List<Result> completed = new ArrayList<>();
  private Path report;
  private Properties fixtures;
  private String suite;
  private long readyMillis;
  private long startNanos;
  private ClientTest test;
  private boolean finished;

  public ClientRegression() {
    suite = System.getProperty(PREFIX + "suite");
    if (suite == null) return;
    report = Path.of(System.getProperty(PREFIX + "report")).toAbsolutePath().normalize();
    fixtures = new Properties();
    try (var reader = Files.newBufferedReader(Path.of(System.getProperty(PREFIX + "fixtures")))) {
      fixtures.load(reader);
    } catch (IOException failure) {
      throw new UncheckedIOException("Cannot read client regression fixtures", failure);
    }
    String cases = System.getProperty(PREFIX + "cases", "");
    var requested = cases.isBlank() ? List.<String>of() : Arrays.asList(cases.split(","));
    SCENARIOS.stream()
        .filter(scenario -> suite.equals("all") || suite.equals(scenario.release()))
        .filter(
            scenario ->
                requested.isEmpty()
                    ? scenario.scope() == Scope.RELEASE
                        || suite.equals("all") && scenario.scope() == Scope.MILESTONE
                    : requested.contains(scenario.name()))
        .forEach(selected::add);
    if (selected.isEmpty() || !requested.isEmpty() && selected.size() != requested.size()) {
      throw new IllegalArgumentException(
          "Unknown client integration selection: " + suite + " " + cases);
    }
    if (selected.stream().anyMatch(scenario -> scenario.name().equals(BrandedStartupCase.NAME))) {
      BrandedStartupCase.watchLoadingFrame(report.getParent());
    }
    NeoForge.EVENT_BUS.addListener(this::tick);
  }

  private void tick(ClientTickEvent.Post event) {
    if (finished) return;
    var game = Minecraft.getInstance();
    if (readyMillis == 0) {
      if (!(game.screen instanceof TitleScreen) || game.getOverlay() != null) return;
      game.options.pauseOnLostFocus = false;
      readyMillis = ManagementFactory.getRuntimeMXBean().getUptime();
      LOG.info("Client integration suite {} reached menu after {} ms", suite, readyMillis);
      writeReport(false);
    }
    if (test == null && !selected.isEmpty()) {
      startNanos = System.nanoTime();
      test = new ClientTest(game, fixtures);
      LOG.info("Running client integration case {}", selected.getFirst().name());
      test.schedule(selected.getFirst().steps());
    }
    if (test != null && test.tick()) {
      var scenario = selected.removeFirst();
      String failure = test.failure();
      if (failure != null) {
        try {
          Screenshot.grab(
              game.gameDirectory,
              "client-regression-" + scenario.name() + ".png",
              game.getMainRenderTarget(),
              message -> LOG.info("{}", message.getString()));
        } catch (RuntimeException error) {
          LOG.warn("Could not capture screenshot for {}", scenario.name(), error);
        }
      }
      completed.add(
          new Result(
              scenario.name(), ClientTest.elapsed(startNanos), failure, test.measurements()));
      LOG.info("Client integration {}: {}", scenario.name(), failure == null ? "passed" : failure);
      test = null;
      writeReport(false);
    }
    if (selected.isEmpty() && test == null) {
      writeReport(true);
      finished = true;
      game.stop();
    }
  }

  private void writeReport(boolean done) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("suite", suite);
    data.put("clientStartupMillis", readyMillis);
    data.put("elapsedJvmMillis", ManagementFactory.getRuntimeMXBean().getUptime());
    data.put("complete", done);
    data.put("passed", done && completed.stream().allMatch(result -> result.failure() == null));
    data.put("cases", completed);
    data.put("pending", selected.stream().map(Scenario::name).toList());
    Path temporary = report.resolveSibling(report.getFileName() + ".tmp");
    try {
      Files.writeString(
          temporary, new GsonBuilder().setPrettyPrinting().create().toJson(data) + "\n");
      Files.move(
          temporary, report, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException failure) {
      throw new UncheckedIOException("Cannot write client regression report", failure);
    }
  }

  private enum Scope {
    RELEASE,
    MILESTONE,
    EXPLICIT,
    REPLAY
  }

  private record Scenario(String release, String name, Consumer<ClientTest> steps, Scope scope) {}

  private record Result(
      String name, long elapsedMillis, String failure, List<ClientTest.Measurement> steps) {}
}
