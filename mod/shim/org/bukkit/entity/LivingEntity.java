package org.bukkit.entity;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public interface LivingEntity extends Entity {
    AttributeInstance getAttribute(Attribute attribute);
    EntityEquipment getEquipment();
    void setFireTicks(int ticks);
    void setHealth(double health);
    double getHealth();
    boolean hasPotionEffect(PotionEffectType type);
    PotionEffect getPotionEffect(PotionEffectType type);
    void setAI(boolean ai);
    void setCollidable(boolean collidable);
    boolean isCollidable();
    void setInvisible(boolean invisible);
    void setRemoveWhenFarAway(boolean remove);
    org.bukkit.Location getEyeLocation();
}
