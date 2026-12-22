package de.bauhilfe.mod.duck;

import net.minecraft.nbt.CompoundTag;

/** Zusatzfelder auf jeder Vanilla-Entity (per Mixin). */
public interface EntityDuck {
    CompoundTag bauhilfe$pdc();
    Object bauhilfe$wrapper();
    void bauhilfe$setWrapper(Object wrapper);
    boolean bauhilfe$persist();
    void bauhilfe$setPersist(boolean persist);
    boolean bauhilfe$visibleByDefault();
    void bauhilfe$setVisibleByDefault(boolean visible);
    boolean bauhilfe$collidable();
    void bauhilfe$setCollidable(boolean collidable);
}
