package org.bukkit.event.player;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

public class PlayerInteractEvent extends Event implements Cancellable {
    private final Player player;
    private final Action action;
    private final ItemStack item;
    private final Block clickedBlock;
    private final BlockFace blockFace;
    private final EquipmentSlot hand;
    private final Vector clickedPosition;
    private Result useBlock = Result.DEFAULT;
    private Result useItem = Result.DEFAULT;

    public PlayerInteractEvent(Player player, Action action, ItemStack item, Block clickedBlock, BlockFace face, EquipmentSlot hand, Vector clickedPosition) {
        this.player = player;
        this.action = action;
        this.item = item == null || item.isEmpty() ? null : item;
        this.clickedBlock = clickedBlock;
        this.blockFace = face;
        this.hand = hand;
        this.clickedPosition = clickedPosition;
        Material type = clickedBlock == null ? null : clickedBlock.getType();
        if (type == null || type.isAir()) useBlock = Result.DENY;
    }

    public Player getPlayer() { return player; }
    public Action getAction() { return action; }
    public ItemStack getItem() { return item; }
    public boolean hasItem() { return item != null; }
    public Material getMaterial() { return item == null ? Material.AIR : item.getType(); }
    public Block getClickedBlock() { return clickedBlock; }
    public boolean hasBlock() { return clickedBlock != null; }
    public BlockFace getBlockFace() { return blockFace; }
    public EquipmentSlot getHand() { return hand; }
    public Vector getClickedPosition() { return clickedPosition == null ? null : clickedPosition.clone(); }
    public Result useInteractedBlock() { return useBlock; }
    public Result useItemInHand() { return useItem; }
    public void setUseInteractedBlock(Result r) { useBlock = r; }
    public void setUseItemInHand(Result r) { useItem = r; }

    @Override public boolean isCancelled() { return useBlock == Result.DENY; }

    @Override public void setCancelled(boolean cancel) {
        setUseInteractedBlock(cancel ? Result.DENY : useBlock == Result.DENY ? Result.DEFAULT : useBlock);
        setUseItemInHand(cancel ? Result.DENY : useItem == Result.DENY ? Result.DEFAULT : useItem);
    }
}
