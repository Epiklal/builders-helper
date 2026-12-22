package org.bukkit.plugin;

import org.bukkit.event.Event;
import org.bukkit.event.Listener;

public interface PluginManager {
    void registerEvents(Listener listener, Plugin plugin);
    void callEvent(Event event);
    boolean isPluginEnabled(String name);
    void disablePlugin(Plugin plugin);
}
