package org.bukkit.craftbukkit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.phys.AABB;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.block.CraftBlockData;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataContainer;

public final class CraftChunk implements Chunk {
    private final CraftWorld world;
    private final int x, z;

    public CraftChunk(CraftWorld world, int x, int z) {
        this.world = world;
        this.x = x;
        this.z = z;
    }

    public static CraftChunk of(LevelChunk c) {
        return new CraftChunk(CraftWorld.of((net.minecraft.server.level.ServerLevel) c.getLevel()), c.getPos().x(), c.getPos().z());
    }

    public LevelChunk handle() {
        LevelChunk c = world.getHandle().getChunkSource().getChunkNow(x, z);
        return c != null ? c : world.getHandle().getChunk(x, z);
    }

    @Override public int getX() { return x; }
    @Override public int getZ() { return z; }
    @Override public World getWorld() { return world; }
    @Override public Block getBlock(int bx, int by, int bz) { return world.getBlockAt((x << 4) + bx, by, (z << 4) + bz); }
    @Override public boolean isLoaded() { return world.isChunkLoaded(x, z); }
    @Override public boolean isEntitiesLoaded() { return world.getHandle().areEntitiesLoaded(net.minecraft.world.level.ChunkPos.pack(x, z)); }

    @Override public Entity[] getEntities() {
        var level = world.getHandle();
        AABB box = new AABB(x << 4, level.getMinY(), z << 4, (x << 4) + 16, level.getMaxY() + 1, (z << 4) + 16);
        List<Entity> out = new ArrayList<>();
        for (net.minecraft.world.entity.Entity e : level.getEntities((net.minecraft.world.entity.Entity) null, box.inflate(2.0),
                e -> e.chunkPosition().x() == x && e.chunkPosition().z() == z)) {
            out.add(CraftEntity.of(e));
        }
        return out.toArray(new Entity[0]);
    }

    @Override public boolean contains(BlockData data) {
        net.minecraft.world.level.block.state.BlockState s = CraftBlockData.state(data);
        for (LevelChunkSection sec : handle().getSections()) {
            if (sec.getStates().maybeHas(st -> st == s)) return true;
        }
        return false;
    }

    @Override public ChunkSnapshot getChunkSnapshot(boolean a, boolean b, boolean c) {
        LevelChunk ch = handle();
        LevelChunkSection[] secs = ch.getSections();
        List<PalettedContainer<net.minecraft.world.level.block.state.BlockState>> copies = new ArrayList<>();
        boolean[] empty = new boolean[secs.length];
        for (int i = 0; i < secs.length; i++) {
            copies.add(secs[i].getStates().copy());
            empty[i] = secs[i].hasOnlyAir();
        }
        int minSection = ch.getMinSectionY();
        return new ChunkSnapshot() {
            @Override public Material getBlockType(int bx, int by, int bz) {
                int si = (by >> 4) - minSection;
                return Material.of(copies.get(si).get(bx & 15, by & 15, bz & 15).getBlock());
            }

            @Override public boolean isSectionEmpty(int sy) { return empty[sy]; }
        };
    }

    @Override public PersistentDataContainer getPersistentDataContainer() {
        return new CraftPersistentDataContainer(() -> ((de.bauhilfe.mod.duck.ChunkDuck) handle()).bauhilfe$pdc(),
                () -> handle().markUnsaved());
    }

    @Override public boolean equals(Object o) { return o instanceof CraftChunk c && c.world == world && c.x == x && c.z == z; }
    @Override public int hashCode() { return (x * 31 + z) * 31 + world.hashCode(); }
    @Override public String toString() { return "CraftChunk{" + world.getName() + "," + x + "," + z + "}"; }
}
