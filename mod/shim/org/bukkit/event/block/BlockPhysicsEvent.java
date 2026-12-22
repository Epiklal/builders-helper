package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.CancellableEvent;

public class BlockPhysicsEvent extends CancellableEvent {
    private Block block;
    private BlockData changedBlockData;
    private Block sourceBlock;

    public BlockPhysicsEvent(Block block, BlockData changedBlockData, Block sourceBlock) {
        this.block = block;
        this.changedBlockData = changedBlockData;
        this.sourceBlock = sourceBlock;
    }

    public Block getBlock() { return block; }
    public BlockData getChangedBlockData() { return changedBlockData; }
    public Block getSourceBlock() { return sourceBlock; }
}
