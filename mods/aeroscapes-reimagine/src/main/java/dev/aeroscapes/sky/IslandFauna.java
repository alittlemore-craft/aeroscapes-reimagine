package dev.aeroscapes.sky;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import io.github.alittlemorecraft.sky_fauna.FaunaEncounters;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.Whales;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

public final class IslandFauna implements FaunaEncounters.Environment {
  private static final ResourceKey<Biome> VOID =
      ResourceKey.create(Registries.BIOME, ResourceLocation.parse("aeroscapes_reimagine:void"));

  private IslandFauna() {}

  public static void register() {
    FaunaEncounters.useEnvironment(new IslandFauna());
    Whales.useEnvironment(new PackWhales());
    NeoForge.EVENT_BUS.addListener(WhaleEncounters::onLevelTick);
    NeoForge.EVENT_BUS.addListener(IslandFauna::whaleJoined);
    if (ModList.get().isLoaded("exposure")) WhalePhotography.register();
  }

  private static void whaleJoined(EntityJoinLevelEvent event) {
    if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof SkyWhale whale) {
      if (whale.getPersistentData().hasUUID(WhalePreviewCommands.MARKER)) whale.setSilent(false);
      if (whale.goalSelector.getAvailableGoals().stream()
          .noneMatch(goal -> goal.getGoal() instanceof WhaleCompanionGoal))
        whale.goalSelector.addGoal(2, new WhaleCompanionGoal(whale));
    }
  }

  @Override
  public boolean openBelowSurface(Holder<Biome> biome) {
    return biome.is(VOID);
  }

  @Override
  public boolean excludesEncounter(ServerLevel level, AABB bounds) {
    return !level.getEntitiesOfClass(SkyWhale.class, bounds.inflate(24)).isEmpty();
  }

  private static final class PackWhales implements Whales.Environment {
    @Override
    public boolean enabled(ServerLevel level) {
      return false;
    }

    @Override
    public int despawnRadius(ServerLevel level) {
      return WhaleEncounterConfig.despawnRadius();
    }

    @Override
    public boolean excludesEncounter(ServerLevel level, AABB bounds) {
      if (level.dimension() == Level.NETHER && bounds.maxY > WhaleHabitats.netherRoof(level))
        return true;
      var ships = SubLevelContainer.getContainer(level);
      return ships != null
          && ships.queryIntersecting(new BoundingBox3d(bounds)).iterator().hasNext();
    }
  }
}
