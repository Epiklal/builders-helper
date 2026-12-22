package org.bukkit.attribute;

import net.kyori.adventure.key.Key;
import net.minecraft.resources.Identifier;

public final class AttributeInstance {
    private final net.minecraft.world.entity.ai.attributes.AttributeInstance handle;

    public AttributeInstance(net.minecraft.world.entity.ai.attributes.AttributeInstance handle) { this.handle = handle; }

    private static Identifier id(Key k) { return Identifier.fromNamespaceAndPath(k.namespace(), k.value()); }

    public double getValue() { return handle.getValue(); }
    public double getBaseValue() { return handle.getBaseValue(); }
    public void setBaseValue(double v) { handle.setBaseValue(v); }
    public void addTransientModifier(AttributeModifier m) { handle.addTransientModifier(m.toVanilla()); }
    public void addModifier(AttributeModifier m) { handle.addPermanentModifier(m.toVanilla()); }
    public void removeModifier(Key key) { handle.removeModifier(id(key)); }

    public AttributeModifier getModifier(Key key) {
        var m = handle.getModifier(id(key));
        return m == null ? null : AttributeModifier.of(m);
    }
}
