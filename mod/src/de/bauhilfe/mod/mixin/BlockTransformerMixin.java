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
@Mixin(BlockTransformer.class)
public abstract class BlockTransformerMixin {
    @Unique private static boolean bauhilfe$cancelled;

    @WrapOperation(method = "transformBlock*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean bauhilfe$change(Level level, BlockPos pos, BlockState to, int flags, Operation<Boolean> op, @Local(argsOnly = true) UseOnContext ctx) {
        if (Hooks.changeBlock(ctx.getPlayer(), level, pos, to)) {
            bauhilfe$cancelled = true;
            return false;
        }
        return op.call(level, pos, to, flags);
    }

    @Inject(method = "transformBlock*", at = @At(value = "INVOKE", target = de.bauhilfe.mod.compat.Targets.LEVEL_PLAY_SOUND_AT_POS), cancellable = true)
    private void bauhilfe$stop(CallbackInfoReturnable<InteractionResult> cir) {
        if (bauhilfe$cancelled) {
            bauhilfe$cancelled = false;
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
