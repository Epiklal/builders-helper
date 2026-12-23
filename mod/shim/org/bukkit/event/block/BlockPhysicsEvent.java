package org.bukkit.event.block;

import java.util.function.Supplier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.CancellableEvent;

public class BlockPhysicsEvent extends CancellableEvent {
    private Block block;
    private BlockData changedBlockData;
    private Supplier<BlockData> changedLazy;
    private Block sourceBlock;

    public BlockPhysicsEvent(Block block, BlockData changedBlockData, Block sourceBlock) {
        this.block = block;
        this.changedBlockData = changedBlockData;
        this.sourceBlock = sourceBlock;
    }

    /** BlockData erst bei Bedarf bauen (Proxy), das Event kommt bei jeder Nachbar-Aenderung. */
    public BlockPhysicsEvent(Block block, Supplier<BlockData> changedBlockData, Block sourceBlock) {
        this.block = block;
        this.changedLazy = changedBlockData;
        this.sourceBlock = sourceBlock;
    }

    public Block getBlock() { return block; }

    public BlockData getChangedBlockData() {
        if (changedBlockData == null && changedLazy != null) {
            changedBlockData = changedLazy.get();
            changedLazy = null;
        }
        return changedBlockData;
    }

    public Block getSourceBlock() { return sourceBlock; }
}
