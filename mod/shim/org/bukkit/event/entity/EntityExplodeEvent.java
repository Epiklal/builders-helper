package org.bukkit.event.entity;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.event.CancellableEvent;

public class EntityExplodeEvent extends CancellableEvent {
    private Entity entity;
    private Location location;
    private List<Block> blocks;
    private float yield;
    private org.bukkit.ExplosionResult result = org.bukkit.ExplosionResult.DESTROY;

    public EntityExplodeEvent(Entity entity, Location location, List<Block> blocks, float yield) {
        this.entity = entity;
        this.location = location;
        this.blocks = blocks;
        this.yield = yield;
    }

    public EntityExplodeEvent(Entity entity, Location location, List<Block> blocks, float yield, org.bukkit.ExplosionResult result) {
        this(entity, location, blocks, yield);
        this.result = result;
    }

    public Entity getEntity() { return entity; }
    public Location getLocation() { return location; }
    public List<Block> getBlocks() { return blocks; }
    public float getYield() { return yield; }
    public org.bukkit.ExplosionResult getExplosionResult() { return result; }
    public List<Block> blockList() { return blocks; }
    public void setYield(float y) { yield = y; }
}
