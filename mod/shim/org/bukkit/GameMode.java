package org.bukkit;

public enum GameMode {
    CREATIVE, SURVIVAL, ADVENTURE, SPECTATOR;

    public static GameMode of(net.minecraft.world.level.GameType t) {
        return switch (t) {
            case CREATIVE -> CREATIVE;
            case ADVENTURE -> ADVENTURE;
            case SPECTATOR -> SPECTATOR;
            default -> SURVIVAL;
        };
    }
}
