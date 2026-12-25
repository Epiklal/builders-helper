package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Fragt Schutz-Plugins (z.B. Grundstuecke), ob ein Spieler an einer Stelle bauen darf:
 * ein Test-BlockPlaceEvent wird ausgeloest, aber nichts gesetzt.
 * Die eigenen Listener von BauHilfe ignorieren dieses Event ({@code e instanceof BuildCheck.Probe}).
 */
final class BuildCheck {

    private BuildCheck() {
    }

    /** Nur ein Test, es wird nichts gesetzt. */
    static final class Probe extends BlockPlaceEvent {
        Probe(Block b, Player p, ItemStack item) {
            super(b, b.getState(), b.getRelative(BlockFace.DOWN), item, p, true, EquipmentSlot.HAND);
        }
    }

    /** Abenteuer und Zuschauer duerfen nicht frei bauen (wie in Vanilla). */
    static boolean noBuildMode(Player p) {
        return p.getGameMode() == GameMode.ADVENTURE || p.getGameMode() == GameMode.SPECTATOR;
    }

    static boolean canBuild(Player p, Block b, ItemStack item) {
        Probe e = new Probe(b, p, item);
        Bukkit.getPluginManager().callEvent(e);
        return !e.isCancelled() && e.canBuild();
    }

    /** Alle Zellen pruefen, beim ersten Verbot abbrechen (sonst bekaeme der Spieler hunderte Meldungen). */
    static boolean canBuildAll(Player p, Iterable<Block> cells, ItemStack item) {
        for (Block b : cells) {
            if (!canBuild(p, b, item)) return false;
        }
        return true;
    }
}
