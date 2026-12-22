package org.bukkit.block.data.type;

import org.bukkit.block.data.Waterlogged;

public interface Slab extends Waterlogged {
    Type getType();
    void setType(Type type);

    enum Type { TOP, BOTTOM, DOUBLE }
}
