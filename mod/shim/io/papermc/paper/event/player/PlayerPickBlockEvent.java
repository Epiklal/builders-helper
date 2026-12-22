package io.papermc.paper.event.player;

public class PlayerPickBlockEvent extends org.bukkit.event.CancellableEvent {
    private final org.bukkit.entity.Player player;
    private final org.bukkit.block.Block block;

    public PlayerPickBlockEvent(org.bukkit.entity.Player player, org.bukkit.block.Block block) {
        this.player = player;
        this.block = block;
    }

    public org.bukkit.entity.Player getPlayer() { return player; }
    public org.bukkit.block.Block getBlock() { return block; }
}
