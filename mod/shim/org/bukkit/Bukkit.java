package org.bukkit;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;

public final class Bukkit {
    private Bukkit() {}

    public static Server getServer() { return CraftServer.get(); }
    public static Collection<? extends Player> getOnlinePlayers() { return CraftServer.get().getOnlinePlayers(); }
    public static Player getPlayer(UUID id) { return CraftServer.get().getPlayer(id); }
    public static Player getPlayerExact(String name) { return CraftServer.get().getPlayerExact(name); }
    public static Entity getEntity(UUID id) { return CraftServer.get().getEntity(id); }
    public static World getWorld(UUID id) { return CraftServer.get().getWorld(id); }
    public static List<World> getWorlds() { return CraftServer.get().getWorlds(); }
    public static PluginManager getPluginManager() { return CraftServer.get().getPluginManager(); }
    public static BukkitScheduler getScheduler() { return CraftServer.get().getScheduler(); }
    public static UnsafeValues getUnsafe() { return CraftServer.get().getUnsafe(); }
    public static int getCurrentTick() { return CraftServer.get().getCurrentTick(); }
    public static boolean addRecipe(Recipe recipe) { return CraftServer.get().addRecipe(recipe); }
    public static boolean removeRecipe(NamespacedKey key) { return CraftServer.get().removeRecipe(key); }
    public static Recipe getCraftingRecipe(ItemStack[] matrix, World world) { return CraftServer.get().getCraftingRecipe(matrix, world); }
    public static String getMinecraftVersion() { return CraftServer.get().getMinecraftVersion(); }
}
