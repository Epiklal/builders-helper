package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Das BauHilfe-Texturpaket macht versteinerte Eichenstufen und gewachste oxidierte geschnittene Kupfertreppen
 * unsichtbar (Basis unter Glas-Stufen/-Treppen). Echte Bloecke davon, die nicht zu BauHilfe gehoeren, werden auf
 * gleich aussehende umgestellt: Eichenstufe bzw. ungewachste oxidierte Kupfertreppe (oxidiert nicht weiter).
 */
final class HiddenBases implements Listener {

    /** config.yml hidden-bases.convert-real-blocks */
    static boolean convert = true;

    private final BauHilfePlugin plugin;
    private final WoolSlabs slabs;
    private final WoolStairs stairs;
    private final List<BlockData> hiddenStates = new ArrayList<>();

    HiddenBases(BauHilfePlugin plugin, WoolSlabs slabs, WoolStairs stairs) {
        this.plugin = plugin;
        this.slabs = slabs;
        this.stairs = stairs;
        for (Slab.Type t : Slab.Type.values()) {
            for (boolean w : new boolean[]{false, true}) {
                Slab s = (Slab) CustomMaterials.HIDDEN_SLAB.createBlockData();
                s.setType(t);
                s.setWaterlogged(w);
                hiddenStates.add(s);
            }
        }
        for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            for (Stairs.Half h : Stairs.Half.values()) {
                for (Stairs.Shape sh : Stairs.Shape.values()) {
                    for (boolean w : new boolean[]{false, true}) {
                        Stairs s = (Stairs) CustomMaterials.HIDDEN_STAIRS.createBlockData();
                        s.setFacing(f);
                        s.setHalf(h);
                        s.setShape(sh);
                        s.setWaterlogged(w);
                        hiddenStates.add(s);
                    }
                }
            }
        }
    }

    private static boolean hidden(Material m) {
        return m == CustomMaterials.HIDDEN_SLAB || m == CustomMaterials.HIDDEN_STAIRS;
    }

    private boolean tracked(Block b) {
        return b.getType() == CustomMaterials.HIDDEN_SLAB ? slabs.slotAt(b) != null : stairs.materialAt(b) != null;
    }

    /** Echten (nicht von BauHilfe stammenden) Block auf den gleich aussehenden umstellen. true = umgestellt */
    private boolean fix(Block b) {
        Material m = b.getType();
        if (!convert || !hidden(m) || tracked(b)) return false;
        BlockData old = b.getBlockData();
        BlockData now;
        if (m == CustomMaterials.HIDDEN_SLAB) {
            Slab s = (Slab) Material.OAK_SLAB.createBlockData();
            s.setType(((Slab) old).getType());
            now = s;
        } else {
            Stairs o = (Stairs) old;
            Stairs s = (Stairs) Material.OXIDIZED_CUT_COPPER_STAIRS.createBlockData();
            s.setFacing(o.getFacing());
            s.setHalf(o.getHalf());
            s.setShape(o.getShape());
            now = s;
        }
        ((Waterlogged) now).setWaterlogged(((Waterlogged) old).isWaterlogged());
        b.setBlockData(now, false);
        return true;
    }

    // ------------------------------------------------------------------ Abdeckung gegen Durchgucken
    // Minecraft zeichnet die Seite eines Nachbarblocks nicht, die an einer vollen Seite einer Stufe/Treppe liegt.
    // Ist die Basis (mit Paket) unsichtbar, fehlt diese Seite -> man schaut durchs Glas in den Nachbarblock.
    // Deshalb dort eine hauchduenne Scheibe des Nachbarblocks zeichnen (nur fuer Spieler mit Paket).

    private static final BlockFace[] SIDES = {BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.WEST, BlockFace.EAST};

    /** Volle Seiten der Basis (alle vier Halbwuerfel an dieser Seite belegt). */
    static List<BlockFace> fullFaces(Block b) {
        boolean[][][] cell = new boolean[2][2][2];
        for (org.bukkit.util.BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            boolean abs = box.getMaxX() > 1.001 || box.getMaxY() > 1.001 || box.getMaxZ() > 1.001
                    || box.getMinX() < -0.001 || box.getMinY() < -0.001 || box.getMinZ() < -0.001;
            double ox = abs ? b.getX() : 0, oy = abs ? b.getY() : 0, oz = abs ? b.getZ() : 0;
            for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
                double cx = x * 0.5 + 0.25, cy = y * 0.5 + 0.25, cz = z * 0.5 + 0.25;
                if (box.getMinX() - ox < cx && cx < box.getMaxX() - ox && box.getMinY() - oy < cy && cy < box.getMaxY() - oy
                        && box.getMinZ() - oz < cz && cz < box.getMaxZ() - oz) cell[x][y][z] = true;
            }
        }
        List<BlockFace> out = new ArrayList<>();
        for (BlockFace f : SIDES) {
            boolean full = true;
            for (int a = 0; a < 2 && full; a++) for (int c = 0; c < 2 && full; c++) {
                int x, y, z;
                if (f.getModY() != 0) { x = a; y = f.getModY() > 0 ? 1 : 0; z = c; }
                else if (f.getModX() != 0) { x = f.getModX() > 0 ? 1 : 0; y = a; z = c; }
                else { x = a; y = c; z = f.getModZ() > 0 ? 1 : 0; }
                if (!cell[x][y][z]) full = false;
            }
            if (full) out.add(f);
        }
        return out;
    }

    /** Scheiben fuer die verdeckten Seiten der Nachbarn zeichnen (Display steht im Block b, gehoert zu dessen Anzeige). */
    static void spawnCaps(Block b, java.util.function.Consumer<org.bukkit.entity.Display> tag) {
        if (!hidden(b.getType())) return;
        float t = 0.002f;
        for (BlockFace f : fullFaces(b)) {
            Block n = b.getRelative(f);
            if (!n.getType().isOccluding()) continue;
            BlockData look = n.getBlockData();
            // Scheibe direkt an der Grenzflaeche, im Nachbarblock (dort ist dessen Seite)
            float x0 = 0, y0 = 0, z0 = 0, sx = 1, sy = 1, sz = 1;
            switch (f) {
                case DOWN -> { y0 = -t; sy = t; }
                case UP -> { y0 = 1; sy = t; }
                case NORTH -> { z0 = -t; sz = t; }
                case SOUTH -> { z0 = 1; sz = t; }
                case WEST -> { x0 = -t; sx = t; }
                default -> { x0 = 1; sx = t; }
            }
            org.joml.Matrix4f m = new org.joml.Matrix4f().translate(x0, y0, z0).scale(sx, sy, sz);
            b.getWorld().spawn(b.getLocation(), org.bukkit.entity.BlockDisplay.class, d -> {
                d.setBlock(look);
                d.setTransformationMatrix(m);
                d.setPersistent(true);
                d.addScoreboardTag("bauhilfe");
                tag.accept(d);
                Paket.packOnly(d);
            });
        }
    }

    /** Nachbar geaendert: unsichtbare Basen daneben neu zeichnen (Scheiben passen sonst nicht mehr). */
    private void neighbourChanged(Block changed) {
        boolean any = false; // meist keine unsichtbare Basis daneben: dann keine Aufgabe einplanen
        for (BlockFace f : SIDES) if (hidden(changed.getRelative(f).getType())) any = true;
        if (!any) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (BlockFace f : SIDES) {
                Block n = changed.getRelative(f);
                if (n.getType() == CustomMaterials.HIDDEN_SLAB) slabs.redraw(n);
                else if (n.getType() == CustomMaterials.HIDDEN_STAIRS) stairs.redraw(n);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Test, nichts gesetzt
        neighbourChanged(e.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyBreak(org.bukkit.event.block.BlockBreakEvent e) {
        neighbourChanged(e.getBlock());
    }

    // ------------------------------------------------------------------ Laden

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent e) {
        // eine Runde spaeter: dann haben WoolSlabs/WoolStairs ihre alten Basen schon umgestellt
        Chunk c = e.getChunk();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (c.isLoaded()) scan(c);
        });
    }

    void scan(Chunk c) {
        boolean any = false;
        for (BlockData d : hiddenStates) {
            if (c.contains(d)) {
                any = true;
                break;
            }
        }
        if (!any) return;
        // Chunks mit eigenen Basen (Glas-Stufen) treffen hier bei jedem Laden zu: die Suche ueber alle Bloecke
        // laeuft deshalb asynchron auf einem Schnappschuss, im Haupt-Thread nur noch die Fundstellen
        ChunkSnapshot snap = c.getChunkSnapshot(false, false, false);
        org.bukkit.World world = c.getWorld();
        int minY = world.getMinHeight(), maxY = world.getMaxHeight();
        int cx = c.getX(), cz = c.getZ();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<int[]> found = new ArrayList<>();
            for (int y = minY; y < maxY; y++) {
                if (snap.isSectionEmpty((y - minY) >> 4)) {
                    y |= 15;
                    continue;
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (hidden(snap.getBlockType(x, y, z))) found.add(new int[]{x, y, z});
                    }
                }
            }
            if (found.isEmpty()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!world.isChunkLoaded(cx, cz)) return;
                Chunk now = world.getChunkAt(cx, cz);
                int n = 0;
                for (int[] p : found) if (fix(now.getBlock(p[0], p[1], p[2]))) n++;
                if (n > 0) plugin.getLogger().info("Chunk " + cx + "," + cz + " (" + world.getName()
                        + "): " + n + " echte Kupfertreppen/versteinerte Stufen umgestellt (sonst mit Paket unsichtbar)");
            });
        });
    }

    // ------------------------------------------------------------------ Setzen, Wachs, Axt

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return;
        Block b = e.getBlockPlaced();
        if (!hidden(b.getType())) return;
        // BauHilfe setzt seine Basis auch ueber dieses Ereignis und merkt sie sich danach -> einen Tick warten
        Bukkit.getScheduler().runTask(plugin, () -> fix(b));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        Block b = e.getBlock();
        Material to = e.getBlockData().getMaterial();
        // Wachs auf eine echte oxidierte Kupfertreppe: wuerde mit Paket unsichtbar
        if (to == CustomMaterials.HIDDEN_STAIRS && b.getType() != CustomMaterials.HIDDEN_STAIRS && !tracked(b)) {
            e.setCancelled(true);
            if (e.getEntity() instanceof Player p) p.sendActionBar(Lang.tr(net.kyori.adventure.text.format.NamedTextColor.GRAY, "paket.kein-wachs"));
            return;
        }
        // Axt an der Basis einer Glas-Treppe: Wachs bliebe ab und die Kupfertreppe sichtbar
        if (b.getType() == CustomMaterials.HIDDEN_STAIRS && to != CustomMaterials.HIDDEN_STAIRS && tracked(b)
                && e.getEntity() instanceof Player) {
            e.setCancelled(true);
        }
    }

    /** Falls Wachs/Axt kein Ereignis ausloesen: einen Tick spaeter nachsehen und richtigstellen. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock();
        Material m = b.getType();
        if (m != Material.OXIDIZED_CUT_COPPER_STAIRS && m != CustomMaterials.HIDDEN_STAIRS) return;
        boolean wasBase = m == CustomMaterials.HIDDEN_STAIRS && tracked(b);
        BlockData before = b.getBlockData();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (b.getType() == CustomMaterials.HIDDEN_STAIRS) {
                fix(b);
            } else if (wasBase && b.getType() == Material.OXIDIZED_CUT_COPPER_STAIRS) {
                b.setBlockData(before, false);
            }
        });
    }
}
