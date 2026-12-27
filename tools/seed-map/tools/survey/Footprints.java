package io.github.alittlemorecraft.sky_fauna;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

// Package access keeps this offline exporter on the same footprint definitions as the pinned mod.
public final class Footprints {
  private Footprints() {}

  public static void main(String[] args) throws IOException {
    try (var output = Files.newOutputStream(Path.of("fossils.bin"))) {
      for (var shape : List.of(FossilShape.WHALE, FossilShape.RAY, FossilShape.FLYER)) {
        for (var point : shape.footprint()) {
          for (int offset : new int[] {point.getX(), point.getY(), point.getZ()}) {
            if (offset < Byte.MIN_VALUE || offset > Byte.MAX_VALUE)
              throw new IOException("Footprint exceeds signed byte range at " + point);
            output.write(offset);
          }
        }
      }
    }
  }
}
