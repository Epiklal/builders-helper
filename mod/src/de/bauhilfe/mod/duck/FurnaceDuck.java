package de.bauhilfe.mod.duck;

import net.minecraft.world.item.ItemStack;

/** Merkt am Ofen, fuer welches Eingabe-Item BlockCookEvent zuletzt gefragt wurde. */
public interface FurnaceDuck {
    ItemStack bauhilfe$cookChecked();
    boolean bauhilfe$cookDenied();
    void bauhilfe$setCookCheck(ItemStack checked, boolean denied);
}
