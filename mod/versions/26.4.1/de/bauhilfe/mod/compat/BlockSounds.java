package de.bauhilfe.mod.compat;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Sound;
import org.bukkit.SoundGroup;
import org.bukkit.craftbukkit.CraftServer;

/** Block-Klaenge ab 26.4: BlockSoundSet aus der Registry (Datenpakete koennen sie aendern). */
public final class BlockSounds {
    private BlockSounds() {}

    public static SoundGroup of(BlockState state) {
        CraftServer cs = CraftServer.getOrNull();
        BlockSoundSet s = cs == null ? BlockSoundSet.EMPTY : state.getSounds(cs.handle().overworld());
        return SoundGroup.of(s.volume(), s.pitch(), sound(s.breakSound()), sound(s.hitSound()), sound(s.placeSound()));
    }

    private static Sound sound(Optional<Holder<SoundEvent>> h) {
        return h.map(Sound::of).orElse(Sound.NONE);
    }
}
