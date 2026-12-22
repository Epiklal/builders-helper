package org.bukkit.event.world;

import org.bukkit.Chunk;
import org.bukkit.event.Event;

public class ChunkLoadEvent extends Event {
    private Chunk chunk;
    private boolean newChunk;

    public ChunkLoadEvent(Chunk chunk, boolean newChunk) {
        this.chunk = chunk;
        this.newChunk = newChunk;
    }

    public Chunk getChunk() { return chunk; }
    public boolean isNewChunk() { return newChunk; }
}
