package org.bukkit.block;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.VoxelShape;

public interface Block {
    int getX();
    int getY();
    int getZ();
    World getWorld();
    Chunk getChunk();
    Location getLocation();
    Material getType();
    BlockData getBlockData();
    Block getRelative(int dx, int dy, int dz);
    Block getRelative(BlockFace face);
    default Block getRelative(BlockFace face, int distance) {
        return getRelative(face.getModX() * distance, face.getModY() * distance, face.getModZ() * distance);
    }
    void setType(Material type);
    void setType(Material type, boolean applyPhysics);
    void setBlockData(BlockData data);
    void setBlockData(BlockData data, boolean applyPhysics);
    BlockState getState();
    BlockState getState(boolean useSnapshot);
    boolean breakNaturally();
    float getBreakSpeed(Player player);
    VoxelShape getCollisionShape();
    boolean isBlockIndirectlyPowered();
    boolean isLiquid();
    boolean isPassable();
    boolean isReplaceable();
    boolean isEmpty();
    long getBlockKey();

    static long getBlockKey(int x, int y, int z) {
        return ((long) x & 0x7FFFFFF) | (((long) z & 0x7FFFFFF) << 27) | ((long) y << 54);
    }
}
