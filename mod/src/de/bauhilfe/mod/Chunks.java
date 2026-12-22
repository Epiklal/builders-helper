package de.bauhilfe.mod;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import de.bauhilfe.mod.mixin.access.ChunkMapAccess;

public final class Chunks {
    private Chunks() {}

    /** Alle voll geladenen Chunks einer Welt. */
    public static List<LevelChunk> loaded(ServerLevel level) {
        List<LevelChunk> out = new ArrayList<>();
        for (ChunkHolder h : ((ChunkMapAccess) level.getChunkSource().chunkMap).bauhilfe$visibleChunkMap().values()) {
            var r = h.getFullChunkFuture().getNow(null);
            if (r == null) continue;
            LevelChunk c = r.orElse(null);
            if (c != null) out.add(c);
        }
        return out;
    }
}
