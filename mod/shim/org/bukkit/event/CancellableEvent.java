package org.bukkit.event;

/** Hilfsklasse der Shim: Event mit Abbruch-Flag. */
public abstract class CancellableEvent extends Event implements Cancellable {
    private boolean cancelled;

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
}
