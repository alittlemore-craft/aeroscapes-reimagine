package dev.aeroscapes.regression;

import dev.aeroscapes.sky.WhaleCompanionGoal;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleSize;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.Whales;
import io.github.mortuusars.exposure.Exposure;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.camera.capture.CaptureParameters;
import io.github.mortuusars.exposure.world.entity.CameraHolder;
import io.github.mortuusars.exposure.world.item.camera.Attachment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** Take a real server-side Exposure frame, including its native triggers and visibility tests. */
final class WhalePhotographyRegression {
  private WhalePhotographyRegression() {}

  static void forms(ServerPlayer player) {
    var level = player.serverLevel();
    Vec3 previous = player.position();
    float pitch = player.getXRot();
    float yaw = player.getYRot();
    var whale = Objects.requireNonNull(Whales.SKY_WHALE.get().create(level));
    try {
      player.setPos(previous.x, level.getMaxBuildHeight() - 24, previous.z);
      whale.moveTo(player.position().add(0, 0, 30));
      level.getChunkAt(whale.blockPosition());
      require(level.addFreshEntity(whale), "Could not place journal whale");
      var challenge = entry(player, "all_whales");
      require(
          challenge.value().display().orElseThrow().isHidden()
              != WhaleVariant.CHALK.available(level),
          "The original challenge requires the chalk habitat");
      for (var form : WhaleVariant.values()) {
        var goal = entry(player, "whale_" + form.id());
        require(
            goal.value().display().orElseThrow().isHidden() != form.available(level),
            "Journal visibility must match habitat availability: " + form);
        if (challenge.value().criteria().containsKey(form.id()) && form != WhaleVariant.CHALK)
          continue;
        whale.setVariant(form);
        whale.addTag(SkyWhale.PREVIEW_TAG);
        shoot(player, whale.getEyePosition(), goal, false, whale);
        whale.removeTag(SkyWhale.PREVIEW_TAG);
        var dimension =
            form.isEndForm() ? Level.END : form.isNetherForm() ? Level.NETHER : Level.OVERWORLD;
        boolean eligible =
            form.available(level) && (form == WhaleVariant.CHALK || dimension == level.dimension());
        int before = player.totalExperience;
        shoot(player, whale.getEyePosition(), goal, eligible, whale);
        if (eligible && form != WhaleVariant.CHALK)
          require(
              player.totalExperience - before == 20,
              "Expected 20 XP for "
                  + goal.id()
                  + " in "
                  + level.dimension().location()
                  + ", got "
                  + (player.totalExperience - before));
        if (form == WhaleVariant.CHALK && !form.available(level))
          require(
              !player
                  .getAdvancements()
                  .getOrStartProgress(challenge)
                  .getCriterion("chalk")
                  .isDone(),
              "The temporary stone appearance must not award a hidden challenge form");
      }
    } finally {
      whale.discard();
      player.moveTo(previous.x, previous.y, previous.z, yaw, pitch);
    }
  }

  static void reply(ServerPlayer player, SkyWhale leader, SkyWhale respondent, boolean expected) {
    Vec3 target = leader.getEyePosition().lerp(respondent.getEyePosition(), .5);
    Vec3 previous = player.position();
    try {
      player.setPos(target.add(0, -2, 76));
      shoot(player, target, entry(player, "whale_pod_reply"), expected, leader, respondent);
    } finally {
      player.setPos(previous);
    }
  }

  static void escort(ServerPlayer player, ServerSubLevel ship) {
    var level = player.serverLevel();
    var center = ship.boundingBox().toMojang().getCenter();
    Vec3 previous = player.position();
    var whale = Objects.requireNonNull(Whales.SKY_WHALE.get().create(level));
    var entry = entry(player, "whale_escort");
    whale.moveTo(center.add(36, 1, 0));
    require(level.addFreshEntity(whale), "Could not place escort whale");
    try {
      familyBesideShip(player, whale, center, entry);
      var goal = escortOpportunity(whale);
      require(goal.canUse(), "The ship must be eligible for an escort");
      goal.start();
      goal.tick();
      player.setPos(center.add(-2, 2.55, 0));
      shoot(player, player.getEyePosition().add(32, -6, 0), entry, true, whale);
      player.setPos(center.add(18, 0, 72));
      var target = center.lerp(whale.getEyePosition(), .5);
      shoot(player, target, entry, true, whale);
      // Cover only the ship. The whale must still reach the Exposure frame.
      var wall = BlockPos.containing(center.add(0, 0, 6));
      var cells =
          BlockPos.betweenClosedStream(wall.offset(-5, -5, 0), wall.offset(6, 5, 0))
              .map(BlockPos::immutable)
              .toList();
      require(cells.stream().allMatch(level::isEmptyBlock), "Expected clear sky for the screen");
      try {
        for (var position : cells)
          level.setBlockAndUpdate(position, Blocks.STONE.defaultBlockState());
        shoot(player, target, entry, false, whale);
      } finally {
        for (var position : cells)
          level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState());
      }
      unrelatedHull(player, ship, whale, entry, target);
      shoot(player, target, entry, true, whale);
      player.setPos(center.add(18, 0, 0));
      shoot(player, whale.getEyePosition(), entry, false, whale);
      player.setPos(center.add(18, 0, 72));
      double step = Math.toRadians(2.5);
      for (int i = 1; i <= 12; i++) {
        var motion = new Vec3(Math.sin(i * step), 0, Math.cos(i * step)).scale(.15);
        WhaleEscortRegression.moveShip(level, ship, motion, step);
        goal.tick();
        whale.aiStep();
        whale.tickCount++;
      }
      require(
          ship.latestLinearVelocity.x > 1 && ship.latestLinearVelocity.z > 2,
          "The escorted ship did not turn across the frame");
      target = ship.boundingBox().toMojang().getCenter().lerp(whale.getEyePosition(), .5);
      shoot(player, target, entry, true, whale);
      whale.tickCount += WhaleCompanionGoal.ESCORT_MAXIMUM_TICKS;
      shoot(player, target, entry, false, whale);
      goal.stop();
      WhaleEscortRegression.moveShip(
          level,
          ship,
          center.subtract(ship.boundingBox().toMojang().getCenter()).add(0, 0, -.1),
          -12 * step);
      WhaleEscortRegression.moveShip(level, ship, new Vec3(0, 0, .1), 0);
    } finally {
      player.setPos(previous);
      whale.discard();
    }
  }

  private static WrappedGoal escortOpportunity(SkyWhale whale) {
    whale.tickCount = 100 + Math.floorMod(-whale.getId(), WhaleCompanionGoal.ESCORT_CHECK_TICKS);
    whale.getRandom().setSeed(4096);
    return whale.goalSelector.getAvailableGoals().stream()
        .filter(candidate -> candidate.getGoal() instanceof WhaleCompanionGoal)
        .findFirst()
        .orElseThrow();
  }

  private static void familyBesideShip(
      ServerPlayer player, SkyWhale adult, Vec3 center, AdvancementHolder entry) {
    var level = player.serverLevel();
    var previous = player.position();
    float yaw = adult.getYRot();
    adult.setYRot(180);
    Whales.tryAddCalf(level, adult, RandomSource.create(0));
    var calf =
        level
            .getEntitiesOfClass(
                SkyWhale.class,
                adult.getBoundingBox().inflate(20),
                whale -> whale.sizeClass() == WhaleSize.CALF)
            .getFirst();
    try {
      var goal = escortOpportunity(calf);
      if (goal.canUse()) {
        goal.start();
        goal.tick();
      }
      calf.aiStep();
      player.setPos(center.add(18, 0, 72));
      shoot(player, center.lerp(calf.getEyePosition(), .5), entry, false, calf);
    } finally {
      player.setPos(previous);
      adult.setYRot(yaw);
      calf.discard();
    }
  }

  private static void unrelatedHull(
      ServerPlayer player,
      ServerSubLevel ship,
      SkyWhale whale,
      AdvancementHolder entry,
      Vec3 target) {
    var level = player.serverLevel();
    // The crossing hull covers the escorted ship and the camera's central block probe.
    var center =
        BlockPos.containing(
            player.getEyePosition().lerp(ship.boundingBox().toMojang().getCenter(), .5));
    var start = center.offset(-3, -3, -1);
    var end = center.offset(11, 3, 1);
    var blocks = BlockPos.betweenClosedStream(start, end).map(BlockPos::immutable).toList();
    require(
        blocks.stream().allMatch(level::isEmptyBlock), "Expected clear sky for the second hull");
    for (var block : blocks) level.setBlockAndUpdate(block, Blocks.OAK_PLANKS.defaultBlockState());
    var other =
        SubLevelAssemblyHelper.assembleBlocks(
            level,
            center,
            blocks,
            new BoundingBox3i(
                start.getX(),
                start.getY(),
                start.getZ(),
                end.getX() + 1,
                end.getY() + 1,
                end.getZ() + 1));
    try {
      other.updateBoundingBox();
      other.forceUpdateGlobalBounds();
      var hits = shoot(player, target, entry, false, whale).getPositionsInFrame();
      require(
          hits.stream().anyMatch(hit -> Sable.HELPER.getContaining(level, hit) == other)
              && hits.stream().noneMatch(hit -> Sable.HELPER.getContaining(level, hit) == ship),
          "Exposure must see the second hull alone beside the whale");
    } finally {
      SubLevelContainer.getContainer(level).removeSubLevel(other, SubLevelRemovalReason.REMOVED);
    }
  }

  private static AdvancementHolder entry(ServerPlayer player, String name) {
    var id = ResourceLocation.fromNamespaceAndPath("aeroscapes_reimagine", "sky_journal/" + name);
    return Objects.requireNonNull(player.server.getAdvancements().get(id), name);
  }

  private static FrameAddedEvent shoot(
      ServerPlayer player,
      Vec3 target,
      AdvancementHolder goal,
      boolean expected,
      SkyWhale... subjects) {
    var progress = player.getAdvancements();
    progress.revoke(goal, "whale");
    player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
    var camera = Exposure.Items.CAMERA.get();
    var stack = camera.getDefaultInstance();
    Attachment.FILM.set(stack, Exposure.Items.COLOR_FILM.get().getDefaultInstance());
    var holder = (CameraHolder) player;
    var parameters =
        new CaptureParameters.Builder(UUID.randomUUID().toString())
            .setCameraHolder(holder)
            .setCameraID(camera.getOrCreateId(stack))
            .setFilmProperties(camera.getFilmProperties(stack))
            .setFov(camera.getFov(player.level(), stack))
            .build();
    var frames = new ArrayList<FrameAddedEvent>();
    Consumer<FrameAddedEvent> listener = frames::add;
    NeoForge.EVENT_BUS.addListener(FrameAddedEvent.class, listener);
    try {
      camera.addNewFrame(player.serverLevel(), holder, stack, parameters);
      require(
          frames.size() == 1
              && frames.getFirst().getEntitiesInFrame().containsAll(List.of(subjects)),
          "Missing Exposure subject for " + goal.id() + " from " + player.position());
      require(
          progress.getOrStartProgress(goal).isDone() == expected,
          "Expected " + goal.id() + "=" + expected + " from " + player.position());
      if (expected) {
        int xp = player.totalExperience;
        camera.addNewFrame(player.serverLevel(), holder, stack, parameters);
        require(player.totalExperience == xp, "Duplicate photo XP for " + goal.id());
      }
      return frames.getFirst();
    } finally {
      NeoForge.EVENT_BUS.unregister(listener);
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
