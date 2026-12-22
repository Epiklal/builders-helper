package org.bukkit.enchantments;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantments;

public final class Enchantment {
    public static final Enchantment FROST_WALKER = new Enchantment(Enchantments.FROST_WALKER);
    public static final Enchantment SOUL_SPEED = new Enchantment(Enchantments.SOUL_SPEED);

    private final ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key;

    private Enchantment(ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) { this.key = key; }

    public ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key() { return key; }
}
