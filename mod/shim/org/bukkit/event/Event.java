package org.bukkit.event;

public abstract class Event {
    public enum Result { DENY, DEFAULT, ALLOW }

    /** Feuert das Event an alle Listener; true, wenn es nicht abgebrochen wurde. */
    public boolean callEvent() {
        org.bukkit.Bukkit.getPluginManager().callEvent(this);
        return !(this instanceof Cancellable c) || !c.isCancelled();
    }

    public String getEventName() { return getClass().getSimpleName(); }
}
