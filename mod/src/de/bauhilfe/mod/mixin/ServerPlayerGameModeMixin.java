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
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;", ordinal = 0), cancellable = true)
    private void bauhilfe$rightClickBlock(ServerPlayer p, Level lv, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult r = Hooks.useItemOn(p, lv, stack, hand, hit);
        if (r != null) cir.setReturnValue(r);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult bauhilfe$useBlockWithItem(BlockState st, ItemStack s, Level lv, Player p, InteractionHand h, BlockHitResult hit, Operation<InteractionResult> op) {
        return Hooks.denyBlockUse() ? InteractionResult.PASS : op.call(st, s, lv, p, h, hit);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;useWithoutItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult bauhilfe$useBlock(BlockState st, Level lv, Player p, BlockHitResult hit, Operation<InteractionResult> op) {
        return Hooks.denyBlockUse() ? InteractionResult.PASS : op.call(st, lv, p, hit);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult bauhilfe$useItemOnBlock(ItemStack s, UseOnContext ctx, Operation<InteractionResult> op) {
        return Hooks.denyItemUse() ? InteractionResult.PASS : op.call(s, ctx);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void bauhilfe$useItemOnDone(ServerPlayer p, Level lv, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        Hooks.useItemOnDone();
    }

    @Inject(method = "useItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"), cancellable = true)
    private void bauhilfe$rightClickAir(ServerPlayer p, Level lv, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (Hooks.useItem(p, lv, stack, hand)) cir.setReturnValue(InteractionResult.PASS);
    }

    @Inject(method = "handleBlockBreakAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getAbilities()Lnet/minecraft/world/entity/player/Abilities;", ordinal = 0), cancellable = true)
    private void bauhilfe$leftClick(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face, int maxY, int seq, CallbackInfo ci) {
        if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK && Hooks.leftClickBlock(player, level, pos, face)) ci.cancel();
    }

    @Inject(method = "handleBlockBreakAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z", ordinal = 1), cancellable = true)
    private void bauhilfe$damage(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face, int maxY, int seq, CallbackInfo ci, @Local(ordinal = 0) float progress) {
        if (Hooks.blockDamage(player, level, pos, progress)) ci.cancel();
    }

    @Inject(method = "abortDestroyBlock", at = @At("HEAD"))
    private void bauhilfe$abort(BlockPos pos, int seq, CallbackInfo ci) { Hooks.blockDamageAbort(player, level, pos); }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void bauhilfe$break(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (Hooks.blockBreak(player, level, pos)) cir.setReturnValue(false);
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void bauhilfe$breakDone(BlockPos pos, CallbackInfoReturnable<Boolean> cir) { Hooks.blockBreakDone(); }
}
