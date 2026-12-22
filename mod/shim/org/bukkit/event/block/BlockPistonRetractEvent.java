package org.bukkit.event.block;

import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.CancellableEvent;

public class BlockPistonRetractEvent extends CancellableEvent {
    private Block block;
    private List<Block> blocks;
    private BlockFace direction;

    public BlockPistonRetractEvent(Block block, List<Block> blocks, BlockFace direction) {
        this.block = block;
        this.blocks = blocks;
        this.direction = direction;
    }

    public Block getBlock() { return block; }
    public List<Block> getBlocks() { return blocks; }
    public BlockFace getDirection() { return direction; }
}
