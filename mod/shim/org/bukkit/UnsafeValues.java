package org.bukkit;

import org.bukkit.entity.Entity;

public interface UnsafeValues {
    byte[] serializeEntity(Entity entity);
    Entity deserializeEntity(byte[] data, World world, boolean preserveUUID);
}
