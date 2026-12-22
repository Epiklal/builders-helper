package de.bauhilfe.mod.mixin.access;

import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ArmorStand.class)
public interface ArmorStandAccess {
    @Invoker("setSmall") void bauhilfe$setSmall(boolean b);
    @Invoker("setMarker") void bauhilfe$setMarker(boolean b);
}
