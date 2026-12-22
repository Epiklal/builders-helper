package org.bukkit.persistence;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.bukkit.NamespacedKey;

/** PDC auf einem CompoundTag (Schluessel "namespace:key"), wie Paper es speichert. */
public final class CraftPersistentDataContainer implements PersistentDataContainer {
    private final Supplier<CompoundTag> tag;
    private final Runnable changed;

    public CraftPersistentDataContainer(Supplier<CompoundTag> tag, Runnable changed) {
        this.tag = tag;
        this.changed = changed == null ? () -> {} : changed;
    }

    public CraftPersistentDataContainer(CompoundTag tag) { this(() -> tag, null); }

    public CompoundTag raw() { return tag.get(); }

    @Override public <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        tag.get().put(key.toString(), type.toTag(value));
        changed.run();
    }

    @Override public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) {
        Tag t = tag.get().get(key.toString());
        return t != null && t.getId() == type.tagId;
    }

    @Override public boolean has(NamespacedKey key) { return tag.get().contains(key.toString()); }

    @Override public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) {
        if (!has(key, type)) return null;
        return type.fromTag(tag.get(), key.toString());
    }

    @Override public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C def) {
        C v = get(key, type);
        return v != null ? v : def;
    }

    @Override public Set<NamespacedKey> getKeys() {
        Set<NamespacedKey> s = new LinkedHashSet<>();
        for (String k : tag.get().keySet()) if (k.indexOf(':') > 0) s.add(NamespacedKey.fromString(k));
        return s;
    }

    @Override public void remove(NamespacedKey key) {
        if (tag.get().remove(key.toString()) != null) changed.run();
    }

    @Override public boolean isEmpty() { return tag.get().isEmpty(); }
}
