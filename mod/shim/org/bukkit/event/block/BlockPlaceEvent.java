package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class BlockPlaceEvent extends CancellableEvent {
    private Block blockPlaced;
    private BlockState blockReplacedState;
    private Block blockAgainst;
    private ItemStack itemInHand;
    private Player player;
    private boolean canBuild;
    private EquipmentSlot hand;

    public BlockPlaceEvent(Block blockPlaced, BlockState blockReplacedState, Block blockAgainst, ItemStack itemInHand, Player player, boolean canBuild, EquipmentSlot hand) {
        this.blockPlaced = blockPlaced;
        this.blockReplacedState = blockReplacedState;
        this.blockAgainst = blockAgainst;
        this.itemInHand = itemInHand;
        this.player = player;
        this.canBuild = canBuild;
        this.hand = hand;
    }

    public Block getBlockPlaced() { return blockPlaced; }
    public BlockState getBlockReplacedState() { return blockReplacedState; }
    public Block getBlockAgainst() { return blockAgainst; }
    public ItemStack getItemInHand() { return itemInHand; }
    public Player getPlayer() { return player; }
    public boolean isCanBuild() { return canBuild; }
    public EquipmentSlot getHand() { return hand; }
    public Block getBlock() { return blockPlaced; }
    public boolean canBuild() { return canBuild; }
    public void setBuild(boolean b) { canBuild = b; }
}
