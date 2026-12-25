package org.bukkit;

import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;

public interface Chunk {
    int getX();
    int getZ();
    World getWorld();
    Block getBlock(int x, int y, int z);
    boolean isLoaded();
    boolean isEntitiesLoaded();
    Entity[] getEntities();
    boolean contains(BlockData data);
    ChunkSnapshot getChunkSnapshot(boolean includeMaxBlockY, boolean includeBiome, boolean includeBiomeTempRain);
    PersistentDataContainer getPersistentDataContainer();
}
