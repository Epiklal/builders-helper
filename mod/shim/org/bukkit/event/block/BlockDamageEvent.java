package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

public class BlockDamageEvent extends CancellableEvent {
    private Player player;
    private Block block;
    private ItemStack itemInHand;
    private boolean instaBreak;

    public BlockDamageEvent(Player player, Block block, ItemStack itemInHand, boolean instaBreak) {
        this.player = player;
        this.block = block;
        this.itemInHand = itemInHand;
        this.instaBreak = instaBreak;
    }

    public Player getPlayer() { return player; }
    public Block getBlock() { return block; }
    public ItemStack getItemInHand() { return itemInHand; }
    public boolean isInstaBreak() { return instaBreak; }
    public void setInstaBreak(boolean b) { instaBreak = b; }
}
