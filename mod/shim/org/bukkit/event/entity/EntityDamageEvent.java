package org.bukkit.event.entity;

import org.bukkit.entity.Entity;
import org.bukkit.event.CancellableEvent;

public class EntityDamageEvent extends CancellableEvent {
    private Entity entity;
    private DamageCause cause;
    private double damage;

    public EntityDamageEvent(Entity entity, DamageCause cause, double damage) {
        this.entity = entity;
        this.cause = cause;
        this.damage = damage;
    }

    public Entity getEntity() { return entity; }
    public DamageCause getCause() { return cause; }
    public double getDamage() { return damage; }
    public void setDamage(double d) { damage = d; }

    public enum DamageCause { FALL, FIRE, LAVA, HOT_FLOOR, SUFFOCATION, VOID, ENTITY_ATTACK, PROJECTILE, DROWNING, EXPLOSION, MAGIC, CUSTOM }
}
