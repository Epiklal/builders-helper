package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.mixin.access.DisplayAccess;
import net.minecraft.world.entity.Display;
import org.bukkit.util.Transformation;

public class CraftDisplay extends CraftEntity implements org.bukkit.entity.Display {
    CraftDisplay(Display e) { super(e); }

    protected DisplayAccess access() { return (DisplayAccess) entity; }

    @Override public void setBrightness(Brightness b) {
        access().bauhilfe$setBrightnessOverride(b == null ? null : new net.minecraft.util.Brightness(b.blockLight(), b.skyLight()));
    }

    @Override public void setViewRange(float r) { access().bauhilfe$setViewRange(r); }
    @Override public void setTransformation(Transformation t) { access().bauhilfe$setTransformation(t.toVanilla()); }
    @Override public void setTransformationMatrix(org.joml.Matrix4f m) { access().bauhilfe$setTransformation(new com.mojang.math.Transformation(m)); }
}
