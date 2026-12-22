package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Inventar ueber einem Vanilla-Container (Crafter, Haendler, ...). */
public class CraftContainerInventory implements Inventory {
    protected final Container container;

    public CraftContainerInventory(Container container) { this.container = container; }

    @Override public int getSize() { return container.getContainerSize(); }
    @Override public ItemStack getItem(int i) { return ItemStack.mirror(container.getItem(i)); }
    @Override public void setItem(int i, ItemStack item) { container.setItem(i, item == null ? net.minecraft.world.item.ItemStack.EMPTY : item.handle().copy()); }

    @Override public ItemStack[] getContents() {
        ItemStack[] out = new ItemStack[getSize()];
        for (int i = 0; i < out.length; i++) out[i] = getItem(i);
        return out;
    }
}
