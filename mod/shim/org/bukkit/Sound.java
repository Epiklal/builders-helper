package org.bukkit;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Nur die Klaenge, die BauHilfe direkt nennt; Klaenge aus SoundGroup kommen per of(). */
public final class Sound {
    // Per ID statt SoundEvents-Feld: ab 26.4 sind Blockklaenge keine festen Felder mehr.
    public static final Sound BLOCK_CHAIN_PLACE = id("block.chain.place");
    public static final Sound BLOCK_SLIME_BLOCK_FALL = id("block.slime_block.fall");
    public static final Sound UI_BUTTON_CLICK = new Sound(SoundEvents.UI_BUTTON_CLICK);
    /** Kein Klang (Block ohne diesen Klang). */
    public static final Sound NONE = null;

    public final Holder<SoundEvent> holder;

    private Sound(Holder<SoundEvent> holder) { this.holder = holder; }

    public static Sound of(SoundEvent e) { return new Sound(Holder.direct(e)); }

    public static Sound of(Holder<SoundEvent> h) { return new Sound(h); }

    private static Sound id(String path) {
        return of(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(path)));
    }
}
