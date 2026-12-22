package de.bauhilfe.mod.mixin.access;

import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.ItemDisplay.class)
public interface ItemDisplayAccess {
    @Invoker("getItemStack") ItemStack bauhilfe$getItemStack();
    @Invoker("setItemStack") void bauhilfe$setItemStack(ItemStack s);
    @Invoker("setItemTransform") void bauhilfe$setItemTransform(ItemDisplayContext c);
}
