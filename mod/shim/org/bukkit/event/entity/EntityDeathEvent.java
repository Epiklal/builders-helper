package org.bukkit.event.entity;

import java.util.List;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

public class EntityDeathEvent extends CancellableEvent {
    private LivingEntity entity;
    private List<ItemStack> drops;
    private int droppedExp;

    public EntityDeathEvent(LivingEntity entity, List<ItemStack> drops, int droppedExp) {
        this.entity = entity;
        this.drops = drops;
        this.droppedExp = droppedExp;
    }

    public LivingEntity getEntity() { return entity; }
    public List<ItemStack> getDrops() { return drops; }
    public int getDroppedExp() { return droppedExp; }
    private double reviveHealth;

    public void setDroppedExp(int e) { droppedExp = e; }
    public double getReviveHealth() { return reviveHealth; }
    public void setReviveHealth(double h) { reviveHealth = h; }
}
