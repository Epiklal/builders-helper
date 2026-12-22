package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.mixin.access.ItemDisplayAccess;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import org.bukkit.inventory.ItemStack;

public final class CraftItemDisplay extends CraftDisplay implements org.bukkit.entity.ItemDisplay {
    CraftItemDisplay(Display.ItemDisplay e) { super(e); }

    @Override public ItemStack getItemStack() { return ItemStack.copyOf(((ItemDisplayAccess) entity).bauhilfe$getItemStack()); }
    @Override public void setItemStack(ItemStack item) {
        ((ItemDisplayAccess) entity).bauhilfe$setItemStack(item == null ? net.minecraft.world.item.ItemStack.EMPTY : item.handle().copy());
    }

    @Override public void setItemDisplayTransform(ItemDisplayTransform t) {
        ((ItemDisplayAccess) entity).bauhilfe$setItemTransform(ItemDisplayContext.values()[t.ordinal()]);
    }
}
