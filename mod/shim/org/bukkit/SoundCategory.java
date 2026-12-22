package org.bukkit;

public enum SoundCategory {
    MASTER(net.minecraft.sounds.SoundSource.MASTER), MUSIC(net.minecraft.sounds.SoundSource.MUSIC),
    RECORDS(net.minecraft.sounds.SoundSource.RECORDS), WEATHER(net.minecraft.sounds.SoundSource.WEATHER),
    BLOCKS(net.minecraft.sounds.SoundSource.BLOCKS), HOSTILE(net.minecraft.sounds.SoundSource.HOSTILE),
    NEUTRAL(net.minecraft.sounds.SoundSource.NEUTRAL), PLAYERS(net.minecraft.sounds.SoundSource.PLAYERS),
    AMBIENT(net.minecraft.sounds.SoundSource.AMBIENT), VOICE(net.minecraft.sounds.SoundSource.VOICE);

    public final net.minecraft.sounds.SoundSource vanilla;

    SoundCategory(net.minecraft.sounds.SoundSource v) { vanilla = v; }
}
