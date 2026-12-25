package io.papermc.paper.event.block;

import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;

/** Trichter fuellt einen Komposter. */
public class CompostItemEvent extends Event {
    private final Block block;
    private final ItemStack item;
    private boolean willRaiseLevel;

    public CompostItemEvent(Block block, ItemStack item, boolean willRaiseLevel) {
        this.block = block;
        this.item = item;
        this.willRaiseLevel = willRaiseLevel;
    }

    public Block getBlock() { return block; }
    public ItemStack getItem() { return item; }
    public boolean willRaiseLevel() { return willRaiseLevel; }
    public void setWillRaiseLevel(boolean raise) { willRaiseLevel = raise; }
}
