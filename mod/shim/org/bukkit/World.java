package org.bukkit;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public interface World {
    String getName();
    UUID getUID();
    Block getBlockAt(int x, int y, int z);
    default Block getBlockAt(Location l) { return getBlockAt(l.getBlockX(), l.getBlockY(), l.getBlockZ()); }
    Chunk getChunkAt(int x, int z);
    boolean isChunkLoaded(int x, int z);
    Chunk[] getLoadedChunks();
    int getMinHeight();
    int getMaxHeight();
    List<Entity> getEntities();
    <T extends Entity> Collection<T> getEntitiesByClass(Class<T> cls);
    List<Player> getPlayers();
    Collection<Entity> getNearbyEntities(Location loc, double x, double y, double z);
    Collection<Entity> getNearbyEntities(Location loc, double x, double y, double z, Predicate<? super Entity> filter);
    Collection<Entity> getNearbyEntities(BoundingBox box);
    Collection<Entity> getNearbyEntities(BoundingBox box, Predicate<? super Entity> filter);
    PersistentDataContainer getPersistentDataContainer();
    Item dropItem(Location loc, ItemStack item);
    Item dropItemNaturally(Location loc, ItemStack item);
    void playSound(Location loc, Sound sound, SoundCategory category, float volume, float pitch);
    RayTraceResult rayTraceBlocks(Location start, Vector direction, double maxDistance, FluidCollisionMode mode, boolean ignorePassableBlocks);
    RayTraceResult rayTraceEntities(Location start, Vector direction, double maxDistance, double raySize, Predicate<? super Entity> filter);
    <T extends Entity> T spawn(Location loc, Class<T> cls, Consumer<? super T> function);
}
