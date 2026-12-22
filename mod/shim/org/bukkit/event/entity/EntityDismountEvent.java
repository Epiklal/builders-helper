package org.bukkit.event.entity;

import org.bukkit.entity.Entity;
import org.bukkit.event.CancellableEvent;

public class EntityDismountEvent extends CancellableEvent {
    private Entity entity;
    private Entity dismounted;

    public EntityDismountEvent(Entity entity, Entity dismounted) {
        this.entity = entity;
        this.dismounted = dismounted;
    }

    public Entity getEntity() { return entity; }
    public Entity getDismounted() { return dismounted; }
}
