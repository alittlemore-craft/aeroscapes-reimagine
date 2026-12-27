package dev.aeroscapes.regression;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import dev.aeroscapes.atmosphere.ShortBladeAttack;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/** Executable regression cases for a fresh, disposable dedicated-server world. */
@Mod(value = "aeroscapes_regression", dist = Dist.DEDICATED_SERVER)
public final class WorldgenRegression {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final long FIXTURE_SEED = -8315743817914385108L;

  private record Site(String structure, int chunkX, int chunkZ) {}

  private record Column(int x, int z) {}

  private static final List<Site> NEGATIVE_SITES =
      List.of(
          new Site("nova_structures:wild_ruin", -20, -27),
          new Site("nova_structures:bunker", -16, -15),
          new Site("nova_structures:wild_ruin", 7, 5),
          new Site("nova_structures:bunker", 31, 17),
          new Site("nova_structures:mangrove_witch_hut", -55, -14),
          new Site("philipsruins:pumpkin_ruins", -41, 3),
          new Site("nova_structures:wild_ruin", -51, 6),
          new Site("nova_structures:illager_camp", -42, 7),
          new Site("nova_structures:bunker", -44, 15),
          new Site("nova_structures:wild_ruin", -19, -46),
          new Site("minecraft:trail_ruins", -23, -34),
          new Site("nova_structures:village_swamp", 1, -45),
          new Site("nova_structures:wild_ruin", 60, -22),
          new Site("nova_structures:bunker", 32, -18),
          new Site("nova_structures:wild_ruin", 31, 33),
          new Site("nova_structures:well_savana", -72, -59),
          new Site("minecraft:trail_ruins", -77, 7),
          new Site("nova_structures:remnant_bridge_remnant", -66, -80),
          new Site("nova_structures:wild_ruin", -81, -74),
          new Site("nova_structures:wild_ruin", 1, -75),
          new Site("nova_structures:wild_ruin", -103, -47),
          new Site("nova_structures:wild_ruin", -101, -22),
          new Site("nova_structures:badlands_miner_outpost", -106, -13),
          new Site("nova_structures:ruin_town", -116, 12),
          new Site("nova_structures:wild_ruin", -127, 31),
          new Site("nova_structures:bunker", -138, 24),
          new Site("nova_structures:wild_ruin", -160, 30),
          new Site("nova_structures:village_jungle", -187, -53),
          new Site("nova_structures:illager_camp", -134, -86),
          new Site("nova_structures:village_jungle", -155, -84),
          new Site("nova_structures:wild_ruin", -131, -73),
          new Site("nova_structures:firewatch_tower_savanna", -173, -90),
          new Site("minecraft:trail_ruins", -152, -98),
          new Site("philipsruins:pumpkin_ruins", -99, -98),
          new Site("nova_structures:village_birch", -102, -97));
  private static final List<Column> COLUMN_SITES =
      List.of(
          new Column(-72, -504),
          new Column(-56, -504),
          new Column(-88, -488),
          new Column(-320, -176),
          new Column(-417, -97),
          new Column(-337, -96),
          new Column(-448, -801),
          new Column(-369, -800),
          new Column(-352, -800),
          new Column(-16, -576),
          new Column(-737, -33),
          new Column(-816, -1313),
          new Column(-689, 112));

  public WorldgenRegression() {
    NeoForge.EVENT_BUS.addListener(WorldgenRegression::verify);
    StartingIslandRegression.register();
    VanillaRegression.register();
  }

  private static void verify(ServerStartedEvent event) {
    ServerLevel level = event.getServer().overworld();
    require(event.getServer().isDedicatedServer(), "Use only a disposable dedicated server");
    if (RedstoneLinkUnloadRegression.schedule(event)) return;
    if (EvasionGeneratorRegression.schedule(event)) return;
    if (ClimbingGearRegression.schedule(event)) return;
    if (Boolean.getBoolean("aeroscapes.regression.expedition_accessories")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    ExpeditionAccessoryRegression.verify(level);
                    LOGGER.info("Expedition accessories regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.ironCurioTrade")) {
      IronCurioTradeRegression.verify(level);
      return;
    }
    String smokeExchange = System.getProperty("aeroscapes.regression.smokeExchange");
    if (smokeExchange != null) {
      SmokeNetworkRegression.start(event.getServer(), Path.of(smokeExchange));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.homeLife")
        || Boolean.getBoolean("aeroscapes.regression.seasonData")
        || Boolean.getBoolean("aeroscapes.regression.habitats")
        || Boolean.getBoolean("aeroscapes.regression.poisoner")) return;
    if (Boolean.getBoolean("aeroscapes.regression.netherExpedition")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> NetherExpeditionRegression.start(event.getServer())));
      return;
    }
    String recovery = System.getProperty("aeroscapes.regression.playerRecovery");
    if (recovery != null) {
      PlayerRecoveryRegression.start(level, "baseline".equals(recovery));
      return;
    }
    String netherFlight = System.getProperty("aeroscapes.regression.netherFlight");
    if (netherFlight != null) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> NetherFlightRegression.start(event.getServer(), netherFlight)));
      return;
    }
    String netherNightStorage = System.getProperty("aeroscapes.regression.netherNightStorage");
    if (netherNightStorage != null) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> NetherRitualRegression.verifyNightStorage(level, netherNightStorage)));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.endWhales")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> WhaleEncounterRegression.verifyEnd(event.getServer().getLevel(Level.END))));
      return;
    }
    boolean netherHabitat = Boolean.getBoolean("aeroscapes.regression.netherHabitat");
    boolean netherRitual = Boolean.getBoolean("aeroscapes.regression.netherRitual");
    boolean netherWhales = Boolean.getBoolean("aeroscapes.regression.netherWhales");
    boolean netherHeat = Boolean.getBoolean("aeroscapes.regression.netherHeat");
    boolean netherDiscovery = Boolean.getBoolean("aeroscapes.regression.netherDiscovery");
    if (netherHabitat || netherRitual || netherWhales || netherHeat || netherDiscovery) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    var nether = event.getServer().getLevel(Level.NETHER);
                    if (netherRitual) NetherRitualRegression.verify(level);
                    if (netherHabitat) NetherHabitatRegression.verify(nether);
                    if (netherWhales) WhaleEncounterRegression.verifyNether(nether);
                    if (netherDiscovery) NetherDiscoveryRegression.verify(nether);
                    if (netherHeat) NetherHeatRegression.verify(nether);
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.brewingProviders")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(), () -> BrewingProviderRegression.verify(level)));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.brewing")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(), () -> BrewingRegression.verify(level)));
      return;
    }
    String islandSurvey = System.getProperty("aeroscapes.regression.largeIslandSurvey");
    if (islandSurvey != null) {
      LargeIslandSurvey.write(level, Path.of(islandSurvey));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.airborneExpedition")) {
      AirborneExpeditionRegression.verify(level);
      return;
    }
    String surveyNotesReport = System.getProperty("aeroscapes.regression.surveyNotesReport");
    if (surveyNotesReport != null) {
      SurveyNotesRegression.verify(level, Path.of(surveyNotesReport));
      return;
    }
    String rescueMode = System.getProperty("aeroscapes.regression.rescue");
    String islandStops = System.getProperty("aeroscapes.regression.islandStops");
    if (rescueMode != null) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    if (islandStops != null)
                      IslandStopsRegression.verify(level, Path.of(islandStops));
                    RescueRegression.start(level, rescueMode);
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.freight")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(), () -> QuestReleaseRegression.start(level)));
      return;
    }
    if (islandStops != null) {
      IslandStopsRegression.verify(level, Path.of(islandStops));
      return;
    }
    String startingIsland = System.getProperty("aeroscapes.regression.startingIsland");
    if (startingIsland != null) {
      StartingIslandRegression.verify(level, startingIsland);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.smallIslandSurface")) {
      IslandUpdateRegression.verifySmallIslandSurface(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.hexLimits")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(), () -> HexLimitsRegression.verify(level)));
      return;
    }
    String skyFauna = System.getProperty("aeroscapes.regression.skyFauna");
    if (skyFauna != null) {
      if (skyFauna.equals("baseline") || skyFauna.equals("populated")) {
        FaunaFlightBenchmark.start(level, skyFauna.equals("populated"));
      } else {
        FaunaRegression.start(level, skyFauna);
      }
      return;
    }
    String whaleFall = System.getProperty("aeroscapes.regression.whaleFall");
    if (whaleFall != null) {
      try {
        SkyWhaleFallRegression.verify(
            level,
            Integer.getInteger("aeroscapes.regression.whaleFallRadius", 20),
            Path.of(whaleFall));
      } catch (java.io.IOException failure) {
        throw new IllegalStateException("Whale-fall report failed", failure);
      }
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.whaleVisuals")) {
      SkyArtRegression.verifySpawnClearance(level);
      WhaleFlightArea.previews(level)
          .whenReady(
              () -> WhalePreviewRegression.verify(level),
              () -> LOGGER.info("Whale anatomy clearance and preview commands regression passed"));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.whaleRecipes")) {
      RecipeCompatibilityRegression.verifyWhaleMaterials(level);
      LOGGER.info("Sky Fauna pack recipe regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.recipeCompatibility")) {
      RecipeCompatibilityRegression.verify(level);
      SkyArtRegression.verifySpawnClearance(level);
      LOGGER.info("Recipe and decorated whale clearance regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.overworldWhales")) {
      WhaleFlightArea.retreat(level)
          .whenReady(
              () -> WhaleEncounterRegression.verify(level),
              () -> LOGGER.info("Overworld whale encounter regression passed"));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.selectiveBreeding")) {
      HusbandryRegression.verifyDeliberatePairing(level);
      LOGGER.info("Selective breeding and grooming regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.household")) {
      HouseholdRegression.verify(level);
      LOGGER.info("Household and whale encounter regression passed");
      return;
    }
    String hostileBenchmark = System.getProperty("aeroscapes.regression.hostile");
    if (hostileBenchmark != null) {
      HostilePerformanceRegression.start(level, hostileBenchmark);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.skyArt")) {
      try {
        SkyArtRegression.verify(level);
      } catch (ReflectiveOperationException failure) {
        throw new IllegalStateException("Cannot verify sky fauna and painting", failure);
      }
      LOGGER.info("Sky fauna and painting regression passed");
      return;
    }
    String steamSave = System.getProperty("aeroscapes.regression.steamSave");
    if (steamSave != null) {
      require(
          steamSave.equals("prepare") || steamSave.equals("reload"),
          "Known steam persistence phase");
      SteamEnergyRegression.verifyPersistence(level, steamSave.equals("reload"));
      LOGGER.info("Steam disk persistence regression passed: {}", steamSave);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.portWatercraft")) {
      PortWatercraftRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.portWatercraftRecipes")) {
      PortWatercraftRegression.verifyRecipes(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.constructionSupply")) {
      ConstructionSupplyRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.groundVehicleRecipes")) {
      GroundVehicleRecipesRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.patternSupply")) {
      PatternSupplyRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.workshopConstruction")) {
      WorkshopConstructionRegression.start(level);
      return;
    }
    String shipFittings = System.getProperty("aeroscapes.regression.shipFittings");
    if (shipFittings != null) {
      ShipFittingsRegression.start(level, shipFittings);
      return;
    }
    String airshipHull = System.getProperty("aeroscapes.regression.airshipHull");
    if (airshipHull != null) {
      AirshipHullRegression.start(level, airshipHull);
      return;
    }
    String wiredWorkshop = System.getProperty("aeroscapes.regression.wiredWorkshop");
    if (wiredWorkshop != null) {
      WiredWorkshopTickRegression.start(level, wiredWorkshop);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.wiredWorkshopData")) {
      AirshipAddonRecipesRegression.verify(level);
      FoundryRegression.verify(level);
      WiredWorkshopDataRegression.verify(level, level.getSharedSpawnPos().above(48));
      LOGGER.info("Wired workshop data and airship recipes passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.airshipAddonRecipes")) {
      AirshipAddonRecipesRegression.verify(level);
      LOGGER.info("Airship addon recipes regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.steamFluid")) {
      TagCompatibilityRegression.verify(level);
      FoundryRegression.verify(level);
      FuelRegression.verify(level);
      SteamEnergyRegression.verify(level);
      FluidLogisticsRegression.verify(level);
      GaugesRegression.run(level, level.getSharedSpawnPos().offset(24, 32, 24));
      LOGGER.info("Steam energy and fluid logistics regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.oilOldFull"))
      OilControlsRegression.verifyOldFull(level);
    String oilControls = System.getProperty("aeroscapes.regression.oilControls");
    if (oilControls != null) {
      if (Boolean.getBoolean("aeroscapes.regression.oilControlsReload"))
        OilControlsRegression.verifyReload(level, Path.of(oilControls));
      else OilControlsRegression.verify(level, Path.of(oilControls));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.diesel")) {
      DieselProductionRegression.verify(level);
      DieselInterfaceRegression.verify(level);
      FuelRegression.verify(level);
      DieselEquipmentRegression.verify(level);
      LOGGER.info("Diesel fuel and equipment regression passed");
      return;
    }
    String oil = System.getProperty("aeroscapes.regression.oil");
    if (oil != null) {
      OilRegression.verify(
          level, Path.of(oil), Boolean.getBoolean("aeroscapes.regression.oilReload"));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.foundry")) {
      FoundryRegression.verify(level);
      LOGGER.info("Foundry material conservation regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.enduranceIntegration")) {
      SurvivalTalentRegression.verify(level);
      LOGGER.info("Endurance integration Survival talent regression passed");
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    event.getServer().getPlayerList().reloadResources();
                    ReforgeRegression.verify(level);
                    LOGGER.info("Endurance integration reforge pool regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.reforging")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    // Simulate the datapack sync that normally applies Iron's settings at login.
                    event.getServer().getPlayerList().reloadResources();
                    ReforgeRegression.verify(level);
                    LOGGER.info("Reforge pool regression passed");
                  }));
      return;
    }
    String magicMigration = System.getProperty("aeroscapes.regression.magicMigration");
    if (Boolean.getBoolean("aeroscapes.regression.characterChanges")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    event.getServer().getPlayerList().reloadResources();
                    var failures =
                        new IllegalStateException("Character change regression failures");
                    for (var check :
                        List.<java.util.function.Consumer<ServerLevel>>of(
                            CharacterChangesRegression::verify,
                            TalentRefundRegression::verify,
                            ChangeTransactionRegression::verify,
                            ChangeSuppliesRegression::run)) {
                      try {
                        check.accept(level);
                      } catch (RuntimeException exception) {
                        failures.addSuppressed(exception);
                      }
                    }
                    if (failures.getSuppressed().length > 0) throw failures;
                    LOGGER.info(
                        "Character changes, redistribution and acquisition regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.mineshaftLoot")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    MineshaftLootRegression.verify(level);
                    LOGGER.info("Mineshaft loot regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.professions")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    var failures = new IllegalStateException("Profession regression failures");
                    for (var check :
                        List.<java.util.function.Consumer<ServerLevel>>of(
                            ProfessionIdentityRegression::verify,
                            ProfessionToolsRegression::verify,
                            ProfessionEffectsRegression::verify,
                            FieldRepairRegression::verify,
                            AnimalLureRegression::verify,
                            ProfessionFurnaceRegression::verify)) {
                      try {
                        check.accept(level);
                      } catch (RuntimeException exception) {
                        failures.addSuppressed(exception);
                      }
                    }
                    if (failures.getSuppressed().length > 0) throw failures;
                    LOGGER.info(
                        "Profession choices, starter kits and personal work regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.carryOnRope")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    CarryOnRopeRegression.verify(level);
                    LOGGER.info("Carry On rope connector and winch regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.beastmaster")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    BeastmasterRegression.verify(level);
                    LOGGER.info(
                        "Beastmaster companions and paid Waystone travel regression passed");
                  }));
      return;
    }
    boolean verifyClasses = Boolean.getBoolean("aeroscapes.regression.classes");
    if (verifyClasses || Boolean.getBoolean("aeroscapes.regression.martial")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    if (verifyClasses) {
                      event.getServer().getPlayerList().reloadResources();
                      ClassProgressionRegression.verify(level);
                    }
                    MartialClassRegression.verify(level);
                    SwingTempoRegression.verify(level);
                    LOGGER.info(
                        verifyClasses
                            ? "Class choice, starter talents, class traits and shared practice"
                                + " regression passed"
                            : "Martial techniques dedicated regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.races")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    var chalk =
                        level
                            .registryAccess()
                            .registryOrThrow(
                                ResourceKey.createRegistryKey(
                                    ResourceLocation.parse("chalk:mark_symbol")));
                    for (String name : List.of("low_passage", "upright_passage")) {
                      require(
                          chalk.containsKey(
                              ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", name)),
                          "Missing Chalk passage mark: " + name);
                    }
                    var loom =
                        level
                            .registryAccess()
                            .registryOrThrow(Registries.BANNER_PATTERN)
                            .getTag(net.minecraft.tags.BannerPatternTags.NO_ITEM_REQUIRED)
                            .orElseThrow();
                    for (String name :
                        List.of("wind_rose", "stone_arch", "rope_knot", "star_leaf")) {
                      var id = ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", name);
                      require(
                          loom.stream()
                              .anyMatch(
                                  pattern ->
                                      pattern.is(id) && pattern.value().assetId().equals(id)),
                          "Missing freely selectable loom motif: " + id);
                    }
                    RaceFoundationRegression.verify(level);
                    RacialAbilitiesRegression.verify(level);
                    AccessoryUseRegression.verify(level);
                    LOGGER.info(
                        "Four playable races, shared innate abilities, Chalk marks and heraldry"
                            + " passed");
                  }));
      return;
    }
    if (magicMigration != null) {
      MagicMigrationRegression.start(level, magicMigration);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.magicSpecializations")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    MagicSpecializationsRegression.verify(level);
                    LOGGER.info("Magic specializations and team behavior regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.magicRebalance")) {
      MagicRebalanceRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.abilities")) {
      AbilitiesRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.expeditionStudy")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    ExpeditionStudyRegression.verify(level);
                    LOGGER.info("Expedition study regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.hexPrograms")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    HexProgramsRegression.verify(level);
                    HexQualityRegression.verify(level);
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.rawHides")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> FireLootRegression.verifyRawHides(level)));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.fireLoot")) {
      FireLootRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.saplanting")) {
      SaplantingRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.crystalResonance")) {
      CrystalResonanceRegression.verify(level);
      LOGGER.info("Crystal resonance regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.whalePodCalls")) {
      WhalePodCallsRegression.verify(level);
      LOGGER.info("Whale pod calls regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.cliffHabitats")) {
      CliffHabitatRegression.verify(level, "Cliff habitat regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.cliffLegacy")) {
      CliffHabitatRegression.verifyLegacy(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.wildlifeReactions")) {
      WildlifeReactionsRegression.verify(level);
      LOGGER.info("Wildlife reactions regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.cliffsRelease")) {
      CrystalResonanceRegression.verify(level);
      WhalePodCallsRegression.verify(level);
      WildlifeReactionsRegression.verify(level);
      LOGGER.info("Cliff animal behavior and crystal resonance regression passed");
      CliffHabitatRegression.verify(level, "Cliffs and wildlife release regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.progression")) {
      ProgressionRegression.verify(level);
      LOGGER.info("Progression bridge regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.endForge")) {
      EndForgeRegression.verify(level);
      LOGGER.info("End forging regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.practiceAwards")) {
      PracticeAwardsRegression.verify(level);
      LOGGER.info("Practice awards regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.magic")) {
      MagicRegression.verify(level);
      if (System.getProperty("aeroscapes.regression.groupTwo") == null) return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.weatheringCare")) {
      boolean reload = Boolean.getBoolean("aeroscapes.regression.weatheringCareReload");
      WeatheringCareRegression.verify(level, reload);
      LOGGER.info("Weathering care regression passed ({})", reload ? "reload" : "prepare");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.weatheringExpansion")) {
      boolean reload = Boolean.getBoolean("aeroscapes.regression.weatheringExpansionReload");
      MasonryWeatheringRegression.verify(level, reload);
      if (!reload) {
        WeatheringDataRegression.verify(level);
        SootSourcesRegression.verify(level);
        SnowyScoriaRegression.verify(level);
      }
      LOGGER.info("Weathering expansion regression passed ({})", reload ? "reload" : "prepare");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.shortBlades")) {
      Map.of(
              "wetland_whimsy:dagger", true,
              "farmersdelight:flint_knife", true,
              "farmersdelight:iron_knife", true,
              "farmersdelight:golden_knife", true,
              "farmersdelight:diamond_knife", true,
              "farmersdelight:netherite_knife", true,
              "minecraft:iron_sword", false,
              "immersive_weathering:ice_sickle", false,
              "farmersdelight:skillet", false)
          .forEach(
              (id, expected) -> {
                var item =
                    BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
                require(
                    new ItemStack(item).is(ShortBladeAttack.BLADES) == expected,
                    "Short blade attack membership for " + id);
              });
      LOGGER.info("Short blade attack registry regression passed");
      return;
    }
    String miscellaneous = System.getProperty("aeroscapes.regression.miscellaneous");
    if (miscellaneous != null) {
      MiscContentRegression.verify(
          level,
          Path.of(miscellaneous),
          Boolean.getBoolean("aeroscapes.regression.miscellaneousReload"));
      LOGGER.info("Miscellaneous content regression passed");
      return;
    }
    String construction = System.getProperty("aeroscapes.regression.construction");
    if (construction != null) {
      ConstructionRegression.start(
          level,
          Path.of(construction),
          Boolean.getBoolean("aeroscapes.regression.constructionReload"));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.removedHook")) {
      RemovedHookRegression.verify(level);
      LOGGER.info("Removed companion hook policy regression passed");
      return;
    }
    String equipmentCatalog = System.getProperty("aeroscapes.regression.equipmentCatalog");
    if (equipmentCatalog != null) {
      EquipmentCatalogRegression.verify(level, Path.of(equipmentCatalog));
      LOGGER.info("Equipment registry catalog regression passed");
      if (!Boolean.getBoolean("aeroscapes.regression.caveNetwork")) return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.manorFoundations")) {
      ManorFoundationRegression.verify(level);
      if (System.getProperty("aeroscapes.regression.groupThree") == null) return;
    }
    String wetlandHabitat = System.getProperty("aeroscapes.regression.wetlandHabitat");
    if (wetlandHabitat != null) {
      WetlandMarshHabitatRegression.run(level, Path.of(wetlandHabitat));
      return;
    }
    String groupThreeInteractions =
        System.getProperty("aeroscapes.regression.groupThreeInteractions");
    if (groupThreeInteractions != null) {
      Path directory = Path.of(groupThreeInteractions);
      GroupThreeFaunaRegression.verify(level, directory.resolve("fauna-runtime.json"));
      GroupThreeArcheologyRegression.run(level, directory.resolve("archeology-runtime.json"));
      GroupThreeWetlandRegression.run(level, directory.resolve("wetland-runtime.json"));
      SurvivalRegression.verify(level, directory.resolve("survival-runtime.json"));
      TranslationRegistryRegression.verify(level, directory.resolve("translations-runtime.json"));
      LOGGER.info("Group three interaction regression passed");
      return;
    }
    String groupThree = System.getProperty("aeroscapes.regression.groupThree");
    if (groupThree != null) {
      GroupThreeGenerationRegression.run(level, Path.of(groupThree));
      return;
    }
    String aerial = System.getProperty("aeroscapes.regression.aerial");
    if (aerial != null) {
      AerialGenerationRegression.run(level, Path.of(aerial));
      return;
    }
    String fauna = System.getProperty("aeroscapes.regression.fauna");
    if (fauna != null) {
      GroupThreeFaunaRegression.verify(level, Path.of(fauna));
      LOGGER.info("Group three fauna regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.ledges")) {
      LedgeRegression.verify(level);
      LedgeRaceRegression.verify(level);
      LOGGER.info("Ledge traversal and rescue regression passed");
      return;
    }
    String gliders = System.getProperty("aeroscapes.regression.gliders");
    if (gliders != null) {
      GliderRegression.runDedicated(level, Path.of(gliders));
      LOGGER.info("Glider regression passed");
      return;
    }
    String archeology = System.getProperty("aeroscapes.regression.archeology");
    if (archeology != null) {
      GroupThreeArcheologyRegression.run(level, Path.of(archeology));
      LOGGER.info("Group three archeology regression passed");
      return;
    }
    String wetland = System.getProperty("aeroscapes.regression.wetland");
    if (wetland != null) {
      GroupThreeWetlandRegression.run(level, Path.of(wetland));
      LOGGER.info("Group three wetland regression passed");
      return;
    }
    String hostParity = System.getProperty("aeroscapes.regression.spawnHostParity");
    if (hostParity != null) {
      SpawnIslandHostRegression.start(
          level,
          Path.of(System.getProperty("aeroscapes.regression.spawnHostPlan")),
          Path.of(System.getProperty("aeroscapes.regression.spawnHostBaseline")),
          Path.of(hostParity));
      return;
    }
    String foodCompatibility = System.getProperty("aeroscapes.regression.spawnFoodCompat");
    if (foodCompatibility != null) {
      SpawnFoodCompatibilityRegression.run(level, Path.of(foodCompatibility));
      return;
    }
    String ecology = System.getProperty("aeroscapes.regression.ecology");
    String templates = System.getProperty("aeroscapes.regression.groupTwoTemplates");
    if (templates != null) {
      GroupTwoTemplateRegression.start(
          level,
          Path.of(System.getProperty("aeroscapes.regression.groupTwoTemplatePlan")),
          Path.of(templates));
      return;
    }
    if (ecology != null) {
      GroupTwoEcologyRegression.run(
          level,
          Path.of(System.getProperty("aeroscapes.regression.ecologyPlan")),
          Path.of(ecology));
      return;
    }
    String groupTwoReport = System.getProperty("aeroscapes.regression.groupTwo");
    if (groupTwoReport != null) {
      GroupTwoGenerationRegression.run(level, Path.of(groupTwoReport));
      return;
    }
    String groupOneCatalog = System.getProperty("aeroscapes.regression.groupOneCatalog");
    if (groupOneCatalog != null) GroupOneCatalog.write(level, Path.of(groupOneCatalog));
    String paragliderMigration = System.getProperty("aeroscapes.regression.paragliderMigration");
    if (paragliderMigration != null) {
      ParagliderMigrationRegression.verify(level, paragliderMigration);
      LOGGER.info("Paraglider migration regression passed: phase={}", paragliderMigration);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.statues")) {
      StatueGenerationRegression.run(event.getServer());
      LOGGER.info("Statue generation regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.aquatic")) {
      AquaticRegression.run(event.getServer());
      return;
    }
    String nutritionPersistence = System.getProperty("aeroscapes.regression.nutritionPersistence");
    if (nutritionPersistence != null) {
      SurvivalRegression.verifyNutritionPersistence(level, nutritionPersistence);
      if (nutritionPersistence.equals("reload")) SurvivalRegression.verifyNutritionCommands(level);
      LOGGER.info("Nutrition persistence {} passed", nutritionPersistence);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.release017")) {
      boolean movement =
          verifyQolCase("0.17 movement and legacy credit", () -> MovementRegression.verify(level));
      boolean nutrition =
          verifyQolCase("0.17 nutrition", () -> SurvivalRegression.verifyNutrition(level));
      boolean talents =
          verifyQolCase("0.17 Survival talents", () -> SurvivalTalentRegression.verify(level));
      boolean martial =
          verifyQolCase("0.17 martial abilities", () -> MartialClassRegression.verify(level));
      if (!(movement && nutrition && talents && martial)) {
        throw new IllegalStateException("One or more release 0.17 regressions failed");
      }
      LOGGER.info("Release 0.17 integrated regressions passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.survivalTalents")) {
      SurvivalTalentRegression.verify(level);
      LOGGER.info("Survival talent regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.nutrition")) {
      SurvivalRegression.verifyNutrition(level);
      LOGGER.info("Nutrition regression passed");
      return;
    }
    String survivalReport = System.getProperty("aeroscapes.regression.survival");
    if (survivalReport != null) {
      SurvivalRegression.verify(level, Path.of(survivalReport));
      LOGGER.info("Survival regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.movement")) {
      MovementRegression.verify(level);
      LOGGER.info("Movement regression passed");
      return;
    }
    if (System.getProperty("aeroscapes.regression.outpostTerrainReport") != null) {
      OutpostTerrainRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.sableOffsets")) {
      SableOffsetRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.caveNetwork")) {
      CarvingSupportRegression.verify(level);
      CaveNetworkRegression.verify(level);
      if (!Boolean.getBoolean("aeroscapes.regression.localPacing")) return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.islandUpdate")) {
      SableOffsetRegression.verify(level);
      ShipwreckSupportRegression.verify(level);
      IslandUpdateRegression.verify(level);
      return;
    }
    String backupRoundtrip = System.getProperty("aeroscapes.regression.backupRoundtrip");
    String backupSaveFailure = System.getProperty("aeroscapes.regression.backupSaveFailure");
    if (backupSaveFailure != null) {
      BackupSaveFailureRegression.start(level, backupSaveFailure);
      return;
    }
    String thirdQol = System.getProperty("aeroscapes.regression.qolGroup3");
    if (Boolean.getBoolean("aeroscapes.regression.waystoneCreativeSearch")) {
      verifyQolCase(
          "Waystone creative search", () -> WaystoneFeedbackRegression.verifyCreativeTabs(level));
      LOGGER.info("Waystone creative search regression completed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.waystoneFeedback")) {
      QolWorkstationReadiness.start(
          level,
          () -> {
            if (verifyQolCase(
                "Waystone feedback", () -> WaystoneFeedbackRegression.verify(level))) {
              LOGGER.info("Waystone feedback regression passed");
            }
            LOGGER.info("Waystone feedback regression completed");
          },
          level.getSharedSpawnPos(),
          level.getSharedSpawnPos().offset(96, 0, 96));
      return;
    }
    if (thirdQol != null) {
      QolWorkstationReadiness.start(
          level,
          () -> {
            boolean trees = verifyQolCase("Trees", () -> TreesRegression.verify(level));
            boolean pickup =
                verifyQolCase("Pickup", () -> PickupRegression.verify(level, Path.of(thirdQol)));
            boolean travel = verifyQolCase("Waystones", () -> WaystonesRegression.verify(level));
            if (trees && pickup && travel) {
              LOGGER.info("Third QoL group regression passed");
            }
            LOGGER.info("Third QoL group regression completed");
          },
          level.getSharedSpawnPos(),
          level.getSharedSpawnPos().offset(48, 0, 48),
          level.getSharedSpawnPos().offset(96, 0, 96));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.waystoneGeneration")) {
      WaystoneGenerationRegression.verify(level);
      return;
    }
    if (backupRoundtrip != null) {
      BackupRoundtripRegression.start(level, backupRoundtrip);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.legacyEnchantingTables")) {
      EnchantingTableMigrationRegression.verify(level);
      LOGGER.info("Enchanting table migration regression passed");
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.libraryEnchanting")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    LibraryEnchantingRegression.verify(level);
                    LOGGER.info("Library enchanting regression passed");
                  }));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.qolWorkstations")) {
      QolWorkstationReadiness.start(
          level,
          () -> {
            CraftingConvenienceRegression.verify(level);
            QolWorkstationRegression.verify(level);
            CompassSearchRegression.verify(level);
            LOGGER.info("QoL workstation regression passed");
          });
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.craftingTweaks")) {
      CraftingConvenienceRegression.verify(level);
      LOGGER.info("Crafting convenience regression passed");
      return;
    }
    String qolInteractions = System.getProperty("aeroscapes.regression.qolInteractions");
    if (qolInteractions != null) {
      QolInteractionRegression.verify(level, Path.of(qolInteractions));
      LOGGER.info("QoL interaction regression passed");
      return;
    }
    String structureFootprints = System.getProperty("aeroscapes.regression.structureFootprints");
    if (structureFootprints != null) {
      StructureFootprintRegression.start(level, Path.of(structureFootprints));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.islandDungeonFit")) {
      IslandDungeonFitRegression.verify(level);
      return;
    }
    String cliffDungeon = System.getProperty("aeroscapes.regression.cliffDungeon");
    if (cliffDungeon != null) {
      CliffDungeonRegression.verify(level, cliffDungeon);
      return;
    }
    String saveUpgradeReport = System.getProperty("aeroscapes.regression.saveUpgradeReport");
    if (saveUpgradeReport != null) {
      SaveUpgradeRegression.verify(level, Path.of(saveUpgradeReport));
      return;
    }
    String blackstoneOres = System.getProperty("aeroscapes.regression.blackstoneOres");
    if (blackstoneOres != null) {
      BlackstoneOreRegression.verify(level, Path.of(blackstoneOres));
      return;
    }
    String release021Worldgen = System.getProperty("aeroscapes.regression.release021Worldgen");
    if (release021Worldgen != null) {
      Release021WorldgenRegression.start(level, Path.of(release021Worldgen));
      return;
    }
    String beeConstructionReport =
        System.getProperty("aeroscapes.regression.beeConstructionReport");
    if (beeConstructionReport != null) {
      BeeConstructionRegression.start(level, Path.of(beeConstructionReport));
      return;
    }
    String dimensionBiomeReport = System.getProperty("aeroscapes.regression.dimensionBiomeReport");
    if (dimensionBiomeReport != null) {
      DimensionBiomeCoverageRegression.start(level, Path.of(dimensionBiomeReport));
      return;
    }
    String translationAudit = System.getProperty("aeroscapes.regression.translations");
    if (translationAudit != null)
      TranslationRegistryRegression.verify(level, Path.of(translationAudit));
    if (Boolean.getBoolean("aeroscapes.regression.jsonPatches")) {
      RuntimeJsonPatchesRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.strongholdBiome")) {
      StrongholdBiomeRegression.verify(level);
      return;
    }
    String voidWeather = System.getProperty("aeroscapes.regression.voidWeather");
    if (voidWeather != null) {
      VoidWeatherRegression.start(level, Path.of(voidWeather));
      return;
    }
    String structureInventory = System.getProperty("aeroscapes.regression.structureInventory");
    String biomeFeatureInventory =
        System.getProperty("aeroscapes.regression.biomeFeatureInventory");
    if (structureInventory != null) {
      StructureInventoryRegression.verify(event.getServer(), Path.of(structureInventory));
      if (biomeFeatureInventory == null) return;
    }
    if (biomeFeatureInventory != null) {
      BiomeFeatureInventoryRegression.verify(level, Path.of(biomeFeatureInventory));
      return;
    }
    String endGatewayPlan = System.getProperty("aeroscapes.regression.endGatewayPlan");
    if (endGatewayPlan != null) {
      ServerLevel endLevel = event.getServer().getLevel(net.minecraft.world.level.Level.END);
      require(endLevel != null, "End gateway probe requires the End dimension");
      EndGatewayReturnProbe.start(
          endLevel,
          Path.of(endGatewayPlan),
          Path.of(System.getProperty("aeroscapes.regression.endGatewayReport")));
      return;
    }
    String nonStructurePlan = System.getProperty("aeroscapes.regression.nonStructurePlan");
    if (nonStructurePlan != null) {
      ServerLevel featureLevel =
          event
              .getServer()
              .getLevel(
                  ResourceKey.create(
                      Registries.DIMENSION,
                      ResourceLocation.parse(
                          System.getProperty(
                              "aeroscapes.regression.nonStructureDimension",
                              "minecraft:overworld"))));
      require(featureLevel != null, "Unknown non-structure probe dimension");
      NonStructureFeatureProbe.start(
          featureLevel,
          Path.of(nonStructurePlan),
          Path.of(System.getProperty("aeroscapes.regression.nonStructureReport")));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.iglooSnowCover")) {
      IglooSnowCoverRegression.verify(level);
      return;
    }
    String desertHouseLocate = System.getProperty("aeroscapes.regression.desertHouseLocate");
    if (desertHouseLocate != null) {
      require(
          desertHouseLocate.equals("baseline") || desertHouseLocate.equals("candidate"),
          "Expected baseline or candidate desert house locate fixture");
      LocateRegression.practicalDesertHouse(level, desertHouseLocate.equals("baseline"));
      return;
    }
    String surfacePrefilterPlan = System.getProperty("aeroscapes.regression.surfacePrefilterPlan");
    if (surfacePrefilterPlan != null) {
      SurfaceStructurePrefilter.start(
          level,
          Path.of(surfacePrefilterPlan),
          Path.of(System.getProperty("aeroscapes.regression.surfacePrefilterReport")));
      return;
    }
    String structureCoveragePlan =
        System.getProperty("aeroscapes.regression.structureCoveragePlan");
    if (structureCoveragePlan != null) {
      StructureCoverageRegression.start(
          event.getServer(),
          Path.of(structureCoveragePlan),
          Path.of(System.getProperty("aeroscapes.regression.structureCoverageReport")));
      return;
    }
    String plantCoveragePlan = System.getProperty("aeroscapes.regression.plantCoveragePlan");
    if (plantCoveragePlan != null) {
      PlantCoverageRegression.start(
          level,
          Path.of(plantCoveragePlan),
          Path.of(System.getProperty("aeroscapes.regression.plantCoverageReport")));
      return;
    }
    String biomeFrequencyPlan = System.getProperty("aeroscapes.regression.biomeFrequencyPlan");
    if (biomeFrequencyPlan != null) {
      BiomeFrequencyRegression.start(
          level,
          Path.of(biomeFrequencyPlan),
          Path.of(System.getProperty("aeroscapes.regression.biomeFrequencyReport")));
      return;
    }
    String biomeReplayPlan = System.getProperty("aeroscapes.regression.biomeReplayPlan");
    if (biomeReplayPlan != null) {
      BiomeReplayRegression.start(
          level,
          Path.of(biomeReplayPlan),
          Path.of(System.getProperty("aeroscapes.regression.biomeReplayReport")));
      return;
    }
    String biomeMismatchFile = System.getProperty("aeroscapes.regression.biomeMismatchFile");
    if (biomeMismatchFile != null) {
      BiomeMismatchRegression.verify(level, Path.of(biomeMismatchFile));
      return;
    }
    String biolithFile = System.getProperty("aeroscapes.regression.biolithFile");
    if (biolithFile != null) {
      BiolithBiomeRegression.verify(level, Path.of(biolithFile));
      return;
    }
    String biomeUpgrade = System.getProperty("aeroscapes.regression.biomeUpgrade");
    if (biomeUpgrade != null) {
      BiomeUpgradeRegression.verify(
          level,
          Path.of(biomeUpgrade),
          Boolean.getBoolean("aeroscapes.regression.biomeUpgradeCapture"));
      return;
    }
    String biomeCoverage = System.getProperty("aeroscapes.regression.biomeCoverage");
    if (biomeCoverage != null) {
      BiomeCoverageRegression.start(level, Path.of(biomeCoverage));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.teleportChunks")
        || Boolean.getBoolean("aeroscapes.regression.flightChunks")) {
      TeleportChunkRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.biomeLocate")) {
      BiomeLocateRegression.verify(level);
      return;
    }
    String testShip = System.getProperty("aeroscapes.regression.testShip");
    if (testShip != null) {
      TestShipRegression.start(level, testShip);
      return;
    }
    String resourceSnapshot = System.getProperty("aeroscapes.regression.resourceSnapshot");
    if (resourceSnapshot != null) {
      ResourceSnapshotRegression.verify(level, resourceSnapshot);
      return;
    }
    String templateRepairs = System.getProperty("aeroscapes.regression.templateRepairs");
    if (templateRepairs != null) {
      RuntimeTemplateRepairsRegression.verify(level, templateRepairs);
      return;
    }
    String sableLighting = System.getProperty("aeroscapes.regression.sableLighting");
    if (sableLighting != null) {
      SableLightingRegression.start(sableLighting);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.featurePreparation")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> FeaturePreparationRegression.verify(level)));
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.localPacing")) {
      LocalChunkPacingRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.sites152")) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(),
                  () -> {
                    SurfacePlacementRegression.verify(level);
                    VillagePlacementRegression.verify(level);
                    LOGGER.info("Terrain sites passed");
                  }));
      return;
    }
    if (System.getProperty("aeroscapes.regression.stageSnapshotFile") != null) {
      event
          .getServer()
          .tell(
              new TickTask(
                  event.getServer().getTickCount(), () -> StageSnapshotRegression.verify(level)));
      return;
    }
    if (System.getProperty("aeroscapes.regression.noiseSnapshot") != null) {
      NoiseSnapshotRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.performance")) {
      ChunkPerformanceRegression.start(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.c2me")) {
      C2meIntegrationRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.polish")) {
      TerrainPolishRegression.verify(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.vertical")) {
      VerticalGenerationRegression.begin(level);
      return;
    }
    if (Boolean.getBoolean("aeroscapes.regression.features")) {
      FeaturePlacementRegression.verify(level);
      return;
    }
    String core = System.getProperty("aeroscapes.regression.core");
    if (core != null) {
      CoreWorldgenRegression.verify(level, core.equals("baseline"));
      return;
    }
    EndBiomeRegression.verify(level);
    WorldgenDataRegression.verify(level);
    if (level.getSeed() == 1) {
      VanillaRegression.begin(level);
      return;
    }
    if (level.getSeed() == AquiferRegression.SEED) {
      AquiferRegression.verify(level);
      LocateRegression.verify(level);
      return;
    }
    require(level.getSeed() == FIXTURE_SEED, "Use fixture seed " + FIXTURE_SEED);
    require(
        level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator,
        "Use the normal Aero Islands preset");
    NoiseBasedChunkGenerator generator =
        (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
    for (Site site : NEGATIVE_SITES) {
      require(
          structure(level, site.structure())
              .findValidGenerationPoint(context(level, generator, site, false))
              .isEmpty(),
          "Accepted bottom-clipped site " + site);
    }
    for (Column column : COLUMN_SITES) {
      var chunk = level.getChunk(column.x() >> 4, column.z() >> 4);
      BlockPos bottom = new BlockPos(column.x(), level.getMinBuildHeight(), column.z());
      require(
          chunk.getBlockState(bottom).isAir(), "Terrain still reaches world bottom at " + bottom);
    }
    naturalStart(level, generator, new Site("terralith:underground/oak_cabin", -1610, 2492));
    naturalStart(level, generator, new Site("terralith:underground/giant_bee_hive", 309, -1473));
    naturalStart(level, generator, new Site("terralith:underground/sunken_tower", -592, 69));
    raisedSurfaceRoot(level, generator);
    LOGGER.info(
        "Worldgen regression passed: {} clipped starts, {} column floors, natural underground"
            + " starts",
        NEGATIVE_SITES.size(),
        COLUMN_SITES.size());
  }

  private static boolean verifyQolCase(String name, Runnable checks) {
    try {
      checks.run();
      LOGGER.info("{} native regression passed", name);
      return true;
    } catch (RuntimeException failure) {
      LOGGER.error("{} native regression failed", name, failure);
      return false;
    }
  }

  private static void raisedSurfaceRoot(ServerLevel level, NoiseBasedChunkGenerator generator) {
    // Isolate the real coconut-village root, whose native start offset is +1.
    // Child placement is covered separately by the complete assembly bounds checks.
    ResourceLocation file =
        ResourceLocation.parse("natures_spirit:worldgen/structure/village_coconut.json");
    try (Reader reader =
        level.getServer().getResourceManager().getResourceOrThrow(file).openAsReader()) {
      var definition = JsonParser.parseReader(reader).getAsJsonObject();
      definition.getAsJsonObject("delegate").addProperty("size", 0);
      Structure rootOnly =
          Structure.DIRECT_CODEC
              .parse(RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), definition)
              .getOrThrow();
      require(
          rootOnly
              .findValidGenerationPoint(
                  context(
                      level,
                      generator,
                      new Site("natures_spirit:village_coconut", -15, -11),
                      false))
              .isPresent(),
          "Lost native surface root with a one-block start offset");
      // A lower island must not count as support for a root suspended above it.
      definition
          .getAsJsonObject("delegate")
          .getAsJsonObject("start_height")
          .addProperty("absolute", 16);
      Structure suspendedRoot =
          Structure.DIRECT_CODEC
              .parse(RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), definition)
              .getOrThrow();
      require(
          suspendedRoot
              .findValidGenerationPoint(
                  context(
                      level,
                      generator,
                      new Site("natures_spirit:village_coconut", -15, -11),
                      false))
              .isEmpty(),
          "Accepted a suspended surface root above a lower island");
    } catch (IOException exception) {
      throw new IllegalStateException("Cannot read raised-root regression fixture", exception);
    }
  }

  private static Structure structure(ServerLevel level, String id) {
    Structure structure =
        level
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .get(ResourceLocation.parse(id));
    if (structure == null) {
      throw new IllegalStateException("Missing regression structure " + id);
    }
    return structure;
  }

  private static Structure.GenerationContext context(
      ServerLevel level, NoiseBasedChunkGenerator generator, Site site, boolean enforceBiome) {
    Structure structure = structure(level, site.structure());
    return new Structure.GenerationContext(
        level.registryAccess(),
        generator,
        generator.getBiomeSource(),
        level.getChunkSource().randomState(),
        level.getStructureManager(),
        level.getSeed(),
        new ChunkPos(site.chunkX(), site.chunkZ()),
        level,
        enforceBiome ? structure.biomes()::contains : ignored -> true);
  }

  private static void naturalStart(
      ServerLevel level, NoiseBasedChunkGenerator generator, Site site) {
    Structure structure = structure(level, site.structure());
    var expected = structure.findValidGenerationPoint(context(level, generator, site, true));
    require(expected.isPresent(), "Lost eligible underground site " + site);
    var start = level.getChunk(site.chunkX(), site.chunkZ()).getStartForStructure(structure);
    require(start != null && start.isValid(), "No naturally selected start " + site);
    if (start == null) {
      throw new IllegalStateException("Missing start after validation");
    }
    var expectedBounds = expected.orElseThrow().getPiecesBuilder().getBoundingBox();
    require(
        start.getBoundingBox().equals(structure.adjustBoundingBox(expectedBounds)),
        "Assembly changed between query and placement " + site);
    for (var piece : start.getPieces()) {
      BoundingBox bounds = piece.getBoundingBox();
      BlockPos center = bounds.getCenter();
      if (site.structure().equals("terralith:underground/oak_cabin")) {
        SurfacePlacementRegression.cabin(level, bounds);
        continue;
      }
      for (BlockPos sample :
          List.of(
              new BlockPos(bounds.minX() - 2, center.getY(), center.getZ()),
              new BlockPos(bounds.maxX() + 2, center.getY(), center.getZ()),
              new BlockPos(center.getX(), bounds.minY() - 2, center.getZ()),
              new BlockPos(center.getX(), bounds.maxY() + 2, center.getZ()),
              new BlockPos(center.getX(), center.getY(), bounds.minZ() - 2),
              new BlockPos(center.getX(), center.getY(), bounds.maxZ() + 2))) {
        BlockState state = level.getBlockState(sample);
        require(
            state.getFluidState().isEmpty()
                && Block.isFaceFull(state.getCollisionShape(level, sample), Direction.UP),
            "Underground room has exposed shell at " + sample + " for " + site);
      }
    }
    LOGGER.info("Natural regression start {} at {}", site.structure(), start.getBoundingBox());
  }

  private static void require(boolean accepted, String failure) {
    if (!accepted) {
      throw new IllegalStateException(failure);
    }
  }
}
