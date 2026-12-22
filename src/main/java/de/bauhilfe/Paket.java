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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Freiwilliges BauHilfe-Texturpaket. Es macht die Basis unter durchsichtigen Stufen/Treppen unsichtbar
 * (siehe CustomMaterials.HIDDEN_SLAB / HIDDEN_STAIRS). Wer es geladen hat, sieht echtes Glas; alle anderen
 * (abgelehnt, Bedrock, Paket nicht eingerichtet) sehen Beton in Glasfarbe bzw. einen Kern in der frueheren Holzfarbe.
 */
final class Paket implements Listener {

    /** Feste ID: ein neues Paket ersetzt beim Client das alte. */
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("nextlvl-bauhilfe-paket".getBytes(StandardCharsets.UTF_8));

    private static BauHilfePlugin plugin;
    private static NamespacedKey packOnlyKey;
    private static NamespacedKey noPackKey;
    private static final Set<UUID> loaded = new HashSet<>();

    private final Opt<String> url;
    private final Opt<String> sha1;
    private final Opt<Boolean> required;

    Paket(BauHilfePlugin p, Opt<String> url, Opt<String> sha1, Opt<Boolean> required) {
        plugin = p;
        packOnlyKey = p.key("nur_mit_paket");
        noPackKey = p.key("nur_ohne_paket");
        this.url = url;
        this.sha1 = sha1;
        this.required = required;
    }

    static boolean hasPack(Player p) {
        return loaded.contains(p.getUniqueId());
    }

    /** Display nur fuer Spieler mit Paket (z.B. Glas-Wuerfel). */
    static void packOnly(org.bukkit.entity.Display d) {
        mark(d, packOnlyKey);
    }

    /** Display nur fuer Spieler ohne Paket (Beton-Huelle, Holz-Kern). */
    static void noPackOnly(org.bukkit.entity.Display d) {
        mark(d, noPackKey);
    }

    private static void mark(org.bukkit.entity.Display d, NamespacedKey key) {
        if (key == null) return;
        d.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        d.setVisibleByDefault(false);
        for (Player p : Bukkit.getOnlinePlayers()) apply(p, d);
    }

    static boolean isMarked(Entity e) {
        return e instanceof org.bukkit.entity.Display && packOnlyKey != null && (e.getPersistentDataContainer().has(packOnlyKey)
                || e.getPersistentDataContainer().has(noPackKey));
    }

    static boolean isNoPackOnly(Entity e) {
        return noPackKey != null && e.getPersistentDataContainer().has(noPackKey);
    }

    /** Sichtbarkeit eines markierten Displays fuer einen Spieler setzen. */
    private static void apply(Player p, Entity d) {
        boolean pack = hasPack(p);
        boolean show = d.getPersistentDataContainer().has(packOnlyKey) ? pack
                : d.getPersistentDataContainer().has(noPackKey) && !pack;
        if (show) p.showEntity(plugin, d);
        else p.hideEntity(plugin, d);
    }

    private static void applyAll(Player p) {
        for (World w : Bukkit.getWorlds()) {
            for (org.bukkit.entity.Display d : w.getEntitiesByClass(org.bukkit.entity.Display.class)) {
                if (isMarked(d)) apply(p, d);
            }
        }
    }

    // ------------------------------------------------------------------ Paket verschicken

    /** true, wenn verschickt wurde */
    boolean send(Player p) {
        String u = url.get() == null ? "" : url.get().trim();
        String h = sha1.get() == null ? "" : sha1.get().trim();
        if (u.isEmpty() || !h.matches("[0-9a-fA-F]{40}")) return false;
        if (BedrockView.detect(p)) return false; // Bedrock kann Java-Pakete nicht laden
        try {
            net.kyori.adventure.resource.ResourcePackInfo info = net.kyori.adventure.resource.ResourcePackInfo
                    .resourcePackInfo(PACK_ID, java.net.URI.create(u), h.toLowerCase(java.util.Locale.ROOT));
            p.sendResourcePacks(net.kyori.adventure.resource.ResourcePackRequest.resourcePackRequest()
                    .packs(info).prompt(Lang.tr("paket.hinweis")).required(Boolean.TRUE.equals(required.get()))
                    .replace(false).build());
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Builder's-Helper-Paket: ungueltige Adresse " + u);
            return false;
        }
        return true;
    }

    /** Fuer die Konsole: allen (neu) schicken. */
    int sendAll() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (send(p)) n++;
        return n;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        loaded.remove(p.getUniqueId());
        // kurz warten, bis die Welt geladen ist (und Floodgate/ViaVersion den Spieler kennen)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            applyAll(p);
            send(p);
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        loaded.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        if (!PACK_ID.equals(e.getID())) return;
        Player p = e.getPlayer();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                loaded.add(p.getUniqueId());
                applyAll(p);
                plugin.getLogger().info(p.getName() + ": Builder's-Helper-Paket geladen");
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                if (loaded.remove(p.getUniqueId())) applyAll(p);
                plugin.getLogger().info(p.getName() + ": Builder's-Helper-Paket " + e.getStatus());
            }
            default -> { }
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) {
            if (!isMarked(en)) continue;
            if (en.isVisibleByDefault()) en.setVisibleByDefault(false);
            for (Player p : Bukkit.getOnlinePlayers()) apply(p, en);
        }
    }
}
