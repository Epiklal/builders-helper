package de.bauhilfe;

import de.settings.api.Setting;
import de.settings.api.Settings;
import de.settings.api.SettingsCategory;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * Anbindung an das (optionale) Settings-Plugin: Einstellungen erscheinen dort unter /settings.
 * Nur diese Klasse kennt de.settings.api - ohne das Plugin wird sie nie geladen.
 */
final class SettingsBridge {

    private SettingsBridge() {
    }

    static Options create(BauHilfePlugin plugin) {
        SettingsCategory settings = Settings.api().category(plugin, "bauhilfe", "§6Builder's Helper", Material.LANTERN);
        Options o = new Options();
        o.maxBridgePartsPerChunk = wrap(settings.integer("bruecke.max-teile-pro-chunk").name("Max. Brückenteile pro Chunk")
                .icon(Material.LEAD).def(800).range(0, 100000).step(100)
                .description("Unsichtbare Kollision + Anzeige pro Chunk.", "Eine 64 lange, 5 breite Brücke hat ca. 2000 Teile", "auf 4-6 Chunks. 0 = kein Limit.").build());
        o.features.put(BauHilfePlugin.Feature.LATERNE, wrap(settings.bool("funktion.laterne").player().name("Wand-Laternen").icon(Material.LANTERN)
                .def(true).permission("buildershelper.use").description("Laternen an Wänden anbringen.").build()));
        o.features.put(BauHilfePlugin.Feature.ZAUN, wrap(settings.bool("funktion.zaun").player().name("Diagonale Zäune").icon(Material.OAK_FENCE)
                .def(true).permission("buildershelper.use").description("Zäune diagonal verbinden.").build()));
        o.features.put(BauHilfePlugin.Feature.SITZEN, wrap(settings.bool("funktion.sitzen").player().name("Auf Stufen sitzen").icon(Material.OAK_STAIRS)
                .def(true).permission("buildershelper.use").description("Rechtsklick mit leerer Hand auf Stufe/Treppe = hinsetzen.", "Schleichen = aufstehen.").build()));
        o.paketUrl = wrap(settings.text("paket.url").name("Texturpaket: Adresse").icon(Material.GLASS)
                .def("auto").description("Download-Adresse des Builder's-Helper-Pakets (zip).", "auto = Paket aus dem GitHub-Release dieser Version.",
                        "Leer = kein Paket, alle sehen Glas-Stufen als Beton.").build());
        o.paketSha1 = wrap(settings.text("paket.sha1").name("Texturpaket: SHA-1").icon(Material.GLASS)
                .def("").description("SHA-1 der zip (40 Zeichen), steht nach dem Bauen im Log.").build());
        o.paketPflicht = wrap(settings.bool("paket.pflicht").name("Texturpaket: Pflicht").icon(Material.GLASS)
                .def(false).description("An = wer ablehnt, wird getrennt.").build());

        // Einmalig: Brueckenlimit aus einer sehr alten config.yml uebernehmen
        if (!settings.isMigrated("config-v1")) {
            FileConfiguration c = plugin.getConfig();
            if (c.isInt("bruecke.max-teile-pro-chunk")) {
                try {
                    o.maxBridgePartsPerChunk.set(Math.max(0, Math.min(100000, c.getInt("bruecke.max-teile-pro-chunk"))));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Übernahme übersprungen: " + ex.getMessage());
                }
            }
            settings.markMigrated("config-v1");
        }
        // Spieler-Schalter, die ohne Settings-Plugin im Spieler gespeichert wurden, beim Betreten uebernehmen
        plugin.getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onJoin(PlayerJoinEvent e) {
                migratePlayer(plugin, o, e.getPlayer());
            }
        }, plugin);
        for (Player p : plugin.getServer().getOnlinePlayers()) migratePlayer(plugin, o, p);
        return o;
    }

    private static void migratePlayer(BauHilfePlugin plugin, Options o, Player player) {
        for (BauHilfePlugin.Feature f : BauHilfePlugin.Feature.values()) {
            NamespacedKey k = plugin.key("off_" + f.id);
            Byte off = player.getPersistentDataContainer().get(k, PersistentDataType.BYTE);
            if (off == null) continue;
            if (off != 0) o.features.get(f).set(player.getUniqueId(), false);
            player.getPersistentDataContainer().remove(k);
        }
    }

    private static <T> Opt<T> wrap(Setting<T> s) {
        return new Opt<>() {
            @Override
            public T get() {
                return s.get();
            }

            @Override
            public void set(T v) {
                s.set(v);
            }

            @Override
            public T get(UUID player) {
                return s.get(player);
            }

            @Override
            public void set(UUID player, T v) {
                s.set(player, v);
            }
        };
    }
}
