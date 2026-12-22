package de.bauhilfe.mod.compat;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Sound;
import org.bukkit.SoundGroup;

/** Block-Klaenge bis 26.3: feste SoundType-Objekte. */
public final class BlockSounds {
    private BlockSounds() {}

    public static SoundGroup of(BlockState state) {
        SoundType t = state.getSoundType();
        return SoundGroup.of(t.getVolume(), t.getPitch(), Sound.of(t.getBreakSound()), Sound.of(t.getHitSound()), Sound.of(t.getPlaceSound()));
    }
}
