package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.mixin.access.BlockDisplayAccess;
import net.minecraft.world.entity.Display;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.block.CraftBlockData;

public final class CraftBlockDisplay extends CraftDisplay implements org.bukkit.entity.BlockDisplay {
    CraftBlockDisplay(Display.BlockDisplay e) { super(e); }

    @Override public BlockData getBlock() { return CraftBlockData.of(((BlockDisplayAccess) entity).bauhilfe$getBlockState()); }
    @Override public void setBlock(BlockData b) { ((BlockDisplayAccess) entity).bauhilfe$setBlockState(CraftBlockData.state(b)); }
}
