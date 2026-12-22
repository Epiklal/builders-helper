package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

public class BlockCookEvent extends CancellableEvent {
    private Block block;
    private ItemStack source;
    private ItemStack result;

    public BlockCookEvent(Block block, ItemStack source, ItemStack result) {
        this.block = block;
        this.source = source;
        this.result = result;
    }

    public Block getBlock() { return block; }
    public ItemStack getSource() { return source; }
    public ItemStack getResult() { return result; }
}
