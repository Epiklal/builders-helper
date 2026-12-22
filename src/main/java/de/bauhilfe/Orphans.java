package de.bauhilfe;

import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;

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
}
