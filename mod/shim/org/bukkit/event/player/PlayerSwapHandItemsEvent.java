package org.bukkit.event.player;

import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.ItemStack;

public class PlayerSwapHandItemsEvent extends CancellableEvent {
    private Player player;
    private ItemStack mainHandItem;
    private ItemStack offHandItem;

    public PlayerSwapHandItemsEvent(Player player, ItemStack mainHandItem, ItemStack offHandItem) {
        this.player = player;
        this.mainHandItem = mainHandItem;
        this.offHandItem = offHandItem;
    }

    public Player getPlayer() { return player; }
    public ItemStack getMainHandItem() { return mainHandItem; }
    public ItemStack getOffHandItem() { return offHandItem; }
}
