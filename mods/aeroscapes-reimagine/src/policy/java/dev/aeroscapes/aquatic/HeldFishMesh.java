package dev.aeroscapes.aquatic;

import static io.github.alittlemorecraft.held_models.EquipmentArtwork.PROFILE_GRID;
import static io.github.alittlemorecraft.held_models.EquipmentArtwork.PROFILE_MAX;
import static io.github.alittlemorecraft.held_models.EquipmentArtwork.PROFILE_MIN;

import com.google.gson.JsonObject;
import dev.aeroscapes.aquatic.EquipmentObjMesh.P;
import io.github.alittlemorecraft.held_models.EquipmentStyle;
import java.io.IOException;
import java.util.List;

/** A continuous painted body on the rotated icon's original half-unit grid. */
final class HeldFishMesh {
  static final List<String> ITEMS =
      NativeEquipmentModels.designs().entrySet().stream()
          .filter(entry -> entry.getValue() == EquipmentStyle.FISH)
          .map(java.util.Map.Entry::getKey)
          .toList();

  private HeldFishMesh() {}

  static void build(EquipmentObjMesh mesh, String material, JsonObject model) throws IOException {
    boolean[][] mask = EquipmentSculpture.silhouette(model, 0);
    // Bridge diagonal-only contacts (one notch on the blazing swordfish's bill).
    for (int row = 1; row < PROFILE_GRID; row++)
      for (int col = 1; col < PROFILE_GRID; col++) {
        boolean left = mask[row][col - 1], right = mask[row][col];
        if (left != right && left == mask[row - 1][col] && right == mask[row - 1][col - 1])
          mask[row][left ? col : col - 1] = true;
      }

    for (int row = 0; row < PROFILE_GRID; row++) {
      for (int col = 0; col < PROFILE_GRID; col++) {
        if (!mask[row][col]) continue;
        double x = PROFILE_MIN + col * .5;
        double y = PROFILE_MAX - row * .5;
        P[] front = panel(x, y, 1), back = panel(x, y, -1);
        for (int direction : new int[] {1, -1}) {
          P[] side = direction == 1 ? front : back;
          P normal = new P(0, 0, direction);
          surface(mesh, material, normal, side[0], side[1], side[2], side[2]);
          surface(mesh, material, normal, side[0], side[2], side[3], side[3]);
        }
        if (row == 0 || !mask[row - 1][col]) rim(mesh, material, front, back, 0, 0, 1);
        if (col + 1 == PROFILE_GRID || !mask[row][col + 1])
          rim(mesh, material, front, back, 1, 1, 0);
        if (row + 1 == PROFILE_GRID || !mask[row + 1][col])
          rim(mesh, material, front, back, 2, 0, -1);
        if (col == 0 || !mask[row][col - 1]) rim(mesh, material, front, back, 3, -1, 0);
      }
    }
  }

  private static P[] panel(double x, double y, int side) {
    return new P[] {
      point(x, y, side), point(x + .5, y, side),
      point(x + .5, y - .5, side), point(x, y - .5, side)
    };
  }

  private static P point(double x, double y, int side) {
    double along = y + 8 * Math.sqrt(2) - 8;
    double cross = Math.max(0, 1 - Math.pow((x - 8.25) / 2.15, 2));
    double taper = Math.max(0, 1 - Math.pow((along - 10.5) / 5.9, 2));
    double radius = .175 + 1.8 * Math.pow(cross * taper, 1.12);
    return new P(x, y, 8 + side * radius);
  }

  private static void rim(
      EquipmentObjMesh mesh, String material, P[] front, P[] back, int edge, int dx, int dy) {
    int end = (edge + 1) % 4;
    surface(mesh, material, new P(dx, dy, 0), back[edge], back[end], front[end], front[edge]);
  }

  private static void surface(EquipmentObjMesh mesh, String material, P normal, P... vertices) {
    double[][] uv = new double[4][2];
    for (int i = 0; i < 4; i++) {
      P point = vertices[i];
      double inset = i < 2 ? .055 : .085;
      uv[i][0] = (6 + point.x() / 2 - normal.x() * inset) / 16;
      uv[i][1] = ((PROFILE_MAX - point.y()) / 2 + normal.y() * inset) / 16;
    }
    mesh.quad(material, vertices, normal, uv);
  }
}
