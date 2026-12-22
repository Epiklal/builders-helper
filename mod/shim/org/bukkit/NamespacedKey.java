package org.bukkit;

import java.util.Locale;
import org.bukkit.plugin.Plugin;

public final class NamespacedKey implements net.kyori.adventure.key.Key {
    public static final String MINECRAFT = "minecraft";
    private final String namespace;
    private final String key;

    public NamespacedKey(String namespace, String key) {
        this.namespace = namespace.toLowerCase(Locale.ROOT);
        this.key = key.toLowerCase(Locale.ROOT);
    }

    public NamespacedKey(Plugin plugin, String key) {
        this(plugin.getName().toLowerCase(Locale.ROOT), key);
    }

    public static NamespacedKey minecraft(String key) { return new NamespacedKey(MINECRAFT, key); }

    public static NamespacedKey of(net.minecraft.resources.Identifier id) { return new NamespacedKey(id.getNamespace(), id.getPath()); }

    public static NamespacedKey fromString(String s) {
        int i = s.indexOf(':');
        return i < 0 ? minecraft(s) : new NamespacedKey(s.substring(0, i), s.substring(i + 1));
    }

    public net.minecraft.resources.Identifier toIdentifier() { return net.minecraft.resources.Identifier.fromNamespaceAndPath(namespace, key); }

    public String getNamespace() { return namespace; }
    public String getKey() { return key; }
    @Override public String namespace() { return namespace; }
    @Override public String value() { return key; }
    @Override public String asString() { return namespace + ":" + key; }

    @Override public boolean equals(Object o) {
        return o instanceof NamespacedKey k && k.namespace.equals(namespace) && k.key.equals(key);
    }

    @Override public int hashCode() { return namespace.hashCode() * 31 + key.hashCode(); }
    @Override public String toString() { return asString(); }
}
