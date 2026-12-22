package org.bukkit.command;

import net.kyori.adventure.text.Component;

public interface CommandSender {
    String getName();
    boolean hasPermission(String permission);
    void sendMessage(String message);
    void sendMessage(Component message);
}
