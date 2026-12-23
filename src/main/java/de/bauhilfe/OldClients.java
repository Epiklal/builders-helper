package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Woll-Stufen/-Treppen gibt es erst ab Minecraft 26.3. Auf dem Server stehen echte Vanilla-Bloecke; Spieler mit
 * aelterer Version (ueber ViaBackwards) sehen darunter eine Holzstufe/-treppe (eigene Zuordnung in
 * plugins/ViaBackwards/mappings-26.3to26.2.nbt) und darueber die Woll-Huelle aus Block-Displays.
 * Diese Huelle ist nur fuer alte Clients sichtbar - Spieler ab 26.3 sehen den Vanilla-Block.
 */
final class OldClients implements Listener {

    /** Protokoll von Minecraft 26.3 - die erste Version mit Woll-Stufen/-Treppen. */
    static final int FIRST_WITH_WOOL_BLOCKS = 777;

    private static BauHilfePlugin plugin;
    private static NamespacedKey hullKey;

    static void init(BauHilfePlugin p) {
        plugin = p;
        hullKey = p.key("old_clients_only");
    }

    static boolean isOld(Player p) {
        if (!Bukkit.getPluginManager().isPluginEnabled("ViaVersion")) return false;
        try {
            return ViaHook.version(p) < FIRST_WITH_WOOL_BLOCKS;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Display als Woll-Huelle markieren: unsichtbar fuer alle, nur alte Clients bekommen es gezeigt. */
    static void hullOnly(BlockDisplay d) {
        d.getPersistentDataContainer().set(hullKey, PersistentDataType.BYTE, (byte) 1);
        d.setVisibleByDefault(false);
        for (Player p : Bukkit.getOnlinePlayers()) if (isOld(p)) p.showEntity(plugin, d);
    }

    static boolean isHull(Entity e) {
        return e instanceof BlockDisplay && e.getPersistentDataContainer().has(hullKey);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // kurz warten, bis ViaVersion die Version sicher kennt
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !isOld(p)) return;
            int n = 0;
            for (World w : Bukkit.getWorlds()) {
                for (BlockDisplay d : w.getEntitiesByClass(BlockDisplay.class)) {
                    if (isHull(d)) {
                        p.showEntity(plugin, d);
                        n++;
                    }
                }
            }
            if (n > 0) plugin.getLogger().fine(p.getName() + ": " + n + " Woll-Huellen sichtbar (alte Version)");
        }, 10L);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        List<Player> old = null; // erst ermitteln, wenn wirklich eine Huelle dabei ist
        for (Entity en : e.getEntities()) {
            if (!isHull(en)) continue;
            if (old == null) {
                old = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) if (isOld(p)) old.add(p);
            }
            if (en.isVisibleByDefault()) en.setVisibleByDefault(false);
            for (Player p : old) p.showEntity(plugin, en);
        }
    }

    /** Eigene Klasse, damit die ViaVersion-API nur geladen wird, wenn ViaVersion da ist. */
    private static final class ViaHook {
        static int version(Player p) {
            return com.viaversion.viaversion.api.Via.getAPI().getPlayerVersion(p.getUniqueId());
        }
    }
}
