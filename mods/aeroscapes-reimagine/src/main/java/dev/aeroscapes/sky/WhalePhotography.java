package dev.aeroscapes.sky;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.camera.frame.EntitiesInFrame;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

final class WhalePhotography {
  private WhalePhotography() {}

  static void register() {
    NeoForge.EVENT_BUS.addListener(WhalePhotography::onFrame);
  }

  private static void onFrame(FrameAddedEvent event) {
    if (!(event.getCameraHolderEntity().level() instanceof ServerLevel level)) return;
    var player = event.getCameraHolder().getServerPlayerAwardedForExposure().orElse(null);
    if (player == null) return;
    var subjects = event.getEntitiesInFrame();
    for (var subject : subjects) {
      if (!(subject instanceof SkyWhale whale) || !visible(whale)) continue;
      var leader = WhalePods.leader(level, whale);
      if (leader != null
          && subjects.contains(leader)
          && visible(leader)
          && WhalePodCalls.answering(level, whale, leader)) award(player, "whale_pod_reply");
      for (var goal : whale.goalSelector.getAvailableGoals()) {
        if (!goal.isRunning() || !(goal.getGoal() instanceof WhaleCompanionGoal companion))
          continue;
        var ship = companion.activeEscort();
        if (ship != null && inFrame(event, level, ship)) award(player, "whale_escort");
      }
    }
  }

  private static boolean visible(SkyWhale whale) {
    return whale.countsAsEncounter() && !whale.isInvisible() && !whale.isNoAi();
  }

  private static void award(ServerPlayer player, String entry) {
    var id = ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "sky_journal/" + entry);
    var goal = player.server.getAdvancements().get(id);
    if (goal != null) player.getAdvancements().award(goal, "whale");
  }

  private static boolean inFrame(FrameAddedEvent event, ServerLevel level, ServerSubLevel ship) {
    if (!(event.getCamera().getItem() instanceof CameraItem camera)) return false;
    var view = camera.getPointOfView(event.getCameraHolder(), event.getCamera());
    Vec3 origin = Sable.HELPER.projectOutOfSubLevel(level, view.pos());
    Vec3 direction =
        Sable.HELPER
            .projectOutOfSubLevel(level, view.pos().add(view.dir()))
            .subtract(origin)
            .normalize();
    double fov = camera.getViewfinderFov(level, event.getCamera());
    var frame =
        EntitiesInFrame.FrustumCheck.createFromCamera(
            origin, direction, (float) Math.toRadians(.95 * fov));
    for (var hit : event.getPositionsInFrame()) {
      if (onHull(level, ship, hit)
          && frame.contains(ship.logicalPose().transformPosition(Vec3.atCenterOf(hit))))
        return true;
    }

    // A narrow rail or a small distant ship can fall between Exposure's block probes.
    // Test a bounded set of rays against the actual blocks, not just the ship bounds.
    var bounds = ship.boundingBox().toMojang();
    var center = bounds.getCenter();
    for (int x = -2; x <= 2; x++)
      for (int y = -2; y <= 2; y++)
        for (int z = -2; z <= 2; z++) {
          var target =
              center.add(
                  x * bounds.getXsize() * .24,
                  y * bounds.getYsize() * .24,
                  z * bounds.getZsize() * .24);
          if (!frame.contains(target) || origin.distanceToSqr(target) > 100 * 100) continue;
          if (!BlockGetter.traverseBlocks(
              origin,
              target,
              level,
              (world, position) -> world.isLoaded(position) ? null : Boolean.FALSE,
              world -> Boolean.TRUE)) continue;
          var hit =
              level.clip(
                  new ClipContext(
                      origin,
                      target,
                      ClipContext.Block.OUTLINE,
                      ClipContext.Fluid.ANY,
                      event.getCameraHolderEntity()));
          if (hit.getType() == HitResult.Type.BLOCK && onHull(level, ship, hit.getBlockPos()))
            return true;
        }
    return false;
  }

  private static boolean onHull(ServerLevel level, ServerSubLevel ship, BlockPos position) {
    return Sable.HELPER.getContaining(level, position) == ship
        && level.getBlockState(position).getRenderShape() != RenderShape.INVISIBLE;
  }
}
