package dev.aeroscapes.atmosphere;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class AtmosphereMixinPlugin implements IMixinConfigPlugin {
  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    var mods = FMLLoader.getLoadingModList();
    return shouldApplyForVersions(
        mixinClassName,
        id -> {
          var file = mods.getModFileById(id);
          if (file == null) return null;
          return file.getMods().stream()
              .filter(mod -> mod.getModId().equals(id))
              .map(mod -> mod.getVersion().toString())
              .findFirst()
              .orElseThrow();
        });
  }

  static boolean shouldApplyForVersions(
      String mixinClassName, Function<String, String> versionLookup) {
    Map<String, String> versions;
    if (mixinClassName.endsWith("VintageLaserPowerMixin")) {
      versions =
          Map.of(
              "vintageimprovements",
              "1.21.1-0.0.0.8",
              "createaddition",
              "1.7.2",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.guide.")) {
      versions = Map.of("modonomicon", "1.123.0", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.brewing.Toil")) {
      versions =
          Map.of(
              "toil_and_trouble",
              "1.6.3+1.21.1",
              "asphodel_api",
              "1.1.2+1.21.1",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("JadeHarvestToolsMixin")) {
      versions = Map.of("jade", "15.10.5+neoforge", "overgeared", "1.21.1-1.7.1");
    } else if (mixinClassName.endsWith("JadeShipRayTraceMixin")) {
      versions = Map.of("jade", "15.10.5+neoforge", "sable", "2.0.6", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("ProfessionOliveHarvestMixin")) {
      versions = Map.of("natures_spirit", "2.2.5-1.21.1");
    } else if (mixinClassName.endsWith("AspectCauldronJadeConfigMixin")) {
      versions =
          Map.of("aspectalchemy", "2.0.0", "jade", "15.10.5+neoforge", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.brewing.Aspect")) {
      versions = Map.of("aspectalchemy", "2.0.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("CreatePotionMixingMixin")) {
      versions = Map.of("create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.brewing.")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.enchanting.")) {
      versions =
          Map.of("immersiveenchanting", "6.0.1", "alfinolib", "1.2.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PharaohScepterCastMixin")) {
      versions =
          Map.of(
              "minecolonies", "1.1.1403-1.21.1",
              "irons_spellbooks", "1.21.1-3.16.3",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("MineColoniesPunchyWorkFallbackMixin")) {
      versions = Map.of("minecolonies", "1.1.1403-1.21.1", "punchy", "3.0", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.minecolonies.")) {
      versions = Map.of("minecolonies", "1.1.1403-1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.hex")) {
      versions = Map.of("hexcasting", "0.11.1-19+neoforge.1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("WorkshopMechanicalCrafterMixin")) {
      versions = Map.of("overgeared", "1.21.1-1.7.1", "create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("WorkshopTerminalResultMixin")) {
      versions =
          Map.of("overgeared", "1.21.1-1.7.1", "toms_storage", "2.4.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterEndHammerReforgeMixin")) {
      versions = Map.of("betterend", "21.0.39", "bclib", "21.0.26", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.workshop.")) {
      versions = Map.of("overgeared", "1.21.1-1.7.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("CorpseOverflowMixin")) {
      versions = Map.of("corpsecurioscompat", "4.2.1", "corpse", "1.21.1-1.1.22");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.inventory.CarryOnRope")) {
      versions =
          Map.of(
              "carryon", "2.2.6", "simulated", "1.3.2", "create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("CoalFurnaceQuickMoveMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("GalosphereMineshaftMapMixin")) {
      versions = Map.of("galosphere", "1.5.3", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.inventory.")) {
      versions = Map.of("curios", "9.5.1+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("AquaticArmorPlayerMixin")) {
      versions = Map.of("hybrid_aquatic", "1.7.4", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("ArmorSpellSelectionMixin")) {
      versions = Map.of("irons_spellbooks", "1.21.1-3.16.3", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BacktankTrainingMixin")
        || mixinClassName.endsWith("DivingBootsTrainingMixin")
        || mixinClassName.endsWith("DivingHelmetTrainingMixin")) {
      versions = Map.of("create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("SterlingBootsTrainingMixin")) {
      versions = Map.of("galosphere", "1.5.3", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("CrystalitePieceTrainingMixin")
        || mixinClassName.endsWith("CrystaliteSetTrainingMixin")) {
      versions = Map.of("betterend", "21.0.39", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.armor.")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.magic.")) {
      versions =
          Map.of(
              "irons_spellbooks",
              "1.21.1-3.16.3",
              "puffish_skills",
              "0.19.2",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("StarterShipPlayerListMixin")
        || mixinClassName.endsWith("StarterShipSaveMixin")) {
      versions =
          Map.of(
              "sable",
              "2.0.6",
              "simulated",
              "1.3.2",
              "aeronautics",
              "1.3.2",
              "create",
              "6.0.10",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("ExposureWhaleFrameMigrationMixin")) {
      if (versionLookup.apply("sky_fauna") == null || versionLookup.apply("skywhales") != null)
        return false;
      versions = Map.of("exposure", "1.9.19", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.sky.")) {
      versions = Map.of("sky_fauna", "0.1.0.alpha.3", "sable", "2.0.6", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("TooltipScrollBoundaryMixin")) {
      versions = Map.of("smart_tooltip_scroll", "1.1.1+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("MiscTranslationFallbackMixin")) {
      versions = Map.of("moonlight", "1.21.1-3.0.18", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.household.")) {
      versions = Map.of("displaydelight", "1.7.0", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.weathering.")) {
      versions =
          Map.of(
              "immersive_weathering", "1.0.4",
              "moonlight", "1.21.1-3.0.18",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("EmiOresSyncMixin")) {
      versions =
          Map.of(
              "emi_ores", "1.3+1.21.1+neoforge",
              "create", "6.0.10",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("LadleAssemblyEmiMixin")) {
      versions =
          Map.of(
              "createmetallurgy", "1.0.3",
              "create", "6.0.10",
              "emi", "1.1.24+1.21.1+neoforge",
              "jei", "19.39.0.372",
              "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.emi.")) {
      versions =
          Map.of(
              "emi_ores", "1.3+1.21.1+neoforge",
              "emi", "1.1.24+1.21.1+neoforge",
              "create", "6.0.10",
              "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.construction.LittleSable")) {
      versions =
          Map.of(
              "littletiles", "1.6.0-pre236",
              "creativecore", "2.13.52",
              "sable", "2.0.6",
              "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.construction.")) {
      versions =
          Map.of(
              "littletiles", "1.6.0-pre236",
              "creativecore", "2.13.52",
              "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.travel.")) {
      versions =
          Map.of(
              "waystones", "21.1.46",
              "waystonessable", "1.0.7",
              "balm", "21.0.57",
              "sable", "2.0.6",
              "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.backup.")) {
      versions = Map.of("simplebackups", "1.21-4.0.21", "sable", "2.0.6", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.engineering.logistics.")) {
      versions = Map.of("fluidlogistics", "1.3.2", "create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.engineering.controls.")) {
      versions =
          Map.of(
              "extra_gauges",
              "2.1.3",
              "deployer",
              "0.1.3",
              "create",
              "6.0.10",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.engineering.steam.")) {
      versions = Map.of("steampowered", "3.2.1", "create", "6.0.10", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.engineering.")) {
      versions =
          Map.of(
              "createdieselgenerators",
              "1.21.1-1.3.15",
              "createliquidfuel",
              "3.0.0-1.21.1",
              "create",
              "6.0.10",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("LegendaryFrostStrikeMixin")
        || mixinClassName.endsWith("ReforgeAnvilReturnMixin")
        || mixinClassName.endsWith("ReforgeCatalystHintMixin")) {
      versions = Map.of("tieredneo", "1.2.0+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterCombatTempoServerMixin")
        || mixinClassName.endsWith("BetterCombatTempoClientMixin")) {
      versions = Map.of("bettercombat", "2.4.0+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("WetlandDaggerEffectsMixin")) {
      versions = Map.of("wetland_whimsy", "2.1.0-1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.technique.")) {
      versions =
          Map.of(
              "irons_spellbooks", "1.21.1-3.16.3",
              "puffish_skills", "0.19.2",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("MeleeRecoveryMixin")) {
      versions = Map.of("pmmo", "2.10.47", "puffish_skills", "0.19.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("GliderGeyserLiftMixin")) {
      versions = Map.of("rocks", "1.8.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("GliderSteeringReforgeMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.reforge.")) {
      var pins =
          new java.util.HashMap<>(Map.of("tieredneo", "1.2.0+1.21.1", "neoforge", "21.1.248"));
      if (mixinClassName.startsWith("dev.aeroscapes.mixin.reforge.engineering.")) {
        if (mixinClassName.contains("Diesel")) {
          pins.put("createdieselgenerators", "1.21.1-1.3.15");
          pins.put("create", "6.0.10");
        } else if (mixinClassName.contains("LadleHandling")) pins.put("createmetallurgy", "1.0.3");
        else if (mixinClassName.contains("SwitchLink") || mixinClassName.contains("GaugesLink"))
          pins.put("rsgauges", "1.0.0");
        else pins.put("createbigcannons", "5.11.7");
      }
      if (mixinClassName.contains("ReforgeEmiRefresh")) pins.put("emi", "1.1.24+1.21.1+neoforge");
      if (mixinClassName.contains("Slingshot")) pins.put("supplementaries", "1.21.1-3.6.8");
      if (mixinClassName.contains("AutoloaderCharge")
          || mixinClassName.contains(".reforge.magic.")) {
        pins.put("irons_spellbooks", "1.21.1-3.16.3");
      }
      if (mixinClassName.contains("QuarkReaper")
          || mixinClassName.contains("Pickarang")
          || mixinClassName.contains("SeedPouch")
          || mixinClassName.contains("TrowelReforge")) pins.put("quark", "4.1-477");
      if (mixinClassName.contains("CardboardSword")
          || mixinClassName.contains("PotatoCannon")
          || mixinClassName.contains("ExtendoCost")
          || mixinClassName.contains("CreateDivingAir")) pins.put("create", "6.0.10");
      if (mixinClassName.contains("CrabClaw") || mixinClassName.contains("CastingNet"))
        pins.put("spawn", "4.0.8-1.21.1");
      if (mixinClassName.contains("NaturalistNet")) pins.put("naturalist", "2.0.7");
      if (mixinClassName.contains("HapiNet")) pins.put("hapi", "1.1.3");
      if (mixinClassName.contains("RopeLauncher"))
        pins.put("create_aeronautics_throwable_rope_connector", "0.4.3");
      if (mixinClassName.contains("ExposureCamera")) pins.put("exposure", "1.9.19");
      if (mixinClassName.contains("BuilderWrenchWear")) pins.put("supplementaries", "1.21.1-3.6.8");
      if (mixinClassName.contains("BuilderShaper")
          || mixinClassName.contains("BuilderInspection")) {
        pins.put("littletiles", "1.6.0-pre236");
        pins.put("creativecore", "2.13.52");
      }
      if (mixinClassName.contains("BuilderChipped")) pins.put("chipped", "4.0.2");
      if (mixinClassName.contains("DivinationRodReforge")) pins.put("theurgy", "1.79.0");
      if (mixinClassName.contains("CuttingBoard")) pins.put("farmersdelight", "1.2.11a");
      if (mixinClassName.contains(".Tide")) pins.put("tide", "2.1.1");
      versions = pins;
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.Compass")) {
      versions =
          Map.of(
              "naturescompass",
              "1.21.1-3.4.0-neoforge",
              "explorerscompass",
              "1.21.1-3.4.0-neoforge",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.AccuratePlacement")) {
      // Connector exposes the Fabric build separator as '_' in the loaded mod version.
      versions =
          Map.of(
              "accurateblockplacement",
              "1.4.8_mc-1.20.5-1.21.1",
              "connector",
              "2.0.0-beta.17+1.21.1",
              "cloth_config",
              "15.0.140",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("ScrollFallbackModelMixin")
        || mixinClassName.endsWith("IronCurioTradeMixin")) {
      versions = Map.of("irons_spellbooks", "1.21.1-3.16.3", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PharaohScepterPresentationMixin")
        || mixinClassName.endsWith("PharaohScepterAnimationModeMixin")) {
      versions =
          Map.of(
              "minecolonies", "1.1.1403-1.21.1",
              "irons_spellbooks", "1.21.1-3.16.3",
              "playeranimator", "2.0.4+1.21.1",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("SwordCastPresentationMixin")) {
      versions = Map.of("irons_spellbooks", "1.21.1-3.16.3", "playeranimator", "2.0.4+1.21.1");
    } else if (mixinClassName.endsWith("CarryOnPlayerPoseMixin")) {
      versions = Map.of("carryon", "2.2.6", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("NotEnoughAnimationsCarryOnMixin")) {
      versions =
          Map.of("carryon", "2.2.6", "notenoughanimations", "1.12.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PunchyPlayerAnimatorHandsMixin")) {
      versions = Map.of("punchy", "3.0", "playeranimator", "2.0.4+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("ContainerSlotAnimationMixin")
        || mixinClassName.endsWith("TinyItemAnimationAccess")) {
      versions = Map.of("curios", "9.5.1+1.21.1", "tia", "1.2.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PunchyCarryOnMixin")) {
      versions = Map.of("carryon", "2.2.6", "punchy", "3.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("ThirdPersonArmRenderMixin")) {
      versions =
          Map.of(
              "entity_model_features", "3.3.12",
              "entity_texture_features", "7.2.6",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("TinctureNativeDrinkingMixin")) {
      versions =
          Map.of(
              "irons_spellbooks",
              "1.21.1-3.16.3",
              "notenoughanimations",
              "1.12.2",
              "entity_model_features",
              "3.3.12",
              "entity_texture_features",
              "7.2.6",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("SoundCaptionMixin")) {
      versions = Map.of("irons_spellbooks", "1.21.1-3.16.3", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("NativeSoundSampleRepairMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("AuroraDistantDepthMixin")) {
      versions =
          Map.of(
              "auroras", "1.6.2",
              "distanthorizons", "3.3.3",
              "iris", "1.8.14-beta.1+mc1.21.1",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("AuroraShaderOwnershipMixin")) {
      versions = Map.of("auroras", "1.6.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("MakeUpBlockLightMixin")
        || mixinClassName.endsWith("MakeUpFallbackColorMixin")) {
      versions = Map.of("iris", "1.8.14-beta.1+mc1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("CelestialSkyMixin")) {
      versions = Map.of("neoforge", "21.1.248");
      if (versionLookup.apply("spyglass_astronomy") != null) return false;
    } else if (mixinClassName.endsWith("SpyglassAstronomyMixin")) {
      versions = Map.of("spyglass_astronomy", "1.0.20", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("SpyglassAstronomyDepthMixin")) {
      versions =
          Map.of(
              "spyglass_astronomy", "1.0.20",
              "distanthorizons", "3.3.3",
              "iris", "1.8.14-beta.1+mc1.21.1",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("LanguageCorrectionMixin")
        || mixinClassName.endsWith("NativeConfigurationLanguageMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.contains("CatnipConfig")) {
      versions = Map.of("ponder", "1.0.82+mc1.21.1");
    } else if (mixinClassName.endsWith("PuzzlesConfigurationLanguageMixin")) {
      versions = Map.of("puzzleslib", "21.1.66");
    } else if (mixinClassName.contains("Dusk")) {
      versions = Map.of("collective", "8.72");
    } else if (mixinClassName.endsWith("DistantHorizonsLanguageMixin")
        || mixinClassName.endsWith("DistantHorizonsCompatibilityChatMixin")
        || mixinClassName.endsWith("DistantHorizonsLightMaterialMixin")) {
      versions = Map.of("distanthorizons", "3.3.3");
    } else if (mixinClassName.endsWith("DistantHorizonsClientSetupMixin")) {
      versions =
          Map.of(
              "distanthorizons", "3.3.3",
              "betterclouds", "1.13.11+1.21.1-neoforge",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterCloudsMessageDefaultMixin")) {
      versions = Map.of("betterclouds", "1.13.11+1.21.1-neoforge");
    } else if (mixinClassName.endsWith("BetterCloudsCoverageMixin")) {
      versions =
          Map.of(
              "betterclouds", "1.13.11+1.21.1-neoforge",
              "distanthorizons", "3.3.3",
              "iris", "1.8.14-beta.1+mc1.21.1");
    } else if (mixinClassName.endsWith("DistantHorizonsChunkyStartupMixin")) {
      versions = Map.of("distanthorizons", "3.3.3", "chunky", "1.4.23");
    } else if (mixinClassName.endsWith("EffectDescriptionPagesMixin")) {
      versions = Map.of("emiffect", "2.1.6+mc1.21.1", "emi", "1.1.24+1.21.1+neoforge");
    } else if (mixinClassName.endsWith("CreativeSearchMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.contains("EmiTrades")) {
      versions = Map.of("emitrades", "2.0.0+alpha.1", "emi", "1.1.24+1.21.1+neoforge");
    } else if (mixinClassName.endsWith("EmiReloadStepLanguageMixin")) {
      versions = Map.of("emi", "1.1.24+1.21.1+neoforge", "jei", "19.39.0.372");
    } else if (mixinClassName.endsWith("HorseMountedMiningScopeMixin")
        || mixinClassName.endsWith("HorseRecallSnapshotMixin")) {
      versions = Map.of("horseman", "1.5.13");
    } else if (mixinClassName.endsWith("EasyAnvilsFormattingGuideMixin")) {
      versions = Map.of("easyanvils", "21.1.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("EasyAnvilsFreeRenameMixin")) {
      versions =
          Map.of(
              "easyanvils",
              "21.1.0",
              "allurement",
              "5.0.2",
              "puzzleslib",
              "21.1.66",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("PickupNotifierLanguageMixin")) {
      versions = Map.of("pickupnotifier", "21.1.1");
    } else if (mixinClassName.endsWith("ImprintSizeLanguageMixin")) {
      versions = Map.of("imprint", "1.4.1", "cloth_config", "15.0.140");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.atmosphere.InvMove")) {
      versions = Map.of("invmove", "0.9.3", "cloth_config", "15.0.140");
    } else if (mixinClassName.endsWith("SophisticatedInventoryFocusAccess")) {
      versions = Map.of("sophisticatedcore", "1.5.17");
    } else if (mixinClassName.endsWith("TomsTerminalPopupAccess")
        || mixinClassName.endsWith("TomsPopupMenuAccess")) {
      versions = Map.of("toms_storage", "2.4.2");
    } else if (mixinClassName.endsWith("ForgematicaMessageMixin")) {
      versions = Map.of("forgematica", "0.4.3+mc1.21.1", "mafglib", "0.4.3+mc1.21.1");
    } else if (mixinClassName.endsWith("AdvancementCriterionLanguageMixin")) {
      versions = Map.of("betteradvancements", "0.4.3.21", "zeta", "1.1-40");
    } else if (mixinClassName.endsWith("ArmoryArmorLayerMixin")
        || mixinClassName.endsWith("ArmoryEmfMixin")) {
      versions = Map.of("neoforge", "21.1.248", "entity_model_features", "3.3.12");
    } else if (mixinClassName.endsWith("RaceInventoryPreviewMixin")) {
      versions = Map.of("neoforge", "21.1.248", "pehkui", "3.9.2+1.21.1");
    } else if (mixinClassName.endsWith("AnimalHusbandryDetailsMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("QuiverEmfMixin")) {
      versions = Map.of("entity_model_features", "3.3.12");
    } else if (mixinClassName.endsWith("StaffOfLifeFoilMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterCombatThirdPersonMixin")) {
      versions =
          Map.of(
              "bettercombat",
              "2.4.0+1.21.1",
              "playeranimator",
              "2.0.4+1.21.1",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("BetterCombatReachMixin")) {
      versions = Map.of("bettercombat", "2.4.0+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterCombatConfigEnumMixin")) {
      versions = Map.of("bettercombat", "2.4.0+1.21.1", "cloth_config", "15.0.140");
    } else if (mixinClassName.endsWith("BetterCombatShipAimMixin")) {
      versions = Map.of("bettercombat", "2.4.0+1.21.1", "sable", "2.0.6", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("BetterCombatCastingMixin")) {
      versions =
          Map.of(
              "bettercombat",
              "2.4.0+1.21.1",
              "irons_spellbooks",
              "1.21.1-3.16.3",
              "neoforge",
              "21.1.248");
    } else if (mixinClassName.endsWith("PunchyBetterCombatImpactMixin")
        || mixinClassName.endsWith("PunchyBetterCombatBladeClipMixin")) {
      versions = Map.of("bettercombat", "2.4.0+1.21.1", "punchy", "3.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PunchyShortBladeAttackMixin")) {
      versions = Map.of("punchy", "3.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PunchyEmfMixin")) {
      versions =
          Map.of(
              "punchy",
              "3.0",
              "entity_model_features",
              "3.3.12",
              "entity_texture_features",
              "7.2.6");
    } else if (mixinClassName.endsWith("FastRodCaptureMixin")) {
      versions = Map.of("punchy", "3.0", "flerovium", "1.1.2");
    } else if (mixinClassName.endsWith("RopeLauncherFirstPersonMixin")) {
      versions =
          Map.of(
              "punchy", "3.0",
              "create", "6.0.10",
              "create_aeronautics_throwable_rope_connector", "0.4.3",
              "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("LanternGripMixin")
        || mixinClassName.endsWith("PunchyMapMixin")) {
      versions = Map.of("punchy", "3.0");
    } else if (mixinClassName.endsWith("RodCaptureTraceMixin")
        || mixinClassName.endsWith("RodLineTraceMixin")) {
      versions = Map.of("punchy", "3.0");
    } else if (mixinClassName.endsWith("SteeringOwnershipMixin")) {
      versions = Map.of("simulated", "1.3.2", "sable", "2.0.6");
    } else if (mixinClassName.endsWith("TestShipContainerMixin")) {
      versions = Map.of("sable", "2.0.6");
    } else if (mixinClassName.endsWith("SableLadderContactMixin")) {
      versions = Map.of("sable", "2.0.6", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("MidnightLibLookAndFeelMixin")) {
      versions = Map.of("midnightlib", "1.9.2");
    } else if (mixinClassName.endsWith("PuzzleLoadingOverlayMixin")) {
      versions = Map.of("puzzle", "2.3.0", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("InitialRaceInputMixin")
        || mixinClassName.endsWith("InitialRaceSimulationMixin")) {
      versions = Map.of("neoorigins", "2.2.38", "pehkui", "3.9.2+1.21.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("SkillsScreenAccessor")
        || mixinClassName.endsWith("SkillsClientAccessor")
        || mixinClassName.endsWith("TalentCategoryAccess")) {
      versions = Map.of("puffish_skills", "0.19.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("ProjectMmoAdminDataMixin")
        || mixinClassName.endsWith("TalentPracticeGateMixin")) {
      versions = Map.of("pmmo", "2.10.47", "puffish_skills", "0.19.2", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.progression.Profession")) {
      var pins =
          new java.util.HashMap<>(Map.of("puffish_skills", "0.19.2", "neoforge", "21.1.248"));
      if (mixinClassName.contains("Pot")
          || mixinClassName.contains("CuttingBoard")
          || mixinClassName.contains("Feast")
          || mixinClassName.contains("Stove")
          || mixinClassName.contains("Skillet")
          || mixinClassName.contains("PickedCrop")) pins.put("farmersdelight", "1.2.11a");
      if (mixinClassName.contains("EasyAnvil")) pins.put("easyanvils", "21.1.0");
      if (mixinClassName.contains("QuarkHarvest")) {
        pins.put("quark", "4.1-477");
        pins.put("pmmo", "2.10.47");
      }
      if (mixinClassName.contains("AgriCrop")) pins.put("agricraft", "4.0.27");
      if (mixinClassName.contains("EmiTransfer")) pins.put("emi", "1.1.24+1.21.1+neoforge");
      if (mixinClassName.contains("JeiTransfer")) pins.put("jei", "19.39.0.372");
      if (mixinClassName.contains("Transfer")) pins.put("farmersdelight", "1.2.11a");
      versions = pins;
    } else if (mixinClassName.endsWith("TreeChopPracticeMixin")) {
      versions = Map.of("treechop", "0.19.3", "pmmo", "2.10.47", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.progression.ToolHandling")) {
      versions = Map.of("pmmo", "2.10.47", "puffish_skills", "0.19.2", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("PunchyOrdinaryBowDrawMixin")
        || mixinClassName.endsWith("PunchyOrdinaryBowPullMixin")) {
      versions = Map.of("punchy", "3.0", "pmmo", "2.10.47", "neoforge", "21.1.248");
    } else if (mixinClassName.startsWith("dev.aeroscapes.mixin.progression.")) {
      versions = Map.of("pmmo", "2.10.47", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("FirstPersonBodyMixin")) {
      versions = Map.of("neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("EclipticSnowGeometryMixin")) {
      versions = Map.of("eclipticseasons", "0.15.5.1", "neoforge", "21.1.248");
    } else if (mixinClassName.endsWith("EclipticGpuSnowMixin")
        || mixinClassName.endsWith("SeasonalGpuFoliageMixin")
        || mixinClassName.endsWith("FoliageGpuRouteAccess")) {
      versions =
          Map.of(
              "eclipticseasons",
              "0.15.5.1",
              "mc2_interactivefoliage",
              "2.2.1",
              "neoforge",
              "21.1.248");
    } else {
      versions = Map.of("particlerain", "4.0.4");
    }
    if (versions.keySet().stream().anyMatch(id -> versionLookup.apply(id) == null)) return false;
    for (var entry : versions.entrySet()) {
      String actual = versionLookup.apply(entry.getKey());
      if (!entry.getValue().equals(actual)) {
        throw new IllegalStateException(
            "Review atmosphere adapter for "
                + entry.getKey()
                + " "
                + actual
                + "; expected "
                + entry.getValue());
      }
    }
    return true;
  }

  @Override
  public void onLoad(String mixinPackage) {}

  @Override
  public String getRefMapperConfig() {
    return null;
  }

  @Override
  public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

  @Override
  public List<String> getMixins() {
    return null;
  }

  @Override
  public void preApply(
      String targetClassName, ClassNode targetClass, String mixinName, IMixinInfo info) {}

  @Override
  public void postApply(
      String targetClassName, ClassNode targetClass, String mixinName, IMixinInfo info) {
    if (mixinName.endsWith("PuzzleLoadingOverlayMixin"))
      PuzzleLoadingOverlayTransformer.patch(targetClass);
  }
}
