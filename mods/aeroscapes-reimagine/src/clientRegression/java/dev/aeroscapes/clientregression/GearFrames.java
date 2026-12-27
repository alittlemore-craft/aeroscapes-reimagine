package dev.aeroscapes.clientregression;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Preserve real playback times even when the software renderer skips frames. */
final class GearFrames implements Consumer<RenderFrameEvent.Post> {
  private final ClientTest test;
  private final String name;
  private final List<String> files = new ArrayList<>();
  private final AtomicInteger saved = new AtomicInteger();
  private long start;
  private long previous = -50_000;

  GearFrames(ClientTest test, String name) {
    this.test = test;
    this.name = name;
    test.step(
        "Record " + name,
        () -> {
          start = System.nanoTime();
          NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, this);
        });
  }

  @Override
  public void accept(RenderFrameEvent.Post event) {
    long micros = (System.nanoTime() - start) / 1000;
    if (micros - previous < 50_000 || files.size() - saved.get() >= 4 || files.size() >= 900)
      return;
    previous = micros;
    String file = "gear-" + name + "-" + micros + ".png";
    files.add(file);
    Screenshot.grab(
        test.game.gameDirectory,
        file,
        test.game.getMainRenderTarget(),
        result -> saved.incrementAndGet());
  }

  void finish() {
    test.step(
        "Stop recording " + name,
        () -> {
          NeoForge.EVENT_BUS.unregister(this);
          ClientTest.require(!files.isEmpty(), "No rendered frames for " + name);
        });
    test.await(
        "Save " + name,
        30,
        () -> {
          if (saved.get() != files.size()) return false;
          var path = test.game.gameDirectory.toPath().resolve("screenshots");
          return files.stream().allMatch(file -> Files.isRegularFile(path.resolve(file)));
        });
  }
}
