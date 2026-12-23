package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * Gras-, Podsol-, Myzel- und Nyzel-Stufen/-Treppen: Wird darueber etwas gesetzt oder abgebaut, die Anzeige neu
 * zeichnen (auch wenn ein anderes Plugin-Teil das Setzen selbst uebernimmt und das Ereignis abbricht), damit verdeckte Teile Erde (bzw. Netherrack) zeigen und freie wieder Gras - wie beim echten Grasblock.
 */
final class GrassCover implements Listener {

    private final BauHilfePlugin plugin;
    private final WoolSlabs slabs;
    private final WoolStairs stairs;
    private final SlabCells cells;
    private final VerticalStairs vertical;

    GrassCover(BauHilfePlugin plugin, WoolSlabs slabs, WoolStairs stairs, SlabCells cells, VerticalStairs vertical) {
        this.vertical = vertical;
        this.plugin = plugin;
        this.slabs = slabs;
        this.stairs = stairs;
        this.cells = cells;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Test, nichts gesetzt
        later(e.getBlockPlaced().getRelative(0, -1, 0));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onBreak(BlockBreakEvent e) {
        later(e.getBlock().getRelative(0, -1, 0));
    }

    private void later(Block below) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (slabs != null) slabs.refresh(below);
            if (stairs != null) stairs.refresh(below);
            if (cells != null) cells.refresh(below);
            if (vertical != null) vertical.refresh(below);
        }, 2L);
    }
}
