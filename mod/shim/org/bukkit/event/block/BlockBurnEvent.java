package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;

public class BlockBurnEvent extends CancellableEvent {
    private Block block;
    private Block ignitingBlock;

    public BlockBurnEvent(Block block, Block ignitingBlock) {
        this.block = block;
        this.ignitingBlock = ignitingBlock;
    }

    public Block getBlock() { return block; }
    public Block getIgnitingBlock() { return ignitingBlock; }
}
