package dev.aeroscapes.regression;

import com.cyberday1.neoorigins.event.PlayerLifecycleEvents;
import com.herobrot.tieredneo.api.ModifierUtils;
import com.herobrot.tieredneo.api.TieredNeoAPI;
import com.mojang.logging.LogUtils;
import dev.aeroscapes.races.CharacterClass;
import dev.aeroscapes.races.Profession;
import dev.aeroscapes.races.Race;
import dev.aeroscapes.races.RaceIdentity;
import io.github.alittlemorecraft.endurance.movement.SharedStamina;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.github.alittlemorecraft.endurance.rope.Ropes;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;

/** Dedicated-only fixture. Build the cliff and rope in a disposable world without other players. */
final class ClimbingGearRegression {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final UUID NONE = new UUID(0, 0);

  // Endurance 0.6.0 rope_input v7. Encode exactly what the client sends.
  private enum Action {
    USE,
    ATTACK,
    MOVE,
    STOP,
    CONTINUE,
    THROW,
    TRANSFER,
    MOUNT,
    CUT,
    CLIP,
    PLACE_STOPPER,
    REMOVE_STOPPER,
    PICKS,
    TAP,
    TIE,
    DROP,
    PAY_OUT
  }

  private static final int DOWN = 2;
  private static final int RIGHT = 8;
  private static final int FORWARD = 16;
  private static final int JUMP = 64;
  private static final int AIR = 128;
  private static final int HOLD_USE = 256;
  private static final int HOLD_JUMP = 512;

  private final TestShipPlayerSession rider;
  private final TestShipPlayerSession helper;
  private final ServerPlayer player;
  private final ServerLevel level;
  private final BlockPos site;
  private final StaminaReserve stamina;

  static boolean schedule(ServerStartedEvent event) {
    if (!Boolean.getBoolean("aeroscapes.regression.climbingGear")) return false;
    var server = event.getServer();
    server.tell(
        new TickTask(
            server.getTickCount(),
            () -> {
              verify(server.overworld());
              LOGGER.info("Endurance climbing gear regression passed");
            }));
    return true;
  }

  private static void verify(ServerLevel level) {
    require(level.players().isEmpty(), "Use an empty disposable world");
    BlockPos site =
        new BlockPos(level.getSharedSpawnPos().getX() + 48, 289, level.getSharedSpawnPos().getZ());
    for (var pos : BlockPos.betweenClosed(site.offset(-5, -18, -7), site.offset(8, 7, 3)))
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    Vec3 start = Vec3.atLowerCornerOf(site).add(.5, 0, -1);
    try (var rider =
            TestShipPlayerSession.create(level, UUID.randomUUID(), "RopeRider", start, null);
        var helper =
            TestShipPlayerSession.create(
                level, UUID.randomUUID(), "RopeHelper", start.add(6, 0, 0), null)) {
      createCharacter(level, rider.player);
      var fixture = new ClimbingGearRegression(level, site, rider, helper);
      try {
        fixture.enchantments();
        fixture.picks();
        fixture.fixedAnchor();
        fixture.crossing();
        var line = fixture.payOut();
        fixture.stoppers(line);
        fixture.rides(line);
        fixture.chase(line);
      } finally {
        Ropes.leave(new PlayerEvent.PlayerLoggedOutEvent(rider.player));
        Ropes.leave(new PlayerEvent.PlayerLoggedOutEvent(helper.player));
      }
    }
  }

  // The server ignores hotbar packets until character creation is complete.
  private static void createCharacter(ServerLevel level, ServerPlayer player) {
    ProgressionRegression.listPlayer(level, player, true);
    try {
      PlayerLifecycleEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(player));
      require(
          RaceIdentity.choose(
              player,
              Race.HUMAN,
              0,
              CharacterClass.WARRIOR,
              "quick_block",
              Profession.BLACKSMITH,
              "material_repair"),
          "Choose a character before switching slots");
      require(!RaceIdentity.awaitingChoice(player), "Character selection still blocks input");
      player.getInventory().clearContent();
    } finally {
      ProgressionRegression.listPlayer(level, player, false);
    }
  }

  private void selectSlot(int slot) {
    rider.selectHotbarSlot(slot);
    require(
        player.getInventory().selected == slot,
        "Requested hotbar slot " + slot + ", selected " + player.getInventory().selected);
  }

  private ClimbingGearRegression(
      ServerLevel level, BlockPos site, TestShipPlayerSession rider, TestShipPlayerSession helper) {
    this.rider = rider;
    this.helper = helper;
    this.level = level;
    this.player = rider.player;
    this.site = site;
    stamina = StaminaReserve.get(player);
    require(!player.isCreative() && player.mayBuild(), "Run the fixture in survival");
    fill(stamina);
    fill(StaminaReserve.get(helper.player));
  }

  private static void fill(StaminaReserve reserve) {
    reserve.setExtraStamina(0);
    reserve.setStamina(reserve.maxStamina());
    reserve.setDepleted(false);
  }

  private void exhaust() {
    stamina.setExtraStamina(0);
    stamina.setStamina(0);
    stamina.setDepleted(true);
  }

  private static void send(
      TestShipPlayerSession session, Action action, Ropes.Selection target, int keys) {
    var id = ResourceLocation.parse("endurance:rope_input");
    var codec = NetworkRegistry.getCodec(id, ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND);
    require(codec != null, "Missing rope input codec");
    var buf =
        new RegistryFriendlyByteBuf(
            Unpooled.buffer(), session.player.registryAccess(), ConnectionType.NEOFORGE);
    try {
      buf.writeEnum(action);
      buf.writeEnum(InteractionHand.MAIN_HAND);
      buf.writeUUID(target == null ? NONE : target.line());
      buf.writeVarInt(target == null ? 0 : target.revision());
      buf.writeFloat(target == null ? 0 : (float) target.index());
      buf.writeVarInt(keys);
      session.receivePlayPayload(codec.decode(buf), "7");
      require(!buf.isReadable(), "Unconsumed input bytes");
    } finally {
      buf.release();
    }
  }

  private void step(int keys) {
    send(rider, Action.MOVE, null, keys);
    player.tickCount++;
    Ropes.tick(new LevelTickEvent.Post(() -> true, level));
    Ropes.travel(player);
    Ropes.travel(helper.player);
  }

  private void advance(int keys, int ticks) {
    for (int i = 0; i < ticks; i++) step(keys);
  }

  private void rate(double value, String reason) {
    double actual = Ropes.cost(player);
    require(
        Ropes.suspended(player) && Math.abs(value - actual) < 1.e-6,
        reason + ", expected " + value + ", actual " + actual + " at " + player.position());
  }

  private static ItemStack item(String name) {
    var key = ResourceLocation.parse(name.contains(":") ? name : "endurance:" + name);
    var stack = new ItemStack(BuiltInRegistries.ITEM.get(key));
    require(!stack.isEmpty(), "Missing " + key);
    return stack;
  }

  private static ItemStack legendary(String name) {
    var stack = item(name);
    var id =
        ResourceLocation.parse(
            "aeroscapes_reimagine:" + name.replace("reinforced_", "") + "_legendary");
    var attribute = TieredNeoAPI.getTierAttribute(id);
    require(attribute != null && attribute.isValid(stack.getItem()), "Unsupported grade " + id);
    ModifierUtils.applyTierToStack(stack, id, attribute);
    require(id.equals(TieredNeoAPI.getTierId(stack)), "Tier not applied " + id);
    return stack;
  }

  private void main(ItemStack stack) {
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
  }

  private ItemStack equip(ItemStack stack) {
    var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
    var slot = inventory.getStacksHandler("safety_tether").orElseThrow();
    require(
        slot.getSlots() == 1 && slot.getActiveStates().get(0), "Expected a dedicated active slot");
    var stacks = slot.getStacks();
    if (!stack.isEmpty()) {
      require(stacks.isItemValid(0, stack), "Rejected tether " + stack);
      require(!stacks.isItemValid(0, item("zipline_trolley")), "Trolley fits tether slot");
      inventory
          .getStacksHandler("belt")
          .ifPresent(
              belt -> require(!belt.getStacks().isItemValid(0, stack), "Tether fits belt slot"));
    }
    stacks.setStackInSlot(0, stack);
    return stacks.getStackInSlot(0);
  }

  private void enchantments() {
    var registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
    var mending = registry.getHolderOrThrow(Enchantments.MENDING);
    var unbreaking = registry.getHolderOrThrow(Enchantments.UNBREAKING);
    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
    for (String prefix : List.of("", "reinforced_")) {
      for (String type : List.of("safety_tether", "zipline_trolley")) {
        ItemStack stack = item(prefix + type);
        require(
            stack.supportsEnchantment(mending) && stack.supportsEnchantment(unbreaking),
            "Enchantment eligibility " + stack);
        stack.enchant(mending, 1);
        stack.enchant(unbreaking, 3);
        stack.setDamageValue(10);
        if (type.equals("safety_tether")) stack = equip(stack);
        else main(stack);
        int before = player.totalExperience;
        player.takeXpDelay = 0;
        var orb = new ExperienceOrb(level, player.getX(), player.getY(), player.getZ(), 10);
        orb.playerTouch(player);
        require(
            stack.getDamageValue() == 0 && player.totalExperience == before + 5,
            "Expected 10 durability and five unspent XP for "
                + stack
                + ", gained "
                + (player.totalExperience - before)
                + ", remaining damage "
                + stack.getDamageValue());
        require(
            player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "Displaced armor");
        equip(ItemStack.EMPTY);
        main(ItemStack.EMPTY);
      }
    }
    LOGGER.info("Endurance gear enchantments and XP passed");
  }

  private void wall(Block block) {
    for (var pos : BlockPos.betweenClosed(site.offset(-2, -4, 0), site.offset(2, 6, 0)))
      level.setBlock(pos, block.defaultBlockState(), 2);
    player.absMoveTo(site.getX() + .5, site.getY(), site.getZ() - .52, 0, 0);
    player.setOnGround(false);
  }

  private void pair(ItemStack mainPick, ItemStack offPick) {
    main(mainPick);
    player.setItemInHand(InteractionHand.OFF_HAND, offPick);
    send(rider, Action.PICKS, null, 0);
  }

  private void picks() {
    wall(Blocks.OAK_PLANKS);
    pair(item("climbing_pick"), item("reinforced_climbing_pick"));
    require(!Ropes.gripping(player), "Picks gripped planks");
    facingWall();
    hardSurfaces();
    for (var block :
        List.of(
            Blocks.SMOOTH_STONE,
            Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS,
            Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE,
            Blocks.NETHERRACK,
            Blocks.END_STONE,
            Blocks.ICE,
            Blocks.PACKED_ICE,
            Blocks.BLUE_ICE)) {
      wall(block);
      var first = item("climbing_pick");
      var second = item("reinforced_climbing_pick");
      pair(first, second);
      final Vec3 start = player.position();
      step(FORWARD);
      rate(3, "Two moving picks " + block);
      require(
          player.getY() > start.y && first.getDamageValue() == 1 && second.getDamageValue() == 1,
          "Each pick takes one initial charge " + block);
      step(RIGHT);
      require(Math.abs(player.getX() - start.x) > .05, "Failed lateral climb " + block);
      main(legendary("climbing_pick"));
      step(FORWARD);
      rate(2.7, "One legendary pick");
      step(JUMP);
      require(!Ropes.gripping(player), "Jump did not release both picks");
    }
    wall(Blocks.STONE);
    pair(legendary("climbing_pick"), legendary("reinforced_climbing_pick"));
    step(FORWARD);
    rate(2.4, "Two legendary picks");
    var cost = player.getAttribute(StaminaReserve.CLIMB_COST);
    double previous = cost.getBaseValue();
    try {
      double base = debit();
      cost.setBaseValue(previous * .8);
      require(
          base > 0 && Math.abs(debit() - base * .8) < 1.e-6,
          "Climbing cost modifier applied twice");
    } finally {
      cost.setBaseValue(previous);
    }
    Vec3 held = player.position();
    main(item("iron_anchor"));
    step(FORWARD);
    rate(3.6, "One stationary legendary pick");
    require(player.position().distanceToSqr(held) < 1.e-6, "Climbing on one pick");
    player.setXRot(-90);
    send(rider, Action.USE, null, 0);
    require(player.getMainHandItem().is(item("iron_anchor").getItem()), "Miss consumed piton");
    player.setXRot(0);
    send(rider, Action.USE, null, 0);
    require(player.getMainHandItem().isEmpty(), "Failed to install piton from picks");
    main(item("climbing_pick"));
    step(FORWARD);
    require(player.getY() > held.y, "Two picks did not resume climbing");
    level.setBlock(site.above(), Blocks.AIR.defaultBlockState(), 3);
    step(0);
    require(!Ropes.gripping(player), "Held on through a gap");
    LOGGER.info("Endurance wall contacts and pick costs passed");
  }

  private void facingWall() {
    wall(Blocks.STONE);
    for (var pos : BlockPos.betweenClosed(site.offset(-2, 2, 0), site.offset(2, 6, 0)))
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    pair(item("climbing_pick"), item("climbing_pick"));
    step(0);
    var start = player.position();
    var damage = player.getMainHandItem().getDamageValue();
    for (int yaw : new int[] {90, -90, 180}) {
      player.setYRot(yaw);
      advance(FORWARD | RIGHT, 5);
      step(DOWN);
      rate(1.5, "Looking away at a lip");
      require(
          player.position().distanceToSqr(start) < 1.e-6
              && player.getMainHandItem().getDamageValue() == damage,
          "Climbed or wore a pick while looking away " + yaw);
    }
    step(JUMP);
    require(!Ropes.gripping(player), "Turning away blocked a deliberate release");
    wall(Blocks.STONE);
    pair(item("climbing_pick"), item("climbing_pick"));
    player.setYRot(90);
    step(FORWARD);
    var stopped = player.position();
    player.setYRot(35);
    player.setXRot(-70);
    step(FORWARD);
    require(player.getY() > stopped.y, "Looking up along the wall blocked a climb");
    step(JUMP);
  }

  private void hardSurfaces() {
    for (var block :
        List.of(
            Blocks.DEEPSLATE,
            Blocks.COBBLED_DEEPSLATE,
            Blocks.POLISHED_DEEPSLATE,
            Blocks.DEEPSLATE_TILES,
            Blocks.OBSIDIAN,
            Blocks.IRON_BLOCK,
            Blocks.WAXED_OXIDIZED_COPPER)) {
      wall(block);
      pair(item("climbing_pick"), item("reinforced_climbing_pick"));
      require(!Ropes.gripping(player), "Basic main pick gripped " + block);
      pair(item("reinforced_climbing_pick"), item("climbing_pick"));
      require(!Ropes.gripping(player), "Basic offhand pick gripped " + block);
      pair(item("reinforced_climbing_pick"), item("reinforced_climbing_pick"));
      step(FORWARD);
      rate(3, "Reinforced pair on " + block);
      main(item("iron_anchor"));
      step(FORWARD);
      rate(4.5, "Piton swap on " + block);
      main(item("reinforced_climbing_pick"));
      step(FORWARD);
      rate(3, "Regrip on " + block);
      step(JUMP);
    }
    wall(Blocks.STONE_BRICKS);
    level.setBlock(site.west().above(), Blocks.DEEPSLATE.defaultBlockState(), 2);
    pair(item("climbing_pick"), item("reinforced_climbing_pick"));
    advance(RIGHT, 10);
    require(
        Ropes.suspended(player) && player.getX() >= site.getX() + player.getBbWidth() * .32,
        "Mixed pair crossed the seam into deepslate");
    step(JUMP);
    wall(Blocks.BEDROCK);
    pair(item("reinforced_climbing_pick"), item("reinforced_climbing_pick"));
    require(!Ropes.gripping(player), "Reinforced pair gripped bedrock");
  }

  private double debit() {
    double before = stamina.stamina();
    SharedStamina.playerTick(new PlayerTickEvent.Post(player));
    return before - stamina.stamina();
  }

  private void fixedAnchor() {
    wall(Blocks.STONE);
    fill(stamina);
    var safety = equip(item("safety_tether"));
    main(item("iron_anchor"));
    player.setXRot(55);
    send(rider, Action.USE, null, 0);
    require(player.getMainHandItem().isEmpty(), "Piton was not placed");
    var anchor = Ropes.target(player).orElseThrow();
    require(anchor.units() == 0, "Expected bare iron piton");
    send(rider, Action.CLIP, anchor, 0);
    rate(-2.5, "Manual clip");
    player.setXRot(0);
    pair(item("climbing_pick"), item("reinforced_climbing_pick"));
    equip(ItemStack.EMPTY);
    step(0);
    equip(safety);
    exhaust();
    step(0);
    require(!Ropes.gripping(player), "Unequipped tether retained the pin");
    fill(stamina);
    face(player, point(anchor.line(), 0));
    send(rider, Action.CLIP, anchor, 0);
    player.setXRot(0);
    var weakest = item("climbing_pick");
    weakest.setDamageValue(weakest.getMaxDamage() - 1);
    pair(weakest, item("reinforced_climbing_pick"));
    rate(1.5, "Pair with fixed clip");
    step(RIGHT);
    require(weakest.isEmpty(), "Last point of the pick did not break");
    rate(-2.5, "Tether did not arrest a broken pick");
    advance(0, 25);
    require(safety.getDamageValue() == 0, "A short catch with stamina wore the tether");
    double y = player.getY();
    exhaust();
    advance(DOWN, 25);
    require(
        player.getY() < y - .4 && player.getY() > y - .8 && safety.getDamageValue() == 1,
        "Controlled lowering at zero or wear failed");
    Ropes.leave(new PlayerEvent.PlayerLoggedOutEvent(player));
    require(!Ropes.gripping(player), "Logged-out tether held a live grip");
    Ropes.login(new PlayerEvent.PlayerLoggedInEvent(player));
    rate(-2.5, "Loaded clip did not resume");
    advance(0, 20);
    require(safety.getDamageValue() == 2, "Loaded reconnect waived wear");
    Ropes.change(
        new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
    Ropes.login(new PlayerEvent.PlayerLoggedInEvent(player));
    require(!Ropes.gripping(player), "Stale attachment after dimension event");
    fill(stamina);
    wall(Blocks.STONE);
    player.setXRot(55);
    send(rider, Action.CLIP, anchor, 0);
    rate(-2.5, "Re-clip");
    step(0);
    Ropes.death(new LivingDeathEvent(player, player.damageSources().fall()));
    Ropes.login(new PlayerEvent.PlayerLoggedInEvent(player));
    require(!Ropes.gripping(player), "Stale attachment after death event");
    equip(ItemStack.EMPTY);
    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    LOGGER.info("Endurance fixed clip, lowering and lifecycle handlers passed");
  }

  private void crossing() {
    var log = site.offset(-4, 4, -3);
    for (int i = 0; i <= 2; i++) {
      level.setBlock(log.offset(i, -2, -1), Blocks.STONE.defaultBlockState(), 2);
      if (i != 1) level.setBlock(log.offset(i, 0, 0), Blocks.OAK_LOG.defaultBlockState(), 2);
    }
    var start = Vec3.atLowerCornerOf(log).add(.5, -1, -.9);
    player.absMoveTo(start.x, start.y, start.z, 0, 0);
    player.setDeltaMovement(Vec3.ZERO);
    player.setOnGround(true);
    main(item("climbing_rope").copyWithCount(5));
    var stock = player.getMainHandItem();
    send(rider, Action.USE, null, 0);
    send(rider, Action.STOP, null, 0);
    var line = Ropes.target(player).orElseThrow().line();
    require(stock.getCount() == 4, "Initial knot must pay one unit");
    main(ItemStack.EMPTY);
    var end = aim(player, line, 2);
    send(rider, Action.USE, end, 0);
    require(Ropes.gripping(player) && !Ropes.suspended(player), "Loose end not carried");
    main(stock);
    int slot = player.getInventory().selected;
    face(player, Vec3.atCenterOf(log.east(2)));
    send(rider, Action.TIE, end, slot);
    require(
        Ropes.gripping(player) && stock.getCount() == 4,
        "Short tie dropped the end or spent stock");
    player.absMoveTo(start.x + .43, start.y, start.z, 0, 0);
    player.setOnGround(true);
    send(rider, Action.PAY_OUT, end, slot);
    send(rider, Action.PAY_OUT, end, slot);
    require(
        Ropes.gripping(player) && stock.getCount() == 3,
        "One more unit at the limit, ignoring stale repeat");
    var carried = aim(player, line, 4);
    player.absMoveTo(start.x + 1.5, start.y, start.z, 0, 0);
    player.setOnGround(true);
    face(player, Vec3.atLowerCornerOf(log.east(2)).add(.5, player.getEyeHeight() - 1, 0));
    send(rider, Action.TIE, carried, slot);
    var points = route(line).getList("points", Tag.TAG_COMPOUND);
    require(
        !Ropes.gripping(player) && points.getCompound(4).getBoolean("taut"),
        "Tie must retain tension");
    for (int side : new int[] {0, 1}) {
      send(rider, Action.USE, aim(player, line, side * 4), 0);
      send(rider, Action.STOP, null, 0);
      require(
          stock.getCount() == 2
              && !route(line).getList("points", Tag.TAG_COMPOUND).getCompound(6).getBoolean("taut"),
          "Unloaded knot did not feed slack");
      send(rider, Action.ATTACK, aim(player, line, side * 6), 0);
      send(rider, Action.STOP, null, 0);
      require(
          stock.getCount() == 3
              && route(line).getList("points", Tag.TAG_COMPOUND).getCompound(4).getBoolean("taut"),
          "Tightening must return exactly one unit");
      send(rider, Action.ATTACK, aim(player, line, side * 4), 0);
      require(
          stock.getCount() == 3 && route(line).getList("points", Tag.TAG_COMPOUND).size() == 5,
          "Taut knot was removed or overdrawn");
    }
    fallingCatch(line);
    LOGGER.info("Endurance carry, short tie, stale payout, fixed tension and stock passed");
  }

  private void fallingCatch(UUID line) {
    fill(stamina);
    var knot = point(line, 0);
    var stock = player.getMainHandItem();
    int count = stock.getCount();
    var obstruction = BlockPos.containing(knot.add(0, 0, -1));
    player.absMoveTo(knot.x, knot.y - player.getEyeHeight(), knot.z - 2.8, 0, 0);
    player.setOnGround(false);
    player.setKnownMovement(new Vec3(0, -.9, 0));
    var target = aim(player, line, 0);
    main(item("zipline_trolley"));
    send(rider, Action.MOUNT, target, 0);
    require(!Ropes.gripping(player), "Falling extended the trolley mount range");
    main(stock);
    level.setBlock(obstruction, Blocks.STONE.defaultBlockState(), 2);
    send(rider, Action.USE, target, AIR);
    require(!Ropes.gripping(player), "Caught a rope through a wall");
    level.setBlock(obstruction, Blocks.AIR.defaultBlockState(), 2);
    for (double speed : new double[] {0, -.4, -.6, -.8, -1.2}) {
      double reach = speed >= -.4 ? 2 : speed == -.6 ? 2.5 : 3;
      for (double margin : new double[] {.05, -.05}) {
        double gap = reach + margin + player.getBbWidth() / 2;
        player.absMoveTo(knot.x, knot.y - player.getEyeHeight(), knot.z - gap, 0, 0);
        player.setOnGround(false);
        player.setKnownMovement(new Vec3(0, speed, 0));
        send(rider, Action.USE, aim(player, line, 0), AIR);
        require(Ropes.suspended(player) == (margin < 0), "Catch at " + speed + " and " + gap);
        if (Ropes.gripping(player)) send(rider, Action.USE, null, 0);
        require(!Ropes.gripping(player) && stock.getCount() == count, "Catch altered the knot");
      }
    }
    player.setKnownMovement(Vec3.ZERO);
  }

  private UUID payOut() {
    var log = site.offset(5, 1, 0);
    level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 2);
    level.setBlock(log.offset(0, -2, -2), Blocks.STONE.defaultBlockState(), 2);
    player.absMoveTo(log.getX() + .5, site.getY(), log.getZ() - 1.5, 0, 0);
    player.setOnGround(true);
    main(item("climbing_rope").copyWithCount(14));
    send(rider, Action.USE, null, 0);
    var line = Ropes.target(player).orElseThrow();
    for (int tick = 0; tick < 55 && !player.getMainHandItem().isEmpty(); tick++) {
      send(rider, Action.CONTINUE, null, 0);
      step(0);
    }
    send(rider, Action.STOP, null, 0);
    require(player.getMainHandItem().isEmpty(), "Payout stopped early");
    level.setBlock(log.offset(0, -2, -2), Blocks.AIR.defaultBlockState(), 2);
    advance(0, 90);
    require(
        route(line.line()).getList("points", Tag.TAG_COMPOUND).size() == 29,
        "Expected fourteen paid units");
    return line.line();
  }

  // Observe the serialized route to aim at the actual moving strand, without changing solver state.
  private CompoundTag route(UUID id) {
    var factory =
        new SavedData.Factory<SavedData>(
            () -> {
              throw new IllegalStateException("Missing live rope data");
            },
            (tag, lookup) -> {
              throw new IllegalStateException("Expected a loaded rope");
            });
    var data = level.getDataStorage().get(factory, "endurance_ropes");
    if (data == null) throw new IllegalStateException("No saved rope data");
    var lines =
        data.save(new CompoundTag(), level.registryAccess()).getList("lines", Tag.TAG_COMPOUND);
    for (int i = 0; i < lines.size(); i++) {
      var tag = lines.getCompound(i);
      if (id.equals(tag.getUUID("id"))) return tag;
    }
    throw new IllegalStateException("Missing live route " + id);
  }

  private Vec3 point(UUID line, int index) {
    var points = route(line).getList("points", Tag.TAG_COMPOUND);
    require(index >= 0 && index < points.size(), "No such node " + index);
    var p = points.getCompound(index);
    return new Vec3(p.getDouble("x"), p.getDouble("y"), p.getDouble("z"));
  }

  private static void face(ServerPlayer who, Vec3 target) {
    Vec3 delta = target.subtract(who.getEyePosition());
    who.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
    who.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
  }

  private Ropes.Selection aim(ServerPlayer who, UUID line, int index) {
    face(who, point(line, index));
    var tag = route(line);
    return new Ropes.Selection(
        line,
        tag.getInt("revision"),
        index,
        (tag.getList("points", Tag.TAG_COMPOUND).size() - 1) / 2);
  }

  private void placeNear(ServerPlayer who, UUID line, int index) {
    require(!Ropes.gripping(who), "Fixture still gripping before placement");
    Vec3 goal = point(line, index);
    who.absMoveTo(goal.x, goal.y - who.getEyeHeight(), goal.z - 1.1, 0, 0);
    who.setOnGround(false);
    who.setDeltaMovement(Vec3.ZERO);
  }

  private void ride(UUID line, int index, ItemStack trolley) {
    fill(stamina);
    selectSlot(0);
    placeNear(player, line, index);
    main(trolley);
    var target = aim(player, line, index);
    send(rider, Action.MOUNT, target, 0);
    rate(.5, "Mount " + trolley);
  }

  private void stoppers(UUID line) {
    fill(stamina);
    placeNear(player, line, 6);
    main(ItemStack.EMPTY);
    send(rider, Action.USE, aim(player, line, 6), 0);
    rate(1.5, "Bare grip");
    var rings = item("copper_stopper_ring").copyWithCount(2);
    main(rings);
    var target = aim(player, line, 6);
    double before = stamina.stamina();
    send(rider, Action.PLACE_STOPPER, target, 0);
    double paid = stamina.stamina();
    require(paid < before && rings.getCount() == 1, "Stopper was not paid once");
    send(rider, Action.PLACE_STOPPER, target, 0);
    require(
        stamina.stamina() == paid && rings.getCount() == 1, "Stale placement was charged twice");
    send(rider, Action.REMOVE_STOPPER, aim(player, line, 6), 0);
    require(player.getInventory().countItem(rings.getItem()) == 2, "Unloaded copper ring lost");
    main(item("stopper_ring"));
    send(rider, Action.PLACE_STOPPER, aim(player, line, 6), 0);
    require(player.getMainHandItem().isEmpty(), "Failed to install iron ring while hanging");
    step(JUMP);
    require(!Ropes.gripping(player), "Bare jump was delayed");

    ride(line, 2, item("zipline_trolley"));
    advance(0, 20);
    rate(-1.25, "Supported stopper");
    exhaust();
    advance(DOWN, 20);
    rate(-1.25, "Exhausted stopper");
    for (int i = 0; i < 24; i++) debit();
    require(stamina.stamina() > 0, "Stopper did not recover stamina");
    fill(stamina);
    advance(DOWN, 18);
    rate(-1.25, "Held key bypassed mandatory neutral");
    step(0);
    advance(DOWN, 15);
    rate(-1.25, "Early passage");
    step(0);
    advance(DOWN, 15);
    rate(-1.25, "Cancelled crossing counted");
    before = stamina.stamina();
    step(DOWN);
    require(stamina.stamina() < before, "Missing paid crossing");
    rate(.5, "Held crossing");
    advance(HOLD_USE, 11);
    require(Ropes.suspended(player), "Early release");
    step(0);
    advance(HOLD_USE, 11);
    require(Ropes.suspended(player), "Cancelled release counted");
    step(HOLD_USE);
    require(!Ropes.gripping(player), "Could not unclip");
    ride(line, 2, item("reinforced_zipline_trolley"));
    advance(0, 20);
    rate(-1.25, "Second stopper arrival");
    before = stamina.stamina();
    send(rider, Action.TAP, aim(player, line, 8), 0);
    require(stamina.stamina() < before, "Aimed crossing missing charge");
    rate(.5, "Aimed crossing");
    step(0);
    advance(HOLD_JUMP, 12);
    require(!Ropes.gripping(player), "Failed jump release");
    ride(line, 2, item("zipline_trolley"));
    advance(0, 20);
    rate(-1.25, "Loaded stop before removal");
    placeNear(helper.player, line, 6);
    send(helper, Action.REMOVE_STOPPER, aim(helper.player, line, 6), 0);
    require(
        helper.player.getInventory().countItem(item("stopper_ring").getItem()) == 0,
        "Loaded ring refunded");
    exhaust();
    step(0);
    require(!Ropes.gripping(player), "Removed ring still carrying exhausted rider");
    LOGGER.info("Endurance stopper payment, recovery, cancellation and removal passed");
  }

  private void rides(UUID line) {
    for (boolean upgraded : new boolean[] {false, true}) {
      var trolley = upgraded ? legendary("reinforced_zipline_trolley") : item("zipline_trolley");
      ride(line, 2, trolley);
      selectSlot(2);
      step(0);
      rate(.5, "Coasting after slot switch");
      player.setXRot(-89);
      step(FORWARD);
      rate(upgraded ? 1.6 : 2, "Active brake with tool in hotbar");
      advance(0, 48);
      rate(.5, "Intact free end");
      require(trolley.getDamageValue() == 1, "Distance wear after 13 blocks");
      double rest = player.getY();
      advance(0, 30);
      require(
          trolley.getDamageValue() == 1 && Math.abs(rest - player.getY()) < .25,
          "Idle end wear or drift");
      var safety = equip(upgraded ? legendary("reinforced_safety_tether") : ItemStack.EMPTY);
      exhaust();
      step(0);
      if (!upgraded) {
        require(!Ropes.gripping(player), "Unsupported free end caught rider");
      } else {
        rate(-3, "Legendary tether recovery");
        advance(0, 20);
        require(safety.getDamageValue() == 1, "Tether grade affected wear");
        fill(stamina);
        send(rider, Action.TAP, aim(player, line, 28), 0);
        rate(1.5, "Tether regrip");
        step(JUMP);
        equip(ItemStack.EMPTY);
      }
    }
    ride(line, 2, item("create:wrench"));
    double start = player.getY();
    advance(0, 10);
    require(player.getY() < start - .3, "Create wrench did not descend");
    exhaust();
    step(0);
    require(!Ropes.gripping(player), "Create wrench caught exhausted rider");

    for (boolean worn : new boolean[] {false, true}) {
      var safety = equip(worn ? item("safety_tether") : ItemStack.EMPTY);
      var last = item("zipline_trolley");
      last.setDamageValue(last.getMaxDamage() - 1);
      ride(line, 2, last);
      advance(0, 45);
      require(last.isEmpty(), "Distance did not break trolley");
      if (worn) {
        rate(-2.5, "Tool break with stamina");
        require(safety.getDamageValue() == 0, "Non-exhaustion break wore tether");
        advance(HOLD_USE, 12);
      } else require(!Ropes.gripping(player), "Broken trolley forced hand grip");
      equip(ItemStack.EMPTY);
    }
    ride(line, 4, item("zipline_trolley"));
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHEARS));
    selectSlot(2);
    var target = aim(player, line, 4);
    send(rider, Action.TAP, new Ropes.Selection(line, target.revision() - 1, 4, target.units()), 0);
    rate(.5, "Stale tap changed grip");
    send(rider, Action.TAP, target, 0);
    rate(1.5, "Same-span handoff");
    require(player.getOffhandItem().getDamageValue() == 0, "Offhand shears intercepted grip");
    exhaust();
    step(0);
    require(!Ropes.gripping(player), "Hand grip supported at zero");
    LOGGER.info("Endurance free end, wrench, trolley, wear and grip transitions passed");
  }

  private void chase(UUID line) {
    cutBetween(line, 15, 18, 22, false);
    fill(stamina);
    placeNear(player, line, 18);
    main(ItemStack.EMPTY);
    send(rider, Action.USE, aim(player, line, 18), 0);
    rate(1.5, "Grip loose end before piton");
    var point = point(line, 18);
    var block = BlockPos.containing(point.x, point.y + .5, site.getZ() + 1);
    level.setBlock(block, Blocks.STONE.defaultBlockState(), 2);
    Vec3 target = new Vec3(point.x, point.y + .5, block.getZ());
    face(player, target);
    main(item("iron_anchor"));
    send(rider, Action.ATTACK, null, 0);
    require(player.getMainHandItem().isEmpty(), "Missing lower anchor before second chase");
    send(rider, Action.USE, null, 0);
    require(!Ropes.gripping(player), "Failed hand release before chase");
    cutBetween(line, 5, 8, 12, true);
    LOGGER.info("Endurance chase cuts retain exactly the supported riders");
  }

  private void cutBetween(UUID line, int top, int cut, int bottom, boolean both) {
    ride(line, top, item("zipline_trolley"));
    placeNear(helper.player, line, bottom);
    helper.player.setItemInHand(InteractionHand.MAIN_HAND, item("reinforced_zipline_trolley"));
    send(helper, Action.MOUNT, aim(helper.player, line, bottom), 0);
    require(Ropes.suspended(helper.player), "Second rider did not mount");
    selectSlot(2);
    main(new ItemStack(Items.SHEARS));
    var target = aim(player, line, cut);
    send(rider, Action.CUT, target, 0);
    send(rider, Action.CUT, target, 0);
    require(player.getMainHandItem().getDamageValue() == 1, "Duplicate cut or missed shears");
    require(
        Ropes.gripping(player) && Ropes.gripping(helper.player) == both,
        "Unexpected support after cut. Second anchor = " + both);
    require(route(line).getList("points", Tag.TAG_COMPOUND).size() == cut + 1, "Wrong split");
    advance(HOLD_USE, 12);
    require(!Ropes.gripping(player) && Ropes.gripping(helper.player) == both, "Late cut state");
  }

  private static void require(boolean value, String reason) {
    if (!value) throw new IllegalStateException(reason);
  }
}
