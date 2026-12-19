package dev.aeroscapes.clientregression;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.aeroscapes.testship.TestShips;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.alittlemorecraft.endurance.ledge.LedgeClient;
import io.github.alittlemorecraft.endurance.ledge.LedgeNetwork;
import io.github.alittlemorecraft.endurance.ledge.Ledges;
import io.github.alittlemorecraft.endurance.movement.StaminaReserve;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

final class MovingDeckLedgeCase {
  private final ClientTest test;
  private UUID shipId;
  private final DeckDrive drive = new DeckDrive();

  private MovingDeckLedgeCase(ClientTest test) {
    this.test = test;
  }

  static void add(ClientTest test) {
    new MovingDeckLedgeCase(test).schedule();
  }

  private void schedule() {
    test.fixture("moving-ship");
    test.await(
        "Prepare the test airfield",
        120,
        LedgeClientCase.server(
            test,
            p -> {
              var level = p.serverLevel();
              for (int x = 0; x <= 2; x++)
                for (int z = -1; z <= 1; z++) {
                  level.getChunk(x, z);
                  level.setChunkForced(x, z, true);
                }
              for (var pos : BlockPos.betweenClosed(13, 82, -13, 32, 116, 15))
                if (!level.isEmptyBlock(pos))
                  level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
              p.stopRiding();
              p.setGameMode(GameType.SURVIVAL);
              for (int y = 63; y <= 66; y++)
                level.setBlockAndUpdate(
                    new BlockPos(2, y, 2),
                    (y == 63 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
              p.teleportTo(level, 2.5, 64, 2.5, -90, 0);
              return true;
            }));
    test.await(
        "Assemble a real Sable ship with a flat bow",
        90,
        LedgeClientCase.server(
            test,
            p -> {
              if (!p.onGround() || !p.blockPosition().equals(new BlockPos(2, 64, 2))) return false;
              try {
                var ship = TestShips.spawn(p);
                shipId = ship.getUniqueId();
                var plot = ship.getPlot();
                var center = plot.getCenterBlock();
                // The ship schematic stops in the center chunk. The bow crosses its north edge.
                for (int z = -4; z >= -11; z--)
                  for (int x = -2; x <= 2; x++) {
                    var pos = center.offset(x, 0, z);
                    var chunk = new ChunkPos(pos);
                    if (plot.getChunk(plot.toLocal(chunk)) == null) plot.newEmptyChunk(chunk);
                    if (p.serverLevel().isEmptyBlock(pos))
                      p.serverLevel()
                          .setBlockAndUpdate(pos, Blocks.SPRUCE_PLANKS.defaultBlockState());
                    ClientTest.require(
                        plot.getChunk(plot.toLocal(chunk))
                            .getBlockState(pos)
                            .is(Blocks.SPRUCE_PLANKS),
                        "Cannot build the full bow at " + pos.subtract(center));
                  }
                ship.updateBoundingBox();
                ship.forceUpdateGlobalBounds();
                drive.ship = ship;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, drive);
                return true;
              } catch (CommandSyntaxException e) {
                throw new IllegalStateException(e);
              }
            }));
    test.await(
        "The client tracks the bow and pilot",
        90,
        () -> {
          var ship = clientShip();
          if (ship == null || !ship.isFinalized() || !test.game.player.isPassenger()) return false;
          var plot = ship.getPlot();
          var lip = plot.getCenterBlock().offset(0, 0, -11);
          var chunk = plot.getChunk(plot.toLocal(new ChunkPos(lip)));
          return chunk != null && chunk.getBlockState(lip).is(Blocks.SPRUCE_PLANKS);
        });
    test.await(
        "Leave the seat",
        LedgeClientCase.server(
            test,
            p -> {
              p.stopRiding();
              return true;
            }));
    test.await("Begin an unmounted approach", () -> !test.game.player.isPassenger());
    LedgeClientCase.waitForInput(test);
    test.step(
        "Face the bow in first person",
        () -> test.game.options.setCameraType(CameraType.FIRST_PERSON));
    fastApproach();
    trial("rest", 0, 0);
    trial("translation", 2, 0);
    trial("rescue", 1.5, .17);
    bowWall(true);
    trial("wall", -1.5, .17);
    bowWall(false);
    trial("turn", 0, .17);
    test.step("Stop the ship drive", () -> NeoForge.EVENT_BUS.unregister(drive));
  }

  private void bowWall(boolean installed) {
    var block = installed ? Blocks.STONE_BRICK_WALL : Blocks.AIR;
    test.await(
        "Set the moving bow rail to " + block,
        LedgeClientCase.server(
            test,
            p -> {
              var ship = serverShip(p);
              var center = ship.getPlot().getCenterBlock();
              for (int x = -2; x <= 2; x++) {
                var pos = center.offset(x, 1, -11);
                ClientTest.require(
                    p.serverLevel()
                        .getBlockState(pos)
                        .is(installed ? Blocks.AIR : Blocks.STONE_BRICK_WALL),
                    "Unexpected block on the bow at " + pos);
                p.serverLevel().setBlockAndUpdate(pos, block.defaultBlockState());
              }
              ship.updateBoundingBox();
              ship.forceUpdateGlobalBounds();
              return true;
            }));
    test.await(
        "Track the bow rail change on the client",
        () -> {
          var plot = clientShip().getPlot();
          for (int x = -2; x <= 2; x++) {
            var pos = plot.getCenterBlock().offset(x, 1, -11);
            var chunk = plot.getChunk(plot.toLocal(new ChunkPos(pos)));
            if (chunk == null || !chunk.getBlockState(pos).is(block)) return false;
          }
          return true;
        });
  }

  // The added planks outweigh the standard airship's spare lift. Keep the test rig
  // level using only Sable velocities and measure the resulting poses on the moving ship.
  private static final class DeckDrive implements Consumer<ServerTickEvent.Pre> {
    private ServerSubLevel ship;
    private Vec3 velocity = Vec3.ZERO;
    private double spin;
    private boolean fast;

    @Override
    public void accept(ServerTickEvent.Pre event) {
      if (ship.isRemoved()) {
        NeoForge.EVENT_BUS.unregister(this);
        return;
      }
      if (event.getServer() != ship.getLevel().getServer()) return;
      var pipeline = SubLevelContainer.getContainer(ship.getLevel()).physicsSystem().getPipeline();
      var pose = ship.logicalPose();
      var up = new Vector3d(0, 1, 0).rotate(pose.orientation());
      var linear =
          fast
              ? new Vector3d(0, 0, -20).rotate(pose.orientation())
              : new Vector3d(velocity.x, velocity.y, velocity.z);
      pipeline.resetVelocity(ship);
      pipeline.addLinearAndAngularVelocity(ship, linear, new Vector3d(-8 * up.z, spin, 8 * up.x));
    }
  }

  private void fastApproach() {
    test.await(
        "Send the bow towards a stationary climber",
        LedgeClientCase.server(
            test,
            p -> {
              drive.fast = true;
              return true;
            }));
    test.await(
        "Compare stationary and matched arrivals at one fast contact",
        LedgeClientCase.server(
            test,
            p -> {
              var ship = serverShip(p);
              var pose = ship.logicalPose();
              var contact = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()).add(.5, 1, -11);
              var hand = pose.transformPosition(contact);
              var speed = hand.subtract(ship.lastPose().transformPosition(contact));
              var outward = pose.transformPosition(contact.add(0, 0, -1)).subtract(hand);
              if (speed.dot(outward) < .75) return false;
              drive.fast = false;
              var lip = ship.getPlot().getCenterBlock().offset(0, 0, -11);
              ClientTest.require(
                  p.serverLevel().getBlockState(lip).is(Blocks.SPRUCE_PLANKS),
                  "The fast bow lost its plank");
              ClientRegression.LOG.info(
                  "Sable contact hand={} speed={} orientation={} local={} box={}",
                  hand,
                  speed,
                  pose.orientation(),
                  lip,
                  ship.getPlot().getBoundingBox());
              var feet = pose.transformPosition(contact.add(0, -p.getBbHeight() * .96, -.52));
              p.connection.teleport(feet.x, feet.y, feet.z, 0, 0);
              p.setOnGround(false);
              p.setKnownMovement(Vec3.ZERO);
              p.setDeltaMovement(Vec3.ZERO);
              var stamina = StaminaReserve.get(p);
              stamina.setDepleted(false);
              stamina.setStamina(stamina.maxStamina());
              // Use the same server catch path twice before the next physics step changes the pose.
              ClientTest.require(
                  !Ledges.fromHook(p, hand) && !Ledges.hanging(p),
                  "A fast impact caught a stationary player");
              p.setKnownMovement(speed);
              ClientTest.require(
                  Ledges.fromHook(p, hand) && Ledges.hanging(p),
                  "The same contact was not reachable at matched velocity");
              ClientRegression.LOG.info(
                  "Fast approach rejected at rest and caught at matched velocity {}", speed);
              SubLevelContainer.getContainer(p.serverLevel())
                  .physicsSystem()
                  .getPipeline()
                  .resetVelocity(ship);
              return true;
            }));
    test.await("Track the matched handhold", () -> Ledges.hanging(test.game.player));
    test.await(
        "Finish the matched pull-up",
        () -> !Ledges.hanging(test.game.player) && test.game.player.onGround());
  }

  private void trial(String name, double speed, double spin) {
    var ready = new int[1];
    test.await(
        "Set the ship motion for " + name,
        LedgeClientCase.server(
            test,
            p -> {
              drive.velocity = new Vec3(speed, 0, 0);
              drive.spin = spin;
              ready[0] = p.tickCount + 10;
              return true;
            }));
    test.await(
        "Clear any previous grip and wait for " + name,
        LedgeClientCase.server(test, p -> p.tickCount >= ready[0] && !Ledges.hanging(p)));
    test.step("Reach out before contact in " + name, () -> test.game.options.keyJump.setDown(true));
    var inputs = new int[1];
    test.await("Transmit Jump before approaching the deck", () -> ++inputs[0] >= 5);
    test.await(
        "Approach the same local point in " + name,
        LedgeClientCase.server(
            test,
            p -> {
              var ship = serverShip(p);
              var pose = ship.logicalPose();
              var local =
                  Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock())
                      .add(.5, 1 - p.getBbHeight() * .96, -11.52);
              var point = pose.transformPosition(local);
              var direction = new Vector3d(0, 0, 1).rotate(pose.orientation());
              p.connection.teleport(
                  point.x,
                  point.y,
                  point.z,
                  (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)),
                  0);
              p.setDeltaMovement(Vec3.ZERO);
              p.setOnGround(false);
              var velocity = point.subtract(ship.lastPose().transformPosition(local));
              p.setKnownMovement(velocity);
              ClientRegression.LOG.info(
                  "Sable approach {} at {} local={} motion={} orientation={}",
                  name,
                  point,
                  local,
                  velocity,
                  pose.orientation());
              var reserve = StaminaReserve.get(p);
              reserve.setDepleted(false);
              reserve.setStamina(reserve.maxStamina());
              return true;
            }));
    test.await(
        "Catch the bow in " + name,
        () -> {
          if (!Ledges.hanging(test.game.player)) return false;
          test.game.options.keyJump.setDown(false);
          return true;
        });
    var frames = new DeckFrames(name);
    var settle = new int[1];
    test.await(
        "Settle into a stationary grip in " + name,
        () -> ++settle[0] > 5 && Ledges.hanging(test.game.player));
    test.step(
        "Track the rendered bow in " + name,
        () -> {
          if (name.equals("wall")) frames.trackWall();
          NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, frames);
        });
    frames.hold(new Vec3(speed, 0, 0));
    if (name.equals("translation")) {
      frames.hold(new Vec3(-2, 0, 0));
      frames.hold(new Vec3(0, 2, 0));
      frames.hold(new Vec3(0, -2, 0));
      frames.hold(new Vec3(0, 0, 2));
      frames.hold(new Vec3(0, 0, -2));
      frames.hold(new Vec3(2, 0, 0));
    }
    if (name.equals("translation") || name.equals("turn")) observeClimbers(frames);
    test.step(
        "Traverse the bow in " + name,
        () -> {
          frames.traversing = true;
          test.game.options.keyLeft.setDown(true);
        });
    test.await(
        "Advance relative to the hull in " + name,
        LedgeClientCase.server(
            test,
            p -> {
              var ship = serverShip(p);
              var relative =
                  ship.logicalPose()
                      .transformPositionInverse(p.position())
                      .subtract(Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()));
              return Ledges.hanging(p) && relative.x > .79 && Math.abs(relative.z + 11.4) < .22;
            }));
    test.step("Stop traversing in " + name, () -> test.game.options.keyLeft.setDown(false));
    LedgeClientCase.capture(test, "ledge-deck-" + name + ".png");
    test.await("Render movement relative to the bow in " + name, frames::checkTraversal);
    if (name.equals("rescue")) {
      movingRescue();
    } else if (name.equals("turn")) {
      var motion = new ReleaseProbe();
      test.step(
          "Observe the velocity received by the climber",
          () -> {
            motion.owner = test.game.player.getId();
            test.game
                .player
                .connection
                .getConnection()
                .channel()
                .pipeline()
                .addBefore("packet_handler", "bow_release_probe", motion);
          });
      test.await(
          "Remove the supporting planks during the turn",
          LedgeClientCase.server(
              test,
              p -> {
                var ship = serverShip(p);
                var local = ship.logicalPose().transformPositionInverse(p.position());
                var center = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
                var hand = new Vec3(local.x, center.y + 1, center.z - 11);
                motion.observe(p, ship, hand);
                for (int x = -2; x <= 2; x++)
                  p.serverLevel()
                      .setBlockAndUpdate(
                          ship.getPlot().getCenterBlock().offset(x, 0, -11),
                          Blocks.AIR.defaultBlockState());
                return true;
              }));
      test.await(
          "Detach when the turning rail disappears", () -> !Ledges.hanging(test.game.player));
      var after = new int[1];
      test.await("Wait for the release packet and any repeated impulse", () -> ++after[0] > 6);
      test.step(
          "Inherit the turning bow velocity exactly once",
          () -> {
            test.game.player.connection.getConnection().channel().pipeline().remove(motion);
            motion.check();
            ClientTest.require(
                !Ledges.hanging(test.game.player), "The vanished rail recaptured the climber");
          });
    } else {
      test.step("Hold Jump to board in " + name, () -> test.game.options.keyJump.setDown(true));
      test.await(
          "Finish on the deck in " + name,
          () -> {
            if (Ledges.hanging(test.game.player)) return false;
            test.game.options.keyJump.setDown(false);
            var ship = clientShip();
            var position =
                ship.logicalPose()
                    .transformPositionInverse(test.game.player.position())
                    .subtract(Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()));
            if (name.equals("wall"))
              return position.y > .88
                  && position.y < 1.12
                  && position.z > -10
                  && test.game.player.onGround();
            return position.y > .88 && position.z > -11;
          });
    }
    test.step(
        "Check the rendered climb in " + name,
        () -> {
          NeoForge.EVENT_BUS.unregister(frames);
          frames.finish();
        });
  }

  // Compare the position actually submitted for rendering with the bow in that same frame.
  // A check against the server's logical pose cannot see jitter between movement packets.
  private final class DeckFrames implements Consumer<RenderFrameEvent.Post> {
    final String name;
    private Vec3 bow, startBow, initial, previous;
    private int count, firstFrame;
    private double worstError, crossing;
    private boolean traversing, lifting;
    private boolean changedGrip, renderedCrest;
    private final WallProbe wall = new WallProbe();

    void trackWall() {
      wall.owner = test.game.player.getId();
      test.game
          .player
          .connection
          .getConnection()
          .channel()
          .pipeline()
          .addBefore("packet_handler", "bow_wall_probe", wall);
    }

    DeckFrames(String name) {
      this.name = name;
    }

    void hold(Vec3 velocity) {
      test.await(
          "Set bow velocity " + velocity + " during " + name,
          LedgeClientCase.server(
              test,
              p -> {
                drive.velocity = velocity;
                return true;
              }));
      test.await(
          "Measure the rendered handhold during " + name + " " + velocity,
          () -> {
            ClientTest.require(
                Ledges.hanging(test.game.player), "Grip lost while measuring " + name);
            if (bow == null) return false;
            if (startBow == null) {
              startBow = bow;
              firstFrame = count;
            }
            if (count - firstFrame < 6) return false;
            var shift = bow.subtract(startBow);
            if (velocity.lengthSqr() > 0 && shift.dot(velocity.normalize()) < .35) return false;
            if (name.equals("turn") && shift.horizontalDistance() < .35) return false;
            ClientRegression.LOG.info(
                "Sable {} velocity={} bow shift={} frames={} max grip error={}",
                name,
                velocity,
                shift,
                count - firstFrame,
                worstError);
            startBow = null;
            checkDrift();
            return true;
          });
    }

    @Override
    public void accept(RenderFrameEvent.Post event) {
      var camera = test.game.gameRenderer.getMainCamera();
      var player = test.game.player;
      if (player == null
          || camera.isDetached()
          || camera.getEntity() != player
          || !Ledges.hanging(player)) return;
      var ship = clientShip();
      if (ship == null) return;
      var pose = ship.renderPose(camera.getPartialTickTime());
      var origin = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock()).add(.5, 1, -11);
      bow = pose.transformPosition(origin);
      Vec3 feet = camera.getPosition().subtract(0, player.getEyeHeight(), 0);
      var local = pose.transformPositionInverse(feet).subtract(origin);
      // The radius of the player's world-aligned box in deck coordinates changes on a turn.
      var axis = pose.orientation().transformInverse(new Vector3d(1, 0, 0));
      double radius = player.getBbWidth() * .5 * (Math.abs(axis.x) + Math.abs(axis.z)) + .025;
      var error = local.add(0, player.getBbHeight() * .96, radius);
      count++;
      if (initial == null) initial = previous = error;
      double lateral =
          traversing ? Math.max(0, previous.x - error.x) : Math.abs(error.x - initial.x);
      if (lifting && name.equals("rescue")) {
        // The helper occupies the direct exit. Only the final crossing can step
        // sideways. Track the camera against that path, including between packets.
        var path = LedgeClient.pose(player, camera.getPartialTickTime());
        if (path != null && path.motion() == LedgeNetwork.Motion.ASSIST) {
          double aim = pose.transformPositionInverse(path.feet()).x - origin.x;
          double edge = pose.transformPositionInverse(path.hand()).x - origin.x;
          double shift = aim - edge;
          lateral = Math.abs(error.x - aim);
          double stepError = Math.abs(crossing) - Math.abs(shift);
          if (shift * crossing < 0 || path.animationTick() <= 8) stepError = Math.abs(shift);
          lateral = Math.max(lateral, Math.max(stepError, Math.abs(shift) - 1));
          crossing = shift;
        }
      }
      double vertical = lifting ? Math.max(0, previous.y - error.y) : Math.abs(error.y);
      if (lifting && name.equals("wall")) {
        var path = LedgeClient.pose(player, camera.getPartialTickTime());
        if (path != null && path.motion() == LedgeNetwork.Motion.BARRIER) {
          var hand = pose.transformPositionInverse(path.hand()).subtract(origin);
          var base = pose.transformPositionInverse(path.feet()).subtract(origin);
          changedGrip |= hand.y > .98;
          if (base.z > .2 && base.z < .8) {
            ClientTest.require(base.y >= 1.49, "Climber passed through the moving wall");
          }
          renderedCrest |= base.y >= 1.49 && base.z > 0;
          // On the far side the player descends. Measure drift against that moving target.
          if (base.z > 1 && path.animationTick() >= 13) {
            vertical = Math.abs(local.y - base.y);
          }
        }
      }
      double depth = lifting ? Math.max(0, previous.z - error.z) : Math.abs(error.z);
      worstError = Math.max(worstError, Math.max(lateral, Math.max(vertical, depth)));
      previous = error;
    }

    private void checkDrift() {
      // Half a model texel, including interpolation of the changing clearance on a turn.
      ClientTest.require(worstError < 1. / 32, "Rendered " + name + " grip drifted " + worstError);
    }

    boolean checkTraversal() {
      checkDrift();
      if (previous.x - initial.x <= .2) return false;
      lifting = true;
      return true;
    }

    void finish() {
      ClientRegression.LOG.info(
          "Sable {} frames={} start={} end={} peak camera drift={}",
          name,
          count,
          initial,
          previous,
          worstError);
      if (name.equals("wall")) {
        test.game.player.connection.getConnection().channel().pipeline().remove(wall);
        wall.check();
        ClientTest.require(
            changedGrip && renderedCrest,
            "Missing rendered hand transfer or clearance above the wall");
      }
      checkDrift();
      if (!name.equals("turn"))
        ClientTest.require(previous.y > .5, "No rendered ascent in " + name);
    }
  }

  private void observeClimbers(DeckFrames frames) {
    var peer = new LedgeRescueCase();
    var rendered = new Climbers();
    test.await(
        "Hang a second player beside the climber",
        LedgeClientCase.server(
            test,
            p -> {
              var ship = serverShip(p);
              var center = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
              var local = center.add(-.9, 1 - p.getBbHeight() * .96, -11.52);
              var pose = ship.logicalPose();
              var point = pose.transformPosition(local);
              var remote = peer.addPeer(p, point, p.getYRot());
              remote.setOnGround(false);
              remote.setKnownMovement(point.subtract(ship.lastPose().transformPosition(local)));
              remote.connection.handleCustomPayload(
                  new ServerboundCustomPayloadPacket(
                      new LedgeNetwork.Input(true, false, 0, false, 0, 0).stamped(1)));
              Ledges.tryCatch(remote);
              ClientTest.require(Ledges.hanging(remote), "Second player could not catch the bow");
              remote.connection.handleCustomPayload(
                  new ServerboundCustomPayloadPacket(
                      new LedgeNetwork.Input(false, false, 0, false, 0, 0).stamped(2)));
              rendered.peerId = remote.getId();
              // The embedded listener does not participate in the server's socket tick loop.
              rendered.send =
                  event -> {
                    if (event.getServer() == remote.server) remote.connection.tick();
                  };
              NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, rendered.send);
              return true;
            }));
    test.step(
        "View both climbers from behind",
        () -> test.game.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    var settle = new int[1];
    test.await(
        "Observer receives the second grip",
        () -> {
          var remote = test.game.level.getEntity(rendered.peerId);
          return remote instanceof Player player && Ledges.hanging(player) && ++settle[0] > 5;
        });
    test.step(
        "Check both rendered players",
        () -> NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, rendered));
    test.await(
        "Resolve both moving poses", () -> rendered.localSamples >= 8 && rendered.peerSamples >= 8);
    test.step(
        "Confirm stable F5 and remote grips in " + frames.name,
        () -> {
          NeoForge.EVENT_BUS.unregister(rendered);
          test.game.options.setCameraType(CameraType.FIRST_PERSON);
          ClientRegression.LOG.info(
              "Sable {} F5 frames={} remote frames={} peak model drift={}",
              frames.name,
              rendered.localSamples,
              rendered.peerSamples,
              rendered.worst);
          ClientTest.require(
              rendered.worst < 1. / 32,
              "Local or remote climber slipped " + rendered.worst + " blocks");
        });
    test.await(
        "Remove second climber",
        LedgeClientCase.server(
            test,
            p -> {
              NeoForge.EVENT_BUS.unregister(rendered.send);
              peer.removePeer(p);
              return true;
            }));
  }

  private final class Climbers implements Consumer<RenderPlayerEvent.Pre> {
    private int peerId, localSamples, peerSamples;
    private Vec3 localStart, peerStart;
    private double worst;
    private Consumer<ServerTickEvent.Post> send;

    @Override
    public void accept(RenderPlayerEvent.Pre event) {
      var player = event.getEntity();
      var camera = test.game.gameRenderer.getMainCamera();
      boolean local = player == test.game.player;
      if (!camera.isDetached() || !Ledges.hanging(player) || !local && player.getId() != peerId)
        return;
      var position = event.getPoseStack().last().pose();
      var feet = camera.getPosition().add(position.m30(), position.m31(), position.m32());
      var ship = clientShip();
      var pose = ship.renderPose(event.getPartialTick());
      var origin = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
      var axis = pose.orientation().transformInverse(new Vector3d(1, 0, 0));
      double radius = player.getBbWidth() * .5 * (Math.abs(axis.x) + Math.abs(axis.z)) + .025;
      var contact =
          pose.transformPositionInverse(feet)
              .subtract(origin)
              .add(0, player.getBbHeight() * .96 - 1, 11 + radius);
      double baseline;
      if (local) {
        if (localSamples++ == 0) localStart = contact;
        baseline = localStart.x;
      } else {
        if (peerSamples++ == 0) peerStart = contact;
        baseline = peerStart.x;
      }
      worst = Math.max(worst, contact.subtract(baseline, 0, 0).length());
    }
  }

  private void movingRescue() {
    var movement = new AtomicReference<Vec3>();
    var deckOnly = new AtomicBoolean();
    var paidOnDeck = new AtomicBoolean();
    var chargedTwice = new AtomicBoolean();
    var turning = new AtomicBoolean();
    // The fixture helper has no client to send walking packets. Keep its feet on a fixed plank.
    Consumer<ServerTickEvent.Pre> stand =
        event -> {
          var level = event.getServer().overworld();
          var ship = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(shipId);
          if (ship == null) return;
          for (var helper : level.players()) {
            if (!helper.getGameProfile().getName().equals("LedgeHelper")) continue;
            var center = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
            var place = ship.logicalPose().transformPosition(center.add(1.1, 1, -10.5));
            helper.setPos(place);
            var plank = ship.getPlot().getCenterBlock().offset(1, 0, -11);
            var plankState = level.getBlockState(plank);
            boolean supported =
                plankState.is(Blocks.SPRUCE_PLANKS)
                    && !plankState.getCollisionShape(level, plank).isEmpty();
            helper.setOnGround(supported);
            boolean noTerrain = level.noCollision(helper, helper.getBoundingBox().move(0, -.08, 0));
            if (supported && noTerrain) {
              if (deckOnly.compareAndSet(false, true))
                ClientRegression.LOG.info("Deck-only footing on ship {} at {}", shipId, plank);
              if (Ledges.cost(helper) > 0) {
                paidOnDeck.set(true);
                var bowVelocity =
                    place.subtract(ship.lastPose().transformPosition(center.add(1.1, 1, -10.5)));
                var centerVelocity =
                    ship.logicalPose()
                        .transformPosition(center)
                        .subtract(ship.lastPose().transformPosition(center));
                if (bowVelocity.subtract(centerVelocity).horizontalDistance() > .01)
                  turning.set(true);
              }
            }
            if (movement.get() == null) movement.set(place);
            for (var climber : level.players()) {
              if (!Ledges.hanging(climber)) continue;
              if (Ledges.cost(helper) > 0 && Ledges.cost(climber) > 0) chargedTwice.set(true);
              var direction =
                  climber
                      .position()
                      .add(0, climber.getBbHeight() - .03, 0)
                      .subtract(helper.getEyePosition());
              helper.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
              helper.setXRot(
                  (float) Math.toDegrees(Math.atan2(-direction.y, direction.horizontalDistance())));
            }
          }
        };
    test.step(
        "Keep the partner on a moving plank",
        () ->
            NeoForge.EVENT_BUS.addListener(
                EventPriority.HIGHEST, ServerTickEvent.Pre.class, stand));
    new LedgeRescueCase().assist(test, "ledge-deck-offer.png");
    test.step(
        "Stop simulated walking on the moving deck", () -> NeoForge.EVENT_BUS.unregister(stand));
    test.check("A real plank supplied support while the terrain query missed", deckOnly::get);
    test.check("The partner paid for the lift with only the deck underfoot", paidOnDeck::get);
    test.check("The bow was turning while the partner lifted", turning::get);
    test.check("No lift tick charged both players", () -> !chargedTwice.get());
    int[] checks = {0};
    test.await(
        "The rescue ended on the moving bow",
        LedgeClientCase.server(
            test,
            player -> {
              var ship = serverShip(player);
              var center = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
              var relative =
                  ship.logicalPose().transformPositionInverse(player.position()).subtract(center);
              var plank = ship.logicalPose().transformPosition(center.add(1.1, 1, -10.5));
              if (movement.get() != null && checks[0]++ % 20 == 0)
                ClientRegression.LOG.info(
                    "Sable rescue landing {} grounded={} plank travel={}",
                    relative,
                    player.onGround(),
                    plank.subtract(movement.get()).horizontalDistance());
              return movement.get() != null
                  && plank.subtract(movement.get()).horizontalDistance() > .2
                  && Math.abs(relative.y - 1) < .22
                  && relative.z > -11
                  && relative.z < -8
                  && player.onGround()
                  && !player.isPassenger();
            }));
  }

  private abstract static class DeckProbe extends ChannelDuplexHandler {
    abstract void capture(Object message);

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
      if (message instanceof ClientboundBundlePacket bundle) {
        for (var packet : bundle.subPackets()) capture(packet);
      } else capture(message);
      context.fireChannelRead(message);
    }
  }

  // The six-tick crossing can pass the middle of the wall between render frames.
  // Check the complete transmitted route independently of the rendered camera and limbs.
  private final class WallProbe extends DeckProbe {
    private final ConcurrentLinkedQueue<Vec3> positions = new ConcurrentLinkedQueue<>();
    private int owner;

    @Override
    void capture(Object message) {
      if (message instanceof ClientboundCustomPayloadPacket packet
          && packet.payload() instanceof LedgeNetwork.State grip
          && grip.owner() == owner
          && grip.motion() == LedgeNetwork.Motion.BARRIER
          && grip.deck() != null
          && grip.deck().ship().equals(shipId)) positions.add(grip.deck().local());
    }

    void check() {
      var origin = Vec3.atLowerCornerOf(clientShip().getPlot().getCenterBlock()).add(.5, 1, -11);
      boolean crossed = false;
      for (var feet : positions) {
        var base = feet.subtract(origin);
        if (base.z > .2 && base.z < .8) {
          ClientTest.require(base.y >= 1.49, "The transmitted path crossed the moving wall");
          crossed = true;
        }
      }
      ClientTest.require(crossed, "Missing positions over the moving wall");
    }
  }

  private static final class ReleaseProbe extends DeckProbe {
    private final ConcurrentLinkedQueue<Vec3> packets = new ConcurrentLinkedQueue<>();
    private int owner;
    private volatile Vec3 expected;
    private volatile Vec3 actual;
    private volatile Vec3 originMotion;

    void observe(ServerPlayer player, ServerSubLevel ship, Vec3 hand) {
      NeoForge.EVENT_BUS.addListener(
          EventPriority.LOWEST,
          ServerTickEvent.Pre.class,
          new Consumer<ServerTickEvent.Pre>() {
            @Override
            public void accept(ServerTickEvent.Pre event) {
              if (event.getServer() != player.server) return;
              NeoForge.EVENT_BUS.unregister(this);
              var origin = Vec3.atLowerCornerOf(ship.getPlot().getCenterBlock());
              originMotion =
                  ship.logicalPose()
                      .transformPosition(origin)
                      .subtract(ship.lastPose().transformPosition(origin));
              expected =
                  ship.logicalPose()
                      .transformPosition(hand)
                      .subtract(ship.lastPose().transformPosition(hand));
              actual = player.getDeltaMovement();
            }
          });
    }

    @Override
    void capture(Object message) {
      if (message instanceof ClientboundSetEntityMotionPacket packet && packet.getId() == owner) {
        packets.add(new Vec3(packet.getXa(), packet.getYa(), packet.getZa()));
      }
    }

    void check() {
      ClientRegression.LOG.info(
          "Bow release contact={} origin={} impulse={} client={}",
          expected,
          originMotion,
          actual,
          packets);
      ClientTest.require(
          actual != null
              && expected != null
              && expected.subtract(originMotion).horizontalDistance() > .01,
          "The bow was no longer rotating on release");
      ClientTest.require(
          actual.distanceToSqr(expected) < .000025,
          "Server impulse did not follow the contact point");
      ClientTest.require(
          packets.size() == 1 && packets.element().distanceToSqr(expected) < .000025,
          "The client did not receive exactly one contact velocity");
    }
  }

  private ServerSubLevel serverShip(ServerPlayer player) {
    return (ServerSubLevel)
        SubLevelContainer.getContainer(player.serverLevel()).getSubLevel(shipId);
  }

  private ClientSubLevel clientShip() {
    return (ClientSubLevel) SubLevelContainer.getContainer(test.game.level).getSubLevel(shipId);
  }
}
