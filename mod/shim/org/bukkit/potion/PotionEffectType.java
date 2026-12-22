package org.bukkit.potion;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

public final class PotionEffectType {
    public static final PotionEffectType FIRE_RESISTANCE = new PotionEffectType(MobEffects.FIRE_RESISTANCE);
    public static final PotionEffectType HASTE = new PotionEffectType(MobEffects.HASTE);
    public static final PotionEffectType MINING_FATIGUE = new PotionEffectType(MobEffects.MINING_FATIGUE);

    private final Holder<MobEffect> holder;

    private PotionEffectType(Holder<MobEffect> holder) { this.holder = holder; }

    public Holder<MobEffect> holder() { return holder; }
}
