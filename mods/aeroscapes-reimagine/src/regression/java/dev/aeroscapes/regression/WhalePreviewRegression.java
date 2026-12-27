package dev.aeroscapes.regression;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.aeroscapes.sky.WhaleEncounters;
import dev.aeroscapes.sky.WhalePreviewCommands;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleSize;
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
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Runs the owner's preview commands through the real registered command tree. */
public final class WhalePreviewRegression {
  private WhalePreviewRegression() {}

  public static void verify(ServerLevel level) {
    verifySavedFrame();
    BlockPos origin = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - 64);
    for (int x = -5; x <= 5; x++)
      for (int z = -7; z <= 7; z++) level.getChunk(origin.offset(x * 16, 0, z * 16));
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
              && preview.sizeClass() == WhaleSize.ADULT
              && !preview.isNoAi()
              && !preview.countsAsEncounter()
              && preview.isNoGravity()
              && preview.isInvulnerable()
              && !preview.isSilent()
              && preview.isPersistenceRequired(),
          "The default preview is a protected, persistent adult with active AI");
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
      verifyGroups(level, player, stranger);
    } catch (CommandSyntaxException failure) {
      throw new IllegalStateException("Whale preview commands failed", failure);
    } finally {
      if (preview != null && !preview.isRemoved()) preview.discard();
      player.getPersistentData().remove(WhalePreviewCommands.MARKER);
    }
  }

  private static SkyWhale member(FakePlayer player, String key) {
    var group = player.getPersistentData().getCompound(WhalePreviewCommands.MARKER);
    var entity = player.serverLevel().getEntity(group.getUUID(key));
    if (!(entity instanceof SkyWhale whale)) throw new AssertionError("Missing preview " + key);
    require(
        !whale.countsAsEncounter()
            && whale
                .getPersistentData()
                .getUUID(WhalePreviewCommands.MARKER)
                .equals(player.getUUID()),
        "Every preview is excluded from natural encounters and owned by the caller");
    return whale;
  }

  private static void verifyGroups(ServerLevel level, FakePlayer player, FakePlayer other)
      throws CommandSyntaxException {
    var dispatcher = level.getServer().getCommands().getDispatcher();
    var source = player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
    var second = other.createCommandSourceStack().withPermission(2).withSuppressedOutput();
    var origin = player.position();
    other.getPersistentData().remove(WhalePreviewCommands.MARKER);
    other.moveTo(origin.x, origin.y, origin.z, 180, 0);
    dispatcher.execute("aeroscapes_whales show cherry giant", second);
    require(member(other, "entity").giantTrial(), "The cherry giant carries its new habitat");
    dispatcher.execute("aeroscapes_whales show moss giant", second);
    require(!member(other, "entity").giantTrial(), "Other giants keep their existing habitat");
    dispatcher.execute("aeroscapes_whales show stone giant", second);
    var giant = member(other, "entity");
    require(
        giant.sizeClass() == WhaleSize.GIANT && giant.giantTrial(),
        "The stone giant uses its own dimensions and habitat");
    dispatcher.execute("aeroscapes_whales show stone calf", source);
    var lone = member(player, "entity");
    require(
        lone.sizeClass() == WhaleSize.CALF
            && !lone.giantTrial()
            && !lone.saveWithoutId(new CompoundTag()).hasUUID("WhaleParent"),
        "A lone calf swims independently");
    for (var whale : new SkyWhale[] {giant, lone}) {
      var start = whale.position();
      for (int step = 0; step < 12; step++) {
        whale.tickCount++;
        whale.aiStep();
      }
      require(whale.position().distanceTo(start) > 1, "Preview AI swims in clear sky");
    }
    var blocked = BlockPos.containing(origin.add(0, 10, 32));
    var previous = level.getBlockState(blocked);
    try {
      level.setBlockAndUpdate(blocked, Blocks.STONE.defaultBlockState());
      dispatcher.execute("aeroscapes_whales show stone giant", source);
      throw new AssertionError("A blocked giant must fail placement");
    } catch (CommandSyntaxException expected) {
      require(member(player, "entity") == lone, "Blocked placement retains the previous preview");
    } finally {
      level.setBlockAndUpdate(blocked, previous);
    }
    Consumer<EntityJoinLevelEvent> rejectCalf =
        event -> {
          if (event.getEntity() instanceof SkyWhale whale && whale.sizeClass() == WhaleSize.CALF)
            event.setCanceled(true);
        };
    NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, rejectCalf);
    try {
      dispatcher.execute("aeroscapes_whales show stone family", source);
      throw new AssertionError("A rejected calf must fail the whole family");
    } catch (CommandSyntaxException expected) {
      require(
          member(player, "entity") == lone
              && level
                      .getEntitiesOfClass(
                          SkyWhale.class,
                          lone.getBoundingBox().inflate(32),
                          whale -> whale.getTags().contains(SkyWhale.PREVIEW_TAG))
                      .size()
                  == 1,
          "The provisional adult is discarded without changing the previous preview");
    } finally {
      NeoForge.EVENT_BUS.unregister(rejectCalf);
    }
    dispatcher.execute("aeroscapes_whales show stone family", source);
    var adult = member(player, "entity");
    var calf = member(player, "calf");
    require(
        lone.isRemoved()
            && adult.sizeClass() == WhaleSize.ADULT
            && calf.sizeClass() == WhaleSize.CALF
            && calf.saveWithoutId(new CompoundTag()).getUUID("WhaleParent").equals(adult.getUUID())
            && !adult.getBoundingBox().intersects(calf.getBoundingBox()),
        "Family mode creates a separate calf following the selected adult");
    var start = adult.position();
    var flank = calf.position();
    for (int step = 0; step < 50; step++) {
      adult.tickCount++;
      calf.tickCount++;
      adult.aiStep();
      calf.aiStep();
    }
    require(
        adult.position().distanceTo(start) > 6 && calf.position().distanceTo(flank) > 1,
        "Both members swim after the calf's following delay");
    dispatcher.execute("aeroscapes_whales next", source);
    require(
        adult.getVariant() == WhaleVariant.MOSS
            && calf.getVariant() == WhaleVariant.MOSS
            && member(other, "entity") == giant
            && giant.getVariant() == WhaleVariant.STONE,
        "Next changes the entire family without touching the other operator's whale");
    dispatcher.execute("aeroscapes_whales clear", second);
    require(giant.isRemoved() && !adult.isRemoved() && !calf.isRemoved(), "Clear is per operator");

    // Recreate the player from the saved reference while the calf is absent from entity lookup.
    var rejoined = new FakePlayer(level, player.getGameProfile());
    rejoined
        .getPersistentData()
        .put(
            WhalePreviewCommands.MARKER,
            player.getPersistentData().getCompound(WhalePreviewCommands.MARKER).copy());
    rejoined.moveTo(origin.x, origin.y, origin.z - 64, 0, 0);
    var resumed = rejoined.createCommandSourceStack().withPermission(2).withSuppressedOutput();
    var savedCalf = calf.saveWithoutId(new CompoundTag());
    calf.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
    dispatcher.execute("aeroscapes_whales next", resumed);
    var newAdult = member(rejoined, "entity");
    var newCalf = member(rejoined, "calf");
    require(
        adult.isRemoved()
            && newAdult.getVariant() == WhaleVariant.ROOTED
            && newCalf.getVariant() == WhaleVariant.ROOTED
            && newAdult.position().distanceTo(rejoined.position().add(0, 8, 32)) < .01,
        "After travel next brings the complete family to the caller");
    verifyRetired(level, savedCalf);
    var savedAdult = newAdult.saveWithoutId(new CompoundTag());
    newAdult.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
    dispatcher.execute("aeroscapes_whales clear", resumed);
    require(newCalf.isRemoved(), "Clear also removes the loaded member of a split group");
    verifyRetired(level, savedAdult);
    dispatcher.execute("aeroscapes_whales show stone adult", resumed);
    require(member(rejoined, "entity").sizeClass() == WhaleSize.ADULT, "Explicit adult mode");
    dispatcher.execute("aeroscapes_whales clear", resumed);
  }

  private static void verifyRetired(ServerLevel level, CompoundTag saved) {
    var restored = Whales.SKY_WHALE.get().create(level);
    require(restored != null, "Restore the saved preview");
    restored.load(saved);
    require(
        !level.addFreshEntity(restored) && level.getEntity(restored.getUUID()) == null,
        "An unloaded preview cannot reappear after next or clear");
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
      require(captured.size() == 1, "Previews emit their real ambient sound");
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
      saved.putBoolean("NoAI", true);
      natural.load(saved);
      require(
          !natural.isSilent() && !natural.isNoAi() && !natural.countsAsEncounter(),
          "Loading an older preview restores movement and voice without affecting encounters");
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
