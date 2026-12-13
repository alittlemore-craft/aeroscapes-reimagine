package dev.aeroscapes.testship;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = "aeroscapes_reimagine")
public final class TestShipCommands {
  private TestShipCommands() {}

  @SubscribeEvent
  public static void register(RegisterCommandsEvent event) {
    event
        .getDispatcher()
        .register(
            Commands.literal("aeroscapes_test_ship")
                .requires(source -> source.hasPermission(2))
                .executes(TestShipCommands::spawn)
                .then(Commands.literal("spawn").executes(TestShipCommands::spawn))
                .then(Commands.literal("freight").executes(TestShipCommands::spawnFreighter))
                .then(evasionCommands())
                .then(Commands.literal("board").executes(context -> run(context, "board")))
                .then(Commands.literal("leave").executes(context -> run(context, "leave")))
                .then(Commands.literal("remove").executes(context -> run(context, "remove"))));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> evasionCommands() {
    var lanes = Commands.literal("lane");
    for (var lane : EvasionTestShip.Lane.values()) {
      lanes.then(Commands.literal(lane.name).executes(context -> startTrail(context, lane)));
    }
    return Commands.literal("evasion")
        .executes(TestShipCommands::spawnEvasion)
        .then(Commands.literal("trail").executes(context -> startTrail(context, null)))
        .then(Commands.literal("stop").executes(TestShipCommands::stopSmoke))
        .then(Commands.literal("status").executes(TestShipCommands::evasionStatus))
        .then(
            Commands.literal("cruise")
                .executes(context -> cruise(context, true))
                .then(Commands.literal("stop").executes(context -> cruise(context, false))))
        .then(lanes);
  }

  private static int spawnEvasion(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    TestShips.spawnEvasion(context.getSource().getPlayerOrException());
    feedback(context, "evasion_spawned");
    return 1;
  }

  private static int startTrail(
      CommandContext<CommandSourceStack> context, EvasionTestShip.Lane lane)
      throws CommandSyntaxException {
    var ship = EvasionTestShip.owned(context.getSource().getPlayerOrException());
    controls(ship).startTrail(ship, lane);
    feedback(context, "evasion_arming");
    return 1;
  }

  private static int stopSmoke(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    var ship = EvasionTestShip.owned(context.getSource().getPlayerOrException());
    controls(ship).stopSmoke(ship);
    feedback(context, "evasion_stopped");
    return 1;
  }

  private static int evasionStatus(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    var source = context.getSource();
    EvasionTestShip.status(EvasionTestShip.owned(source.getPlayerOrException()), source);
    return 1;
  }

  private static int cruise(CommandContext<CommandSourceStack> context, boolean enabled)
      throws CommandSyntaxException {
    var ship = EvasionTestShip.owned(context.getSource().getPlayerOrException());
    controls(ship).setCruise(ship, enabled);
    feedback(context, enabled ? "evasion_cruise" : "evasion_cruise_stopped");
    return 1;
  }

  private static EvasionTestShip.Controls controls(ServerSubLevel ship) {
    return ((TestShipContainer) SubLevelContainer.getContainer(ship.getLevel()))
        .aeroscapes$testShips()
        .evasion();
  }

  @SubscribeEvent
  public static void clonePlayer(PlayerEvent.Clone event) {
    TestShips.copyReference(event.getOriginal(), event.getEntity());
  }

  private static int spawn(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    TestShips.spawn(context.getSource().getPlayerOrException());
    feedback(context, "spawned");
    return 1;
  }

  private static int spawnFreighter(CommandContext<CommandSourceStack> context)
      throws CommandSyntaxException {
    TestShips.spawn(context.getSource().getPlayerOrException(), true);
    feedback(context, "freight_spawned");
    return 1;
  }

  private static int run(CommandContext<CommandSourceStack> context, String operation)
      throws CommandSyntaxException {
    ServerPlayer player = context.getSource().getPlayerOrException();
    switch (operation) {
      case "board" -> TestShips.board(player);
      case "leave" -> TestShips.leave(player);
      case "remove" -> TestShips.remove(player);
      default -> throw new IllegalArgumentException(operation);
    }
    feedback(context, operation.equals("board") ? "waiting" : operation + "_done");
    return 1;
  }

  private static void feedback(CommandContext<CommandSourceStack> context, String key) {
    context
        .getSource()
        .sendSuccess(
            () -> Component.translatable("message.aeroscapes_reimagine.test_ship." + key), false);
  }
}
