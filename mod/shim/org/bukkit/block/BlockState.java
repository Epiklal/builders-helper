package org.bukkit.block;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

public interface BlockState {
    Block getBlock();
    Material getType();
    BlockData getBlockData();
    boolean update(boolean force, boolean applyPhysics);
    default boolean update(boolean force) { return update(force, true); }
    default boolean update() { return update(false, true); }
}
