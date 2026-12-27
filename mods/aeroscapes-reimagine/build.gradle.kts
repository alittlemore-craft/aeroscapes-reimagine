import java.io.File

plugins {
  java
  pmd
  id("net.neoforged.moddev") version "2.0.148"
  id("com.diffplug.spotless") version "8.11.0"
}

group = "dev.aeroscapes"

version = "0.1.0"

java { toolchain.languageVersion = JavaLanguageVersion.of(25) }

neoForge {
  enable {
    version = "21.1.248"
    // The binary-patched Minecraft API produces different javac bridge methods in entity renderers.
    isDisableRecompilation = false
  }
  mods { create("aeroscapes_reimagine") { sourceSet(sourceSets.main.get()) } }
}

repositories {
  mavenCentral()
  for (projectName in listOf("endurance", "evasion", "held-models", "sky-fauna")) {
    val artifactName = projectName.replace('-', '_') + "-neoforge-1.21.1"
    exclusiveContent {
      forRepository {
        ivy {
          url = uri("https://github.com/alittlemore-craft/$projectName/releases/download")
          patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
          metadataSources { artifact() }
        }
      }
      filter { includeModule("io.github.alittlemorecraft", artifactName) }
    }
  }
  exclusiveContent {
    forRepository { maven("https://cursemaven.com") }
    filter { includeGroup("curse.maven") }
  }
  exclusiveContent {
    forRepository { maven("https://maven.minecraftforge.net/") }
    filter { includeModule("com.github.glitchfiend", "TerraBlender-neoforge") }
  }
  exclusiveContent {
    forRepository { maven("https://api.modrinth.com/maven") }
    filter {
      includeModule("maven.modrinth", "c2me-neoforge")
      includeModule("maven.modrinth", "sable")
      includeModule("maven.modrinth", "corpse")
      includeModule("maven.modrinth", "advanced-core-info")
      includeModule("maven.modrinth", "advanced-loot-info")
      includeModule("maven.modrinth", "particle-rain")
      includeModule("maven.modrinth", "Gj6Yce3v")
      includeModule("maven.modrinth", "Q5xngUCT")
      includeModule("maven.modrinth", "8yPMyGv5")
      includeModule("maven.modrinth", "punchy-fpa")
      includeModule("maven.modrinth", "better-combat")
      includeModule("maven.modrinth", "playeranimator")
      includeModule("maven.modrinth", "irons-spells-n-spellbooks")
      includeModule("maven.modrinth", "ecliptic-seasons")
      includeModule("maven.modrinth", "jade")
      includeModule("maven.modrinth", "project-mmo")
      includeModule("maven.modrinth", "neo-origins")
      includeModule("maven.modrinth", "pehkui-rebuilt")
      includeModule("maven.modrinth", "skills")
      includeModule("maven.modrinth", "curios")
      includeModule("maven.modrinth", "entity-model-features")
      includeModule("maven.modrinth", "entitytexturefeatures")
      includeModule("maven.modrinth", "puzzle")
      includeModule("maven.modrinth", "puzzles-lib")
      includeModule("maven.modrinth", "flerovium")
      includeModule("maven.modrinth", "iceberg")
      includeModule("maven.modrinth", "emi")
      includeModule("maven.modrinth", "emi-ores")
      includeModule("maven.modrinth", "smart-tooltip-scroll")
      includeModule("maven.modrinth", "immersive-weather-renewed")
      includeModule("maven.modrinth", "moonlight")
      includeModule("maven.modrinth", "emi-trades-reborn")
      includeModule("maven.modrinth", "create-aeronautics")
      includeModule("maven.modrinth", "create")
      includeModule("maven.modrinth", "create-diesel-generators")
      includeModule("maven.modrinth", "GWp4jCJj")
      includeModule("maven.modrinth", "Soft45xC")
      includeModule("maven.modrinth", "createaddition")
      includeModule("maven.modrinth", "create-liquid-fuel")
      includeModule("maven.modrinth", "create-steam-powered")
      includeModule("maven.modrinth", "createfluidlogistic")
      includeModule("maven.modrinth", "extra-gauges")
      includeModule("maven.modrinth", "deployer")
      includeModule("maven.modrinth", "distanthorizons")
      includeModule("maven.modrinth", "better-clouds")
      includeModule("maven.modrinth", "invmove")
      includeModule("maven.modrinth", "modonomicon")
      includeModule("maven.modrinth", "aeronautics-delivery-quests")
      includeModule("maven.modrinth", "mafglib")
      includeModule("maven.modrinth", "cloth-config")
      includeModule("maven.modrinth", "sophisticated-core")
      includeModule("maven.modrinth", "toms-storage")
      includeModule("maven.modrinth", "easy-anvils")
      includeModule("maven.modrinth", "7bdKEtKC")
      includeModule("maven.modrinth", "aspect-alchemy")
      includeModule("maven.modrinth", "immersive-enchanting")
      includeModule("maven.modrinth", "toil-and-trouble")
      includeModule("maven.modrinth", "alfinolib")
      includeModule("maven.modrinth", "horseman")
      includeModule("maven.modrinth", "simple-backups")
      includeModule("maven.modrinth", "natures-compass")
      includeModule("maven.modrinth", "explorers-compass")
      includeModule("maven.modrinth", "accurate-block-placement-reborn")
      includeModule("maven.modrinth", "creativecore")
      includeModule("maven.modrinth", "littletiles")
      includeModule("maven.modrinth", "theurgy")
      includeModule("maven.modrinth", "itemphysic")
      includeModule("maven.modrinth", "waystones")
      includeModule("maven.modrinth", "waystones-sable")
      includeModule("maven.modrinth", "balm")
      includeModule("maven.modrinth", "hybrid-aquatic")
      includeModule("maven.modrinth", "hybrid-api")
      includeModule("maven.modrinth", "geckolib")
      includeModule("maven.modrinth", "tide")
      includeModule("maven.modrinth", "chalk-mod")
      includeModule("maven.modrinth", "yori3os-grappling-hooks")
      includeModule("maven.modrinth", "heros-tiered")
      includeModule("maven.modrinth", "spawn-mod")
      includeModule("maven.modrinth", "teallib")
      includeModule("maven.modrinth", "farmers-delight")
      includeModule("maven.modrinth", "biolith")
      includeModule("maven.modrinth", "wetland-whimsy")
      includeModule("maven.modrinth", "naturalist")
      includeModule("maven.modrinth", "critters-and-companions")
      includeModule("maven.modrinth", "better-archeology")
      includeModule("maven.modrinth", "architectury-api")
      includeModule("maven.modrinth", "quark")
      includeModule("maven.modrinth", "supplementaries")
      includeModule("maven.modrinth", "handcrafted")
      includeModule("maven.modrinth", "chipped")
      includeModule("maven.modrinth", "brewin-and-chewin")
      includeModule("maven.modrinth", "comforts")
      includeModule("maven.modrinth", "galosphere")
      includeModule("maven.modrinth", "sophisticated-storage")
      includeModule("maven.modrinth", "create-aeronautics-throwable-rope-connector")
      includeModule("maven.modrinth", "exposure")
      includeModule("maven.modrinth", "joy-of-painting")
      includeModule("maven.modrinth", "xaeros-minimap")
      includeModule("maven.modrinth", "xaeros-world-map")
      includeModule("maven.modrinth", "animalhusbandry")
      includeModule("maven.modrinth", "hexcast-neoforged")
    }
  }
}

val c2meApi =
  configurations.create("c2meApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val c2meApiDirectory = layout.buildDirectory.dir("c2me-api")
val c2meApiEntries =
  listOf(
    "META-INF/jars/c2me-neoforge-base-*.jar",
    "META-INF/jars/c2me-neoforge-opts-dfc-*.jar",
  )
val extractC2meApi =
  tasks.register<Sync>("extractC2meApi") {
    from(c2meApi.map { zipTree(it) })
    inputs.property("nestedApiEntries", c2meApiEntries)
    include(c2meApiEntries)
    eachFile { path = name }
    includeEmptyDirs = false
    into(c2meApiDirectory)
  }

val sableApi =
  configurations.create("sableApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val shipApi =
  configurations.create("shipApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val shipNestedApiDirectory = layout.buildDirectory.dir("ship-api")
val extractShipApi =
  tasks.register<Sync>("extractShipApi") {
    from(shipApi.map { zipTree(it) })
    include(
      "META-INF/jarjar/dev.eriksonn.aeronautics.aeronautics-neoforge-1.21.1-1.3.2.jar",
      "META-INF/jarjar/dev.simulated_team.simulated.simulated-neoforge-1.21.1-1.3.2.jar",
      "META-INF/jarjar/Registrate-MC1.21-1.3.0+67.jar",
      "META-INF/jarjar/ponder-neoforge-1.0.82+mc1.21.1.jar",
    )
    eachFile { path = name }
    includeEmptyDirs = false
    into(shipNestedApiDirectory)
  }
val navigationApi =
  configurations.create("navigationApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val navigationApiDirectory = layout.buildDirectory.dir("navigation-api")
val extractNavigationApi =
  tasks.register<Sync>("extractNavigationApi") {
    from(navigationApi.map { zipTree(it) })
    include("META-INF/jarjar/xaerolib-neoforge-1.21.1-1.7.3.jar")
    eachFile { path = name }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    includeEmptyDirs = false
    into(navigationApiDirectory)
  }

val atmosphereApi =
  configurations.create("atmosphereApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val explorationApi =
  configurations.create("explorationApi") {
    isCanBeConsumed = false
    isTransitive = false
  }
val equipmentAssets =
  configurations.create("equipmentAssets") {
    isCanBeConsumed = false
    isTransitive = false
  }
val sableNestedApiDirectory = layout.buildDirectory.dir("sable-api")
val extractSableApi =
  tasks.register<Sync>("extractSableApi") {
    from(sableApi.map { zipTree(it) })
    include(
      "META-INF/jarjar/veil-neoforge-1.21.1-4.3.2.jar",
      "META-INF/jarjar/sable-companion-common-1.21.1-1.6.0.jar",
      "META-INF/jarjar/dev.ryanhcode.sable.sable-sable_rapier-1.21.1-2.0.6.jar",
    )
    eachFile { path = name }
    includeEmptyDirs = false
    into(sableNestedApiDirectory)
  }

val standaloneModels =
  configurations.create("standaloneModels") {
    isCanBeConsumed = false
    isTransitive = false
  }

val standaloneAssets = layout.buildDirectory.dir("standalone-assets")
val extractStandaloneAssets =
  tasks.register<Sync>("extractStandaloneAssets") {
    from(standaloneModels.map { zipTree(it) })
    include("models/assets/**", "assets/sky_fauna/**", "assets/endurance/**", "assets/evasion/**")
    into(standaloneAssets)
  }

dependencies {
  standaloneModels("io.github.alittlemorecraft:evasion-neoforge-1.21.1:0.1.0.alpha.8@jar")
  standaloneModels("io.github.alittlemorecraft:sky_fauna-neoforge-1.21.1:0.1.0.alpha.8@jar")
  standaloneModels("io.github.alittlemorecraft:held_models-neoforge-1.21.1:0.1.0.alpha.9@jar")
  compileOnly(files(standaloneModels))
  compileOnly("maven.modrinth:modonomicon:OKyLanIn") { isTransitive = false }
  compileOnly("maven.modrinth:aeronautics-delivery-quests:GBzcF6Il") { isTransitive = false }
  compileOnly("curse.maven:mca-quests-1579993:9650433") { isTransitive = false }
  compileOnly("maven.modrinth:immersive-enchanting:1axWAPS7") { isTransitive = false }
  compileOnly("maven.modrinth:advanced-core-info:xaWwatoU") { isTransitive = false }
  compileOnly("maven.modrinth:advanced-loot-info:adxS0PUF") { isTransitive = false }
  compileOnly("maven.modrinth:toil-and-trouble:cweMFXSb") { isTransitive = false }
  compileOnly("maven.modrinth:aspect-alchemy:MVAFcYOT") { isTransitive = false }
  compileOnly("maven.modrinth:alfinolib:T3iUMjhn") { isTransitive = false }
  compileOnly("maven.modrinth:hexcast-neoforged:3qkLQwpf") { isTransitive = false }
  equipmentAssets("maven.modrinth:hexcast-neoforged:3qkLQwpf") { isTransitive = false }
  compileOnly("maven.modrinth:animalhusbandry:Evazn2xm") { isTransitive = false }
  compileOnly("curse.maven:agricraft-rereloaded-1616052:9559254") { isTransitive = false }
  compileOnly("maven.modrinth:ecliptic-seasons:ReqQpW6c") { isTransitive = false }
  compileOnly("maven.modrinth:jade:yd8FKCmx") { isTransitive = false }
  compileOnly("maven.modrinth:project-mmo:9lu4zNd1") { isTransitive = false }
  compileOnly("maven.modrinth:corpse:SElnDbg1") { isTransitive = false }
  compileOnly("maven.modrinth:better-combat:VhIOvcXP") { isTransitive = false }
  compileOnly("maven.modrinth:neo-origins:XGLQQPkP") { isTransitive = false }
  compileOnly("maven.modrinth:pehkui-rebuilt:pQdozoO0") { isTransitive = false }
  // Compile-only Mojang-mapped API. Runtime remains the pinned Fabric file via Connector.
  compileOnly("maven.modrinth:skills:8tfcI2wU") { isTransitive = false }
  compileOnly("maven.modrinth:Q5xngUCT:ua1037dF") { isTransitive = false }
  compileOnly("maven.modrinth:8yPMyGv5:NEWQFZX4") { isTransitive = false }
  compileOnly("maven.modrinth:joy-of-painting:73U02HbA") { isTransitive = false }
  navigationApi("maven.modrinth:xaeros-minimap:irjR7dHk")
  navigationApi("maven.modrinth:xaeros-world-map:SnQ4SoDe")
  compileOnly(files(navigationApi))
  compileOnly(
    files(fileTree(navigationApiDirectory) { include("*.jar") }).builtBy(extractNavigationApi),
  )
  compileOnly("maven.modrinth:create-diesel-generators:UoPH8lO1") { isTransitive = false }
  compileOnly("maven.modrinth:create-liquid-fuel:rLn2bDVE") { isTransitive = false }
  compileOnly("maven.modrinth:create-steam-powered:w3zLn2Kv") { isTransitive = false }
  compileOnly("maven.modrinth:createfluidlogistic:HiLD5edv") { isTransitive = false }
  compileOnly("maven.modrinth:extra-gauges:xtIBXji9") { isTransitive = false }
  compileOnly("maven.modrinth:deployer:ltYnbVvP") { isTransitive = false }
  equipmentAssets("maven.modrinth:quark:qcDWHGnS")
  equipmentAssets("maven.modrinth:supplementaries:Agn1kmUY")
  equipmentAssets("maven.modrinth:handcrafted:JfqnpP2Z")
  equipmentAssets("maven.modrinth:chipped:eqVowbGc")
  equipmentAssets("maven.modrinth:brewin-and-chewin:CKLYp96Y")
  equipmentAssets("maven.modrinth:comforts:3kpPjcTc")
  equipmentAssets("maven.modrinth:galosphere:Y3deS8Po")
  equipmentAssets("maven.modrinth:sophisticated-storage:wVZfDecJ")
  val ropeLauncherArtifact = "maven.modrinth:create-aeronautics-throwable-rope-connector:EDzeTV17"
  equipmentAssets(ropeLauncherArtifact)
  compileOnly(ropeLauncherArtifact) { isTransitive = false }
  compileOnly("maven.modrinth:exposure:iBvaR6AK") { isTransitive = false }
  equipmentAssets("maven.modrinth:exposure:iBvaR6AK")
  equipmentAssets("maven.modrinth:irons-spells-n-spellbooks:slKLosTb")
  equipmentAssets("maven.modrinth:Q5xngUCT:ua1037dF")
  equipmentAssets("maven.modrinth:createaddition:hsjVajlP")
  equipmentAssets("maven.modrinth:hybrid-aquatic:jdOU7Pzu")
  equipmentAssets("maven.modrinth:chalk-mod:Cw4mfhCD")
  equipmentAssets("maven.modrinth:tide:1ki6UyqV")
  equipmentAssets("maven.modrinth:littletiles:c2SowFEz")
  equipmentAssets("maven.modrinth:theurgy:EBO0aQOY")
  equipmentAssets("maven.modrinth:GWp4jCJj:bOiDu0LS")
  equipmentAssets("maven.modrinth:Soft45xC:4RhIMmaJ")
  equipmentAssets("curse.maven:vintage-improvements-ssw-1255448:8941692")
  explorationApi("maven.modrinth:hybrid-aquatic:jdOU7Pzu")
  explorationApi("maven.modrinth:hybrid-api:4HsWNhJz")
  explorationApi("maven.modrinth:geckolib:Grwn5rUB")
  explorationApi("maven.modrinth:tide:1ki6UyqV")
  explorationApi("maven.modrinth:yori3os-grappling-hooks:lf4DqQBf")
  explorationApi("maven.modrinth:heros-tiered:GY1XViBt")
  explorationApi("maven.modrinth:supplementaries:Agn1kmUY")
  explorationApi("maven.modrinth:spawn-mod:OgmUYgeL")
  explorationApi("maven.modrinth:biolith:EAjbdreT")
  explorationApi("maven.modrinth:wetland-whimsy:rSs37OB4")
  explorationApi("maven.modrinth:naturalist:9Yn8ig4c")
  explorationApi("maven.modrinth:critters-and-companions:aeDUpTJS")
  explorationApi("maven.modrinth:better-archeology:zTMR6t3J")
  explorationApi("maven.modrinth:architectury-api:1IiqEQGl")
  explorationApi("maven.modrinth:teallib:lZTBRemW")
  explorationApi("maven.modrinth:farmers-delight:rOESN0jP")
  explorationApi("curse.maven:legendary-survival-overhaul-840254:8597620")
  explorationApi("curse.maven:nutritional-balance-448222:7980604")
  compileOnly(files(explorationApi))
  standaloneModels("io.github.alittlemorecraft:endurance-neoforge-1.21.1:0.6.0@jar")
  compileOnly("org.jetbrains.kotlin:kotlin-stdlib:2.3.0") { isTransitive = false }
  // Compile-only API: classes match the pinned Modrinth runtime; only MANIFEST.MF differs.
  compileOnly("com.github.glitchfiend:TerraBlender-neoforge:1.21.1-4.1.0.8") {
    isTransitive = false
  }
  shipApi("maven.modrinth:create-aeronautics:44pLdPGg")
  shipApi("maven.modrinth:create:UjX6dr61")
  compileOnly(files(shipApi))
  compileOnly(files(fileTree(shipNestedApiDirectory) { include("*.jar") }).builtBy(extractShipApi))
  sableApi("maven.modrinth:sable:fg9dTRz9")
  compileOnly(files(sableApi))
  atmosphereApi("maven.modrinth:particle-rain:DW2m22Qi")
  atmosphereApi("maven.modrinth:Gj6Yce3v:uGTq42kW")
  atmosphereApi("maven.modrinth:punchy-fpa:83nCNSX4")
  atmosphereApi("maven.modrinth:playeranimator:HJZB6bmA")
  atmosphereApi("maven.modrinth:irons-spells-n-spellbooks:slKLosTb")
  atmosphereApi("maven.modrinth:curios:yohfFbgD")
  atmosphereApi("maven.modrinth:entity-model-features:197m3VoU")
  atmosphereApi("maven.modrinth:entitytexturefeatures:lwNx1nD1")
  atmosphereApi("maven.modrinth:puzzle:bZNDTLHq")
  atmosphereApi("maven.modrinth:puzzles-lib:kmN5PWk9")
  atmosphereApi("maven.modrinth:flerovium:oU1q3eIj")
  atmosphereApi("maven.modrinth:iceberg:IMssx9du")
  atmosphereApi("maven.modrinth:emi:5sIPA1To")
  atmosphereApi("maven.modrinth:emi-ores:V2MXZKsX")
  atmosphereApi("maven.modrinth:smart-tooltip-scroll:5yxY9Gl4")
  atmosphereApi("maven.modrinth:immersive-weather-renewed:n3NgrJOg")
  atmosphereApi("maven.modrinth:moonlight:CO2fjXOk")
  atmosphereApi("maven.modrinth:emi-trades-reborn:VPRhN8yf")
  atmosphereApi("maven.modrinth:distanthorizons:9w34y8ai")
  atmosphereApi("maven.modrinth:better-clouds:UvRCtZxT")
  atmosphereApi("maven.modrinth:invmove:C7ePwvWW")
  atmosphereApi("maven.modrinth:mafglib:CgDQ0u0Q")
  atmosphereApi("maven.modrinth:cloth-config:izKINKFg")
  atmosphereApi("maven.modrinth:sophisticated-core:gtPF4VTh")
  atmosphereApi("maven.modrinth:toms-storage:WQAMoIMC")
  atmosphereApi("maven.modrinth:easy-anvils:fSQSKhdF")
  atmosphereApi("maven.modrinth:7bdKEtKC:QkXw8Fsl")
  atmosphereApi("maven.modrinth:horseman:jJ93aLVn")
  atmosphereApi("maven.modrinth:simple-backups:6JQL4qSR")
  atmosphereApi("maven.modrinth:natures-compass:nFniEtJV")
  atmosphereApi("maven.modrinth:explorers-compass:hIJ2Ev1Q")
  atmosphereApi("maven.modrinth:accurate-block-placement-reborn:rA95AHFG")
  atmosphereApi("maven.modrinth:creativecore:JS0K93bG")
  atmosphereApi("maven.modrinth:littletiles:c2SowFEz")
  atmosphereApi("maven.modrinth:itemphysic:rYw9JKpB")
  atmosphereApi("maven.modrinth:waystones:6Z6MQ6os")
  atmosphereApi("maven.modrinth:waystones-sable:Wot8Pf4C")
  atmosphereApi("maven.modrinth:balm:XC1JUHmA")
  atmosphereApi("curse.maven:treechop-421377:6254465")
  atmosphereApi("curse.maven:pandas-falling-trees-880630:7858908")
  atmosphereApi("curse.maven:pandalib-975460:8787579")
  compileOnly(files(atmosphereApi))
  compileOnly(
    files(fileTree(sableNestedApiDirectory) { include("*.jar") }).builtBy(extractSableApi),
  )
  c2meApi("maven.modrinth:c2me-neoforge:avwWYPbG")
  compileOnly(files(fileTree(c2meApiDirectory) { include("*.jar") }).builtBy(extractC2meApi))
}

val policy =
  sourceSets.create("policy") {
    compileClasspath =
      sourceSets.main.get().output +
        sourceSets.main.get().compileClasspath +
        configurations[compileClasspathConfigurationName]
    runtimeClasspath = output + compileClasspath
  }

dependencies {
  add(policy.implementationConfigurationName, "org.ow2.asm:asm-tree:9.11.1")
  add(policy.implementationConfigurationName, "org.ow2.asm:asm-analysis:9.11.1")
}

val regression =
  sourceSets.create("regression") {
    java.srcDir("src/fossilRegression/java")
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath = output + compileClasspath
  }

dependencies {
  add(regression.compileOnlyConfigurationName, "maven.modrinth:createaddition:hsjVajlP") {
    isTransitive = false
  }
  add(
    regression.compileOnlyConfigurationName,
    "curse.maven:vintage-improvements-ssw-1255448:8941692",
  ) {
    isTransitive = false
  }
}

val clientRegression =
  sourceSets.create("clientRegression") {
    java.srcDir("src/fossilRegression/java")
    compileClasspath = sourceSets.main.get().compileClasspath + sourceSets.main.get().output
  }

val simulatedAdditionsLocator =
  sourceSets.create("simulatedAdditionsLocator") {
    compileClasspath = sourceSets.main.get().compileClasspath
  }

val simulatedAdditionsLocatorJar =
  tasks.register<Jar>("simulatedAdditionsLocatorJar") {
    from(simulatedAdditionsLocator.output)
    archiveBaseName = "aeroscapes-simulated-additions-locator"
  }

spotless {
  java {
    target("src/**/*.java")
    googleJavaFormat("1.36.1")
  }
  kotlinGradle { ktfmt("0.65").googleStyle() }
}

pmd {
  toolVersion = "7.29.0"
  isConsoleOutput = true
  ruleSets = emptyList()
  ruleSetFiles = files("config/pmd.xml")
}

tasks.withType<JavaCompile>().configureEach {
  options.release = 21
  options.encoding = "UTF-8"
  options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.withType<Jar>().configureEach {
  includeEmptyDirs = false
  isPreserveFileTimestamps = false
  isReproducibleFileOrder = true
}

tasks.withType<org.gradle.api.plugins.quality.Pmd>().configureEach {
  classpath =
    (classpath ?: files()) +
      files(
        javaToolchains
          .launcherFor {
            languageVersion = JavaLanguageVersion.of(25)
          }
          .map { it.metadata.installationPath.file("lib/jrt-fs.jar") },
      )
}

val progressionViewTest =
  tasks.register<JavaExec>("progressionViewTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.progression.ProgressionViewTest"
  }

val policyTest =
  tasks.register<JavaExec>("policyTest") {
    group = "verification"
    description = "Checks island footprint policy without starting Minecraft."
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.worldgen.IslandFootprintTest"
  }

val guideViewportTest =
  tasks.register<JavaExec>("guideViewportTest") {
    group = "verification"
    description = "Checks the guide camera against compact and scrolling chapters."
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.guide.client.GuideViewportTest"
  }

val worldgenRegressionJar =
  tasks.register<Jar>("worldgenRegressionJar") {
    group = "verification"
    description = "Builds the server-only worldgen regression fixture; never shipped in the pack."
    dependsOn(tasks.named(regression.classesTaskName))
    from(regression.output)
    archiveBaseName = "aeroscapes-worldgen-regression"
  }

val clientRegressionJar =
  tasks.register<Jar>("clientRegressionJar") {
    group = "verification"
    description = "Builds the client integration test mod for disposable instances."
    from(clientRegression.output)
    archiveBaseName = "aeroscapes-client-regression"
  }

val islandLayoutTest =
  tasks.register<JavaExec>("islandLayoutTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.worldgen.IslandLayoutTest"
  }

val exposedIslandSurfacesTest =
  tasks.register<JavaExec>("exposedIslandSurfacesTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.worldgen.ExposedIslandSurfacesTest"
  }

val ecologyContractTest =
  tasks.register<JavaExec>("ecologyContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.ecology.EcologyContractTest"
  }

val spawnTintTransformerTest =
  tasks.register<JavaExec>("spawnTintTransformerTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.ecology.SpawnTintTransformerTest"
  }

val templateStructureSupportTest =
  tasks.register<JavaExec>("templateStructureSupportTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.worldgen.TemplateStructureSupportTest"
  }

val biomeTerrainMaskTest =
  tasks.register<JavaExec>("biomeTerrainMaskTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.worldgen.BiomeTerrainMaskTest"
  }

val sableTraceBufferTest =
  tasks.register<JavaExec>("sableTraceBufferTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.diagnostics.SableTraceBufferTest"
  }

val monitorControllerTest =
  tasks.register<JavaExec>("monitorControllerTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.monitor.MonitorControllerTest"
  }

val frameIntervalStatsTest =
  tasks.register<JavaExec>("frameIntervalStatsTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.diagnostics.FrameIntervalStatsTest"
  }

val awaitTrackerTest =
  tasks.register<JavaExec>("awaitTrackerTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.diagnostics.AwaitTrackerTest"
  }

val shoulderCameraTransformerTest =
  tasks.register<JavaExec>("shoulderCameraTransformerTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.camera.ShoulderCameraTransformerTest"
  }

val atmosphereContractTest =
  tasks.register<JavaExec>("atmosphereContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.atmosphere.AtmosphereContractTest"
    systemProperty(
      "aeroscapes.shortBlades.firstPerson",
      layout.projectDirectory
        .file(
          "../../pack/resourcepacks/aeroscapes-reimagine-atmosphere/assets/minecraft/punchy/animations/aeroscapes_thrust.animation.json",
        )
        .asFile
        .absolutePath,
    )
    doFirst {
      systemProperty(
        "aeroscapes.atmosphere.apis",
        (atmosphereApi.files +
            sableApi.files +
            shipApi.files +
            fileTree(shipNestedApiDirectory) { include("*.jar") }.files)
          .joinToString(File.pathSeparator),
      )
    }
  }

val punchyMapProfileTest =
  tasks.register<JavaExec>("punchyMapProfileTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.atmosphere.PunchyMapProfileTest"
    systemProperty(
      "aeroscapes.map.profile",
      layout.projectDirectory
        .file(
          "../../pack/resourcepacks/aeroscapes-reimagine-atmosphere/assets/minecraft/punchy/compat/aeroscapes_map.json",
        )
        .asFile
        .absolutePath,
    )
  }

val preflightReadingsTest =
  tasks.register<JavaExec>("preflightReadingsTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.preflight.PreflightReadingsTest"
  }

val mapLayerSelectionTest =
  tasks.register<JavaExec>("mapLayerSelectionTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath =
      policy.runtimeClasspath +
        files(
          tasks
            .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
            .flatMap { it.resourcesArtifact },
        )
    mainClass = "dev.aeroscapes.navigation.MapLayerSelectionTest"
  }

val soundCaptionsTest =
  tasks.register<JavaExec>("soundCaptionsTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.atmosphere.SoundCaptionsTest"
  }

val itemModelResourcesTest =
  tasks.register<JavaExec>("itemModelResourcesTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath =
      policy.runtimeClasspath +
        files(
          tasks
            .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
            .flatMap { it.resourcesArtifact },
        )
    mainClass = "io.github.alittlemorecraft.held_models.ItemModelResourcesTest"
  }

val celestialLayoutTest =
  tasks.register<JavaExec>("celestialLayoutTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.atmosphere.CelestialLayoutTest"
  }

val tradeRecipeContractTest =
  tasks.register<JavaExec>("tradeRecipeContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath =
      policy.runtimeClasspath +
        files(
          tasks
            .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
            .flatMap { it.resourcesArtifact },
        )
    mainClass = "dev.aeroscapes.qualityoflife.TradeRecipeContractTest"
  }

val curseCleansingEmiTest =
  tasks.register<JavaExec>("curseCleansingEmiTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath =
      policy.runtimeClasspath +
        files(
          tasks
            .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
            .flatMap { it.resourcesArtifact },
        )
    mainClass = "dev.aeroscapes.enchanting.client.CurseCleansingEmiTest"
  }

val ladleAssemblyOutputsTest =
  tasks.register<JavaExec>("ladleAssemblyOutputsTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath =
      policy.runtimeClasspath +
        files(
          tasks
            .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
            .flatMap { it.resourcesArtifact },
        )
    mainClass = "dev.aeroscapes.engineering.LadleAssemblyOutputsTest"
  }

val managedBackupArchiveTest =
  tasks.register<JavaExec>("managedBackupArchiveTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.backup.ManagedBackupArchiveTest"
  }

val distantHorizonsBackupPolicyTest =
  tasks.register<JavaExec>("distantHorizonsBackupPolicyTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.backup.DistantHorizonsBackupPolicyTest"
    args(layout.projectDirectory.file("../../pack/config/simplebackups-common.toml").asFile)
  }

tasks.register<JavaExec>("generateCelestialAtlas") {
  group = "build"
  dependsOn(tasks.named(policy.classesTaskName))
  classpath = policy.runtimeClasspath
  mainClass = "dev.aeroscapes.atmosphere.CelestialAtlas"
  args(
    layout.projectDirectory
      .file("src/main/resources/assets/aeroscapes_reimagine/textures/environment/celestials.png")
      .asFile
      .absolutePath,
  )
}

val effectDescriptionPagesTest =
  tasks.register<JavaExec>("effectDescriptionPagesTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.atmosphere.EffectDescriptionPagesTest"
  }

// Exercise the same provider resources that the client actually loads from the pinned JAR.
val equipmentRoot = layout.buildDirectory.dir("equipment-check")
val equipmentInputs =
  tasks.register<Sync>("equipmentInputs") {
    dependsOn(extractStandaloneAssets)
    into(equipmentRoot)
    from("../..") {
      include(
        "pack/resourcepacks/aeroscapes-reimagine-atmosphere/**",
        "pack/resourcepacks/aeroscapes-reimagine-refined-compat/**",
        "mods/aeroscapes-reimagine/src/main/resources/assets/**",
      )
    }
    from(standaloneAssets.map { it.dir("models/assets") }) {
      into("pack/resourcepacks/aeroscapes-reimagine-refined-compat/assets")
      exclude(
        "nutritionalbalance/**",
        "minecraft/punchy/compat/aeroscapes_minecolonies_tools.json",
        "minecraft/punchy/animations/aeroscapes_short_blade.animation.json",
      )
    }
    from(standaloneAssets.map { it.dir("models/assets") }) {
      into("pack/resourcepacks/aeroscapes-reimagine-atmosphere/assets")
      include(
        "nutritionalbalance/**",
        "minecraft/punchy/compat/aeroscapes_minecolonies_tools.json",
        "minecraft/punchy/animations/aeroscapes_short_blade.animation.json",
      )
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  }

val equipmentModelsCheck =
  tasks.register<JavaExec>("equipmentModelsCheck") {
    group = "verification"
    val minecraftResources =
      tasks
        .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
        .flatMap { it.resourcesArtifact }
    dependsOn(tasks.named(policy.classesTaskName), minecraftResources)
    classpath = policy.runtimeClasspath + files(minecraftResources) + files(equipmentAssets)
    mainClass = "dev.aeroscapes.aquatic.EquipmentModels"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath, "--check")
    systemProperty("java.awt.headless", "true")
  }

val hookCompatibilityTest =
  tasks.register<JavaExec>("hookCompatibilityTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.movement.HookCompatibilityTest"
    args(
      layout.projectDirectory
        .dir(
          "../../pack/resourcepacks/aeroscapes-reimagine-atmosphere/assets/yo_hooks/models/item/equipment/held",
        )
        .asFile
        .absolutePath,
      layout.projectDirectory
        .file(
          "../../pack/resourcepacks/aeroscapes-reimagine-atmosphere/assets/yo_hooks/textures/entity/hook_rope.png",
        )
        .asFile
        .absolutePath,
    )
  }

val toolModelContractTest =
  tasks.register<JavaExec>("toolModelContractTest") {
    group = "verification"
    val minecraftResources =
      tasks
        .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
        .flatMap { it.resourcesArtifact }
    dependsOn(tasks.named(policy.classesTaskName), minecraftResources)
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.aquatic.ToolModelContractTest"
    classpath += files(minecraftResources) + files(equipmentAssets)
    argumentProviders.add(
      CommandLineArgumentProvider { listOf(minecraftResources.get().asFile.absolutePath) },
    )
  }

val equipmentArtworkTest =
  tasks.register<JavaExec>("equipmentArtworkTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "io.github.alittlemorecraft.held_models.EquipmentArtworkTest"
    systemProperty("java.awt.headless", "true")
  }

val vanillaEquipmentModelTest =
  tasks.register<JavaExec>("vanillaEquipmentModelTest") {
    group = "verification"
    val minecraftResources =
      tasks
        .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
        .flatMap { it.resourcesArtifact }
    dependsOn(tasks.named(policy.classesTaskName), minecraftResources)
    classpath = policy.runtimeClasspath + files(minecraftResources) + files(equipmentAssets)
    classpath += sourceSets.main.get().runtimeClasspath
    mainClass = "dev.aeroscapes.aquatic.VanillaEquipmentModelTest"
    dependsOn(extractStandaloneAssets)
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    args(standaloneAssets.get().dir("models/assets").asFile.absolutePath)
  }

tasks.register<JavaExec>("modelPreview") {
  group = "verification"
  description = "Render held item states and posed fauna to an offline contact sheet"
  val projectRoot = layout.projectDirectory.dir("../..")
  dependsOn(equipmentInputs)
  dependsOn(tasks.named(policy.classesTaskName), tasks.named("createMinecraftArtifacts"))
  classpath = vanillaEquipmentModelTest.get().classpath
  mainClass = "dev.aeroscapes.aquatic.ModelPreview"
  systemProperty("java.awt.headless", "true")
  maxHeapSize = "1500m"
  args(
    providers
      .gradleProperty("previewAssets")
      .getOrElse(
        equipmentRoot
          .get()
          .dir("pack/resourcepacks/aeroscapes-reimagine-refined-compat/assets")
          .asFile
          .absolutePath,
      ),
    providers
      .gradleProperty("previewOutput")
      .getOrElse(projectRoot.dir(".runtime/model-preview").asFile.absolutePath),
    providers.gradleProperty("previewSubject").getOrElse("hexcasting:staff/oak"),
    providers.gradleProperty("previewSize").getOrElse("400x250"),
    providers.gradleProperty("previewFov").getOrElse("70"),
    providers.gradleProperty("previewTick").getOrElse("0"),
    providers.gradleProperty("previewTint").getOrElse("d49bfa"),
    providers.gradleProperty("previewKind").getOrElse("INGREDIENT"),
    providers.gradleProperty("previewRefined").getOrElse("true"),
    providers.gradleProperty("previewArm").getOrElse("classic"),
  )
}

val previewRasterTest =
  tasks.register<JavaExec>("previewRasterTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.aquatic.PreviewRasterTest"
    systemProperty("java.awt.headless", "true")
  }

val rodModelContractTest =
  tasks.register<JavaExec>("rodModelContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.aquatic.RodModelContractTest"
  }

val climbingSurfaceTest =
  tasks.register<JavaExec>("climbingSurfaceTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.ClimbingSurfaceTest"
    args(standaloneAssets.get().asFile.absolutePath)
  }

val reviewedEquipmentModelTest =
  tasks.register<JavaExec>("reviewedEquipmentModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.ReviewedEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val knifeEquipmentModelTest =
  tasks.register<JavaExec>("knifeEquipmentModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.KnifeEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val constructionEquipmentModelTest =
  tasks.register<JavaExec>("constructionEquipmentModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.ConstructionEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val aquaticToolModelTest =
  tasks.register<JavaExec>("aquaticToolModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.AquaticToolModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val constructionPlacementTest =
  tasks.register<JavaExec>("constructionPlacementTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.ConstructionPlacementTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val farmingEquipmentModelTest =
  tasks.register<JavaExec>("farmingEquipmentModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.FarmingEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    providers.gradleProperty("farmingEquipmentPreview").orNull?.let { args(it) }
  }

val paintingEquipmentModelTest =
  tasks.register<JavaExec>("paintingEquipmentModelTest") {
    group = "verification"
    dependsOn(vanillaEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.PaintingEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    providers.gradleProperty("paintingEquipmentPreview").orNull?.let { args(it) }
  }

val skyWhaleArtworkTest =
  tasks.register<JavaExec>("skyWhaleArtworkTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.sky.SkyWhaleArtworkTest"
    dependsOn(extractStandaloneAssets)
    args(standaloneAssets.get().dir("assets/sky_fauna").asFile.absolutePath)
  }

val skyLifeContractTest =
  tasks.register<JavaExec>("skyLifeContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.sky.SkyLifeContractTest"
    args(layout.projectDirectory.dir("../..").asFile.absolutePath)
  }

val heldEquipmentRenderingTest =
  tasks.register<JavaExec>("heldEquipmentRenderingTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.equipment.held.HeldEquipmentRenderingTest"
  }

val utilityEquipmentModelTest =
  tasks.register<JavaExec>("utilityEquipmentModelTest") {
    group = "verification"
    dependsOn(reviewedEquipmentModelTest)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.UtilityEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val fieldEquipmentModelTest =
  tasks.register<JavaExec>("fieldEquipmentModelTest") {
    group = "verification"
    dependsOn(equipmentModelsCheck)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.FieldEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val engineeringContainerModelTest =
  tasks.register<JavaExec>("engineeringContainerModelTest") {
    group = "verification"
    dependsOn(equipmentModelsCheck)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.EngineeringContainerModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    providers.gradleProperty("engineeringContainerPreview").orNull?.let { args(it) }
  }

val copperBucketHeldRenderingTest =
  tasks.register<JavaExec>("copperBucketHeldRenderingTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.equipment.held.CopperBucketHeldRenderingTest"
  }

val allBucketHeldRenderingTest =
  tasks.register<JavaExec>("allBucketHeldRenderingTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "io.github.alittlemorecraft.held_models.AllBucketHeldRenderingTest"
  }

val bucketContentRenderingTest =
  tasks.register<JavaExec>("bucketContentRenderingTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "io.github.alittlemorecraft.held_models.BucketContentRenderingTest"
  }

val bucketCreaturePresentationTest =
  tasks.register<JavaExec>("bucketCreaturePresentationTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "io.github.alittlemorecraft.held_models.BucketCreaturePresentationTest"
  }

val ironHeldModelTest =
  tasks.register<JavaExec>("ironHeldModelTest") {
    group = "verification"
    dependsOn(equipmentModelsCheck)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.IronHeldModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    providers.gradleProperty("ironHeldPreview").orNull?.let { args(it) }
  }

val hexHeldModelTest =
  tasks.register<JavaExec>("hexHeldModelTest") {
    group = "verification"
    dependsOn(equipmentModelsCheck)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.HexHeldModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
  }

val dieselEquipmentModelTest =
  tasks.register<JavaExec>("dieselEquipmentModelTest") {
    group = "verification"
    dependsOn(equipmentModelsCheck)
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.aquatic.DieselEquipmentModelTest"
    dependsOn(equipmentInputs)
    args(equipmentRoot.get().asFile.absolutePath)
    providers.gradleProperty("dieselPreview").orNull?.let { args(it) }
  }

val weatheringTextureTest =
  tasks.register<JavaExec>("weatheringTextureTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.weathering.WeatheringTextureTest"
    systemProperty("java.awt.headless", "true")
  }

val orePresentationContractTest =
  tasks.register<JavaExec>("orePresentationContractTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = vanillaEquipmentModelTest.get().classpath
    mainClass = "dev.aeroscapes.atmosphere.OrePresentationContractTest"
    systemProperty("java.awt.headless", "true")
  }

val staminaReserveTest =
  tasks.register<JavaExec>("staminaReserveTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.movement.StaminaReserveTest"
  }

val gliderDescentTest =
  tasks.register<JavaExec>("gliderDescentTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.movement.glider.GliderDescentTest"
  }

val seatedRiderAnimationTest =
  tasks.register<JavaExec>("seatedRiderAnimationTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.fauna.SeatedRiderAnimationTest"
  }

val hookHangMathTest =
  tasks.register<JavaExec>("hookHangMathTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.movement.HookHangMathTest"
  }

val spellMouseGestureTest =
  tasks.register<JavaExec>("spellMouseGestureTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.SpellMouseGestureTest"
  }

val preparationTest =
  tasks.register<JavaExec>("preparationTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.PreparationTest"
  }

val abilityWheelGeometryTest =
  tasks.register<JavaExec>("abilityWheelGeometryTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.client.AbilityWheelGeometryTest"
  }

val travelMagicPolicyTest =
  tasks.register<JavaExec>("travelMagicPolicyTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.travel.TravelMagicPolicyTest"
  }

val abilityInputPressesTest =
  tasks.register<JavaExec>("abilityInputPressesTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.client.AbilityInputPressesTest"
  }

val abilityCatalogueTest =
  tasks.register<JavaExec>("abilityCatalogueTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.client.AbilityCatalogueTest"
  }

val husbandryLootTransformerTest =
  tasks.register<JavaExec>("husbandryLootTransformerTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.husbandry.HusbandryLootTransformerTest"
  }

val magicTalentsTest =
  tasks.register<JavaExec>("magicTalentsTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    val spellbook =
      atmosphereApi.incoming
        .artifactView {
          componentFilter {
            it is ModuleComponentIdentifier && it.module == "irons-spells-n-spellbooks"
          }
        }
        .files
    classpath = policy.runtimeClasspath + spellbook
    mainClass = "dev.aeroscapes.magic.MagicTalentsTest"
  }

val magicPracticeProgressTest =
  tasks.register<JavaExec>("magicPracticeProgressTest") {
    group = "verification"
    dependsOn(tasks.named(policy.classesTaskName))
    classpath = policy.runtimeClasspath
    mainClass = "dev.aeroscapes.magic.MagicPracticeProgressTest"
  }

tasks.register<JavaExec>("generateEquipmentModels") {
  group = "build"
  val minecraftResources =
    tasks
      .named<net.neoforged.nfrtgradle.CreateMinecraftArtifacts>("createMinecraftArtifacts")
      .flatMap { it.resourcesArtifact }
  dependsOn(tasks.named(policy.classesTaskName), minecraftResources)
  classpath = policy.runtimeClasspath + files(minecraftResources) + files(equipmentAssets)
  mainClass = "dev.aeroscapes.aquatic.EquipmentModels"
  dependsOn(equipmentInputs)
  args(equipmentRoot.get().asFile.absolutePath)
  systemProperty("java.awt.headless", "true")
}

tasks.check {
  dependsOn(
    guideViewportTest,
    preflightReadingsTest,
    tasks.spotlessCheck,
    effectDescriptionPagesTest,
    equipmentModelsCheck,
    engineeringContainerModelTest,
    copperBucketHeldRenderingTest,
    allBucketHeldRenderingTest,
    bucketContentRenderingTest,
    bucketCreaturePresentationTest,
    hookCompatibilityTest,
    toolModelContractTest,
    equipmentArtworkTest,
    vanillaEquipmentModelTest,
    climbingSurfaceTest,
    reviewedEquipmentModelTest,
    knifeEquipmentModelTest,
    constructionEquipmentModelTest,
    aquaticToolModelTest,
    constructionPlacementTest,
    farmingEquipmentModelTest,
    paintingEquipmentModelTest,
    skyWhaleArtworkTest,
    skyLifeContractTest,
    utilityEquipmentModelTest,
    fieldEquipmentModelTest,
    ironHeldModelTest,
    hexHeldModelTest,
    dieselEquipmentModelTest,
    weatheringTextureTest,
    orePresentationContractTest,
    heldEquipmentRenderingTest,
    rodModelContractTest,
    previewRasterTest,
    staminaReserveTest,
    gliderDescentTest,
    seatedRiderAnimationTest,
    hookHangMathTest,
    spellMouseGestureTest,
    preparationTest,
    abilityWheelGeometryTest,
    abilityInputPressesTest,
    abilityCatalogueTest,
    magicTalentsTest,
    husbandryLootTransformerTest,
    magicPracticeProgressTest,
    travelMagicPolicyTest,
    progressionViewTest,
    policyTest,
    islandLayoutTest,
    exposedIslandSurfacesTest,
    ecologyContractTest,
    spawnTintTransformerTest,
    templateStructureSupportTest,
    biomeTerrainMaskTest,
    sableTraceBufferTest,
    monitorControllerTest,
    frameIntervalStatsTest,
    awaitTrackerTest,
    shoulderCameraTransformerTest,
    atmosphereContractTest,
    punchyMapProfileTest,
    celestialLayoutTest,
    itemModelResourcesTest,
    soundCaptionsTest,
    mapLayerSelectionTest,
    tradeRecipeContractTest,
    curseCleansingEmiTest,
    ladleAssemblyOutputsTest,
    managedBackupArchiveTest,
    distantHorizonsBackupPolicyTest,
    worldgenRegressionJar,
    clientRegressionJar,
  )
}
