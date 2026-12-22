package org.bukkit.event.inventory;

import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

public class FurnaceBurnEvent extends CancellableEvent {
    private Block block;
    private ItemStack fuel;
    private int burnTime;

    public FurnaceBurnEvent(Block block, ItemStack fuel, int burnTime) {
        this.block = block;
        this.fuel = fuel;
        this.burnTime = burnTime;
    }

    public Block getBlock() { return block; }
    public ItemStack getFuel() { return fuel; }
    public int getBurnTime() { return burnTime; }
}
