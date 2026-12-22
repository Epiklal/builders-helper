package io.papermc.paper.event.player;

public class PlayerPickEntityEvent extends org.bukkit.event.CancellableEvent {
    private final org.bukkit.entity.Player player;
    private final org.bukkit.entity.Entity entity;

    public PlayerPickEntityEvent(org.bukkit.entity.Player player, org.bukkit.entity.Entity entity) {
        this.player = player;
        this.entity = entity;
    }

    public org.bukkit.entity.Player getPlayer() { return player; }
    public org.bukkit.entity.Entity getEntity() { return entity; }
}
