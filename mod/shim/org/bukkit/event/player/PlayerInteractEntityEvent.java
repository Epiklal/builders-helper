package org.bukkit.event.player;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.EquipmentSlot;

public class PlayerInteractEntityEvent extends CancellableEvent {
    private Player player;
    private Entity rightClicked;
    private EquipmentSlot hand;

    public PlayerInteractEntityEvent(Player player, Entity rightClicked, EquipmentSlot hand) {
        this.player = player;
        this.rightClicked = rightClicked;
        this.hand = hand;
    }

    public Player getPlayer() { return player; }
    public Entity getRightClicked() { return rightClicked; }
    public EquipmentSlot getHand() { return hand; }
}
