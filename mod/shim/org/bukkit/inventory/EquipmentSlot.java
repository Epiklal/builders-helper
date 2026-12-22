package org.bukkit.inventory;

public enum EquipmentSlot {
    HAND(net.minecraft.world.entity.EquipmentSlot.MAINHAND), OFF_HAND(net.minecraft.world.entity.EquipmentSlot.OFFHAND),
    FEET(net.minecraft.world.entity.EquipmentSlot.FEET), LEGS(net.minecraft.world.entity.EquipmentSlot.LEGS),
    CHEST(net.minecraft.world.entity.EquipmentSlot.CHEST), HEAD(net.minecraft.world.entity.EquipmentSlot.HEAD),
    BODY(net.minecraft.world.entity.EquipmentSlot.BODY), SADDLE(net.minecraft.world.entity.EquipmentSlot.SADDLE);

    public final net.minecraft.world.entity.EquipmentSlot vanilla;

    EquipmentSlot(net.minecraft.world.entity.EquipmentSlot v) { vanilla = v; }

    public static EquipmentSlot of(net.minecraft.world.InteractionHand h) { return h == net.minecraft.world.InteractionHand.OFF_HAND ? OFF_HAND : HAND; }

    public net.minecraft.world.InteractionHand hand() {
        return this == OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
    }
}
