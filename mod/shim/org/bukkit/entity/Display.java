package org.bukkit.entity;

import org.bukkit.util.Transformation;

public interface Display extends Entity {
    void setBrightness(Brightness brightness);
    void setViewRange(float range);
    void setTransformation(Transformation transformation);
    void setTransformationMatrix(org.joml.Matrix4f matrix);

    record Brightness(int blockLight, int skyLight) {
        public int getBlockLight() { return blockLight; }
        public int getSkyLight() { return skyLight; }
    }
}
