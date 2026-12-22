package org.bukkit.util;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public class Transformation {
    private final Vector3f translation, scale;
    private final Quaternionf left, right;

    public Transformation(Vector3f translation, Quaternionf leftRotation, Vector3f scale, Quaternionf rightRotation) {
        this.translation = new Vector3f(translation);
        this.left = new Quaternionf(leftRotation);
        this.scale = new Vector3f(scale);
        this.right = new Quaternionf(rightRotation);
    }

    public Vector3f getTranslation() { return translation; }
    public Quaternionf getLeftRotation() { return left; }
    public Vector3f getScale() { return scale; }
    public Quaternionf getRightRotation() { return right; }

    public com.mojang.math.Transformation toVanilla() {
        return new com.mojang.math.Transformation(translation, left, scale, right);
    }
}
