package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

public class CraftEntityEquipment implements EntityEquipment {
    protected final LivingEntity entity;

    public CraftEntityEquipment(LivingEntity entity) { this.entity = entity; }

    @Override public ItemStack getBoots() { return ItemStack.mirror(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET)); }
    @Override public ItemStack getItemInMainHand() { return ItemStack.mirror(entity.getMainHandItem()); }
    @Override public ItemStack getItemInOffHand() { return ItemStack.mirror(entity.getOffhandItem()); }
}
