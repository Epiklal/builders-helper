package de.bauhilfe.mod.duck;

import net.minecraft.nbt.CompoundTag;

/** Zusatzfelder auf jeder Vanilla-Entity (per Mixin). */
public interface EntityDuck {
    CompoundTag bauhilfe$pdc();
    /** Roh-Tag ohne Anlegen (null = leer). */
    CompoundTag bauhilfe$pdcOrNull();
    void bauhilfe$setPdc(CompoundTag pdc);
    Object bauhilfe$wrapper();
    void bauhilfe$setWrapper(Object wrapper);
    boolean bauhilfe$persist();
    void bauhilfe$setPersist(boolean persist);
    boolean bauhilfe$visibleByDefault();
    void bauhilfe$setVisibleByDefault(boolean visible);
    boolean bauhilfe$collidable();
    void bauhilfe$setCollidable(boolean collidable);
    /** Bukkit-setInvisible: bleibt auch ohne Unsichtbarkeits-Effekt und ueber Neustarts erhalten (wie Paper). */
    boolean bauhilfe$keepInvisible();
    void bauhilfe$setKeepInvisible(boolean keep);
}
