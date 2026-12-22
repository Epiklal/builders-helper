package org.bukkit;

public interface SoundGroup {
    float getVolume();
    float getPitch();
    Sound getBreakSound();
    Sound getHitSound();
    Sound getPlaceSound();

    static SoundGroup of(float volume, float pitch, Sound breakSound, Sound hitSound, Sound placeSound) {
        return new SoundGroup() {
            public float getVolume() { return volume; }
            public float getPitch() { return pitch; }
            public Sound getBreakSound() { return breakSound; }
            public Sound getHitSound() { return hitSound; }
            public Sound getPlaceSound() { return placeSound; }
        };
    }
}
