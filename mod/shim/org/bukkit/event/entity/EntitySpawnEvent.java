package org.bukkit.event.entity;

import org.bukkit.entity.Entity;
import org.bukkit.event.CancellableEvent;

public class EntitySpawnEvent extends CancellableEvent {
    private Entity entity;

    public EntitySpawnEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() { return entity; }
}
