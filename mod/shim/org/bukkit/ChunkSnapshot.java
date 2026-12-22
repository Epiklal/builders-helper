package org.bukkit;

public interface ChunkSnapshot {
    Material getBlockType(int x, int y, int z);
    boolean isSectionEmpty(int sy);
}
