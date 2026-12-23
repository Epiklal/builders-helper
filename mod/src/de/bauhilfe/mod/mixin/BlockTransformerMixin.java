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
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Axt (abschaben, entwachsen, entrinden) und aehnliche Werkzeuge. */
// NeoForge: transformBlock(ctx) ruft transformBlock(ctx, Holder) auf, daher "transformBlock*".
// Das Event kommt direkt nach dem Berechnen des neuen Zustands (erster getPlayer-Aufruf), also vor
// Beute (Kupferkiste), Verbrauch und Haltbarkeit: bei Abbruch passiert gar nichts.
@Mixin(BlockTransformer.class)
public abstract class BlockTransformerMixin {
    @Inject(method = "transformBlock*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/context/UseOnContext;getPlayer()Lnet/minecraft/world/entity/player/Player;", ordinal = 0), cancellable = true)
    private void bauhilfe$change(CallbackInfoReturnable<InteractionResult> cir, @Local(argsOnly = true) UseOnContext ctx, @Local(ordinal = 1) BlockState to) {
        if (Hooks.changeBlock(ctx.getPlayer(), ctx.getLevel(), ctx.getClickedPos(), to)) cir.setReturnValue(InteractionResult.FAIL);
    }
}
