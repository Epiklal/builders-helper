package org.bukkit.event.inventory;

import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.Inventory;

/** Kommt in der Mod nur fuer das Ergebnis des Steinschneiders. */
public class InventoryClickEvent extends CancellableEvent {
    private final Inventory inventory;
    private final int rawSlot;

    public InventoryClickEvent(Inventory inventory, int rawSlot) {
        this.inventory = inventory;
        this.rawSlot = rawSlot;
    }

    public Inventory getInventory() { return inventory; }
    public int getRawSlot() { return rawSlot; }
}
