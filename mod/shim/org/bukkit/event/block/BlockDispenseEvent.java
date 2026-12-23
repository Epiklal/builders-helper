package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

/** Werfer/Spender gibt ein Item aus. Abbruch: nichts passiert, das Item bleibt im Werfer. */
public class BlockDispenseEvent extends CancellableEvent {
    private final Block block;
    private final ItemStack item;

    public BlockDispenseEvent(Block block, ItemStack item) {
        this.block = block;
        this.item = item;
    }

    public Block getBlock() { return block; }
    /** Kopie eines einzelnen Items, wie bei Paper. */
    public ItemStack getItem() { return item; }
}
