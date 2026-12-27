package dev.aeroscapes.seedmap;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/** Record placement predicates and connector offsets without shipping templates or block states. */
final class Discoveries {
  private final ServerLevel level;
  private final PrintWriter out;
  private final Set<String> shapes = new HashSet<>();
  private final Set<String> children = new HashSet<>();

  private Discoveries(ServerLevel level, PrintWriter out) {
    this.level = level;
    this.out = out;
  }

  static void export(ServerLevel level, Path directory) throws IOException {
    var registries = level.registryAccess();
    var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
    var set =
        registries
            .registryOrThrow(Registries.STRUCTURE_SET)
            .get(ResourceLocation.parse("aeroscapes_reimagine:surface_discoveries"));
    if (set == null) throw new IllegalStateException("Missing surface discoveries");
    try (var out = new PrintWriter(Files.newBufferedWriter(directory.resolve("discoveries.tsv")))) {
      var survey = new Discoveries(level, out);
      for (var member : set.structures()) {
        var structure = member.structure().value();
        var id = member.structure().unwrapKey().orElseThrow().location().toString();
        var json =
            Structure.DIRECT_CODEC.encodeStart(ops, structure).getOrThrow().getAsJsonObject();
        var delegate = json.getAsJsonObject("delegate");
        var pool = delegate.get(delegate.has("template") ? "template" : "start_pool").getAsString();
        var biomes =
            structure.biomes().stream()
                .map(b -> b.unwrapKey().orElseThrow().location().toString())
                .sorted()
                .collect(Collectors.joining(","));
        out.println("biomes\t" + id + "\t" + biomes);
        survey.pool(id, pool, true);
      }
      if (out.checkError()) throw new IOException("Failed to write discovery profile");
    }
  }

  // Enumerate the actual weighted roll table, including duplicates and mod substitutions.
  private static final class Ticket extends LegacyRandomSource {
    final int index;

    Ticket(int index) {
      super(0);
      this.index = index;
    }

    @Override
    public int nextInt(int bound) {
      return index;
    }
  }

  private void pool(String id, String key, boolean root) {
    var pool =
        level
            .registryAccess()
            .registryOrThrow(Registries.TEMPLATE_POOL)
            .get(ResourceLocation.parse(key));
    if (pool == null
        || pool.size() == 0
        || !pool.getFallback()
            .unwrapKey()
            .orElseThrow()
            .location()
            .toString()
            .equals("minecraft:empty"))
      throw new IllegalStateException("Unsupported discovery pool " + key);
    for (int i = 0; i < pool.size(); i++) {
      if (!(pool.getRandomTemplate(new Ticket(i)) instanceof SinglePoolElement entry))
        throw new IllegalStateException("Not a single element in " + key);
      var name = entry.template.left().orElseThrow();
      var template = level.getStructureManager().get(name).orElseThrow();
      var size = template.getSize();
      out.printf(
          "entry\t%s\t%s\t%d\t%d\t%d\t%d\t%b%n",
          id,
          name,
          size.getX(),
          size.getY(),
          size.getZ(),
          entry.getGroundLevelDelta(),
          entry.getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING);
      if (!shapes.add(name.toString())) continue;
      if (template.palettes.size() != 1)
        throw new IllegalStateException("Expected one palette in " + name);
      StringBuilder blocks = new StringBuilder();
      var hex = HexFormat.of();
      boolean joint = false;
      for (var info : template.palettes.getFirst().blocks()) {
        var state = info.state();
        var p = info.pos();
        if (state.is(Blocks.JIGSAW)) {
          var data = info.nbt();
          if (data == null) throw new IllegalStateException("Missing jigsaw state in " + name);
          // Formations uses simple placement or depth zero. Its jigsaws leave
          // final-state blocks but never select a child template in this set.
          if (!name.getNamespace().equals("formationsoverworld")) {
            var orientation = state.getValue(JigsawBlock.ORIENTATION).getSerializedName();
            var expected =
                name.getNamespace().equals("mvs")
                    ? (root ? "up_east" : "down_south")
                    : (root ? "up_west" : "down_west");
            if (joint
                || p.getY() != 0
                || !orientation.equals(expected)
                || !data.getString("joint")
                    .equals(expected.endsWith("west") ? "aligned" : "rollable"))
              throw new IllegalStateException("Unsupported discovery connector in " + name);
            joint = true;
            String child = ResourceLocation.parse(data.getString("pool")).toString();
            out.printf(
                "joint\t%s\t%d\t%d\t%s\t%s\t%s%n",
                name,
                p.getX(),
                p.getZ(),
                ResourceLocation.parse(data.getString("name")),
                ResourceLocation.parse(data.getString("target")),
                child);
            if (root && children.add(child)) pool(child, child, false);
          }
          try {
            state =
                BlockStateParser.parseForBlock(
                        level.registryAccess().lookupOrThrow(Registries.BLOCK),
                        data.getString("final_state"),
                        true)
                    .blockState();
          } catch (CommandSyntaxException e) {
            throw new IllegalStateException("Invalid jigsaw final state in " + name, e);
          }
        }
        if (state.isAir() || state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.STRUCTURE_BLOCK))
          continue;
        if ((p.getX() | p.getY() | p.getZ()) >>> 8 != 0)
          throw new IllegalStateException("Unsupported discovery size " + name);
        blocks
            .append(hex.toHexDigits((byte) p.getX()))
            .append(hex.toHexDigits((byte) p.getY()))
            .append(hex.toHexDigits((byte) p.getZ()))
            .append(hex.toHexDigits(flags(state)));
      }
      out.println("shape\t" + name + "\t" + (blocks.isEmpty() ? "-" : blocks));
    }
  }

  static byte flags(BlockState state) {
    if (!state.getFluidState().isEmpty()) return 0;
    var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    boolean floor =
        Block.isFaceFull(shape, Direction.UP)
            || state.is(Blocks.DIRT_PATH)
            || state.getBlock() instanceof StairBlock
            || state.getBlock() instanceof SlabBlock;
    boolean door = state.getBlock() instanceof DoorBlock && !state.is(Blocks.IRON_DOOR);
    boolean pass = shape.isEmpty() || state.getBlock() instanceof CarpetBlock || door;
    int facing = 0;
    if (door && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
      facing = 1 + (state.getValue(DoorBlock.FACING).get2DDataValue() + 2) % 4;
    }
    return (byte) ((floor ? 1 : 0) | (pass ? 2 : 0) | (facing << 2));
  }
}
