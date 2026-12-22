package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.duck.EntityDuck;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.craftbukkit.inventory.CraftEntityEquipment;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class CraftLivingEntity extends CraftEntity implements org.bukkit.entity.LivingEntity {
    protected CraftLivingEntity(LivingEntity e) { super(e); }

    public LivingEntity living() { return (LivingEntity) entity; }

    @Override public AttributeInstance getAttribute(Attribute a) {
        var inst = living().getAttribute(a.holder());
        return inst == null ? null : new AttributeInstance(inst);
    }

    @Override public EntityEquipment getEquipment() { return new CraftEntityEquipment(living()); }
    @Override public void setFireTicks(int ticks) { entity.setRemainingFireTicks(ticks); }
    @Override public void setHealth(double h) { living().setHealth((float) h); }
    @Override public double getHealth() { return living().getHealth(); }
    @Override public boolean hasPotionEffect(PotionEffectType t) { return living().hasEffect(t.holder()); }

    @Override public PotionEffect getPotionEffect(PotionEffectType t) {
        var e = living().getEffect(t.holder());
        return e == null ? null : new PotionEffect(t, e.getDuration(), e.getAmplifier());
    }

    @Override public void setAI(boolean ai) {
        if (entity instanceof net.minecraft.world.entity.Mob m) m.setNoAi(!ai);
    }

    @Override public void setCollidable(boolean c) { ((EntityDuck) entity).bauhilfe$setCollidable(c); }
    @Override public boolean isCollidable() { return ((EntityDuck) entity).bauhilfe$collidable(); }
    @Override public void setInvisible(boolean invisible) { entity.setInvisible(invisible); }

    @Override public void setRemoveWhenFarAway(boolean remove) {
        if (entity instanceof net.minecraft.world.entity.Mob m) {
            if (remove) {
                // Vanilla hat kein "nicht mehr dauerhaft"; Feld per Accessor waere noetig - BauHilfe braucht nur false.
            } else m.setPersistenceRequired();
        }
    }

    @Override public Location getEyeLocation() {
        Location l = getLocation();
        l.setY(l.getY() + entity.getEyeHeight());
        return l;
    }
}
