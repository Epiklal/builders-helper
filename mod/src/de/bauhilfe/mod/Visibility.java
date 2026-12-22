package de.bauhilfe.mod;

import de.bauhilfe.mod.duck.EntityDuck;
import de.bauhilfe.mod.duck.TrackedDuck;
import de.bauhilfe.mod.mixin.access.ChunkMapAccess;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Entities fuer einzelne Spieler aus- und einblenden (wie Player#hideEntity bei Paper). */
public final class Visibility {
    /** Spieler -> Entities, die er nicht sieht, obwohl sie normal sichtbar sind. */
    private static final Map<UUID, Set<UUID>> HIDDEN = new HashMap<>();
    /** Spieler -> Entities, die er sieht, obwohl sie normal unsichtbar sind. */
    private static final Map<UUID, Set<UUID>> SHOWN = new HashMap<>();
    private static boolean anyInvisible;

    private Visibility() {}

    public static boolean canSee(ServerPlayer viewer, Entity e) {
        if (viewer == e) return true;
        boolean def = ((EntityDuck) e).bauhilfe$visibleByDefault();
        if (def) {
            Set<UUID> h = HIDDEN.get(viewer.getUUID());
            return h == null || !h.contains(e.getUUID());
        }
        Set<UUID> s = SHOWN.get(viewer.getUUID());
        return s != null && s.contains(e.getUUID());
    }

    /** Schneller Test fuer den Tracker: muss ueberhaupt gefiltert werden? */
    public static boolean filtering() { return !HIDDEN.isEmpty() || anyInvisible; }

    public static void hide(ServerPlayer viewer, Entity e) {
        if (((EntityDuck) e).bauhilfe$visibleByDefault()) HIDDEN.computeIfAbsent(viewer.getUUID(), k -> new HashSet<>()).add(e.getUUID());
        else remove(SHOWN, viewer.getUUID(), e.getUUID());
        update(viewer, e);
    }

    public static void show(ServerPlayer viewer, Entity e) {
        if (((EntityDuck) e).bauhilfe$visibleByDefault()) remove(HIDDEN, viewer.getUUID(), e.getUUID());
        else SHOWN.computeIfAbsent(viewer.getUUID(), k -> new HashSet<>()).add(e.getUUID());
        update(viewer, e);
    }

    /** Nach setVisibleByDefault: Zaehler pflegen und fuer alle Spieler neu pruefen. */
    public static void refresh(Entity e) {
        if (!((EntityDuck) e).bauhilfe$visibleByDefault()) anyInvisible = true;
        if (!(e.level() instanceof ServerLevel level)) return;
        for (ServerPlayer p : level.players()) update(p, e);
    }

    private static void remove(Map<UUID, Set<UUID>> m, UUID k, UUID v) {
        Set<UUID> s = m.get(k);
        if (s != null && s.remove(v) && s.isEmpty()) m.remove(k);
    }

    private static void update(ServerPlayer viewer, Entity e) {
        if (!(e.level() instanceof ServerLevel level) || viewer.level() != level) return;
        Object tracked = ((ChunkMapAccess) level.getChunkSource().chunkMap).bauhilfe$entityMap().get(e.getId());
        if (tracked instanceof TrackedDuck t) t.bauhilfe$updatePlayer(viewer);
    }

    /** Beim Laden einer Entity, die gespeichert unsichtbar war. */
    public static void markInvisible() { anyInvisible = true; }

    public static void forget(ServerPlayer p) {
        HIDDEN.remove(p.getUUID());
        SHOWN.remove(p.getUUID());
    }

    public static void clear() {
        HIDDEN.clear();
        SHOWN.clear();
        anyInvisible = false;
    }
}
