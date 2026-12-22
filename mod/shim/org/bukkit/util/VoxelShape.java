package org.bukkit.util;

import java.util.Collection;

public final class VoxelShape {
    private final java.util.List<BoundingBox> boxes;

    public VoxelShape(net.minecraft.world.phys.shapes.VoxelShape shape) {
        java.util.List<BoundingBox> l = new java.util.ArrayList<>();
        for (net.minecraft.world.phys.AABB a : shape.toAabbs()) l.add(BoundingBox.of(a));
        this.boxes = l;
    }

    public Collection<BoundingBox> getBoundingBoxes() { return boxes; }
}
