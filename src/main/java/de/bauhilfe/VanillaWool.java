package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Minecraft 26.3 hat echte Woll-Stufen und -Treppen. Aeltere Clients (ueber ViaBackwards) kennen sie nicht.
 * BauHilfe fuehrt jede echte Woll-Stufe/-Treppe in seiner Liste und legt eine Woll-Huelle darueber, die nur alte
 * Clients sehen (OldClients). Ueber BauHilfe gesetzte sind schon erfasst; hier werden die uebrigen uebernommen
 * (z.B. per WorldEdit oder vor diesem Update gesetzt).
 *
 * Jeder Chunk wird einmal durchsucht (Merker im Chunk), die Suche laeuft asynchron auf einem Schnappschuss.
 * /bauhilfe wolle-umwandeln durchsucht alle geladenen Chunks erneut (z.B. nach WorldEdit).
 */
final class VanillaWool implements Listener {

    private static final int CHECK_VERSION = 3; // 2 = Vanilla-Block bleibt, nur Eintrag + Huelle fuer alte Clients; 3 = auch Beton

    private final BauHilfePlugin plugin;
    private final WoolSlabs slabs;
    private final WoolStairs stairs;
    private final NamespacedKey checkedKey;
    private final Set<Material> types = EnumSet.noneOf(Material.class);

    VanillaWool(BauHilfePlugin plugin, WoolSlabs slabs, WoolStairs stairs) {
        this.plugin = plugin;
        this.slabs = slabs;
        this.stairs = stairs;
        this.checkedKey = plugin.key("vanilla_wool_checked");
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isBlock()) continue;
            if (CustomMaterials.vanillaWool(m, false) != null || CustomMaterials.vanillaWool(m, true) != null) types.add(m);
        }
    }

    /** Gibt es die Bloecke in dieser Server-Version ueberhaupt? (auf 26.2 nicht) */
    boolean active() {
        return !types.isEmpty();
    }

    /** Beim Start: alle schon geladenen Chunks (noch nicht gepruefte) durchsuchen. */
    void scanLoaded() {
        if (!active()) return;
        for (World w : Bukkit.getWorlds()) for (Chunk c : w.getLoadedChunks()) scan(c, false, null);
    }

    /** Alle geladenen Chunks erneut durchsuchen; meldet am Ende die Anzahl. */
    void rescanAll(java.util.function.IntConsumer done) {
        if (!active()) {
            done.accept(0);
            return;
        }
        List<Chunk> chunks = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) chunks.addAll(List.of(w.getLoadedChunks()));
        int[] remaining = {chunks.size()};
        int[] total = {0};
        if (chunks.isEmpty()) {
            done.accept(0);
            return;
        }
        for (Chunk c : chunks) {
            scan(c, true, n -> {
                total[0] += n;
                if (--remaining[0] == 0) done.accept(total[0]);
            });
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (active()) scan(e.getChunk(), false, null);
    }

    private void scan(Chunk chunk, boolean force, java.util.function.IntConsumer result) {
        if (!force && chunk.getPersistentDataContainer().getOrDefault(checkedKey, PersistentDataType.INTEGER, 0) >= CHECK_VERSION) {
            if (result != null) result.accept(0);
            return;
        }
        World world = chunk.getWorld();
        ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<int[]> found = new ArrayList<>();
            for (int sy = minY; sy < maxY; sy += 16) {
                if (snap.isSectionEmpty((sy - minY) >> 4)) continue;
                for (int y = sy; y < sy + 16 && y < maxY; y++)
                    for (int x = 0; x < 16; x++)
                        for (int z = 0; z < 16; z++)
                            if (types.contains(snap.getBlockType(x, y, z))) found.add(new int[]{x, y, z});
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                int n = 0;
                if (world.isChunkLoaded(cx, cz)) {
                    Chunk c = world.getChunkAt(cx, cz);
                    for (int[] p : found) {
                        Block b = c.getBlock(p[0], p[1], p[2]);
                        if (slabs.convertVanilla(b) || stairs.convertVanilla(b)) n++;
                    }
                    c.getPersistentDataContainer().set(checkedKey, PersistentDataType.INTEGER, CHECK_VERSION);
                    if (n > 0) plugin.getLogger().info(n + " echte Woll-/Beton-Stufen/-Treppen in Chunk " + cx + "," + cz
                            + " (" + world.getName() + ") fuer alte Clients mit Woll-Huelle versehen");
                }
                if (result != null) result.accept(n);
            });
        });
    }
}
