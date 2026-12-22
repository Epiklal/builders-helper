package org.bukkit.plugin.java;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.plugin.Plugin;

/** Laufzeit fuer genau ein "Plugin" in der Mod: Daten in config/bauhilfe, Log ueber SLF4J. */
public abstract class JavaPlugin implements Plugin {
    private final Logger logger;
    private File dataFolder;
    private FileConfiguration config;
    private boolean enabled;

    protected JavaPlugin() {
        logger = Logger.getLogger("BuildersHelper");
        logger.setUseParentHandlers(false);
        for (Handler h : logger.getHandlers()) logger.removeHandler(h);
        org.slf4j.Logger out = de.bauhilfe.mod.BauHilfeMod.LOG;
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord r) {
                String msg = r.getMessage();
                if (r.getParameters() != null && r.getParameters().length > 0) msg = java.text.MessageFormat.format(msg, r.getParameters());
                int lv = r.getLevel().intValue();
                if (lv >= Level.SEVERE.intValue()) out.error(msg, r.getThrown());
                else if (lv >= Level.WARNING.intValue()) out.warn(msg, r.getThrown());
                else out.info(msg, r.getThrown());
            }

            @Override public void flush() {}
            @Override public void close() {}
        });
    }

    public void init(File dataFolder) { this.dataFolder = dataFolder; }

    @Override public String getName() { return "BuildersHelper"; }
    @Override public Logger getLogger() { return logger; }
    @Override public File getDataFolder() { return dataFolder; }
    @Override public Server getServer() { return CraftServer.get(); }
    @Override public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean e) { enabled = e; }

    public io.papermc.paper.plugin.configuration.PluginMeta getPluginMeta() {
        return new io.papermc.paper.plugin.configuration.PluginMeta() {
            public String getName() { return JavaPlugin.this.getName(); }
            public String getVersion() { return de.bauhilfe.mod.BauHilfeMod.version(); }
        };
    }

    public InputStream getResource(String name) { return JavaPlugin.class.getClassLoader().getResourceAsStream(name); }

    public void onEnable() {}
    public void onDisable() {}

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) { return false; }
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) { return null; }

    // ------------------------------------------------------------------ config.yml

    private File configFile() { return new File(dataFolder, "config.yml"); }

    public void saveDefaultConfig() {
        File f = configFile();
        if (f.exists()) return;
        try (InputStream in = getResource("config.yml")) {
            if (in == null) return;
            Files.createDirectories(dataFolder.toPath());
            Files.copy(in, f.toPath());
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Could not write " + f, ex);
        }
    }

    public void reloadConfig() {
        try (Reader r = new InputStreamReader(Files.newInputStream(configFile().toPath()), StandardCharsets.UTF_8)) {
            config = FileConfiguration.load(r);
        } catch (IOException ex) {
            config = new FileConfiguration();
        }
    }

    public FileConfiguration getConfig() {
        if (config == null) reloadConfig();
        return config;
    }

    public void saveConfig() {
        try (Writer w = Files.newBufferedWriter(configFile().toPath(), StandardCharsets.UTF_8)) {
            getConfig().save(w);
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Could not save config.yml", ex);
        }
    }
}
