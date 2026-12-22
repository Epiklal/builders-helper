package io.papermc.paper.event.packet;

public class PlayerChunkLoadEvent extends org.bukkit.event.CancellableEvent {
    private final org.bukkit.entity.Player player;
    private final org.bukkit.Chunk chunk;

    public PlayerChunkLoadEvent(org.bukkit.entity.Player player, org.bukkit.Chunk chunk) {
        this.player = player;
        this.chunk = chunk;
    }

    public org.bukkit.entity.Player getPlayer() { return player; }
    public org.bukkit.Chunk getChunk() { return chunk; }
}
