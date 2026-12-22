package org.bukkit.entity;

import org.bukkit.inventory.ItemStack;

public interface ItemDisplay extends Display {
    ItemStack getItemStack();
    void setItemStack(ItemStack item);
    void setItemDisplayTransform(ItemDisplayTransform transform);

    enum ItemDisplayTransform {
        NONE, THIRDPERSON_LEFTHAND, THIRDPERSON_RIGHTHAND, FIRSTPERSON_LEFTHAND, FIRSTPERSON_RIGHTHAND, HEAD, GUI, GROUND, FIXED, ON_SHELF;
    }
}
