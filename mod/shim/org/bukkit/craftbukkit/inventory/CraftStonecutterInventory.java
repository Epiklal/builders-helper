package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.StonecutterInventory;

public final class CraftStonecutterInventory extends CraftContainerInventory implements StonecutterInventory {
    public CraftStonecutterInventory(Container container) { super(container); }

    @Override public ItemStack getInputItem() { return getItem(0); }
}
