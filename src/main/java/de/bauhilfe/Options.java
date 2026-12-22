package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * Alle Einstellungen von BauHilfe.
 * Ist das Settings-Plugin installiert, kommen Server- und Spieler-Werte von dort (/settings, siehe SettingsBridge).
 * Sonst: Server-Werte aus config.yml, Spieler-Schalter im Spieler selbst (PersistentDataContainer).
 * "debug" und "hidden-bases" stehen immer in config.yml.
 */
final class Options {

    Opt<Integer> maxBridgePartsPerChunk;
    Opt<String> paketUrl;
    Opt<String> paketSha1;
    Opt<Boolean> paketPflicht;
    final Map<BauHilfePlugin.Feature, Opt<Boolean>> features = new EnumMap<>(BauHilfePlugin.Feature.class);
    /** true = Werte kommen aus dem Settings-Plugin */
    boolean fromSettingsPlugin;
    /** Konsolen-Testbefehle (teststufe, testbruecke, ...) */
    boolean debug;
    /** Echte versteinerte Eichenstufen / gewachste oxidierte Kupfertreppen auf gleich aussehende umstellen */
    boolean convertHiddenBases;

    static Options load(BauHilfePlugin plugin) {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();
        Options o = null;
        if (Bukkit.getPluginManager().isPluginEnabled("Settings")) {
            try {
                o = SettingsBridge.create(plugin);
                o.fromSettingsPlugin = true;
            } catch (Throwable t) { // anderes Plugin namens "Settings" oder alte Version
                plugin.getLogger().warning("Settings plugin found but not usable (" + t + "), using config.yml.");
                o = null;
            }
        }
        if (o == null) o = fromConfig(plugin, c);
        o.debug = c.getBoolean("debug", false);
        o.convertHiddenBases = c.getBoolean("hidden-bases.convert-real-blocks", true);
        return o;
    }

    private static Options fromConfig(BauHilfePlugin plugin, FileConfiguration c) {
        Options o = new Options();
        o.maxBridgePartsPerChunk = configValue(plugin, "bridge.max-parts-per-chunk",
                Math.max(0, Math.min(100000, c.getInt("bridge.max-parts-per-chunk", 800))));
        o.paketUrl = configValue(plugin, "resource-pack.url", c.getString("resource-pack.url", ""));
        o.paketSha1 = configValue(plugin, "resource-pack.sha1", c.getString("resource-pack.sha1", ""));
        o.paketPflicht = configValue(plugin, "resource-pack.required", c.getBoolean("resource-pack.required", false));
        for (BauHilfePlugin.Feature f : BauHilfePlugin.Feature.values()) o.features.put(f, playerToggle(plugin, f));
        return o;
    }

    /** Server-Wert aus config.yml; set() schreibt zurueck. */
    private static <T> Opt<T> configValue(BauHilfePlugin plugin, String path, T initial) {
        return new Opt<>() {
            private T value = initial;

            @Override
            public T get() {
                return value;
            }

            @Override
            public void set(T v) {
                value = v;
                plugin.getConfig().set(path, v);
                plugin.saveConfig();
            }
        };
    }

    /** Spieler-Schalter: Standard an, "aus" steht als Byte im Spieler (gleicher Schluessel wie frueher). */
    private static Opt<Boolean> playerToggle(BauHilfePlugin plugin, BauHilfePlugin.Feature f) {
        NamespacedKey key = plugin.key("off_" + f.id);
        return new Opt<>() {
            @Override
            public Boolean get() {
                return true;
            }

            @Override
            public void set(Boolean v) {
            }

            @Override
            public Boolean get(UUID id) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) return true;
                Byte off = p.getPersistentDataContainer().get(key, PersistentDataType.BYTE);
                return off == null || off == 0;
            }

            @Override
            public void set(UUID id, Boolean on) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) return;
                if (on) p.getPersistentDataContainer().remove(key);
                else p.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            }
        };
    }
}
