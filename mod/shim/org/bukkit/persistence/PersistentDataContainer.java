package org.bukkit.persistence;

import java.util.Set;
import org.bukkit.NamespacedKey;

public interface PersistentDataContainer {
    <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value);
    <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type);
    boolean has(NamespacedKey key);
    <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type);
    <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C defaultValue);
    Set<NamespacedKey> getKeys();
    void remove(NamespacedKey key);
    boolean isEmpty();
}
