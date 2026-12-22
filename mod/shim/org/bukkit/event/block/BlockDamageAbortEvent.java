package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;

public class BlockDamageAbortEvent extends Event {
    private Player player;
    private Block block;
    private ItemStack itemInHand;

    public BlockDamageAbortEvent(Player player, Block block, ItemStack itemInHand) {
        this.player = player;
        this.block = block;
        this.itemInHand = itemInHand;
    }

    public Player getPlayer() { return player; }
    public Block getBlock() { return block; }
    public ItemStack getItemInHand() { return itemInHand; }
}
