package dev.aeroscapes.clientregression;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.alittlemorecraft.endurance.ledge.LedgeClient;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import org.lwjgl.glfw.GLFW;

final class LedgeRescueCase {
  private int sequence;

  private static final class OfferProbe extends ChannelInboundHandlerAdapter {
    private int owner;
    private volatile int offer;

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
      if (message instanceof ClientboundBundlePacket bundle) {
        for (var packet : bundle.subPackets()) capture(packet);
      } else capture(message);
      context.fireChannelRead(message);
    }

    private void capture(Object message) {
      if (message instanceof ClientboundCustomPayloadPacket packet
          && packet.payload() instanceof LedgeNetwork.State state
          && state.owner() == owner) offer = state.offer();
    }
  }

  private ServerPlayer helper;
  private Consumer<ServerTickEvent.Pre> keepHolding;
  private EmbeddedChannel channel;

  static void add(ClientTest test) {
    LedgeClientCase.fixture(test);
    LedgeClientCase.catchEdge(test);
    var original = new InputConstants.Key[1];
    test.step(
        "Bind Use to a separate key",
        () -> {
          original[0] = test.game.options.keyUse.getKey();
          test.game.options.keyUse.setKey(
              InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_KP_7));
          KeyMapping.resetMapping();
        });
    new LedgeRescueCase().assist(test);
    test.step(
        "Restore the original Use binding",
        () -> {
          test.game.options.keyUse.setKey(original[0]);
          KeyMapping.resetMapping();
        });
  }

  void assist(ClientTest test) {
    assist(test, "ledge-offer.png");
  }

  void assist(ClientTest test, String captureName) {
    var probe = new OfferProbe();
    test.step(
        "Hold Use before the offer",
        () -> {
          KeyMapping.set(test.game.options.keyUse.getKey(), true);
          test.game.player.setXRot(-38);
          probe.owner = test.game.player.getId();
          test.game
              .player
              .connection
              .getConnection()
              .channel()
              .pipeline()
              .addBefore("packet_handler", "ledge_offer_probe", probe);
        });
    test.check("The assigned key activates Use", () -> test.game.options.keyUse.isDown());
    test.await("A crouching teammate offers a hand", LedgeClientCase.server(test, this::join));
    var ticks = new int[1];
    test.await(
        "A held key does not accept the new offer",
        () -> probe.offer != 0 && ++ticks[0] > 8 && Ledges.hanging(test.game.player));
    test.await(
        "The climber still pays",
        LedgeClientCase.server(test, p -> Ledges.cost(p) > 0 && Ledges.cost(helper) == 0));
    test.check(
        "An offer alone has no readiness ring",
        () -> LedgeClient.indicator(test.game.player, 1) == null);
    LedgeClientCase.capture(test, captureName);
    test.step(
        "Release Use and look away",
        () -> {
          KeyMapping.set(test.game.options.keyUse.getKey(), false);
          test.game.player.setXRot(22);
          test.game.player.connection.getConnection().channel().pipeline().remove(probe);
        });
    test.await("Keep the helper on the rim", LedgeClientCase.server(test, p -> helper.onGround()));
    var motion =
        new LedgeClientCase.MotionFrames(
            test,
            captureName.substring("ledge-".length()).replace(".png", "-lift"),
            LedgeNetwork.Motion.ASSIST);
    motion.begin();
    test.step(
        "Accept with a new press and keep holding",
        () -> KeyMapping.set(test.game.options.keyUse.getKey(), true));
    test.await(
        "The helper alone pays for the lift",
        LedgeClientCase.server(
            test, p -> Ledges.hanging(p) && Ledges.cost(helper) > 0 && Ledges.cost(p) == 0));
    test.await(
        "Reach the deck with help",
        () -> !Ledges.hanging(test.game.player) && test.game.player.onGround());
    motion.finish();
    test.step(
        "Release Use after landing",
        () -> KeyMapping.set(test.game.options.keyUse.getKey(), false));
    test.await(
        "Remove the fixture helper",
        LedgeClientCase.server(
            test,
            p -> {
              NeoForge.EVENT_BUS.unregister(keepHolding);
              removePeer(p);
              return true;
            }));
  }

  ServerPlayer addPeer(ServerPlayer climber, Vec3 place, float yaw) {
    var server = climber.server;
    var level = climber.serverLevel();
    var info = ClientInformation.createDefault();
    helper =
        new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "LedgeHelper"), info);
    var connection =
        new Connection(PacketFlow.SERVERBOUND) {
          @Override
          public boolean isMemoryConnection() {
            return true;
          }

          @Override
          public void send(
              Packet<?> packet, @Nullable PacketSendListener listener, boolean flush) {}
        };
    channel = new EmbeddedChannel(connection);
    var id = new LedgeNetwork.Input(false, false, 0, false, 0, 0).type().id();
    ChannelAttributes.setConnectionType(connection, ConnectionType.NEOFORGE);
    ChannelAttributes.setPayloadSetup(
        connection,
        new NetworkPayloadSetup(
            Map.of(ConnectionProtocol.PLAY, Map.of(id, new NetworkChannel(id, "2")))));
    var cookie =
        new CommonListenerCookie(helper.getGameProfile(), 0, info, false, ConnectionType.NEOFORGE);
    new ServerGamePacketListenerImpl(server, connection, helper, cookie) {
      @Override
      public void send(Packet<?> packet, @Nullable PacketSendListener callback) {}
    };
    helper.absMoveTo(place.x, place.y, place.z, yaw, 0);
    climber.connection.send(
        ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(helper)));
    // New players receive the field guide in the first free hotbar slot.
    helper.getInventory().selected = 8;
    level.addNewPlayer(helper);
    helper.setGameMode(GameType.SURVIVAL);
    StaminaReserve.get(helper).setDepleted(false);
    StaminaReserve.get(helper).setStamina(800);
    if (!helper.getMainHandItem().isEmpty() || !helper.getOffhandItem().isEmpty())
      throw new AssertionError("Helper needs both hands free");
    return helper;
  }

  void removePeer(ServerPlayer climber) {
    helper.serverLevel().removePlayerImmediately(helper, Entity.RemovalReason.DISCARDED);
    climber.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(helper.getUUID())));
    helper.getTextFilter().leave();
    helper.getAdvancements().stopListening();
    channel.finishAndReleaseAll();
  }

  private boolean join(ServerPlayer climber) {
    var place = climber.position().add(0, climber.getBbHeight() * .96, .78);
    addPeer(climber, place, 180);
    helper.setOnGround(true);
    helper.setShiftKeyDown(true);
    var request = new LedgeNetwork.Input(false, true, 0, true, climber.getId(), 0);
    keepHolding =
        event -> {
          if (event.getServer() == climber.server && !helper.isRemoved()) {
            var direction =
                climber
                    .position()
                    .add(0, climber.getBbHeight() - .03, 0)
                    .subtract(helper.getEyePosition());
            helper.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
            helper.setXRot(
                (float) Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance())));
            helper.connection.handleCustomPayload(
                new ServerboundCustomPayloadPacket(request.stamped(++sequence)));
          }
        };
    NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, keepHolding);
    return true;
  }
}
