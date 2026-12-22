package io.papermc.paper.event.player;

public class PrePlayerAttackEntityEvent extends org.bukkit.event.CancellableEvent {
    private final org.bukkit.entity.Player player;
    private final org.bukkit.entity.Entity attacked;

    public PrePlayerAttackEntityEvent(org.bukkit.entity.Player player, org.bukkit.entity.Entity attacked) {
        this.player = player;
        this.attacked = attacked;
    }

    public org.bukkit.entity.Player getPlayer() { return player; }
    public org.bukkit.entity.Entity getAttacked() { return attacked; }
}
