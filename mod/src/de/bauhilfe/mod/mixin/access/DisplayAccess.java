package de.bauhilfe.mod.mixin.access;

import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccess {
    @Invoker("setTransformation") void bauhilfe$setTransformation(com.mojang.math.Transformation t);
    @Invoker("setBrightnessOverride") void bauhilfe$setBrightnessOverride(Brightness b);
    @Invoker("setViewRange") void bauhilfe$setViewRange(float r);
}
