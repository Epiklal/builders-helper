package de.bauhilfe.mod.compat;

/** Mixin-Ziele, deren Signatur sich zwischen Minecraft-Versionen unterscheidet. */
public final class Targets {
    private Targets() {}

    public static final String LEVEL_PLAY_SOUND_AT_POS = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V";
}
