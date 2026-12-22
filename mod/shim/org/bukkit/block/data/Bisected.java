package org.bukkit.block.data;

public interface Bisected extends BlockData {
    Half getHalf();
    void setHalf(Half half);

    enum Half { TOP, BOTTOM }
}
