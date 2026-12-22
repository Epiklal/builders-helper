package org.bukkit.block.data.type;

import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;

public interface Wall extends Waterlogged {
    boolean isUp();
    void setUp(boolean up);
    Height getHeight(BlockFace face);
    void setHeight(BlockFace face, Height height);

    enum Height { NONE, LOW, TALL }
}
