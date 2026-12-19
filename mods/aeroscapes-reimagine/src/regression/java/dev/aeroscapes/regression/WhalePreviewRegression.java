package dev.aeroscapes.regression;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.aeroscapes.sky.WhaleEncounters;
import dev.aeroscapes.sky.WhalePreviewCommands;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.Whales;
import io.github.mortuusars.exposure.util.ExtraData;
import io.github.mortuusars.exposure.world.camera.frame.EntityInFrame;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

/** Runs the owner's preview commands through the real registered command tree. */
public final class WhalePreviewRegression {
  private WhalePreviewRegression() {}

  public static void verify(ServerLevel level) throws CommandSyntaxException {
    verifySavedFrame();
    BlockPos origin = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 64);
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= 3; z++) level.getChunk(origin.offset(x * 16, 0, z * 16));
    var player =
        new FakePlayer(
            level,
            new GameProfile(
                UUID.fromString("0fb507eb-bb07-4fb3-bbc0-19932134527d"), "WhalePreview"));
    player.moveTo(origin.getX(), origin.getY(), origin.getZ(), 0, 0);
    CommandSourceStack source =
        player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
    var dispatcher = level.getServer().getCommands().getDispatcher();
    var command = dispatcher.getRoot().getChild("aeroscapes_whales");
    require(
        command != null && command.canUse(source) && !command.canUse(source.withPermission(0)),
        "Preview commands require administrative permission");
    SkyWhale preview = null;
    try {
      dispatcher.execute("aeroscapes_whales show stone", source);
      UUID id =
          player.getPersistentData().getCompound(WhalePreviewCommands.MARKER).getUUID("entity");
      preview = (SkyWhale) level.getEntity(id);
      require(
          preview != null
              && preview.isNoAi()
              && preview.isNoGravity()
              && preview.isInvulnerable()
              && !preview.isSilent()
              && preview.isPersistenceRequired(),
          "Actual native preview is stationary, protected and persistent");
      require(
          preview.position().distanceTo(player.position().add(0, 8, 32)) < 0.01,
          "Preview is placed horizontally ahead even when the player looks up or down");
      verifySound(level, preview);
      preview.setSilent(true);
      dispatcher.execute("aeroscapes_whales show stone", source);
      require(!preview.isSilent(), "Selecting an existing preview restores its native voice");
      var available =
          Arrays.stream(WhaleVariant.values()).filter(form -> form.available(level)).toList();
      var suggestions =
          dispatcher
              .getCompletionSuggestions(dispatcher.parse("aeroscapes_whales show ", source))
              .join()
              .getList()
              .stream()
              .map(suggestion -> suggestion.getText())
              .toList();
      for (WhaleVariant variety : WhaleVariant.values()) {
        require(
            suggestions.contains(variety.id()) == available.contains(variety),
            "Only installed habitats are suggested: " + variety.id());
        if (!available.contains(variety)) {
          try {
            dispatcher.execute("aeroscapes_whales show " + variety.id(), source);
            throw new AssertionError("Preview accepted an absent habitat: " + variety.id());
          } catch (CommandSyntaxException expected) {
            continue;
          }
        }
        SkyWhale previous = preview;
        dispatcher.execute("aeroscapes_whales show " + variety.id(), source);
        id = player.getPersistentData().getCompound(WhalePreviewCommands.MARKER).getUUID("entity");
        preview = (SkyWhale) level.getEntity(id);
        require(
            preview != null
                && preview.getVariant() == variety
                && preview.position().equals(previous.position()),
            "Every synchronized variety appears at the same preview position");
        require(
            preview == previous && !previous.isDeadOrDying(),
            "Native variant changes preserve the live preview and its saved identity");
        CompoundTag saved = new CompoundTag();
        preview.saveWithoutId(saved);
        require(
            saved.getString(SkyWhale.VARIANT_TAG).equals(variety.id())
                && saved
                    .getCompound("NeoForgeData")
                    .getUUID(WhalePreviewCommands.MARKER)
                    .equals(player.getUUID()),
            "Variant and preview ownership survive native entity serialization");
      }
      dispatcher.execute("aeroscapes_whales next", source);
      preview =
          (SkyWhale)
              level.getEntity(
                  player
                      .getPersistentData()
                      .getCompound(WhalePreviewCommands.MARKER)
                      .getUUID("entity"));
      require(
          preview.getVariant() == WhaleVariant.STONE,
          "Next wraps from the final variant to the first");
      for (int index = 1; index < available.size(); index++) {
        dispatcher.execute("aeroscapes_whales next", source);
        preview =
            (SkyWhale)
                level.getEntity(
                    player
                        .getPersistentData()
                        .getCompound(WhalePreviewCommands.MARKER)
                        .getUUID("entity"));
        require(
            preview.getVariant() == available.get(index),
            "Next traverses every variant in the advertised order");
      }
      var stranger =
          new FakePlayer(
              level,
              new GameProfile(
                  UUID.fromString("0fb507eb-bb07-4fb3-bbc0-19932134527e"), "OtherPreview"));
      stranger
          .getPersistentData()
          .put(
              WhalePreviewCommands.MARKER,
              player.getPersistentData().getCompound(WhalePreviewCommands.MARKER).copy());
      try {
        dispatcher.execute(
            "aeroscapes_whales clear",
            stranger.createCommandSourceStack().withPermission(2).withSuppressedOutput());
        throw new AssertionError(
            "A forged player reference cannot remove another player's preview");
      } catch (CommandSyntaxException expected) {
        require(!preview.isRemoved(), "Ownership rejection leaves the actual preview intact");
      }
      dispatcher.execute("aeroscapes_whales clear", source);
      require(
          preview.getRemovalReason() == Entity.RemovalReason.DISCARDED
              && !preview.isDeadOrDying()
              && level.getEntity(preview.getUUID()) == null
              && !player.getPersistentData().contains(WhalePreviewCommands.MARKER),
          "Clear discards only the preview without death, drops or a carcass");
    } finally {
      if (preview != null && !preview.isRemoved()) preview.discard();
      player.getPersistentData().remove(WhalePreviewCommands.MARKER);
    }
  }

  private static void verifySound(ServerLevel level, SkyWhale preview) {
    var captured = new ArrayList<PlayLevelSoundEvent.AtPosition>();
    Consumer<PlayLevelSoundEvent.AtPosition> listener = captured::add;
    NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, listener);
    var natural = Whales.SKY_WHALE.get().create(level);
    require(natural != null, "Native whale is available for the sound control");
    try {
      preview.ambientSoundTime = 1000;
      preview.baseTick();
      require(captured.size() == 1, "NoAI previews still emit their real ambient sound");
      var sound = captured.removeFirst();
      require(
          BuiltInRegistries.SOUND_EVENT
                  .getKey(sound.getSound().value())
                  .toString()
                  .equals("sky_fauna:entity.sky_whale.ambient")
              && sound.getSource() == SoundSource.NEUTRAL
              && sound.getOriginalVolume() == WhaleEncounters.VOICE_VOLUME
              && sound.getSound().value().getRange(sound.getNewVolume()) >= 96,
          "Preview voice retains its native event/category and natural whale range");
      natural.moveTo(preview.position());
      natural.ambientSoundTime = 1000;
      natural.baseTick();
      require(
          captured.size() == 1
              && captured.getFirst().getOriginalVolume() == WhaleEncounters.VOICE_VOLUME,
          "Natural whales sound exactly like previews and reach their encounter distance");
      CompoundTag saved = new CompoundTag();
      preview.saveWithoutId(saved);
      saved.putBoolean("Silent", true);
      natural.load(saved);
      require(
          !natural.isSilent() && natural.isNoAi(),
          "Loading an older silent preview restores voice while retaining stationary viewing");
    } finally {
      NeoForge.EVENT_BUS.unregister(listener);
      natural.discard();
    }
  }

  private static void verifySavedFrame() {
    var whaleId = ResourceLocation.parse("sky_fauna:sky_whale");
    var extra = new ExtraData();
    extra.putString("AeroscapesWhaleVariety", "chalk");
    var original =
        new EntityInFrame(whaleId, "Chalk Sky Whale", new BlockPos(12, 144, -8), 42, extra);
    var saved =
        (CompoundTag) EntityInFrame.CODEC.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
    saved.putString("id", "skywhales:sky_whale");
    var upgraded = EntityInFrame.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
    require(
        upgraded.equals(original),
        "A legacy Exposure photograph retains whale identity and metadata");
    var rewritten = EntityInFrame.CODEC.encodeStart(NbtOps.INSTANCE, upgraded).getOrThrow();
    require(
        ((CompoundTag) rewritten).getString("id").equals(whaleId.toString()),
        "Resaving the photograph writes the new whale ID");
    saved.putString("id", "minecraft:bat");
    require(
        EntityInFrame.CODEC
            .parse(NbtOps.INSTANCE, saved)
            .getOrThrow()
            .id()
            .equals(ResourceLocation.withDefaultNamespace("bat")),
        "Exposure still preserves unrelated entity identifiers");
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
