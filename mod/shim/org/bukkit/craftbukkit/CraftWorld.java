package org.bukkit.craftbukkit;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class CraftWorld implements World {
    private static final Map<ServerLevel, CraftWorld> WORLDS = new WeakHashMap<>();

    private final ServerLevel level;
    private final UUID uid;
    private final String name;
    private CompoundTag pdcTag;
    private boolean pdcDirty;
    private CraftPersistentDataContainer pdc;

    private CraftWorld(ServerLevel level) {
        this.level = level;
        String id = level.dimension().identifier().toString();
        this.uid = UUID.nameUUIDFromBytes(("bauhilfe-world:" + id).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String base = level.getServer().getWorldData().getLevelName();
        if (level.dimension() == Level.OVERWORLD) name = base;
        else if (level.dimension() == Level.NETHER) name = base + "_nether";
        else if (level.dimension() == Level.END) name = base + "_the_end";
        else name = id.replace(':', '_').replace('/', '_');
    }

    public static synchronized CraftWorld of(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, CraftWorld::new);
    }

    public ServerLevel getHandle() { return level; }

    @Override public String getName() { return name; }
    @Override public UUID getUID() { return uid; }
    @Override public Block getBlockAt(int x, int y, int z) { return new CraftBlock(level, new BlockPos(x, y, z)); }
    @Override public Chunk getChunkAt(int x, int z) { level.getChunk(x, z); return new CraftChunk(this, x, z); }
    @Override public boolean isChunkLoaded(int x, int z) { return level.getChunkSource().getChunkNow(x, z) != null; }

    @Override public Chunk[] getLoadedChunks() {
        List<Chunk> out = new ArrayList<>();
        for (LevelChunk c : de.bauhilfe.mod.Chunks.loaded(level)) out.add(new CraftChunk(this, c.getPos().x(), c.getPos().z()));
        return out.toArray(new Chunk[0]);
    }

    @Override public int getMinHeight() { return level.getMinY(); }
    @Override public int getMaxHeight() { return level.getMaxY() + 1; }

    @Override public List<Entity> getEntities() {
        List<Entity> out = new ArrayList<>();
        for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
            if (e != null && !e.isRemoved()) out.add(CraftEntity.of(e));
        }
        return out;
    }

    @Override @SuppressWarnings("unchecked")
    public <T extends Entity> Collection<T> getEntitiesByClass(Class<T> cls) {
        List<T> out = new ArrayList<>();
        for (Entity e : getEntities()) if (cls.isInstance(e)) out.add((T) e);
        return out;
    }

    @Override public List<Player> getPlayers() {
        List<Player> out = new ArrayList<>();
        for (net.minecraft.server.level.ServerPlayer p : level.players()) out.add((Player) CraftEntity.of(p));
        return out;
    }

    @Override public Collection<Entity> getNearbyEntities(Location l, double x, double y, double z) {
        return getNearbyEntities(l, x, y, z, null);
    }

    @Override public Collection<Entity> getNearbyEntities(Location l, double x, double y, double z, Predicate<? super Entity> f) {
        return getNearbyEntities(new BoundingBox(l.getX() - x, l.getY() - y, l.getZ() - z, l.getX() + x, l.getY() + y, l.getZ() + z), f);
    }

    @Override public Collection<Entity> getNearbyEntities(BoundingBox box) { return getNearbyEntities(box, null); }

    @Override public Collection<Entity> getNearbyEntities(BoundingBox box, Predicate<? super Entity> f) {
        List<Entity> out = new ArrayList<>();
        for (net.minecraft.world.entity.Entity e : level.getEntities((net.minecraft.world.entity.Entity) null, box.toAABB(), x -> true)) {
            Entity w = CraftEntity.of(e);
            if (f == null || f.test(w)) out.add(w);
        }
        return out;
    }

    // ------------------------------------------------------------------ PDC (Datei je Dimension)

    private Path pdcFile() {
        Path root = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        return net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), root).resolve("data").resolve("bauhilfe_world.dat");
    }

    private CompoundTag pdcTag() {
        if (pdcTag == null) {
            pdcTag = new CompoundTag();
            Path f = pdcFile();
            if (Files.exists(f)) {
                try {
                    pdcTag = NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()).getCompound("BukkitValues").orElse(new CompoundTag());
                } catch (Exception ex) {
                    de.bauhilfe.mod.BauHilfeMod.LOG.error("Could not read {}", f, ex);
                }
            }
        }
        return pdcTag;
    }

    @Override public PersistentDataContainer getPersistentDataContainer() {
        if (pdc == null) pdc = new CraftPersistentDataContainer(this::pdcTag, () -> pdcDirty = true);
        return pdc;
    }

    public void save() {
        if (!pdcDirty || pdcTag == null) return;
        try {
            Path f = pdcFile();
            Files.createDirectories(f.getParent());
            CompoundTag root = new CompoundTag();
            root.put("BukkitValues", pdcTag.copy());
            NbtIo.writeCompressed(root, f);
            pdcDirty = false;
        } catch (Exception ex) {
            de.bauhilfe.mod.BauHilfeMod.LOG.error("Could not save world data of {}", name, ex);
        }
    }

    public static void saveAll() {
        List<CraftWorld> ws;
        synchronized (CraftWorld.class) { ws = new ArrayList<>(WORLDS.values()); }
        for (CraftWorld w : ws) w.save();
    }

    /** Beim Stoppen: Huellen loslassen (Einzelspieler/LAN startet im selben Prozess neue Welten). */
    public static synchronized void clear() { WORLDS.clear(); }

    // ------------------------------------------------------------------ Items, Klaenge, Strahlen, Spawnen

    @Override public Item dropItem(Location loc, ItemStack item) {
        ItemEntity e = new ItemEntity(level, loc.getX(), loc.getY(), loc.getZ(), item.handle().copy());
        e.setDefaultPickUpDelay();
        level.addFreshEntity(e);
        return (Item) CraftEntity.of(e);
    }

    @Override public Item dropItemNaturally(Location loc, ItemStack item) {
        double xs = level.getRandom().nextFloat() * 0.5F + 0.25D;
        double ys = level.getRandom().nextFloat() * 0.5F + 0.25D;
        double zs = level.getRandom().nextFloat() * 0.5F + 0.25D;
        return dropItem(new Location(this, loc.getX() + xs - 0.5, loc.getY() + ys - 0.5, loc.getZ() + zs - 0.5), item);
    }

    @Override public void playSound(Location l, Sound sound, SoundCategory c, float volume, float pitch) {
        if (sound == null) return;
        level.playSound(null, l.getX(), l.getY(), l.getZ(), sound.holder, c.vanilla, volume, pitch);
    }

    @Override public RayTraceResult rayTraceBlocks(Location start, Vector direction, double max, FluidCollisionMode mode, boolean ignorePassable) {
        Vector dir = direction.clone().normalize().multiply(max);
        Vec3 from = start.toVec3();
        Vec3 to = from.add(dir.getX(), dir.getY(), dir.getZ());
        ClipContext.Fluid fluid = switch (mode) {
            case NEVER -> ClipContext.Fluid.NONE;
            case SOURCE_ONLY -> ClipContext.Fluid.SOURCE_ONLY;
            case ALWAYS -> ClipContext.Fluid.ANY;
        };
        BlockHitResult hit = level.clip(new ClipContext(from, to, ignorePassable ? ClipContext.Block.COLLIDER : ClipContext.Block.OUTLINE,
                fluid, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit == null || hit.getType() == HitResult.Type.MISS) return null;
        return new RayTraceResult(Vector.of(hit.getLocation()), new CraftBlock(level, hit.getBlockPos()), BlockFace.of(hit.getDirection()), null);
    }

    @Override public RayTraceResult rayTraceEntities(Location start, Vector direction, double max, double raySize, Predicate<? super Entity> filter) {
        Vector dir = direction.clone().normalize();
        Vec3 from = start.toVec3();
        Vec3 to = from.add(dir.getX() * max, dir.getY() * max, dir.getZ() * max);
        AABB search = new AABB(from, to).inflate(raySize + 2.0);
        RayTraceResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (net.minecraft.world.entity.Entity e : level.getEntities((net.minecraft.world.entity.Entity) null, search, x -> true)) {
            Entity w = CraftEntity.of(e);
            if (filter != null && !filter.test(w)) continue;
            AABB box = e.getBoundingBox().inflate(raySize);
            Vec3 hitPos;
            if (box.contains(from)) hitPos = from;
            else {
                java.util.Optional<Vec3> h = box.clip(from, to);
                if (h.isEmpty()) continue;
                hitPos = h.get();
            }
            double d = hitPos.distanceToSqr(from);
            if (d < bestDist) {
                bestDist = d;
                best = new RayTraceResult(Vector.of(hitPos), null, null, w);
            }
        }
        return best;
    }

    @Override public <T extends Entity> T spawn(Location loc, Class<T> cls, Consumer<? super T> function) {
        net.minecraft.world.entity.EntityType<?> type = CraftEntity.typeFor(cls);
        net.minecraft.world.entity.Entity e = type.create(level, EntitySpawnReason.COMMAND);
        if (e == null) throw new IllegalArgumentException("Cannot spawn " + cls.getSimpleName());
        e.snapTo(loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
        if (e instanceof net.minecraft.world.entity.Mob mob) mob.setYHeadRot(loc.getYaw());
        T w = cls.cast(CraftEntity.of(e));
        if (function != null) function.accept(w);
        level.addFreshEntity(e);
        return w;
    }

    @Override public boolean equals(Object o) { return o instanceof CraftWorld w && w.level == level; }
    @Override public int hashCode() { return uid.hashCode(); }
    @Override public String toString() { return "CraftWorld{" + name + "}"; }
}
