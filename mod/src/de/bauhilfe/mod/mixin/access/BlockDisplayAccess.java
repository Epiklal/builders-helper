package de.bauhilfe.mod.mixin.access;

import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.BlockDisplay.class)
public interface BlockDisplayAccess {
    @Invoker("getBlockState") BlockState bauhilfe$getBlockState();
    @Invoker("setBlockState") void bauhilfe$setBlockState(BlockState s);
}
