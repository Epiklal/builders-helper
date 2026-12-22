package org.bukkit.event.world;

import java.util.List;
import org.bukkit.Chunk;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;

public class EntitiesLoadEvent extends Event {
    private Chunk chunk;
    private List<Entity> entities;

    public EntitiesLoadEvent(Chunk chunk, List<Entity> entities) {
        this.chunk = chunk;
        this.entities = entities;
    }

    public Chunk getChunk() { return chunk; }
    public List<Entity> getEntities() { return entities; }
    public org.bukkit.World getWorld() { return chunk.getWorld(); }
}
