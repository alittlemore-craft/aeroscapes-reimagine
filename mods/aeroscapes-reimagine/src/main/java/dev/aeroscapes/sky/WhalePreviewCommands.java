package dev.aeroscapes.sky;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.WhaleSize;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.Whales;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Each operator controls one swimming preview, independently of natural encounters. */
@EventBusSubscriber(modid = "aeroscapes_reimagine")
public final class WhalePreviewCommands {
  public static final String MARKER = "aeroscapes_reimagine:whale_preview";
  public static final String PREVIEW_TAG = SkyWhale.PREVIEW_TAG;
  private static final String MESSAGE = "message.aeroscapes_reimagine.whale_preview.";
  private static final DynamicCommandExceptionType ERROR =
      new DynamicCommandExceptionType(value -> (Component) value);

  private WhalePreviewCommands() {}

  private enum Mode {
    ADULT(WhaleSize.ADULT),
    GIANT(WhaleSize.GIANT),
    CALF(WhaleSize.CALF),
    FAMILY(WhaleSize.ADULT);

    final WhaleSize size;

    Mode(WhaleSize size) {
      this.size = size;
    }

    String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    static Mode saved(String id) {
      for (var mode : values()) if (mode.id().equals(id)) return mode;
      return ADULT;
    }
  }

  @SubscribeEvent
  public static void register(RegisterCommandsEvent event) {
    var variety =
        Commands.argument("variety", StringArgumentType.word())
            .suggests(
                (context, builder) ->
                    SharedSuggestionProvider.suggest(
                        available(context.getSource().getLevel()).stream().map(WhaleVariant::id),
                        builder))
            .executes(context -> show(context, Mode.ADULT));
    for (var mode : Mode.values())
      variety.then(Commands.literal(mode.id()).executes(context -> show(context, mode)));
    event
        .getDispatcher()
        .register(
            Commands.literal("aeroscapes_whales")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("show").then(variety))
                .then(Commands.literal("next").executes(context -> show(context, null)))
                .then(Commands.literal("clear").executes(WhalePreviewCommands::clear)));
  }

  @SubscribeEvent
  public static void clonePlayer(PlayerEvent.Clone event) {
    CompoundTag reference = event.getOriginal().getPersistentData().getCompound(MARKER);
    if (reference.hasUUID("entity"))
      event.getEntity().getPersistentData().put(MARKER, reference.copy());
  }

  @SubscribeEvent
  public static void onJoin(EntityJoinLevelEvent event) {
    if (event.getLevel() instanceof ServerLevel level
        && event.getEntity() instanceof SkyWhale whale
        && whale.getPersistentData().hasUUID(MARKER)
        && WhalePreviews.get(level.getServer())
            .consume(whale.getPersistentData().getUUID(MARKER), whale.getUUID()))
      event.setCanceled(true);
  }

  private static void require(boolean condition, String key) throws CommandSyntaxException {
    if (!condition) throw ERROR.create(Component.translatable(MESSAGE + key));
  }

  private static List<WhaleVariant> available(ServerLevel level) {
    return Arrays.stream(WhaleVariant.values()).filter(form -> form.available(level)).toList();
  }

  private record Group(
      Mode mode, WhaleVariant variety, List<SkyWhale> loaded, List<UUID> unloaded) {
    static Group find(ServerPlayer player) throws CommandSyntaxException {
      var reference = player.getPersistentData().getCompound(MARKER);
      var loaded = new ArrayList<SkyWhale>();
      var unloaded = new ArrayList<UUID>();
      require(
          !reference.hasUUID("owner") || reference.getUUID("owner").equals(player.getUUID()),
          "owner");
      for (String key : List.of("entity", "calf")) {
        if (!reference.hasUUID(key)) continue;
        var id = reference.getUUID(key);
        var entity = player.server.overworld().getEntity(id);
        if (entity == null) {
          unloaded.add(id);
          continue;
        }
        require(
            entity instanceof SkyWhale
                && entity.getPersistentData().hasUUID(MARKER)
                && entity.getPersistentData().getUUID(MARKER).equals(player.getUUID()),
            "owner");
        loaded.add((SkyWhale) entity);
      }
      var variety =
          loaded.isEmpty()
              ? WhaleVariant.fromId(reference.getString("variety"))
              : loaded.getFirst().getVariant();
      return new Group(Mode.saved(reference.getString("mode")), variety, loaded, unloaded);
    }

    boolean nearby(ServerPlayer player, Mode requested) {
      return mode == requested
          && unloaded.isEmpty()
          && loaded.size() == (mode == Mode.FAMILY ? 2 : 1)
          && loaded.stream()
              .allMatch(
                  whale ->
                      whale.isAlive()
                          && whale.distanceToSqr(player) <= 64 * 64
                          && player.serverLevel().isPositionEntityTicking(whale.blockPosition()));
    }

    void remove(ServerPlayer player) {
      for (var whale : loaded) whale.discard();
      for (var id : unloaded) WhalePreviews.get(player.server).retire(player.getUUID(), id);
      player.getPersistentData().remove(MARKER);
    }
  }

  private static int show(CommandContext<CommandSourceStack> context, Mode requested)
      throws CommandSyntaxException {
    var player = context.getSource().getPlayerOrException();
    require(player.level().dimension() == Level.OVERWORLD, "overworld");
    var level = player.serverLevel();
    var group = Group.find(player);
    var forms = available(level);
    Mode mode = requested == null ? group.mode() : requested;
    WhaleVariant variety;
    if (requested == null) {
      int previous =
          group.loaded().isEmpty() && group.unloaded().isEmpty()
              ? -1
              : forms.indexOf(group.variety());
      variety = forms.get((previous + 1) % forms.size());
    } else {
      String id = StringArgumentType.getString(context, "variety");
      variety = WhaleVariant.fromId(id);
      require(variety.id().equals(id) && forms.contains(variety), "variety");
    }
    List<SkyWhale> whales;
    if (group.nearby(player, mode)) {
      whales = group.loaded();
      for (var whale : whales) require(WhaleSpawnClearance.clear(level, whale, variety), "blocked");
      for (var whale : whales) {
        whale.setVariant(variety);
        whale.setSilent(false);
        whale.setNoAi(false);
      }
    } else {
      whales = spawn(player, variety, mode);
      group.remove(player);
    }
    var reference = new CompoundTag();
    reference.putUUID("owner", player.getUUID());
    reference.putUUID("entity", whales.getFirst().getUUID());
    if (mode == Mode.FAMILY) reference.putUUID("calf", whales.getLast().getUUID());
    reference.putString("mode", mode.id());
    reference.putString("variety", variety.id());
    player.getPersistentData().put(MARKER, reference);
    context
        .getSource()
        .sendSuccess(
            () ->
                Component.translatable(
                    MESSAGE + "shown",
                    Component.translatable("entity.sky_fauna.sky_whale." + variety.id()),
                    Component.translatable(MESSAGE + mode.id()),
                    forms.indexOf(variety) + 1,
                    forms.size()),
            false);
    return 1;
  }

  private static List<SkyWhale> spawn(ServerPlayer player, WhaleVariant variety, Mode mode)
      throws CommandSyntaxException {
    var level = player.serverLevel();
    var first = create(player, variety, mode.size);
    Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
    Vec3 pos = player.position().add(forward.scale(32)).add(0, 8, 0);
    first.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180, 0);
    require(fits(level, first), "blocked");
    var whales = new ArrayList<SkyWhale>();
    whales.add(first);
    if (mode == Mode.FAMILY) {
      var calf = create(player, variety, WhaleSize.CALF);
      Whales.positionCalf(first, calf, 1);
      if (!fits(level, calf)) Whales.positionCalf(first, calf, -1);
      require(fits(level, calf), "blocked");
      whales.add(calf);
    }
    for (var whale : whales) {
      whale.yBodyRot = whale.yBodyRotO = whale.yHeadRot = whale.yHeadRotO = whale.getYRot();
      if (!level.addFreshEntity(whale)) {
        if (whale != first) first.discard();
        throw ERROR.create(Component.translatable(MESSAGE + "failed"));
      }
    }
    return whales;
  }

  private static boolean fits(ServerLevel level, SkyWhale whale) {
    return level.isPositionEntityTicking(whale.blockPosition())
        && WhaleSpawnClearance.clear(level, whale);
  }

  private static SkyWhale create(ServerPlayer player, WhaleVariant variety, WhaleSize size)
      throws CommandSyntaxException {
    var whale = Whales.SKY_WHALE.get().create(player.serverLevel());
    require(whale != null, "failed");
    whale.setSizeClass(size);
    whale.setVariant(variety);
    whale.setNoGravity(true);
    whale.setInvulnerable(true);
    whale.setPersistenceRequired();
    whale.getPersistentData().putUUID(MARKER, player.getUUID());
    whale.addTag(PREVIEW_TAG);
    return whale;
  }

  private static int clear(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    var player = context.getSource().getPlayerOrException();
    Group.find(player).remove(player);
    context.getSource().sendSuccess(() -> Component.translatable(MESSAGE + "cleared"), false);
    return 1;
  }
}
