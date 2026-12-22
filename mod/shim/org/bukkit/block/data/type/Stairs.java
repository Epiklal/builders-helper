package org.bukkit.block.data.type;

import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Waterlogged;

public interface Stairs extends Bisected, Directional, Waterlogged {
    Shape getShape();
    void setShape(Shape shape);

    enum Shape { STRAIGHT, INNER_LEFT, INNER_RIGHT, OUTER_LEFT, OUTER_RIGHT }
}
