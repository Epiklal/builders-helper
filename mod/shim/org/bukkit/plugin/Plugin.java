package org.bukkit.plugin;

import java.io.File;
import java.util.logging.Logger;

public interface Plugin {
    String getName();
    Logger getLogger();
    File getDataFolder();
    boolean isEnabled();
    org.bukkit.Server getServer();
}
