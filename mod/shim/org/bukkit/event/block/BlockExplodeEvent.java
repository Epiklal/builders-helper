package org.bukkit.event.block;

import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;

public class BlockExplodeEvent extends CancellableEvent {
    private Block block;
    private List<Block> blocks;
    private float yield;

    public BlockExplodeEvent(Block block, List<Block> blocks, float yield) {
        this.block = block;
        this.blocks = blocks;
        this.yield = yield;
    }

    public Block getBlock() { return block; }
    public List<Block> getBlocks() { return blocks; }
    public float getYield() { return yield; }
    public List<Block> blockList() { return blocks; }
    public void setYield(float y) { yield = y; }
}
