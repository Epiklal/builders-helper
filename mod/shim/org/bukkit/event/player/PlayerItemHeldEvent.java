package org.bukkit.event.player;

import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;

public class PlayerItemHeldEvent extends CancellableEvent {
    private Player player;
    private int previousSlot;
    private int newSlot;

    public PlayerItemHeldEvent(Player player, int previousSlot, int newSlot) {
        this.player = player;
        this.previousSlot = previousSlot;
        this.newSlot = newSlot;
    }

    public Player getPlayer() { return player; }
    public int getPreviousSlot() { return previousSlot; }
    public int getNewSlot() { return newSlot; }
}
