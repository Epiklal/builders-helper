package de.bauhilfe.mod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import de.bauhilfe.mod.Hooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import de.bauhilfe.mod.duck.FurnaceDuck;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceMixin implements FurnaceDuck {
    @Unique private ItemStack bauhilfe$cookChecked;
    @Unique private boolean bauhilfe$cookDenied;

    @Override public ItemStack bauhilfe$cookChecked() { return bauhilfe$cookChecked; }
    @Override public boolean bauhilfe$cookDenied() { return bauhilfe$cookDenied; }
    @Override public void bauhilfe$setCookCheck(ItemStack checked, boolean denied) {
        bauhilfe$cookChecked = checked;
        bauhilfe$cookDenied = denied;
    }

    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;getBurnDuration(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)I"))
    private static int bauhilfe$fuel(int time, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) AbstractFurnaceBlockEntity be) {
        return Hooks.burnTime(level, pos, be.getItem(1), time);
    }

    // canBurn laeuft jeden Tick, solange der Ofen brennt. Wie bisher wird schon hier gesperrt (dann brennt
    // kein Brennstoff fuer ein gesperrtes Item weg), das Event kommt aber nur, wenn sich das Eingabe-Item aendert.
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;canBurn(Lnet/minecraft/core/NonNullList;ILnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean bauhilfe$cook(boolean can, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) AbstractFurnaceBlockEntity be) {
        if (!can || !Hooks.on(org.bukkit.event.block.BlockCookEvent.class)) return can;
        ItemStack source = be.getItem(0);
        FurnaceDuck d = (FurnaceDuck) be;
        ItemStack last = d.bauhilfe$cookChecked();
        if (last != null && ItemStack.isSameItemSameComponents(last, source)) return !d.bauhilfe$cookDenied();
        boolean denied = Hooks.cook(level, pos, source, ItemStack.EMPTY);
        d.bauhilfe$setCookCheck(source.copyWithCount(1), denied);
        return !denied;
    }
}
