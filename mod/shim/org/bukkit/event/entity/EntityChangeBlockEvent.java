package org.bukkit.event.entity;

import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.event.CancellableEvent;

public class EntityChangeBlockEvent extends CancellableEvent {
    private Entity entity;
    private Block block;
    private BlockData blockData;

    public EntityChangeBlockEvent(Entity entity, Block block, BlockData blockData) {
        this.entity = entity;
        this.block = block;
        this.blockData = blockData;
    }

    public Entity getEntity() { return entity; }
    public Block getBlock() { return block; }
    public BlockData getBlockData() { return blockData; }
    public org.bukkit.Material getTo() { return blockData.getMaterial(); }
}
