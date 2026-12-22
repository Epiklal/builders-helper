package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.duck.EntityDuck;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Shulker;
import org.bukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

public class CraftEntity implements Entity {
    protected net.minecraft.world.entity.Entity entity;
    private PersistentDataContainer pdc;

    protected CraftEntity(net.minecraft.world.entity.Entity entity) { this.entity = entity; }

    /** Immer dieselbe Huelle je Vanilla-Entity (wie CraftBukkit). */
    public static CraftEntity of(net.minecraft.world.entity.Entity e) {
        if (e == null) return null;
        EntityDuck d = (EntityDuck) e;
        Object w = d.bauhilfe$wrapper();
        if (w instanceof CraftEntity ce) return ce;
        CraftEntity ce = create(e);
        d.bauhilfe$setWrapper(ce);
        return ce;
    }

    private static CraftEntity create(net.minecraft.world.entity.Entity e) {
        if (e instanceof ServerPlayer p) return new CraftPlayer(p);
        if (e instanceof net.minecraft.world.entity.Display.BlockDisplay b) return new CraftBlockDisplay(b);
        if (e instanceof net.minecraft.world.entity.Display.ItemDisplay i) return new CraftItemDisplay(i);
        if (e instanceof net.minecraft.world.entity.Display x) return new CraftDisplay(x);
        if (e instanceof net.minecraft.world.entity.decoration.ArmorStand a) return new CraftArmorStand(a);
        if (e instanceof net.minecraft.world.entity.monster.Shulker s) return new CraftShulker(s);
        if (e instanceof net.minecraft.world.entity.item.ItemEntity i) return new CraftItem(i);
        if (e instanceof net.minecraft.world.entity.LivingEntity l) return new CraftLivingEntity(l);
        return new CraftEntity(e);
    }

    public static net.minecraft.world.entity.EntityType<?> typeFor(Class<?> cls) {
        if (BlockDisplay.class.isAssignableFrom(cls)) return net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY;
        if (ItemDisplay.class.isAssignableFrom(cls)) return net.minecraft.world.entity.EntityTypes.ITEM_DISPLAY;
        if (ArmorStand.class.isAssignableFrom(cls)) return net.minecraft.world.entity.EntityTypes.ARMOR_STAND;
        if (Shulker.class.isAssignableFrom(cls)) return net.minecraft.world.entity.EntityTypes.SHULKER;
        throw new IllegalArgumentException("Unsupported entity class " + cls.getName());
    }

    public net.minecraft.world.entity.Entity getHandle() { return entity; }

    /** Neue Vanilla-Instanz (z.B. Spieler nach dem Respawn) an dieselbe Huelle haengen. */
    public void rebind(net.minecraft.world.entity.Entity e) {
        this.entity = e;
        this.pdc = null;
        ((EntityDuck) e).bauhilfe$setWrapper(this);
    }

    protected ServerLevel level() { return (ServerLevel) entity.level(); }

    @Override public UUID getUniqueId() { return entity.getUUID(); }
    @Override public int getEntityId() { return entity.getId(); }
    @Override public EntityType getType() { return new EntityType(entity.getType()); }
    @Override public World getWorld() { return CraftWorld.of(level()); }

    @Override public Location getLocation() {
        return new Location(getWorld(), entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
    }

    @Override public BoundingBox getBoundingBox() { return BoundingBox.of(entity.getBoundingBox()); }
    @Override public double getWidth() { return entity.getBbWidth(); }
    @Override public double getHeight() { return entity.getBbHeight(); }
    @Override public Vector getVelocity() { return Vector.of(entity.getDeltaMovement()); }

    @Override public void setVelocity(Vector v) {
        entity.setDeltaMovement(v.toVec3());
        entity.needsSync = true;
    }

    @Override public boolean isOnGround() { return entity.onGround(); }
    @Override public boolean isValid() { return !entity.isRemoved() && entity.isAlive() && entity.level().getEntity(entity.getId()) == entity; }
    @Override public boolean isDead() { return !entity.isAlive(); }
    @Override public void remove() { de.bauhilfe.mod.Hooks.pluginRemove(entity); }

    @Override public boolean teleport(Location loc) {
        if (entity.isVehicle() || entity.isRemoved()) return false;
        if (entity.isPassenger()) entity.stopRiding();
        ServerLevel target = ((CraftWorld) (loc.getWorld() != null ? loc.getWorld() : getWorld())).getHandle();
        return entity.teleportTo(target, loc.getX(), loc.getY(), loc.getZ(), Set.<Relative>of(), loc.getYaw(), loc.getPitch(), false);
    }

    @Override public boolean spawnAt(Location loc) {
        ServerLevel target = ((CraftWorld) loc.getWorld()).getHandle();
        entity.snapTo(loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
        return target.addFreshEntity(entity);
    }

    @Override public boolean isPersistent() { return ((EntityDuck) entity).bauhilfe$persist(); }
    @Override public void setPersistent(boolean p) { ((EntityDuck) entity).bauhilfe$setPersist(p); }
    @Override public boolean isVisibleByDefault() { return ((EntityDuck) entity).bauhilfe$visibleByDefault(); }

    @Override public void setVisibleByDefault(boolean v) {
        if (isVisibleByDefault() == v) return;
        ((EntityDuck) entity).bauhilfe$setVisibleByDefault(v);
        de.bauhilfe.mod.Visibility.refresh(entity);
    }

    @Override public PersistentDataContainer getPersistentDataContainer() {
        if (pdc == null) {
            net.minecraft.world.entity.Entity e = entity;
            pdc = new CraftPersistentDataContainer(() -> ((EntityDuck) e).bauhilfe$pdc(), null);
        }
        return pdc;
    }

    @Override public Set<String> getScoreboardTags() { return entity.entityTags(); }
    @Override public boolean addScoreboardTag(String tag) { return entity.addTag(tag); }
    @Override public boolean removeScoreboardTag(String tag) { return entity.removeTag(tag); }

    @Override public List<Entity> getPassengers() {
        List<Entity> out = new ArrayList<>();
        for (net.minecraft.world.entity.Entity p : entity.getPassengers()) out.add(of(p));
        return out;
    }

    @Override public boolean addPassenger(Entity passenger) {
        return ((CraftEntity) passenger).entity.startRiding(entity, true, true);
    }

    @Override public boolean removePassenger(Entity passenger) {
        net.minecraft.world.entity.Entity p = ((CraftEntity) passenger).entity;
        if (p.getVehicle() != entity) return false;
        p.stopRiding();
        return true;
    }

    @Override public boolean eject() {
        if (!entity.isVehicle()) return false;
        entity.ejectPassengers();
        return true;
    }

    @Override public Entity getVehicle() { return of(entity.getVehicle()); }
    @Override public boolean isInsideVehicle() { return entity.isPassenger(); }

    @Override public boolean leaveVehicle() {
        if (!entity.isPassenger()) return false;
        entity.stopRiding();
        return true;
    }

    @Override public boolean hasGravity() { return !entity.isNoGravity(); }
    @Override public void setGravity(boolean g) { entity.setNoGravity(!g); }
    @Override public void setFallDistance(float d) { entity.fallDistance = d; }
    @Override public float getFallDistance() { return (float) entity.fallDistance; }
    @Override public void setInvulnerable(boolean f) { entity.setPermanentlyInvulnerable(f); }
    @Override public void setSilent(boolean f) { entity.setSilent(f); }
    @Override public String getName() { return entity.getName().getString(); }

    public void setInvisible(boolean invisible) {
        ((EntityDuck) entity).bauhilfe$setKeepInvisible(invisible);
        entity.setInvisible(invisible);
    }

    @Override public boolean equals(Object o) { return o instanceof CraftEntity c && c.getEntityId() == getEntityId(); }
    @Override public int hashCode() { return getEntityId(); }
    @Override public String toString() { return getClass().getSimpleName() + "{" + getType() + "," + getUniqueId() + "}"; }
}
