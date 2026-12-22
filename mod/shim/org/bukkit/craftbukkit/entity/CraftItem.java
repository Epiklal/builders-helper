package org.bukkit.craftbukkit.entity;

import net.minecraft.world.entity.item.ItemEntity;
import org.bukkit.inventory.ItemStack;

public final class CraftItem extends CraftEntity implements org.bukkit.entity.Item {
    CraftItem(ItemEntity e) { super(e); }

    @Override public ItemStack getItemStack() { return ItemStack.mirror(((ItemEntity) entity).getItem()); }
}
