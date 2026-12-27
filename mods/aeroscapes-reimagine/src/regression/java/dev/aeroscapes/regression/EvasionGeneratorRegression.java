package dev.aeroscapes.regression;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.alittlemorecraft.smoke_screens.SmokeCloudSync;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.Logger;

/** Two independent Create drives and two players in one ticking chunk of a disposable world. */
final class EvasionGeneratorRegression implements Consumer<ServerTickEvent.Post> {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final Direction OUT = Direction.NORTH;
  private static final int KEEP = -1;
  private final ServerLevel level;
  private final BlockPos detector;
  private final BlockPos basic;
  private final BlockPos advanced;
  private final Holder<MobEffect> trueInvisibility;
  private final boolean forced;
  private TestShipPlayerSession owner;
  private TestShipPlayerSession visitor;
  private long start = -1;
  private int ticks;
  private boolean finished;
  private UUID lastRevision;

  static boolean schedule(ServerStartedEvent event) {
    if (!Boolean.getBoolean("aeroscapes.regression.evasionGenerators")) return false;
    var fixture = new EvasionGeneratorRegression(event.getServer().overworld());
    NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, fixture);
    return true;
  }

  private EvasionGeneratorRegression(ServerLevel level) {
    this.level = level;
    require(
        level.players().isEmpty() && level.getServer().isDedicatedServer(),
        "Use an empty disposable dedicated server");
    var spawn = level.getSharedSpawnPos();
    detector =
        new BlockPos(
            (spawn.getX() & ~15) + 71, level.getMaxBuildHeight() - 16, (spawn.getZ() & ~15) + 4);
    basic = detector.offset(-4, 0, 9);
    advanced = detector.offset(5, 0, 9);
    trueInvisibility =
        BuiltInRegistries.MOB_EFFECT
            .getHolder(ResourceLocation.parse("irons_spellbooks:true_invisibility"))
            .orElseThrow();
    forced = level.setChunkForced(detector.getX() >> 4, detector.getZ() >> 4, true);
  }

  @Override
  public void accept(ServerTickEvent.Post event) {
    if (finished || event.getServer() != level.getServer()) return;
    require(++ticks < 900, "Timed out waiting for Evasion, server tick " + ticks);
    if (!level.isPositionEntityTicking(detector)) return;
    if (owner == null) {
      setUp();
      return;
    }
    long now = level.getGameTime();
    if (start < 0) {
      if (!running(basic) || !running(advanced)) return;
      require(powder() == 2 && activeUntil() == 0, "No charge for visible or distant players");
      require(
          visitor.player.hasEffect(trueInvisibility),
          "An invisible player outside the radius stays hidden");
      boundary(5.98);
      hide(owner.player);
      hide(visitor.player);
      start = now + 1;
      return;
    }
    int age = Math.toIntExact(now - start);
    detectorTick(age);
    generatorTick(age);
    if (age == 400) {
      checkRefillsAndAssembly();
      finished = true;
      visitor.close();
      owner.close();
      if (forced) level.setChunkForced(detector.getX() >> 4, detector.getZ() >> 4, false);
      LOGGER.info("Evasion generators and revealing device regression passed");
    }
  }

  private void checkRefillsAndAssembly() {
    var powder = BuiltInRegistries.ITEM.get(ResourceLocation.parse("evasion:revealing_powder"));
    var bottle = BuiltInRegistries.ITEM.get(ResourceLocation.parse("evasion:smoke_medium"));
    use(basic, InteractionHand.OFF_HAND, new ItemStack(bottle));
    int medium = amount(basic);
    boolean returnedBottle = owner.player.getOffhandItem().is(Items.GLASS_BOTTLE);

    var device = level.getBlockState(detector);
    use(detector, InteractionHand.MAIN_HAND, new ItemStack(powder));
    require(powder() == 1, "Load a dose before assembly");
    use(detector, InteractionHand.OFF_HAND, new ItemStack(powder));
    int loaded = powder();
    boolean consumedDose = owner.player.getOffhandItem().isEmpty();
    int x = detector.getX();
    int y = detector.getY();
    int z = detector.getZ();
    var ship =
        SubLevelAssemblyHelper.assembleBlocks(
            level, detector, List.of(detector), new BoundingBox3i(x, y, z, x + 1, y + 1, z + 1));
    try {
      int aboard = state(ship.getPlot().getCenterBlock()).getInt("Powder");
      int dropped = droppedPowder();
      require(
          medium == 250
              && returnedBottle
              && loaded == 2
              && consumedDose
              && aboard == loaded
              && dropped == 0,
          "Offhand refills and ship assembly: medium="
              + medium
              + " glass="
              + returnedBottle
              + " doses="
              + loaded
              + " consumed="
              + consumedDose
              + " aboard="
              + aboard
              + " dropped="
              + dropped);
    } finally {
      SubLevelContainer.getContainer(level).removeSubLevel(ship, SubLevelRemovalReason.REMOVED);
    }
    level.setBlockAndUpdate(detector, device);
    use(detector, InteractionHand.MAIN_HAND, new ItemStack(powder));
    require(powder() == 1 && level.destroyBlock(detector, true), "Break a loaded device");
    require(droppedPowder() == 1, "Breaking the device returns its powder exactly once");
  }

  private int droppedPowder() {
    var powder = BuiltInRegistries.ITEM.get(ResourceLocation.parse("evasion:revealing_powder"));
    return level.getEntitiesOfClass(ItemEntity.class, new AABB(detector).inflate(1)).stream()
        .map(ItemEntity::getItem)
        .filter(stack -> stack.is(powder))
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  private void use(BlockPos pos, InteractionHand supplyHand, ItemStack supply) {
    var player = owner.player;
    player.setPos(feet(pos.west()));
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    player.setItemInHand(supplyHand, supply);
    double offset = pos.equals(detector) ? 7.0 / 16 : .5;
    var hit =
        new BlockHitResult(
            Vec3.atCenterOf(pos).relative(Direction.WEST, offset), Direction.WEST, pos, false);
    // The client only tries the second hand if the empty main hand passes.
    for (var hand : InteractionHand.values()) {
      var result = player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand, hit);
      if (result != InteractionResult.PASS) break;
    }
  }

  private void setUp() {
    for (var p : BlockPos.betweenClosed(detector.offset(-6, -1, -2), detector.offset(7, 3, 11)))
      level.setBlock(
          p, (p.getY() < detector.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
    for (var p : BlockPos.betweenClosed(detector.offset(2, 0, -1), detector.offset(2, 2, 1)))
      level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
    level.setBlockAndUpdate(
        detector,
        BuiltInRegistries.BLOCK
            .get(ResourceLocation.parse("evasion:revealing_device"))
            .defaultBlockState());
    owner =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "SmokeOwner", feet(detector.west()), null);
    visitor =
        TestShipPlayerSession.create(
            level, UUID.randomUUID(), "SmokeVisitor", feet(detector.east(6)), null);
    require(!owner.player.isCreative() && owner.player.mayBuild(), "Use survival mode");
    var supply =
        new ItemStack(
            BuiltInRegistries.ITEM.get(ResourceLocation.parse("evasion:revealing_powder")), 2);
    owner.player.setItemInHand(InteractionHand.MAIN_HAND, supply);
    for (int i = 1; i <= 2; i++) {
      var hit =
          new BlockHitResult(
              Vec3.atCenterOf(detector).relative(Direction.WEST, .44),
              Direction.WEST,
              detector,
              false);
      owner.player.gameMode.useItemOn(owner.player, level, supply, InteractionHand.MAIN_HAND, hit);
      require(powder() == i && supply.getCount() == 2 - i, "Manual powder transfer " + i);
    }
    for (var pos : List.of(basic, advanced)) {
      String id =
          pos.equals(basic) ? "evasion:smoke_generator" : "evasion:advanced_smoke_generator";
      place(pos, id);
      moveNear(owner, pos);
      moveNear(visitor, pos);
      var initial = revision(pos);
      edit(owner, pos, initial, 2, 3, 0, false);
      settings(pos, 2, 3, false);
      var changed = revision(pos);
      require(!initial.equals(changed), "A successful joint edit replaces the revision");
      edit(visitor, pos, initial, 7, 6, 1, false);
      edit(owner, pos, changed, 8, 9, 1, false);
      settings(pos, 2, 3, false);
      require(changed.equals(revision(pos)), "Stale and invalid edits are atomic");
      visitor.player.setPos(feet(detector.east()));
      edit(visitor, pos, changed, 5, 5, 1, false);
      require(changed.equals(revision(pos)), "Out-of-reach edit rejected");
      level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
      place(pos, id);
      require(!changed.equals(revision(pos)), "Replacement invalidates old drafts");
      edit(owner, pos, changed, 5, 5, 1, false);
      settings(pos, 3, 8, false);
      edit(owner, pos, revision(pos), 2, 3, 0, false);
      settings(pos, 2, 3, false);
      place(pos.south(), "create:creative_motor");
    }
    owner.player.setPos(feet(detector.west()));
    boundary(6.02);
    hide(visitor.player);
  }

  private void detectorTick(int age) {
    if (age == 0) {
      visible(owner.player);
      visible(visitor.player);
      require(
          powder() == 1 && activeUntil() == start + 200,
          "One dose covers both players behind a wall");
      var saved = restored(detector).saveCustomOnly(level.registryAccess());
      require(
          saved.getInt("Powder") == 1 && saved.getLong("ActiveUntil") == start + 200,
          "The active window and remaining powder survive block entity serialization");
      hide(visitor.player);
    }
    if (age == 1) {
      visible(visitor.player);
      boundary(6.02);
    }
    if (age == 2) {
      visible(visitor.player);
      hide(visitor.player);
    }
    if (age == 3) {
      require(
          visitor.player.hasEffect(MobEffects.INVISIBILITY)
              && visitor.player.hasEffect(trueInvisibility),
          "Leaving a live field allows both effects again");
      boundary(5.98);
    }
    if (age == 4) visible(visitor.player);
    if (age < 200)
      require(powder() == 1 && activeUntil() == start + 200, "No early second charge at " + age);
    if (age == 200 || age == 201 || age == 399) {
      visible(visitor.player);
      require(
          powder() == 0 && activeUntil() == start + 400,
          "Final dose protects the full second window at " + age);
    }
    if (age == 199 || age == 200 || age == 398 || age == 399) hide(visitor.player);
    if (age == 400)
      require(
          visitor.player.hasEffect(MobEffects.INVISIBILITY)
              && visitor.player.hasEffect(trueInvisibility),
          "An empty field stops dispelling once its paid window ends");
  }

  private void generatorTick(int age) {
    if (age == 0) {
      moveNear(owner, basic);
      UUID firstRevision = revision(basic);
      fill(basic, 1000);
      edit(owner, basic, firstRevision, 6, 8, 1, false);
      settings(basic, 2, 3, false);
      require(
          firstRevision.equals(revision(basic)) && amount(basic) == 1000,
          "No unconfirmed live burst or partial settings");
      edit(owner, basic, firstRevision, 6, 8, 1, true);
      settings(basic, 6, 8, true);
      lastRevision = revision(basic);
      require(!firstRevision.equals(lastRevision), "Successful burst consumes the draft revision");
      cloud(basic, 4, 7, start);
      edit(owner, basic, firstRevision, 0, 0, 0, false);
      settings(basic, 6, 8, true);
      roundTrip(basic);
      moveNear(owner, advanced);
      fill(advanced, 3999);
      edit(owner, advanced, revision(advanced), 8, 8, 1, false);
      settings(advanced, 8, 8, true);
    }
    if (age == 1) {
      require(amount(advanced) == 3999 && next(advanced) == 0, "Below half a tank cannot fire");
      level.setBlockAndUpdate(advanced.north(2), Blocks.STONE.defaultBlockState());
      fill(advanced, 4001);
    }
    if (age == 2) {
      require(amount(advanced) == 8000 && next(advanced) == 0, "Blocked exhaust cannot fire");
      level.setBlockAndUpdate(advanced.north(2), Blocks.AIR.defaultBlockState());
    }
    if (age == 3) {
      cloud(advanced, 5, 11, start + 3);
      roundTrip(advanced);
    }
    if (age == 10) {
      moveNear(owner, basic);
      require(
          revision(basic).equals(lastRevision), "Ordinary tank and tick updates preserve a draft");
      edit(owner, basic, lastRevision, KEEP, KEEP, 0, false);
      settings(basic, 6, 8, false);
      edit(owner, basic, revision(basic), KEEP, KEEP, 1, false);
      settings(basic, 6, 8, true);
      level.setBlockAndUpdate(basic.south(), Blocks.AIR.defaultBlockState());
    }
    if (age == 17) {
      require(!running(basic), "A detached shaft stops the generator");
      place(basic.south(), "create:creative_motor");
    }
    if (age == 40) require(running(basic), "Reconnected generator receives shaft rotation");
    if (age < 200)
      require(amount(basic) == 500 && next(basic) == start + 200, "Basic cooldown at " + age);
    if (age >= 3 && age < 203)
      require(
          amount(advanced) == 4000 && next(advanced) == start + 203, "Advanced cooldown at " + age);
    if (age == 200 || age == 203) {
      boolean large = age == 203;
      var pos = large ? advanced : basic;
      cloud(pos, large ? 5 : 4, large ? 11 : 7, start + age);
      require(
          amount(pos) == 0 && next(pos) == start + age + 200, "Exactly two paid bursts at " + pos);
    }
    if (age < 204)
      require(
          !visitor.hasPayload(SmokeCloudSync.Batch.class),
          "Unexpected trail or extra burst at " + age);
    if (age == 204) {
      for (BlockPos pos : List.of(basic, advanced)) {
        moveNear(owner, pos);
        edit(owner, pos, revision(pos), KEEP, KEEP, 0, false);
        settings(pos, pos.equals(basic) ? 6 : 8, 8, false);
        fill(pos, pos.equals(basic) ? 10 : 20);
      }
    }
    if (age >= 205 && age < 213)
      require(
          amount(basic) == 5 && amount(advanced) == 10, "Normal trail cost and cadence at " + age);
    if (age == 213)
      require(amount(basic) == 0 && amount(advanced) == 0, "Normal trail resumes on both drives");
  }

  private void roundTrip(BlockPos pos) {
    var copy = restored(pos);
    var saved = copy.saveCustomOnly(level.registryAccess());
    require(
        saved.getLong("NextBurst") == next(pos)
            && saved.getBoolean("Emergency")
            && saved.getInt("SmokeRadiusStep") == 8
            && saved.getInt("ExhaustDistanceStep") == (pos.equals(basic) ? 6 : 8),
        "Block entity serialization preserves the settings and pending cooldown");
    require(
        !saved.hasUUID("SettingsRevision")
            && !revision(pos)
                .equals(copy.getUpdateTag(level.registryAccess()).getUUID("SettingsRevision")),
        "A saved world does not keep a live edit token");
  }

  private BlockEntity restored(BlockPos pos) {
    var saved = entity(pos).saveWithFullMetadata(level.registryAccess());
    var copy =
        Objects.requireNonNull(
            BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
    copy.setLevel(level);
    return copy;
  }

  private void cloud(BlockPos pos, int distance, int radius, long tick) {
    var cloud = visitor.takeSmokeCloud();
    var expected = Vec3.atCenterOf(pos).relative(OUT, distance);
    require(
        cloud.start() == tick
            && cloud.end() == tick + 160
            && !cloud.isSignal()
            && !cloud.directed()
            && cloud.trailId() == 0
            && cloud.radius() == radius
            && cloud.center().distanceToSqr(expected) < .00001,
        "Wrong burst " + cloud);
    require(
        cloud.covers(expected.add(radius - .02, 0, -2), expected.add(radius - .02, 0, 2))
            && !cloud.covers(expected.add(radius + .02, 0, -2), expected.add(radius + .02, 0, 2)),
        "The tactical smoke boundary must match the saved radius");
  }

  private void fill(BlockPos pos, int amount) {
    var medium = BuiltInRegistries.FLUID.get(ResourceLocation.parse("evasion:smoke_medium"));
    require(
        tank(pos).fill(new FluidStack(medium, amount), IFluidHandler.FluidAction.EXECUTE) == amount,
        "Fuel input " + pos);
  }

  private IFluidHandler tank(BlockPos pos) {
    return Objects.requireNonNull(
        level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST));
  }

  private int amount(BlockPos pos) {
    return tank(pos).getFluidInTank(0).getAmount();
  }

  private boolean running(BlockPos pos) {
    return ((KineticBlockEntity) entity(pos)).getSpeed() != 0;
  }

  private void place(BlockPos pos, String id) {
    require(
        level.setBlockAndUpdate(
            pos,
            BuiltInRegistries.BLOCK
                .get(ResourceLocation.parse(id))
                .defaultBlockState()
                .setValue(BlockStateProperties.FACING, OUT)),
        "Place " + id);
  }

  private void boundary(double distance) {
    var player = visitor.player;
    player.setPos(feet(detector).add(distance + player.getBbWidth() / 2, 0, 0));
    double measured = Math.sqrt(player.getBoundingBox().distanceToSqr(Vec3.atCenterOf(detector)));
    require(Math.abs(measured - distance) < .001, "Player hitbox boundary at " + distance);
  }

  private void hide(ServerPlayer player) {
    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 1200));
    player.addEffect(new MobEffectInstance(trueInvisibility, 1200));
    require(
        player.hasEffect(MobEffects.INVISIBILITY) && player.hasEffect(trueInvisibility),
        "Both invisibility effects were granted");
  }

  private void visible(ServerPlayer player) {
    require(
        !player.hasEffect(MobEffects.INVISIBILITY) && !player.hasEffect(trueInvisibility),
        "Device must dispel both effects on " + player.getScoreboardName());
  }

  private static Vec3 feet(BlockPos pos) {
    return Vec3.atBottomCenterOf(pos);
  }

  private static void moveNear(TestShipPlayerSession session, BlockPos pos) {
    session.player.setPos(feet(pos.east()));
  }

  private BlockEntity entity(BlockPos pos) {
    return Objects.requireNonNull(level.getBlockEntity(pos));
  }

  private CompoundTag state(BlockPos pos) {
    return entity(pos).saveCustomOnly(level.registryAccess());
  }

  private int powder() {
    return state(detector).getInt("Powder");
  }

  private long activeUntil() {
    return state(detector).getLong("ActiveUntil");
  }

  private long next(BlockPos pos) {
    return state(pos).getLong("NextBurst");
  }

  private UUID revision(BlockPos pos) {
    return entity(pos).getUpdateTag(level.registryAccess()).getUUID("SettingsRevision");
  }

  private void settings(BlockPos pos, int distance, int radius, boolean emergency) {
    var tag = state(pos);
    require(
        tag.getInt("ExhaustDistanceStep") == distance
            && tag.getInt("SmokeRadiusStep") == radius
            && tag.getBoolean("Emergency") == emergency,
        "Unexpected settings at " + pos + ": " + tag);
  }

  private static void edit(
      TestShipPlayerSession session,
      BlockPos pos,
      UUID token,
      int distance,
      int radius,
      int mode,
      boolean confirm) {
    var id = ResourceLocation.parse("evasion:generator_edit");
    var codec = NetworkRegistry.getCodec(id, ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND);
    require(codec != null, "Missing generator edit codec");
    var buf =
        new RegistryFriendlyByteBuf(
            Unpooled.buffer(), session.player.registryAccess(), ConnectionType.NEOFORGE);
    try {
      buf.writeBlockPos(pos);
      buf.writeUUID(token);
      buf.writeByte(distance);
      buf.writeByte(radius);
      buf.writeByte(mode);
      buf.writeBoolean(confirm);
      session.receivePlayPayload(codec.decode(buf), "1");
      require(!buf.isReadable(), "Generator edit payload was only partly decoded");
    } finally {
      buf.release();
    }
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
