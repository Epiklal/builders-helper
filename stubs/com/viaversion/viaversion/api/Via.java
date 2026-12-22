package com.viaversion.viaversion.api;
/** Nur zum Kompilieren (ViaVersion ist optional). Kommt nicht ins Jar. */
public final class Via {
    public static Api getAPI() { throw new UnsupportedOperationException(); }
    public interface Api { int getPlayerVersion(java.util.UUID player); }
}
