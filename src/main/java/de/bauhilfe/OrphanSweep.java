package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Raeumt alle 2 Sekunden in der Naehe der Spieler BauHilfe-Anzeigen weg, deren Block nicht mehr da ist
 * (WorldEdit, /fill, /setblock ...). Erst wenn eine Einheit zweimal hintereinander verwaist ist, wird sie entfernt,
 * damit nichts mitten im Setzen oder Umbauen verschwindet. Weiter weg erledigt das das Laden der Chunks.
 */
final class OrphanSweep {

    private static final double RADIUS = 64;

    private final BauHilfePlugin plugin;
    private final List<Orphans> parts;
    private Map<String, Integer> lastStrikes = new HashMap<>();
    private int removed;

    OrphanSweep(BauHilfePlugin plugin, List<Orphans> parts) {
        this.plugin = plugin;
        this.parts = parts;
        Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 40, 40);
    }

    private void sweep() {
        Map<String, Integer> strikes = new HashMap<>();
        Map<String, World> worlds = new HashMap<>();
        Set<Entity> seen = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (Entity en : p.getWorld().getNearbyEntities(p.getLocation(), RADIUS, RADIUS, RADIUS,
                    e -> e instanceof org.bukkit.entity.Display || e instanceof org.bukkit.entity.Shulker)) {
                if (!seen.add(en)) continue;
                for (int i = 0; i < parts.size(); i++) {
                    String k = parts.get(i).orphan(en);
                    if (k == null) continue;
                    String full = i + "|" + en.getWorld().getName() + "|" + k;
                    strikes.put(full, i);
                    worlds.put(full, en.getWorld());
                }
            }
        }
        int n = 0;
        for (Map.Entry<String, Integer> e : strikes.entrySet()) {
            if (!lastStrikes.containsKey(e.getKey())) continue; // erst beim zweiten Mal
            String key = e.getKey().substring(e.getKey().indexOf('|', e.getKey().indexOf('|') + 1) + 1);
            try {
                parts.get(e.getValue()).drop(worlds.get(e.getKey()), key);
                n++;
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Aufraeumen von " + key + " fehlgeschlagen: " + ex);
            }
        }
        lastStrikes = strikes;
        if (n > 0) {
            removed += n;
            plugin.getLogger().info(n + " verwaiste Builder's-Helper-Bloecke aufgeraeumt (Block ohne Abbau entfernt, z. B. WorldEdit oder /fill).");
        }
    }

    /** Alle geladenen Welten sofort pruefen (Befehl /bauhilfe aufraeumen). */
    int sweepAll() {
        Map<String, World> found = new HashMap<>();
        Map<String, Integer> owner = new HashMap<>();
        for (World w : Bukkit.getWorlds()) {
            for (Entity en : w.getEntities()) {
                if (!(en instanceof org.bukkit.entity.Display) && !(en instanceof org.bukkit.entity.Shulker)) continue;
                for (int i = 0; i < parts.size(); i++) {
                    String k = parts.get(i).orphan(en);
                    if (k == null) continue;
                    String full = i + "|" + w.getName() + "|" + k;
                    found.put(full, w);
                    owner.put(full, i);
                }
            }
        }
        int n = 0;
        for (Map.Entry<String, Integer> e : owner.entrySet()) {
            String key = e.getKey().substring(e.getKey().indexOf('|', e.getKey().indexOf('|') + 1) + 1);
            try { // ein Fehler soll den Rest nicht abbrechen
                parts.get(e.getValue()).drop(found.get(e.getKey()), key);
                n++;
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Aufraeumen von " + key + " fehlgeschlagen: " + ex);
            }
        }
        removed += n;
        return n;
    }

    int removed() {
        return removed;
    }
}
