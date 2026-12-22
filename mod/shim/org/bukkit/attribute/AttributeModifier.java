package org.bukkit.attribute;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlotGroup;

public class AttributeModifier {
    public enum Operation {
        ADD_NUMBER(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
        ADD_SCALAR(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
        MULTIPLY_SCALAR_1(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        final net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation vanilla;

        Operation(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation v) { vanilla = v; }

        static Operation of(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation v) {
            for (Operation o : values()) if (o.vanilla == v) return o;
            return ADD_NUMBER;
        }
    }

    private final NamespacedKey key;
    private final double amount;
    private final Operation operation;

    public AttributeModifier(NamespacedKey key, double amount, Operation operation, EquipmentSlotGroup slot) {
        this.key = key;
        this.amount = amount;
        this.operation = operation;
    }

    public NamespacedKey getKey() { return key; }
    public double getAmount() { return amount; }
    public Operation getOperation() { return operation; }

    net.minecraft.world.entity.ai.attributes.AttributeModifier toVanilla() {
        return new net.minecraft.world.entity.ai.attributes.AttributeModifier(key.toIdentifier(), amount, operation.vanilla);
    }

    static AttributeModifier of(net.minecraft.world.entity.ai.attributes.AttributeModifier m) {
        return new AttributeModifier(NamespacedKey.of(m.id()), m.amount(), Operation.of(m.operation()), EquipmentSlotGroup.ANY);
    }
}
