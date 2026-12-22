package org.bukkit.entity;

/** Duenne Huelle um den Vanilla-Typ (BauHilfe vergleicht und loggt ihn nur). */
public final class EntityType {
    private final net.minecraft.world.entity.EntityType<?> type;

    public EntityType(net.minecraft.world.entity.EntityType<?> type) { this.type = type; }

    public String name() {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath().toUpperCase(java.util.Locale.ROOT);
    }

    @Override public boolean equals(Object o) { return o instanceof EntityType t && t.type == type; }
    @Override public int hashCode() { return type.hashCode(); }
    @Override public String toString() { return name(); }
}
