package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Redstone-Lampen als Stufe/Treppe (auch hochkant): Sie gehen an, wenn der Block Strom bekommt, wie die echte Lampe.
 *
 * Technik: Darunter liegt eine Holzstufe/-treppe bzw. Barriere. Bei jeder Nachbar-Aenderung (BlockPhysicsEvent) wird
 * geprueft, ob der Block Strom bekommt; dann werden die Block-Displays auf "an" gestellt und ein unsichtbarer
 * Lichtblock in die freie Zelle daneben gesetzt (wie bei Leuchtstein-Stufen). Ausgehen mit 4 Ticks Verzoegerung wie
 * Vanilla. Strom abgeben kann so eine Lampe nicht (die Holzbasis leitet keinen Strom weiter).
 */
final class RedstoneLamps implements Listener {

    private static final int LIGHT = 15;

    private final BauHilfePlugin plugin;
    private final Set<Block> pending = new HashSet<>();
    private final java.util.Map<Block, Block> litBeforeBreak = new java.util.HashMap<>();
    /**
     * Bloecke mit Lampen-Displays (gefuellt beim Laden/Setzen, geleert wenn update() keine mehr findet). Physik-Updates
     * an allen anderen Stufen/Treppen (auch Vanilla) kosten so nur einen Set-Zugriff statt einer geplanten Pruefung.
     */
    private final Set<Block> lampCells = new HashSet<>();

    RedstoneLamps(BauHilfePlugin plugin) {
        this.plugin = plugin;
        // Schon geladene Lampen (Spawn-Chunks, Force-Load, /reload) einmal erfassen
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (org.bukkit.World w : Bukkit.getWorlds()) {
                for (BlockDisplay d : w.getEntitiesByClass(BlockDisplay.class)) {
                    if (isLamp(d.getBlock().getMaterial()) && d.getScoreboardTags().contains("bauhilfe")) {
                        lampCells.add(d.getLocation().getBlock());
                    }
                }
            }
        });
    }

    static boolean isLamp(Material m) {
        return m == Material.REDSTONE_LAMP || isBulb(m);
    }

    /** Kupferlampe (alle Oxidationsstufen, gewachst oder nicht): schaltet bei jedem neuen Signal um. */
    static boolean isBulb(Material m) {
        return m != null && m.name().endsWith("COPPER_BULB");
    }

    private static boolean candidate(Block b) {
        Material t = b.getType();
        return Tag.SLABS.isTagged(t) || Tag.STAIRS.isTagged(t) || t == Material.BARRIER;
    }

    /** Lampen-Displays in diesem Block. */
    private static List<BlockDisplay> lampDisplays(Block b) {
        List<BlockDisplay> out = new ArrayList<>();
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.05),
                en -> en instanceof BlockDisplay d && d.getScoreboardTags().contains("bauhilfe")
                        && isLamp(d.getBlock().getMaterial()))) {
            var l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) out.add((BlockDisplay) en);
        }
        return out;
    }

    private static boolean isLit(BlockDisplay d) {
        return d.getBlock() instanceof Lightable l && l.isLit();
    }

    // ------------------------------------------------------------------ Ausloeser

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        Block b = e.getBlock();
        // Zellen/Hochkant (Barriere) bekommen ihre Lampen-Haelfte ohne echtes Setz-Ereignis: dort immer pruefen
        if ((lampCells.contains(b) || b.getType() == Material.BARRIER) && candidate(b)) schedule(b, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Test, nichts gesetzt
        if (candidate(e.getBlockPlaced())) schedule(e.getBlockPlaced(), 2);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) {
            if (en instanceof BlockDisplay d && isLamp(d.getBlock().getMaterial())
                    && d.getScoreboardTags().contains("bauhilfe")) {
                Block b = en.getLocation().getBlock();
                lampCells.add(b);
                schedule(b, 5);
            }
        }
    }

    private void schedule(Block b, long delay) {
        if (!pending.add(b)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(b);
            update(b);
        }, delay);
    }

    /**
     * Jede Lampen-Haelfte im Block schaltet fuer sich (eine Zelle kann z. B. unten eine Kupferlampe und oben eine
     * Redstone-Lampe haben). Die Displays werden nach Material gruppiert.
     */
    private void update(Block b) {
        if (!b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return;
        if (!candidate(b)) {
            lampCells.remove(b);
            return;
        }
        java.util.Map<Material, List<BlockDisplay>> groups = groups(b);
        if (groups.isEmpty()) {
            lampCells.remove(b);
            return;
        }
        lampCells.add(b);
        boolean powered = b.isBlockIndirectlyPowered();
        for (List<BlockDisplay> ds : groups.values()) {
            boolean lit = isLit(ds.get(0));
            Material mat = ds.get(0).getBlock().getMaterial();
            if (isBulb(mat)) {
                // wie Vanilla: neues Signal -> umschalten; Signal weg -> nur "powered" zuruecksetzen
                boolean was = ds.get(0).getBlock() instanceof org.bukkit.block.data.Powerable pw && pw.isPowered();
                if (powered != was) set(b, ds, powered ? !lit : lit, powered);
                continue;
            }
            if (powered == lit) continue;
            if (!powered) { // wie Vanilla: ausgehen erst nach 4 Ticks, falls der Strom nicht zurueckkommt
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!candidate(b) || b.isBlockIndirectlyPowered()) return;
                    List<BlockDisplay> now = groups(b).get(mat);
                    if (now != null && isLit(now.get(0))) set(b, now, false, false);
                }, 4);
                continue;
            }
            set(b, ds, true, false);
        }
        refreshLight(b); // z. B. nach dem Abbau einer leuchtenden Haelfte
    }

    private static java.util.Map<Material, List<BlockDisplay>> groups(Block b) {
        java.util.Map<Material, List<BlockDisplay>> out = new java.util.LinkedHashMap<>();
        for (BlockDisplay d : lampDisplays(b)) out.computeIfAbsent(d.getBlock().getMaterial(), k -> new ArrayList<>()).add(d);
        return out;
    }

    private void set(Block b, List<BlockDisplay> ds, boolean on, boolean powered) {
        Material mat = ds.get(0).getBlock().getMaterial();
        BlockData look = mat.createBlockData(d -> {
            ((Lightable) d).setLit(on);
            if (d instanceof org.bukkit.block.data.Powerable pw) pw.setPowered(powered);
        });
        for (BlockDisplay d : ds) {
            d.setBlock(look);
            d.setBrightness(on ? new Display.Brightness(Math.max(1, look.getLightEmission()), 15) : null);
        }
        PackModels.setLit(b, mat, on, powered);
        refreshLight(b);
    }

    /** Licht: hellste noch leuchtende Lampen-Haelfte im Block. */
    private static void refreshLight(Block b) {
        int level = 0;
        for (List<BlockDisplay> g : groups(b).values()) {
            if (isLit(g.get(0))) level = Math.max(level, Math.max(1, g.get(0).getBlock().getLightEmission()));
        }
        int lvl = Math.min(LIGHT, level);
        Block cell = lightCell(b);
        if (lvl > 0) {
            if (cell.getType().isAir() || cell.getType() == Material.LIGHT) {
                BlockData light = Material.LIGHT.createBlockData(d -> {
                    if (d instanceof Levelled lv) lv.setLevel(Math.min(lvl, lv.getMaximumLevel()));
                });
                cell.setBlockData(light, false);
            }
        } else if (cell.getType() == Material.LIGHT) {
            cell.setType(Material.AIR, false);
        }
    }

    /** Freie Zelle fuer das Licht: ueber unteren Haelften, unter oberen (wie CustomMaterials.placeLight). */
    private static Block lightCell(Block b) {
        BlockData d = b.getBlockData();
        boolean below = (d instanceof Slab s && s.getType() == Slab.Type.TOP)
                || (d instanceof Stairs st && st.getHalf() == Bisected.Half.TOP);
        return b.getRelative(0, below ? -1 : 1, 0);
    }

    // ------------------------------------------------------------------ Licht wegraeumen

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreakEarly(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!candidate(b)) return;
        List<BlockDisplay> ds = lampDisplays(b);
        if (ds.stream().anyMatch(RedstoneLamps::isLit)) litBeforeBreak.put(b, lightCell(b));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        schedule(b, 3); // halber Abbau einer Zelle: Licht der restlichen Haelfte neu bestimmen
        Block cell = litBeforeBreak.remove(b);
        if (cell != null && !e.isCancelled() && cell.getType() == Material.LIGHT) cell.setType(Material.AIR, false);
    }

    // MONITOR: Schutz-Plugins haben die Liste dann schon gekuerzt; die Bloecke stehen noch (Explosion folgt danach)
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return; // Windkugel: Block bleibt, Licht auch
        explode(e.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return;
        explode(e.blockList());
    }

    private void explode(List<Block> blocks) {
        for (Block b : blocks) {
            if (!lampCells.contains(b) || !candidate(b)) continue;
            List<BlockDisplay> ds = lampDisplays(b);
            if (ds.stream().noneMatch(RedstoneLamps::isLit)) continue;
            Block cell = lightCell(b);
            if (cell.getType() == Material.LIGHT) cell.setType(Material.AIR, false);
        }
    }
}
