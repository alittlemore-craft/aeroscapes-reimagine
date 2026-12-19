package dev.aeroscapes.regression;

import dev.aeroscapes.sky.WhaleEncounters;
import dev.aeroscapes.sky.WhalePods;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.Whales;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

final class WhalePodCallsRegression {
  private WhalePodCallsRegression() {}

  static void verify(ServerLevel level) {
    Vec3 position = Vec3.atCenterOf(level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 35));
    var leader = spawn(level, position);
    var nearer = spawn(level, position.add(29, 0, 0));
    var farther = spawn(level, position.add(-38, 0, 0));
    var unrelated = spawn(level, position.add(0, 0, -30));
    nearer.getPersistentData().putUUID(WhalePods.LEADER, leader.getUUID());
    farther.getPersistentData().putUUID(WhalePods.LEADER, leader.getUUID());

    long originalTime = level.getGameTime();
    try (var session =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "PodListener", position.add(0, -8, 55), null)) {
      session.player.setGameMode(GameType.SURVIVAL);
      var played = new ArrayList<PlayLevelSoundEvent.AtPosition>();
      Consumer<PlayLevelSoundEvent.AtPosition> capture =
          sound -> {
            if (sound.getSound() != null && sound.getSound().value() == Whales.AMBIENT.get()) {
              played.add(sound);
            }
          };
      NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, capture);
      try {
        WhalePhotographyRegression.reply(session.player, leader, nearer, false);
        verifyMusic(level, leader, session.player, played);
        played.clear();
        verifySequence(level, leader, nearer, farther, session.player, played);
        leader.playAmbientSound();
        played.clear();
        tickAt(level, leader, level.getGameTime() + 200);
        require(played.isEmpty(), "Another call during the cooldown started a second exchange");
        verifyHorn(level, leader, nearer, session.player, played);
        setTime(level, level.getGameTime() + 2000);
        leader.playAmbientSound();
        played.clear();
        require(
            leader.hurt(level.damageSources().playerAttack(session.player), 1F)
                && leader.isRetreating(),
            "The injured leader did not retreat");
        tickAt(level, leader, level.getGameTime() + 240);
        require(played.isEmpty(), "Retreat did not interrupt the exchange");
      } finally {
        NeoForge.EVENT_BUS.unregister(capture);
      }
    } finally {
      setTime(level, originalTime);
      for (var whale : List.of(leader, nearer, farther, unrelated)) whale.discard();
    }
  }

  private static void verifyHorn(
      ServerLevel level,
      SkyWhale leader,
      SkyWhale respondent,
      ServerPlayer player,
      List<PlayLevelSoundEvent.AtPosition> played) {
    var previous = player.position();
    var hand = InteractionHand.MAIN_HAND;
    var previousStack = player.getItemInHand(hand);
    try {
      player.setPos(respondent.position().add(0, -8, 5));
      var horn = Items.GOAT_HORN.getDefaultInstance();
      player.setItemInHand(hand, horn);
      long replyAt = level.getGameTime() + horn.getUseDuration(player) + 10;
      Items.GOAT_HORN.use(level, player, hand);
      require(player.getUseItem().is(Items.GOAT_HORN), "The listener did not play the horn");
      setTime(level, replyAt - 10);
      player.stopUsingItem();
      tickAt(level, respondent, replyAt);
      require(
          played.size() == 1
              && from(played.getFirst(), respondent)
              && respondent.songProgress(.5F) > 0,
          "The previous pod respondent did not answer the horn");
    } finally {
      if (player.isUsingItem()) player.stopUsingItem();
      player.setItemInHand(hand, previousStack);
      player.setPos(previous);
    }
    WhalePhotographyRegression.reply(player, leader, respondent, false);
  }

  private static void verifyMusic(
      ServerLevel level,
      SkyWhale leader,
      ServerPlayer player,
      List<PlayLevelSoundEvent.AtPosition> played) {
    var position = leader.blockPosition().below(10);
    var previous = level.getBlockState(position);
    long start = level.getGameTime();
    try {
      level.setBlockAndUpdate(position, Blocks.NOTE_BLOCK.defaultBlockState());
      for (int offset : List.of(0, 5, 10)) {
        setTime(level, start + offset);
        level.getBlockState(position).attack(level, position, player);
      }
      tickAt(level, leader, start + 35);
      require(played.size() == 1 && from(played.getFirst(), leader), "Missing musical answer");
      WhalePhotographyRegression.reply(player, leader, leader, false);
      tickAt(level, leader, start + 135);
      tickAt(level, leader, start + 235);
      require(played.size() == 1, "A musical answer started a pod exchange");
    } finally {
      level.setBlockAndUpdate(position, previous);
    }
  }

  private static void verifySequence(
      ServerLevel level,
      SkyWhale leader,
      SkyWhale nearer,
      SkyWhale farther,
      ServerPlayer player,
      List<PlayLevelSoundEvent.AtPosition> played) {
    long time = level.getGameTime();
    leader.playAmbientSound();
    require(played.size() == 1 && from(played.getFirst(), leader), "Missing native leader call");
    tickAt(level, leader, time + 99);
    require(played.size() == 1, "A companion answered too early");
    WhalePhotographyRegression.reply(player, leader, nearer, false);
    tickAt(level, leader, time + 100);
    require(played.size() == 2 && from(played.getLast(), nearer), "Missing first pod reply");
    nearer.setInvisible(true);
    WhalePhotographyRegression.reply(player, leader, nearer, false);
    nearer.setInvisible(false);
    leader.addTag(SkyWhale.PREVIEW_TAG);
    WhalePhotographyRegression.reply(player, leader, nearer, false);
    leader.removeTag(SkyWhale.PREVIEW_TAG);
    WhalePhotographyRegression.reply(player, leader, nearer, true);
    tickAt(level, leader, time + 200);
    require(played.size() == 3 && from(played.getLast(), farther), "Missing second pod reply");
    WhalePhotographyRegression.reply(player, leader, farther, true);
    tickAt(level, leader, time + 300);
    require(played.size() == 3, "An unrelated whale joined the exchange");
    setTime(level, time + 330);
    WhalePhotographyRegression.reply(player, leader, farther, false);
  }

  private static boolean from(PlayLevelSoundEvent.AtPosition event, SkyWhale whale) {
    return event.getPosition().distanceToSqr(whale.position()) < 25
        && event.getOriginalVolume() == WhaleEncounters.VOICE_VOLUME;
  }

  private static SkyWhale spawn(ServerLevel level, Vec3 position) {
    var whale = Objects.requireNonNull(Whales.SKY_WHALE.get().create(level));
    whale.moveTo(position.x, position.y, position.z);
    whale.ambientSoundTime = -1000;
    level.getChunkAt(whale.blockPosition());
    require(level.addFreshEntity(whale), "Could not add pod fixture whale");
    return whale;
  }

  private static void tickAt(ServerLevel level, SkyWhale whale, long time) {
    setTime(level, time);
    level.tickNonPassenger(whale);
  }

  private static void setTime(ServerLevel level, long time) {
    level.getServer().getWorldData().overworldData().setGameTime(time);
  }

  private static void require(boolean condition, String reason) {
    if (!condition) throw new IllegalStateException(reason);
  }
}
