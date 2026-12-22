package de.bauhilfe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

/**
 * Kleine Bruecke zu Server-Interna (Paper laeuft mit Mojang-Namen), fuer Dinge, die die API nicht kann.
 * Alles in try/catch: Falls sich bei einem Update etwas aendert, faellt nur die Komfortfunktion weg.
 */
final class Nms {

    private Nms() {
    }

    /** Entity soll das Platzieren von Bloecken nicht verhindern (Vanilla prueft "blocksBuilding"). */
    static void allowBuildingThrough(Entity entity) {
        try {
            ((CraftEntity) entity).getHandle().blocksBuilding = false;
        } catch (Throwable ignored) {
        }
    }

    /**
     * Block-Zustand aus allen Nachbarn neu berechnen, genau wie Vanilla beim Setzen
     * (z.B. Treppen-Ecken). Ohne Nachbar-Updates, nur der Block selbst.
     */
    static void recomputeFromNeighbours(Block block) {
        try {
            net.minecraft.server.level.ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) block.getWorld()).getHandle();
            BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
            net.minecraft.world.level.block.state.BlockState updated =
                    net.minecraft.world.level.block.Block.updateFromNeighbourShapes(state, level, pos);
            if (updated != state) level.setBlock(pos, updated, 2);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Wie ein normaler Rechtsklick des Spielers auf einen Block (Bloecke setzen, Tueren oeffnen, ...),
     * inklusive aller Bukkit-Events. Gibt true zurueck, wenn etwas passiert ist.
     */
    static boolean useItemOn(Player player, EquipmentSlot slot, Block block, BlockFace face, Vector hitPos) {
        try {
            ServerPlayer sp = ((CraftPlayer) player).getHandle();
            InteractionHand hand = slot == EquipmentSlot.OFF_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            BlockHitResult hit = new BlockHitResult(
                    new Vec3(hitPos.getX(), hitPos.getY(), hitPos.getZ()),
                    Direction.valueOf(face.name()),
                    new BlockPos(block.getX(), block.getY(), block.getZ()),
                    false);
            InteractionResult result = sp.gameMode.useItemOn(sp, sp.level(), sp.getItemInHand(hand), hand, hit);
            if (result.consumesAction()) player.swingHand(slot); // Paper-API statt NMS swing() (Signatur hat sich in 26.3 geaendert)
            return result.consumesAction();
        } catch (Throwable t) {
            return false;
        }
    }
}
