package dev.aeroscapes.sky;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** A swimming preview can unload far from the spot where the command created it. */
final class WhalePreviews extends SavedData {
  private record Removal(UUID owner, UUID whale) {}

  private final Set<Removal> pending = new HashSet<>();

  private WhalePreviews() {}

  static WhalePreviews get(MinecraftServer server) {
    return server
        .overworld()
        .getDataStorage()
        .computeIfAbsent(
            new Factory<>(WhalePreviews::new, WhalePreviews::load), "aeroscapes_removed_previews");
  }

  void retire(UUID owner, UUID whale) {
    if (pending.add(new Removal(owner, whale))) setDirty();
  }

  boolean consume(UUID owner, UUID whale) {
    if (!pending.remove(new Removal(owner, whale))) return false;
    setDirty();
    return true;
  }

  private static WhalePreviews load(CompoundTag tag, HolderLookup.Provider registries) {
    var data = new WhalePreviews();
    var entries = tag.getList("pending", Tag.TAG_COMPOUND);
    for (int i = 0; i < entries.size(); i++) {
      var entry = entries.getCompound(i);
      if (entry.hasUUID("owner") && entry.hasUUID("whale"))
        data.pending.add(new Removal(entry.getUUID("owner"), entry.getUUID("whale")));
    }
    return data;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    var entries = new ListTag();
    for (var removal : pending) {
      var entry = new CompoundTag();
      entry.putUUID("owner", removal.owner());
      entry.putUUID("whale", removal.whale());
      entries.add(entry);
    }
    tag.put("pending", entries);
    return tag;
  }
}
