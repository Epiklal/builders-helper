package org.bukkit.inventory;

import java.util.HashMap;

public interface PlayerInventory extends Inventory, EntityEquipment {
    HashMap<Integer, ItemStack> addItem(ItemStack... items);
    HashMap<Integer, ItemStack> removeItem(ItemStack... items);
    boolean containsAtLeast(ItemStack item, int amount);
    int getHeldItemSlot();
    void setHeldItemSlot(int slot);
    ItemStack getItem(EquipmentSlot slot);
    void setItem(EquipmentSlot slot, ItemStack item);
    void setItemInMainHand(ItemStack item);
    void setItemInOffHand(ItemStack item);
}
