package org.bukkit.damage;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageTypes;

public final class DamageType {
    public static final DamageType HOT_FLOOR = new DamageType(DamageTypes.HOT_FLOOR);

    final ResourceKey<net.minecraft.world.damagesource.DamageType> key;

    private DamageType(ResourceKey<net.minecraft.world.damagesource.DamageType> key) { this.key = key; }
}
