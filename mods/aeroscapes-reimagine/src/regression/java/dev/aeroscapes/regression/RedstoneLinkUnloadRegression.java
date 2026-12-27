package dev.aeroscapes.regression;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/** A natural pillager airship with three redstone link frequencies across four chunks. */
final class RedstoneLinkUnloadRegression implements Consumer<ServerTickEvent.Post> {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final List<ChunkPos> CHUNKS =
      List.of(
          new ChunkPos(-835, -698),
          new ChunkPos(-834, -698),
          new ChunkPos(-835, -697),
          new ChunkPos(-834, -697));
  private final ServerLevel level;
  private List<LinkBehaviour> previous = List.of();
  private int ticks;
  private int settled;
  private int cycles;
  private boolean unloading;

  static boolean schedule(ServerStartedEvent event) {
    if (!Boolean.getBoolean("aeroscapes.regression.linkUnload")) return false;
    var level = event.getServer().overworld();
    require(level.getSeed() == 328990995504325370L, "Use the pillager airship regression seed");
    require(level.players().isEmpty(), "Use an empty disposable dedicated server");
    NeoForge.EVENT_BUS.addListener(
        ServerTickEvent.Post.class, new RedstoneLinkUnloadRegression(level));
    return true;
  }

  private RedstoneLinkUnloadRegression(ServerLevel level) {
    this.level = level;
  }

  @Override
  public void accept(ServerTickEvent.Post event) {
    if (cycles == 2 || event.getServer() != level.getServer()) return;
    require(++ticks < 1200, "Timed out on airship cycle " + cycles + ", unloading=" + unloading);
    if (ticks == 1) {
      tickets(true);
      return;
    }
    if (unloading) {
      if (previous.stream().anyMatch(link -> !link.blockEntity.isRemoved())) return;
      for (var chunk : CHUNKS) {
        if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null) return;
      }
      require(previous.stream().noneMatch(LinkBehaviour::isAlive), "Unloaded link is still live");
      if (++cycles == 2) {
        previous = List.of();
        LOGGER.info("Redstone link unload regression passed");
        return;
      }
      unloading = false;
      settled = 0;
      tickets(true);
      return;
    }
    for (var chunk : CHUNKS) {
      if (!level.isPositionEntityTicking(chunk.getMiddleBlockPosition(294))) return;
    }
    if (++settled < 20) return;
    require(previous.stream().noneMatch(LinkBehaviour::isAlive), "Stale link survived reload");
    var links =
        CHUNKS.stream()
            .flatMap(pos -> level.getChunk(pos.x, pos.z).getBlockEntities().values().stream())
            .filter(RedstoneLinkBlockEntity.class::isInstance)
            .map(RedstoneLinkBlockEntity.class::cast)
            .map(entity -> entity.getBehaviour(LinkBehaviour.TYPE))
            .toList();
    require(links.size() == 8 && links.stream().allMatch(LinkBehaviour::isAlive), "Airship links");
    var sender = link(-13345, 294, -11167);
    var receiver = link(-13341, 305, -11151);
    var otherFrequency = link(-13341, 303, -11151);
    for (int signal : List.of(15, 0)) {
      sender.transmit(signal);
      require(receiver.getReceivedSignal() == signal, "Cross-chunk signal " + signal);
      require(otherFrequency.getReceivedSignal() == 0, "Signal leaked across frequencies");
    }
    LOGGER.info("Releasing four airship chunks after signal checks, cycle {}", cycles + 1);
    previous = links;
    unloading = true;
    tickets(false);
  }

  private RedstoneLinkBlockEntity link(int x, int y, int z) {
    return (RedstoneLinkBlockEntity) level.getBlockEntity(new BlockPos(x, y, z));
  }

  private void tickets(boolean force) {
    for (var chunk : CHUNKS) {
      require(level.setChunkForced(chunk.x, chunk.z, force), "Unexpected ticket at " + chunk);
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
