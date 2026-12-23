package de.bauhilfe.mod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.bauhilfe.mod.Hooks;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** BlockDispenseEvent (ab 26.4 statisch DispenseBehavior.dispense mit Liste). Bei Abbruch bleibt der Stapel unveraendert. */
@Mixin(DispenserBlock.class)
public abstract class DispenserBlockMixin {
    @WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/dispenser/DispenseBehavior;dispense(Ljava/lang/Iterable;Lnet/minecraft/core/dispenser/BlockSource;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack bauhilfe$dispense(Iterable<DispenseBehavior> behaviors, BlockSource src, ItemStack stack, Operation<ItemStack> op) {
        if (Hooks.dispense(src, stack)) return stack;
        return op.call(behaviors, src, stack);
    }
}
