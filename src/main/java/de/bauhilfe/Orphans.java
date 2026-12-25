package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Teil der BauHilfe, dessen Anzeigen verwaisen koennen, wenn der Block ohne Abbau-Ereignis verschwindet
 * (WorldEdit, /fill, /setblock, andere Plugins). Siehe {@link OrphanSweep}.
 */
interface Orphans {

    /** Schluessel der verwaisten Einheit, zu der diese Entity gehoert, oder null (nicht von hier oder in Ordnung). */
    String orphan(Entity en);

    /** Verwaiste Einheit entfernen: Anzeigen und gespeicherte Daten. */
    void drop(World w, String key);

    static String key(Block b) {
        return b.getX() + "," + b.getY() + "," + b.getZ();
    }

    static Block block(World w, String key) {
        String[] p = key.split(",");
        return w.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }

    /** Bloecke, deren Daten im Chunk je Block unter "Praefix + x_y_z" liegen (x, z im Chunk). */
    static List<Block> stored(Chunk c, NamespacedKey prefix) {
        List<Block> out = new ArrayList<>();
        for (NamespacedKey k : c.getPersistentDataContainer().getKeys()) {
            if (!k.getNamespace().equals(prefix.getNamespace()) || !k.getKey().startsWith(prefix.getKey())) continue;
            String[] p = k.getKey().substring(prefix.getKey().length()).split("_");
            try {
                out.add(c.getBlock(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    /**
     * Umgekehrter Fall: Der Block ist eingetragen, hat aber gar keine Anzeige mehr (Absturz zwischen Chunk- und
     * Entity-Speichern) -> neu zeichnen, sonst bleibt nur die unsichtbare Barriere stehen.
     */
    static void respawnMissing(BauHilfePlugin plugin, Chunk chunk, Collection<Entity> entities, NamespacedKey displayKey,
                               Function<Chunk, List<Block>> stored, Consumer<Block> redraw) {
        World w = chunk.getWorld();
        int cx = chunk.getX(), cz = chunk.getZ();
        if (w.isChunkLoaded(cx, cz) && stored.apply(chunk).isEmpty()) return;
        Set<Block> drawn = new HashSet<>();
        for (Entity en : entities) {
            if (en instanceof Display && en.getPersistentDataContainer().has(displayKey)) drawn.add(en.getLocation().getBlock());
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!w.isChunkLoaded(cx, cz)) return;
            for (Block b : stored.apply(w.getChunkAt(cx, cz))) if (!drawn.contains(b)) redraw.accept(b);
        });
    }
}
