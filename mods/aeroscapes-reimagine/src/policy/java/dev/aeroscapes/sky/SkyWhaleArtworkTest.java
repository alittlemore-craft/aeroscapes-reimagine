package dev.aeroscapes.sky;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.alittlemorecraft.sky_fauna.WhaleAnatomy;
import io.github.alittlemorecraft.sky_fauna.WhaleVariant;
import io.github.alittlemorecraft.sky_fauna.client.WhaleTextureComposer;
import io.github.alittlemorecraft.sky_fauna.client.WhaleTextureComposer.Pixels;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import net.minecraft.world.phys.Vec3;

public final class SkyWhaleArtworkTest {
  private SkyWhaleArtworkTest() {}

  public static void main(String[] args) throws IOException {
    var assets = Path.of(args[0]);
    var layouts = read(assets.resolve("whales/material_layout.json"));
    var surfaces = new HashMap<String, Pixels>();
    var variantTextures = new HashSet<Integer>();
    for (var form : WhaleVariant.values()) {
      var layout = layouts.getAsJsonObject(form.id());
      var geometry = read(assets.resolve("geo/whales/" + form.id() + ".geo.json"));
      for (var texture : WhaleTextureComposer.requiredTextureIds(layout)) {
        surfaces.computeIfAbsent(
            texture,
            id -> {
              var pixels = new int[16 * 16];
              Arrays.fill(pixels, 0xFF000000 | (id.hashCode() & 0x00FFFFFF));
              return new Pixels(16, 16, pixels);
            });
      }
      var image = WhaleTextureComposer.compose(form.id(), geometry, layout, surfaces);
      require(variantTextures.add(Arrays.hashCode(image.argb())), "Identical surface for " + form);
      require(
          !WhaleAnatomy.clearance(form, Vec3.ZERO, 37, 1).isEmpty(),
          "Missing flight clearance for " + form);
    }
  }

  private static JsonObject read(Path path) throws IOException {
    try (var reader = Files.newBufferedReader(path)) {
      return JsonParser.parseReader(reader).getAsJsonObject();
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }
}
