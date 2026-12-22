package org.bukkit.inventory;

public final class EquipmentSlotGroup {
    public static final EquipmentSlotGroup ANY = new EquipmentSlotGroup(net.minecraft.world.entity.EquipmentSlotGroup.ANY);

    public final net.minecraft.world.entity.EquipmentSlotGroup vanilla;

    private EquipmentSlotGroup(net.minecraft.world.entity.EquipmentSlotGroup v) { vanilla = v; }
}
