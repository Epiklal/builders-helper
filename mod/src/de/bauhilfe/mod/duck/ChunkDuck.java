package de.bauhilfe.mod.duck;

import net.minecraft.nbt.CompoundTag;

/** PDC je Chunk (per Mixin auf ChunkAccess), gespeichert als "ChunkBukkitValues" wie bei Paper. */
public interface ChunkDuck {
    /** Legt bei Bedarf einen leeren Container an. */
    CompoundTag bauhilfe$pdc();
    /** null, wenn nie etwas gespeichert wurde. */
    CompoundTag bauhilfe$pdcRaw();
    void bauhilfe$setPdc(CompoundTag tag);
}
