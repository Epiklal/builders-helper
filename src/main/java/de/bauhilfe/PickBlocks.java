package de.bauhilfe;

import io.papermc.paper.event.player.PlayerPickBlockEvent;
import io.papermc.paper.event.player.PlayerPickEntityEvent;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Mittelklick (Block auswaehlen) auf BauHilfe-Bloecke: statt der unsichtbaren Basis (Holzstufe, Barriere,
 * Shulker) bekommt man das, was man sieht - wie in Vanilla:
 * Survival = aus dem Inventar in die Hand holen, Kreativ = notfalls neu geben.
 */
final class PickBlocks implements Listener {

    private final WoolSlabs slabs;
    private final WoolStairs stairs;
    private final VerticalStairs verticalStairs;
    private final DiagonalFences fences;
    private final HangingBridges bridges;

    PickBlocks(WoolSlabs slabs, WoolStairs stairs, VerticalStairs verticalStairs,
               DiagonalFences fences, HangingBridges bridges) {
        this.slabs = slabs;
        this.stairs = stairs;
        this.verticalStairs = verticalStairs;
        this.fences = fences;
        this.bridges = bridges;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickBlock(PlayerPickBlockEvent e) {
        Block b = e.getBlock();
        ItemStack wanted = null;
        WoolSlabs.Slot slot = slabs.slotAt(b);
        if (slot != null) {
            wanted = slabs.item(slot.mat(), 1);
        } else {
            Material m = stairs.materialAt(b);
            if (m != null) wanted = stairs.item(m, 1);
            else {
                wanted = verticalStairs.itemFor(b);
                if (wanted == null && SlabCells.instance() != null) wanted = SlabCells.instance().itemFor(e.getPlayer(), b);
            }
        }
        if (wanted == null) return;
        e.setCancelled(true);
        pick(e.getPlayer(), wanted);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickEntity(PlayerPickEntityEvent e) {
        Material m = bridges.deckOf(e.getEntity());
        if (m == null) m = fences.pickMaterial(e.getEntity(), e.getPlayer());
        if (m == null) return;
        e.setCancelled(true);
        pick(e.getPlayer(), new ItemStack(m));
    }

    /** Wie Vanilla: vorhandenes Item in die Hand holen; im Kreativmodus notfalls neu geben. */
    static void pick(Player p, ItemStack wanted) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (wanted.isSimilar(inv.getItem(i))) {
                inv.setHeldItemSlot(i);
                return;
            }
        }
        for (int i = 9; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (wanted.isSimilar(it)) {
                int target = hotbarTarget(inv);
                ItemStack current = inv.getItem(target);
                inv.setItem(target, it);
                inv.setItem(i, current);
                inv.setHeldItemSlot(target);
                return;
            }
        }
        if (p.getGameMode() == GameMode.CREATIVE) {
            int target = hotbarTarget(inv);
            inv.setItem(target, wanted.clone());
            inv.setHeldItemSlot(target);
        }
    }

    /** Aktueller Slot, wenn leer; sonst der erste freie Hotbar-Slot; sonst der aktuelle. */
    private static int hotbarTarget(PlayerInventory inv) {
        int held = inv.getHeldItemSlot();
        if (isEmpty(inv.getItem(held))) return held;
        for (int i = 0; i < 9; i++) if (isEmpty(inv.getItem(i))) return i;
        return held;
    }

    private static boolean isEmpty(ItemStack it) {
        return it == null || it.getType().isAir();
    }
}
