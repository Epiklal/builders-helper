package org.bukkit.event.player;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

public class PlayerInteractAtEntityEvent extends PlayerInteractEntityEvent {
    private final Vector position;

    public PlayerInteractAtEntityEvent(Player player, Entity clicked, Vector position, EquipmentSlot hand) {
        super(player, clicked, hand);
        this.position = position;
    }

    public Vector getClickedPosition() { return position.clone(); }
}
