package org.bukkit.craftbukkit.block;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;

public class CraftBlockState implements BlockState {
    protected final CraftBlock block;
    protected net.minecraft.world.level.block.state.BlockState data;

    public CraftBlockState(CraftBlock block, net.minecraft.world.level.block.state.BlockState data) {
        this.block = block;
        this.data = data;
    }

    @Override public Block getBlock() { return block; }
    @Override public Material getType() { return Material.of(data.getBlock()); }
    @Override public BlockData getBlockData() { return CraftBlockData.of(data); }

    @Override public boolean update(boolean force, boolean applyPhysics) {
        if (!force && block.nms().getBlock() != data.getBlock()) return false;
        block.set(data, applyPhysics);
        return true;
    }
}
