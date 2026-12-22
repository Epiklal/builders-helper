package org.bukkit.event.entity;

import org.bukkit.entity.Entity;
import org.bukkit.event.Event;

public class EntityRemoveEvent extends Event {
    private Entity entity;
    private Cause cause;

    public EntityRemoveEvent(Entity entity, Cause cause) {
        this.entity = entity;
        this.cause = cause;
    }

    public Entity getEntity() { return entity; }
    public Cause getCause() { return cause; }

    public enum Cause { DEATH, DESPAWN, DROP, ENTER_BLOCK, EXPLODE, HIT, MERGE, OUT_OF_WORLD, PICKUP, PLAYER_QUIT, PLUGIN, TRANSFORMATION, UNLOAD, DISCARD, CHANGED_DIMENSION }
}
