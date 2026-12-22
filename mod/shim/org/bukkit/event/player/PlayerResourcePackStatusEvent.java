package org.bukkit.event.player;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

public class PlayerResourcePackStatusEvent extends Event {
    private Player player;
    private UUID ID;
    private Status status;

    public PlayerResourcePackStatusEvent(Player player, UUID ID, Status status) {
        this.player = player;
        this.ID = ID;
        this.status = status;
    }

    public Player getPlayer() { return player; }
    public UUID getID() { return ID; }
    public Status getStatus() { return status; }

    public enum Status { SUCCESSFULLY_LOADED, DECLINED, FAILED_DOWNLOAD, ACCEPTED, DOWNLOADED, INVALID_URL, FAILED_RELOAD, DISCARDED;

        public boolean isIntermediate() { return this == ACCEPTED || this == DOWNLOADED; }
    }
}
