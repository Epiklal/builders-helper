package org.bukkit.block.data;

import java.util.Set;
import org.bukkit.block.BlockFace;

public interface MultipleFacing extends BlockData {
    boolean hasFace(BlockFace face);
    void setFace(BlockFace face, boolean has);
    Set<BlockFace> getFaces();
    Set<BlockFace> getAllowedFaces();
}
