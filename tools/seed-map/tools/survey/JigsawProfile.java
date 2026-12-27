package dev.aeroscapes.seedmap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.ListPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Geometry and placement predicates of the effective, post-modification Jigsaw graph. */
final class JigsawProfile {
  private final ServerLevel level;
  private final RegistryOps<JsonElement> ops;
  private final PrintWriter out;
  private final PrintWriter audit;
  private final TreeSet<String> pending = new TreeSet<>();
  private final Set<String> visited = new HashSet<>();
  private final Set<String> templates = new HashSet<>();
  private final Set<String> aliases = new HashSet<>();
  private final Map<BlockState, Byte> flags = new IdentityHashMap<>();
  private final Map<String, BlockState> finals = new HashMap<>();
  private int lists;

  private JigsawProfile(ServerLevel level, PrintWriter out, PrintWriter audit) {
    this.level = level;
    this.out = out;
    this.audit = audit;
    this.ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
  }

  static void export(ServerLevel level, Path directory) throws IOException {
    try (var out = new PrintWriter(Files.newBufferedWriter(directory.resolve("jigsaw.tsv")));
        var audit =
            new PrintWriter(Files.newBufferedWriter(directory.resolve("jigsaw-audit.tsv")))) {
      new JigsawProfile(level, out, audit).run();
      if (out.checkError() || audit.checkError())
        throw new IOException("Jigsaw profile write failed");
    }
  }

  private void run() {
    for (var holder : level.getChunkSource().getGeneratorState().possibleStructureSets()) {
      String key = holder.unwrapKey().orElseThrow().location().toString();
      // These two sets already have dedicated Rust placement models.
      if (key.equals("philipsruins:ancient_dungeon") || key.equals("hybrid_aquatic:whale_falls"))
        continue;
      var roots = new ArrayList<JsonObject>();
      for (var member : holder.value().structures()) {
        var object =
            Structure.DIRECT_CODEC
                .encodeStart(ops, member.structure().value())
                .getOrThrow()
                .getAsJsonObject();
        while (object.has("delegate")) object = object.getAsJsonObject("delegate");
        if (!object.get("type").getAsString().equals("minecraft:jigsaw")) {
          roots.clear();
          break;
        }
        roots.add(object);
      }
      if (roots.isEmpty()) continue;
      out.println("set\t" + key);
      for (var root : roots) {
        enqueue(root.get("start_pool").getAsString());
        if (root.has("pool_aliases")) collectAliases(root.get("pool_aliases"));
      }
    }
    while (!pending.isEmpty()) {
      String pool = pending.pollFirst();
      visited.add(pool);
      writePool(pool);
    }
  }

  private void collectAliases(JsonElement value) {
    if (value.isJsonArray()) {
      for (var child : value.getAsJsonArray()) collectAliases(child);
    } else if (value.isJsonObject()) {
      var o = value.getAsJsonObject();
      if (o.has("alias"))
        aliases.add(ResourceLocation.parse(o.get("alias").getAsString()).toString());
      if (o.has("target")) enqueue(o.get("target").getAsString());
      if (o.has("data") && o.get("data").isJsonPrimitive()) enqueue(o.get("data").getAsString());
      for (var e : o.entrySet()) collectAliases(e.getValue());
    }
  }

  private void enqueue(String key) {
    var name = ResourceLocation.parse(key).toString();
    if (!visited.contains(name)) pending.add(name);
  }

  private static final class Ticket extends LegacyRandomSource {
    private final int slot;

    Ticket(int slot) {
      super(0);
      this.slot = slot;
    }

    @Override
    public int nextInt(int bound) {
      if (slot >= bound) throw new IllegalStateException("Invalid pool slot " + slot);
      return slot;
    }
  }

  private void writePool(String id) {
    var pool =
        level
            .registryAccess()
            .registryOrThrow(Registries.TEMPLATE_POOL)
            .get(ResourceLocation.parse(id));
    if (pool == null) {
      if (!aliases.contains(id)) audit.println("absent_pool\t" + id);
      return;
    }
    String fallback = pool.getFallback().unwrapKey().orElseThrow().location().toString();
    enqueue(fallback);
    out.println("pool\t" + id + "\t" + fallback);
    // The codec exposes raw entries, while slot selection resolves modded runtime variants.
    var json =
        StructureTemplatePool.DIRECT_CODEC.encodeStart(ops, pool).getOrThrow().getAsJsonObject();
    int slot = 0;
    for (var item : json.getAsJsonArray("elements")) {
      var record = item.getAsJsonObject();
      var element = record.getAsJsonObject("element");
      var instance = pool.getRandomTemplate(new Ticket(slot));
      int weight = record.get("weight").getAsInt();
      slot += weight;
      int priority = 0;
      if (element.has("delegate")) {
        priority = element.has("forced_count") ? 1 : 0;
        var constraints = element.deepCopy();
        constraints.remove("delegate");
        audit.println("delegate\t" + id + "\t" + slot + "\t" + constraints);
        element = element.getAsJsonObject("delegate");
      }
      String kind;
      String name;
      if (instance instanceof EmptyPoolElement) {
        name = "seed_map:empty";
        kind = "empty";
        point(name, false);
      } else if (instance instanceof FeaturePoolElement
          || type(element).equals("minecraft:feature_pool_element")) {
        name = "seed_map:feature";
        kind = "feature";
        point(name, true);
      } else if (instance instanceof ListPoolElement
          || type(element).equals("minecraft:list_pool_element")) {
        name = "seed_map:list/" + (lists++);
        kind = "list";
        var size = instance.getSize(level.getStructureManager(), Rotation.NONE);
        var first = element.getAsJsonArray("elements").get(0).getAsJsonObject();
        while (first.has("elements"))
          first = first.getAsJsonArray("elements").get(0).getAsJsonObject();
        var template = load(first.get("location").getAsString());
        shape(name, template, size.getX(), size.getY(), size.getZ());
      } else {
        kind = "single";
        name =
            instance instanceof SinglePoolElement single
                ? single.template.left().orElseThrow().toString()
                : ResourceLocation.parse(element.get("location").getAsString()).toString();
        if (templates.add(name)) {
          var template = load(name);
          var size = template.getSize();
          shape(name, template, size.getX(), size.getY(), size.getZ());
        }
      }
      out.println(
          "entry\t"
              + id
              + "\t"
              + weight
              + "\t"
              + name
              + "\t"
              + kind
              + "\t"
              + instance.getProjection().getSerializedName()
              + "\t"
              + instance.getGroundLevelDelta()
              + "\t"
              + priority);
    }
    if (slot != pool.size()) throw new IllegalStateException("Inconsistent pool weights " + id);
  }

  private static String type(JsonObject element) {
    return element.get("element_type").getAsString();
  }

  private StructureTemplate load(String name) {
    var id = ResourceLocation.parse(name);
    if (level.getStructureManager().get(id).isEmpty()) audit.println("missing_template\t" + name);
    return level.getStructureManager().getOrCreate(id);
  }

  private void point(String name, boolean feature) {
    if (!templates.add(name)) return;
    out.println("template\t" + name + "\t1\t1\t1");
    if (feature)
      out.println(
          "joint\t"
              + name
              + "\t0\t0\t0\tdown_south\trollable\tminecraft:bottom\tminecraft:empty"
              + "\tminecraft:empty\t0\t0");
    out.println("mask\t" + name + "\t000100");
  }

  private BlockState material(String value) {
    try {
      return BlockStateParser.parseForBlock(
              level.registryAccess().lookupOrThrow(Registries.BLOCK), value, true)
          .blockState();
    } catch (CommandSyntaxException ex) {
      throw new IllegalStateException("Invalid jigsaw material " + value, ex);
    }
  }

  private void shape(String name, StructureTemplate template, int sx, int sy, int sz) {
    out.println("template\t" + name + "\t" + sx + "\t" + sy + "\t" + sz);
    if (template.palettes.size() != 1)
      audit.println("palettes\t" + name + "\t" + template.palettes.size());
    byte[] mask = new byte[Math.multiplyExact(Math.multiplyExact(sx, sz), sy)];
    if (!template.palettes.isEmpty()) {
      for (var info : template.palettes.getFirst().blocks()) {
        var p = info.pos();
        var state = info.state();
        int bits = state.isAir() ? 0 : 128;
        if (state.is(Blocks.JIGSAW)) {
          var nbt = info.nbt();
          if (nbt == null) throw new IllegalStateException("Missing joint in " + name);
          var orientation = state.getValue(JigsawBlock.ORIENTATION).getSerializedName();
          var joint = nbt.getString("joint");
          if (!joint.equals("rollable") && !joint.equals("aligned"))
            joint =
                orientation.startsWith("up_") || orientation.startsWith("down_")
                    ? "rollable"
                    : "aligned";
          var pool = ResourceLocation.parse(nbt.getString("pool")).toString();
          enqueue(pool);
          out.println(
              "joint\t"
                  + name
                  + "\t"
                  + p.getX()
                  + "\t"
                  + p.getY()
                  + "\t"
                  + p.getZ()
                  + "\t"
                  + orientation
                  + "\t"
                  + joint
                  + "\t"
                  + nbt.getString("name")
                  + "\t"
                  + nbt.getString("target")
                  + "\t"
                  + pool
                  + "\t"
                  + nbt.getInt("selection_priority")
                  + "\t"
                  + nbt.getInt("placement_priority"));
          state = finals.computeIfAbsent(nbt.getString("final_state"), this::material);
        }
        if (state.isAir()) bits |= 64;
        else if (!state.is(Blocks.STRUCTURE_VOID) && !state.is(Blocks.STRUCTURE_BLOCK))
          bits |= 32 | flags.computeIfAbsent(state, Discoveries::flags);
        mask[p.getX() + sx * (p.getZ() + sz * p.getY())] = (byte) bits;
      }
    }
    var hex = HexFormat.of();
    var compressed = new StringBuilder();
    for (int i = 0; i < mask.length; ) {
      int end = i + 1;
      while (end < mask.length && end - i < 65535 && mask[i] == mask[end]) end++;
      compressed.append(hex.toHexDigits((short) (end - i))).append(hex.toHexDigits(mask[i]));
      i = end;
    }
    out.println("mask\t" + name + "\t" + compressed);
  }
}
