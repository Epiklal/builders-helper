package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Auf untere Stufen und Treppen setzen (Vanilla, Plugin-Stufen/-Treppen, gemischte Stufen-Bloecke):
 * Rechtsklick mit leerer Hand. Schleichen = aufstehen. Sitz = unsichtbarer Marker-Ruestungsstaender,
 * wird nie gespeichert und verschwindet, sobald niemand mehr darauf sitzt oder der Block weg ist.
 */
final class Seats implements Listener {

    static final String TAG = "bauhilfe_seat";
    /** Abstand Sitzpunkt -> Oberkante der Stufe (Spieler sitzt so mit dem Hintern auf der Stufe). */
    static double OFFSET = 0.1;

    private final BauHilfePlugin plugin;
    /** Sitz-Entity -> Block, auf dem gesessen wird */
    private final Map<UUID, Block> seats = new HashMap<>();

    Seats(BauHilfePlugin plugin) {
        this.plugin = plugin;
        // alte Sitze (z.B. nach Absturz) entfernen
        for (var w : Bukkit.getWorlds()) for (Entity en : w.getEntities()) if (en.getScoreboardTags().contains(TAG)) en.remove();
        Bukkit.getScheduler().runTaskTimer(plugin, this::check, 20L, 20L);
    }

    /** Hoehe der Sitzflaeche im Block (0..1) oder -1, wenn man darauf nicht sitzen kann. */
    private static double seatHeight(Block b) {
        BlockData d = b.getBlockData();
        if (d instanceof Stairs s) return s.getHalf() == Bisected.Half.BOTTOM ? 0.5 : -1;
        if (d instanceof Slab s) return s.getType() == Slab.Type.BOTTOM ? 0.5 : -1;
        if (b.getType() == Material.BARRIER && SlabCells.instance() != null) {
            List<SlabCells.Half> hs = SlabCells.instance().halves(b);
            if (hs.size() == 1 && hs.get(0).side() == 'D') return 0.5;
        }
        return -1;
    }

    /** Blickrichtung beim Sitzen (weg von der Lehne), null = beliebig */
    private static Float yawFor(Block b) {
        if (!(b.getBlockData() instanceof Stairs s)) return null;
        BlockFace look = s.getFacing().getOppositeFace();
        return switch (look) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> null;
        };
    }

    private boolean occupied(Block b) {
        return seats.containsValue(b);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        if (e.useInteractedBlock() == org.bukkit.event.Event.Result.DENY) return;
        if (Workstations.claimed(e)) return; // Werkbank-Stufe: Menue statt Sitzen
        Player p = e.getPlayer();
        if (p.isSneaking() || p.isInsideVehicle() || p.getGameMode() == GameMode.SPECTATOR) return;
        if (!p.getInventory().getItemInMainHand().getType().isAir()) return;
        if (!plugin.isEnabled(p, BauHilfePlugin.Feature.SITZEN)) return;
        Block b = e.getClickedBlock();
        if (b == null || e.getBlockFace() == BlockFace.DOWN) return;
        double h = seatHeight(b);
        if (h < 0) return;
        Block above = b.getRelative(BlockFace.UP);
        if (!above.isPassable() || above.isLiquid()) return;
        if (p.getLocation().distanceSquared(b.getLocation().add(0.5, h, 0.5)) > 9) return;
        if (occupied(b)) return;
        e.setCancelled(true);
        sit(p, b, h);
    }

    void sit(Player p, Block b, double h) {
        Location seatLoc = b.getLocation().add(0.5, h + OFFSET, 0.5);
        Float yaw = yawFor(b);
        Location look = p.getLocation();
        if (yaw != null) {
            look.setYaw(yaw);
            look.setPitch(0);
            p.teleport(look);
        }
        seatLoc.setYaw(yaw != null ? yaw : look.getYaw());
        ArmorStand seat = b.getWorld().spawn(seatLoc, ArmorStand.class, a -> {
            a.setMarker(true);
            a.setInvisible(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setSilent(true);
            a.setSmall(true);
            a.setBasePlate(false);
            a.setPersistent(false);
            a.addScoreboardTag(TAG);
            a.addScoreboardTag("bauhilfe");
        });
        if (!seat.addPassenger(p)) {
            seat.remove();
            return;
        }
        seats.put(seat.getUniqueId(), b);
    }

    // MONITOR + ignoreCancelled: verbietet ein anderes Plugin das Absteigen (z.B. im Kampf), bleibt der Sitz
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent e) {
        if (!(e.getDismounted() instanceof ArmorStand seat) || !seat.getScoreboardTags().contains(TAG)) return;
        Block b = seats.remove(seat.getUniqueId());
        seat.remove();
        if (!(e.getEntity() instanceof Player p) || b == null) return;
        // einen Tick spaeter auf die Stufe stellen (nicht, wenn er gerade woanders hin teleportiert wird)
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isInsideVehicle() || p.getWorld() != b.getWorld()) return;
            Location now = p.getLocation();
            if (now.distanceSquared(b.getLocation().add(0.5, 0.5, 0.5)) > 4) return;
            Location stand = standLoc(b, now);
            if (stand != null) p.teleport(stand); // sonst sucht Vanilla beim Absteigen einen freien Platz
        });
    }

    /**
     * Wohin der Spieler beim Aufstehen kommt: auf die Stufe, bei abgebautem Block auf den Boden darunter.
     * null, wenn dort kein Platz fuer einen stehenden Spieler ist (z.B. Sitz unter einer niedrigen Decke).
     */
    private static Location standLoc(Block b, Location look) {
        double h = seatHeight(b);
        double y = h >= 0 ? h : b.isPassable() ? 0 : 1;
        if (!headroom(b, y)) return null;
        Location stand = b.getLocation().add(0.5, y, 0.5);
        stand.setYaw(look.getYaw());
        stand.setPitch(look.getPitch());
        return stand;
    }

    /** Platz fuer einen stehenden Spieler (1,8 hoch) ab Hoehe y ueber dem Block b? */
    private static boolean headroom(Block b, double y) {
        int from = (int) Math.ceil(y), to = (int) Math.floor(y + 1.79);
        for (int i = from; i <= to; i++) {
            if (!b.getRelative(0, i, 0).isPassable()) return false;
        }
        return true;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Entity v = e.getPlayer().getVehicle();
        if (v != null && v.getScoreboardTags().contains(TAG)) v.eject();
    }

    /** Leere Sitze und Sitze auf abgebauten/veraenderten Bloecken entfernen */
    private void check() {
        List<Entity> remove = new java.util.ArrayList<>();
        for (Iterator<Map.Entry<UUID, Block>> it = seats.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Entity seat = Bukkit.getEntity(en.getKey());
            if (seat == null || !seat.isValid()) {
                it.remove();
                continue;
            }
            if (seat.getPassengers().isEmpty() || seatHeight(en.getValue()) < 0) remove.add(seat);
        }
        // eject -> onDismount stellt den Spieler sicher hin (sonst steckt er im Boden und faellt durch)
        for (Entity seat : remove) {
            seat.eject();
            seats.remove(seat.getUniqueId());
            seat.remove();
        }
    }

    void shutdown() {
        for (var en : new HashMap<>(seats).entrySet()) {
            Entity seat = Bukkit.getEntity(en.getKey());
            if (seat == null) continue;
            List<Entity> riders = seat.getPassengers();
            seats.remove(en.getKey());
            seat.eject();
            seat.remove();
            for (Entity r : riders) {
                Location stand = standLoc(en.getValue(), r.getLocation());
                if (stand != null) r.teleport(stand);
            }
        }
        seats.clear();
    }
}
