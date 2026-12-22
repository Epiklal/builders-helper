package io.papermc.paper.event.player;

public class PlayerPurchaseEvent extends org.bukkit.event.CancellableEvent {
    private final org.bukkit.entity.Player player;

    public PlayerPurchaseEvent(org.bukkit.entity.Player player) {
        this.player = player;
    }

    public org.bukkit.entity.Player getPlayer() { return player; }
}
