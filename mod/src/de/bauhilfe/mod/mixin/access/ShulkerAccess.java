package de.bauhilfe.mod.mixin.access;

import java.util.Optional;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Shulker.class)
public interface ShulkerAccess {
    @Invoker("getRawPeekAmount") int bauhilfe$getRawPeekAmount();
    @Invoker("setRawPeekAmount") void bauhilfe$setRawPeekAmount(int v);
    @Invoker("setVariant") void bauhilfe$setVariant(Optional<DyeColor> c);
}
