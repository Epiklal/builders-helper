package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.MerchantInventory;

public final class CraftMerchantInventory extends CraftContainerInventory implements MerchantInventory {
    public CraftMerchantInventory(Container container) { super(container); }
}
