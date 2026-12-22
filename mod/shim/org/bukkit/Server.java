package org.bukkit;

import java.util.Collection;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;

public interface Server {
    String getMinecraftVersion();
    String getName();
    Collection<? extends Player> getOnlinePlayers();
    Player getPlayerExact(String name);
    PluginManager getPluginManager();
    BukkitScheduler getScheduler();
    List<World> getWorlds();
    Recipe getCraftingRecipe(ItemStack[] matrix, World world);
}
