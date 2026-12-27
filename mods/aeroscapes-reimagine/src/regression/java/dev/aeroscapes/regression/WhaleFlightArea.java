package dev.aeroscapes.regression;

import dev.aeroscapes.sky.WhaleEncounters;
import io.github.alittlemorecraft.sky_fauna.Whales;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A loaded chunk can hold terrain without simulating flight. Keep the course ticking until tested.
 */
final class WhaleFlightArea implements AutoCloseable {
  private static final TicketType<ChunkPos> TICKET =
      TicketType.create("aeroscapes_whale_flight", Comparator.comparingLong(ChunkPos::toLong));
  private final Set<ChunkPos> chunks = new HashSet<>();
  private final ServerLevel level;
  private int waits;

  private WhaleFlightArea(ServerLevel level) {
    this.level = level;
  }

  static WhaleFlightArea previews(ServerLevel level) {
    var area = new WhaleFlightArea(level);
    var origin = level.getSharedSpawnPos();
    // The preview center is 32 blocks ahead. Clearance includes the full tail on either heading.
    area.cover(origin.getX() - 64, origin.getZ() - 104, origin.getX() + 64, origin.getZ() + 104);
    return area;
  }

  static WhaleFlightArea retreat(ServerLevel level) {
    var area = new WhaleFlightArea(level);
    var origin = level.getSharedSpawnPos();
    // The fixture faces south. Include the initial roll, 110 flight steps and steering lookahead.
    var random = RandomSource.create(42);
    Whales.encounterSize(random);
    double angle = WhaleEncounters.angle(random.nextDouble() * Math.TAU, 0);
    for (int d = 56; d <= 72 + 48; d += 4) {
      int x = origin.getX() + (int) Math.round(Math.cos(angle) * d);
      int z = origin.getZ() + (int) Math.round(Math.sin(angle) * d);
      area.cover(x - 8, z - 8, x + 8, z + 8);
    }
    return area;
  }

  static WhaleFlightArea escort(ServerLevel level) {
    var area = new WhaleFlightArea(level);
    // The cabin starts at (66.5, 66.5). The whale begins 24 blocks astern, then
    // travels 200 blocks and draws eight blocks ahead. Cruise turns need extra room.
    area.cover(96, 40, 111, 282);
    area.cover(64, 64, 140, 150);
    return area;
  }

  private void cover(int minX, int minZ, int maxX, int maxZ) {
    for (int x = minX >> 4; x <= maxX >> 4; x++)
      for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
        var chunk = new ChunkPos(x, z);
        if (chunks.add(chunk)) level.getChunkSource().addRegionTicket(TICKET, chunk, 2, chunk);
      }
  }

  boolean ready() {
    for (var chunk : chunks) {
      BlockPos center = chunk.getMiddleBlockPosition(0);
      if (!level.isPositionEntityTicking(center) || !level.areEntitiesLoaded(chunk.toLong())) {
        if (++waits <= 600) return false;
        close();
        throw new IllegalStateException("Whale course did not start ticking at " + chunk);
      }
    }
    return true;
  }

  void whenReady(Runnable task, Runnable after) {
    Consumer<ServerTickEvent.Post> listener =
        new Consumer<>() {
          @Override
          public void accept(ServerTickEvent.Post event) {
            if (!ready()) return;
            NeoForge.EVENT_BUS.unregister(this);
            try {
              task.run();
            } finally {
              close();
            }
            after.run();
          }
        };
    NeoForge.EVENT_BUS.addListener(listener);
  }

  @Override
  public void close() {
    for (var chunk : chunks) level.getChunkSource().removeRegionTicket(TICKET, chunk, 2, chunk);
    chunks.clear();
  }
}
