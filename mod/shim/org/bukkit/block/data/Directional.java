package org.bukkit.block.data;

import java.util.Set;
import org.bukkit.block.BlockFace;

public interface Directional extends BlockData {
    BlockFace getFacing();
    void setFacing(BlockFace facing);
    Set<BlockFace> getFaces();
}
