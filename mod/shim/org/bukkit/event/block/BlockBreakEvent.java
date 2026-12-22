package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.CancellableEvent;

public class BlockBreakEvent extends CancellableEvent {
    private Block block;
    private Player player;

    public BlockBreakEvent(Block block, Player player) {
        this.block = block;
        this.player = player;
    }

    public Block getBlock() { return block; }
    public Player getPlayer() { return player; }
    private boolean dropItems = true;
    private int expToDrop;

    public boolean isDropItems() { return dropItems; }
    public void setDropItems(boolean d) { dropItems = d; }
    public int getExpToDrop() { return expToDrop; }
    public void setExpToDrop(int e) { expToDrop = e; expChanged = true; }
    private boolean expChanged;
    public boolean expChanged() { return expChanged; }
}
