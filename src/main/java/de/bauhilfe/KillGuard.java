package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRemoveEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Schutz gegen /kill @e: Die Anzeigen, Kollisions-Shulker usw. der BauHilfe sind Entities. Ein /kill ohne Filter
 * wuerde sie loeschen, die Bloecke waeren dann unsichtbar (nur die Barriere/Basis bliebe).
 *
 * Wird eine BauHilfe-Entity getoetet (nicht vom Plugin selbst entfernt, nicht entladen), merkt sich der Server eine
 * genaue Kopie (gleiche UUID, gleiche Daten) und setzt sie im naechsten Tick wieder hin. Sitze (nicht dauerhafte
 * Ruestungsstaender) sind ausgenommen.
 */
final class KillGuard implements Listener {

    private record Saved(byte[] data, World world, Location loc, UUID id, UUID vehicle,
                         List<UUID> riders, List<Location> riderLocs) {
    }

    private final BauHilfePlugin plugin;
    private final List<Saved> pending = new ArrayList<>();
    private int restored;

    KillGuard(BauHilfePlugin plugin) {
        this.plugin = plugin;
    }

    static boolean ours(Entity en) {
        return en.isPersistent() && en.getScoreboardTags().contains("bauhilfe");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveEvent e) {
        EntityRemoveEvent.Cause c = e.getCause();
        if (c != EntityRemoveEvent.Cause.DEATH && c != EntityRemoveEvent.Cause.DISCARD) return;
        Entity en = e.getEntity();
        if (!ours(en)) return;
        byte[] data;
        try {
            data = Bukkit.getUnsafe().serializeEntity(en);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Builder's-Helper-Teil nach /kill nicht gesichert (" + en.getType() + "): " + ex.getMessage());
            return;
        }
        Entity v = en.getVehicle();
        List<UUID> riders = new ArrayList<>();
        List<Location> riderLocs = new ArrayList<>();
        for (Entity r : en.getPassengers()) {
            riders.add(r.getUniqueId());
            riderLocs.add(r.getLocation());
        }
        if (pending.isEmpty()) Bukkit.getScheduler().runTask(plugin, this::restore);
        pending.add(new Saved(data, en.getWorld(), en.getLocation(), en.getUniqueId(), v == null ? null : v.getUniqueId(),
                riders, riderLocs));
    }

    /** Kollisions-Shulker sterben gar nicht erst (Tod abbrechen, volle Gesundheit). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent e) {
        if (!ours(e.getEntity())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        var max = e.getEntity().getAttribute(Attribute.MAX_HEALTH);
        e.setReviveHealth(max == null ? 20 : max.getValue());
        e.setCancelled(true);
    }

    private void restore() {
        List<Saved> list = new ArrayList<>(pending);
        pending.clear();
        List<Entity> back = new ArrayList<>();
        List<UUID> vehicles = new ArrayList<>();
        List<Saved> backSaved = new ArrayList<>();
        for (Saved s : list) {
            if (!s.world().isChunkLoaded(s.loc().getBlockX() >> 4, s.loc().getBlockZ() >> 4)) continue;
            if (Bukkit.getEntity(s.id()) != null) continue; // schon wieder da
            try {
                Entity n = Bukkit.getUnsafe().deserializeEntity(s.data(), s.world(), true);
                if (n instanceof LivingEntity le) {
                    var max = le.getAttribute(Attribute.MAX_HEALTH);
                    le.setHealth(max == null ? 20 : max.getValue());
                    le.setFireTicks(0);
                }
                if (n.spawnAt(s.loc())) {
                    back.add(n);
                    vehicles.add(s.vehicle());
                    backSaved.add(s);
                }
            } catch (Throwable ex) {
                plugin.getLogger().warning("Konnte Builder's-Helper-Teil nach /kill nicht wiederherstellen: " + ex.getMessage());
            }
        }
        // Mitfahrer wieder aufsetzen (z. B. Kollisions-Shulker auf ihrer Halterung)
        for (int i = 0; i < back.size(); i++) {
            UUID vid = vehicles.get(i);
            if (vid == null) continue;
            Entity v = Bukkit.getEntity(vid);
            if (v != null && back.get(i).getVehicle() == null) v.addPassenger(back.get(i));
        }
        // fruehere Mitfahrer (die selbst nicht entfernt wurden) zurueck an ihren Platz und wieder aufsetzen
        for (int i = 0; i < back.size(); i++) {
            Saved s = backSaved.get(i);
            for (int j = 0; j < s.riders().size(); j++) {
                Entity r = Bukkit.getEntity(s.riders().get(j));
                if (r == null || r.getVehicle() != null) continue;
                r.teleport(s.riderLocs().get(j));
                back.get(i).addPassenger(r);
            }
        }
        restored += back.size();
        if (!back.isEmpty()) plugin.getLogger().info(back.size() + " Builder's-Helper-Teile nach /kill wiederhergestellt.");
    }

    int restored() {
        return restored;
    }
}
