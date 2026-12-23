package de.bauhilfe;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Werkbank, Schmiedetisch, Webstuhl und Kartentisch als Stufe/Treppe oeffnen per Rechtsklick ihr Menue wie der
 * echte Block. Mit Schleichen und etwas in der Hand wird wie in Vanilla stattdessen gebaut.
 * Ofen, Fass usw. bleiben Deko: dafuer muesste die Stufe ein eigenes Inventar speichern.
 */
final class Workstations implements Listener {

    private final BauHilfePlugin plugin;
    /** Klick, der eine Werkbank oeffnen soll (damit Sitzen usw. ihn auslassen). */
    private static PlayerInteractEvent claimed;

    static boolean claimed(PlayerInteractEvent e) {
        return claimed == e;
    }

    Workstations(BauHilfePlugin plugin) {
        this.plugin = plugin;
    }

    static boolean isStation(Material m) {
        return m == Material.CRAFTING_TABLE || m == Material.SMITHING_TABLE || m == Material.LOOM
                || m == Material.CARTOGRAPHY_TABLE;
    }

    /** Material der angeklickten Plugin-Stufe, -Treppe oder -Haelfte, sonst null. */
    private Material clicked(Player p, Block b) {
        if (b.getType() == Material.BARRIER) {
            SlabCells cells = SlabCells.instance();
            if (cells != null && !cells.halves(b).isEmpty()) {
                SlabCells.Half h = cells.targeted(p, b);
                return h != null && h.custom() ? h.mat() : null;
            }
            VerticalStairs vs = plugin.verticalStairs();
            return vs != null && vs.isCustom(b) ? vs.trackedType(b) : null;
        }
        if (plugin.woolSlabs() != null) {
            WoolSlabs.Slot s = plugin.woolSlabs().slotAt(b);
            if (s != null) return s.mat();
        }
        return plugin.woolStairs() != null ? plugin.woolStairs().materialAt(b) : null;
    }

    private boolean wantsStation(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return false;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.SPECTATOR) return false;
        boolean hands = !p.getInventory().getItemInMainHand().getType().isAir()
                || !p.getInventory().getItemInOffHand().getType().isAir();
        if (p.isSneaking() && hands) return false; // wie Vanilla: Schleichen + Item = bauen
        Material m = clicked(p, e.getClickedBlock());
        return m != null && isStation(m);
    }

    /** Frueh: nichts in die Werkbank hineinbauen (andere BauHilfe-Teile pruefen useItemInHand). */
    @EventHandler(priority = EventPriority.LOW)
    public void onEarly(PlayerInteractEvent e) {
        if (!wantsStation(e)) return;
        e.setUseItemInHand(Event.Result.DENY);
        claimed = e;
    }

    /** Spaet: oeffnen, wenn kein Schutz-Plugin (z. B. WorldGuard) die Benutzung verboten hat. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLate(PlayerInteractEvent e) {
        boolean mine = claimed == e;
        claimed = null;
        if (!mine && !wantsStation(e)) return;
        e.setUseItemInHand(Event.Result.DENY);
        if (e.useInteractedBlock() == Event.Result.DENY) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Location loc = e.getClickedBlock().getLocation();
        Material m = clicked(p, e.getClickedBlock());
        if (m == null) return; // Block hat sich inzwischen geaendert (switch auf null waere eine NPE)
        switch (m) {
            case CRAFTING_TABLE -> p.openWorkbench(loc, true);
            case SMITHING_TABLE -> p.openSmithingTable(loc, true);
            case LOOM -> p.openLoom(loc, true);
            case CARTOGRAPHY_TABLE -> p.openCartographyTable(loc, true);
            default -> {
            }
        }
    }
}
