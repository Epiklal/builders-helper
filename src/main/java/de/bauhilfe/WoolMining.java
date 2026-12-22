package de.bauhilfe;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

/**
 * Eigene Stufen/Treppen haben eine unsichtbare Holzstufe/-treppe als Basis. Minecraft wuerde deshalb mit
 * Holz-Abbautempo rechnen (Axt schnell, Schere/Spitzhacke ohne Bonus).
 *
 * Loesung: Solange ein Spieler so einen Block abbaut, bekommt er einen voruebergehenden Faktor auf das
 * Attribut "Abbaugeschwindigkeit", sodass genau das Tempo des echten Materials herauskommt
 * (Wolle: Schere; Terrakotta/Beton: Spitzhacke; Staemme: Axt ...). Das Attribut kennt auch der Client,
 * deshalb laufen Risse und Abbauzeit flüssig mit. Beim Aufhoeren / Abbauen / Werkzeugwechsel wird es entfernt.
 */
final class WoolMining implements Listener {

    private final NamespacedKey key;
    private final WoolSlabs slabs;
    private final WoolStairs stairs;

    WoolMining(BauHilfePlugin plugin, WoolSlabs slabs, WoolStairs stairs) {
        this.key = plugin.key("wool_mining_speed");
        this.slabs = slabs;
        this.stairs = stairs;
    }

    private Material realMaterial(Block b) {
        WoolSlabs.Slot s = slabs.slotAt(b);
        if (s != null) return s.mat();
        return stairs.materialAt(b);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStartDig(BlockDamageEvent e) {
        Player p = e.getPlayer();
        clear(p);
        if (e.isCancelled()) return;
        Material real = realMaterial(e.getBlock());
        if (real == null) return;
        ItemStack tool = p.getInventory().getItemInMainHand();
        double target = progress(p, real.createBlockData(), tool);
        double base = progress(p, e.getBlock().getBlockData(), tool);
        if (base <= 0 || target <= 0) return;
        double factor = target / base;
        if (Math.abs(factor - 1) < 0.01) return;
        AttributeInstance attr = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attr == null) return;
        attr.addTransientModifier(new AttributeModifier(key, factor - 1,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
    }

    /** Werkzeugabhaengiger Teil des Vanilla-Abbaufortschritts (Rest ist fuer beide Bloecke gleich). */
    private static double progress(Player p, BlockData data, ItemStack tool) {
        float hardness = data.getMaterial().getHardness();
        if (hardness <= 0) return 0;
        double f = data.getDestroySpeed(tool, false);
        if (f > 1) {
            AttributeInstance eff = p.getAttribute(Attribute.MINING_EFFICIENCY);
            if (eff != null) f += eff.getValue();
        }
        boolean canHarvest = !data.requiresCorrectToolForDrops() || data.isPreferredTool(tool);
        return f / hardness / (canHarvest ? 30.0 : 100.0);
    }

    @EventHandler
    public void onAbort(BlockDamageAbortEvent e) {
        clear(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent e) {
        clear(e.getPlayer());
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        clear(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        clear(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        clear(e.getPlayer());
    }

    private void clear(Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attr != null && attr.getModifier(key) != null) attr.removeModifier(key);
    }
}
