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
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class GamePacketListenerMixin {
    @Shadow public ServerPlayer player;

    @Unique private double bauhilfe$fx, bauhilfe$fy, bauhilfe$fz;
    @Unique private float bauhilfe$fyaw, bauhilfe$fpitch;

    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

    @Inject(method = "handleSetCarriedItem", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void bauhilfe$held(ServerboundSetCarriedItemPacket pkt, CallbackInfo ci) {
        int slot = pkt.getSlot();
        if (slot >= 0 && slot < Inventory.getSelectionSize() && Hooks.held(player, slot)) ci.cancel();
    }

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V", ordinal = 0), cancellable = true)
    private void bauhilfe$swap(ServerboundPlayerActionPacket pkt, CallbackInfo ci) {
        if (Hooks.swap(player)) ci.cancel();
    }

    @WrapOperation(method = "handleInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;interactOn(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult bauhilfe$interact(ServerPlayer p, Entity target, InteractionHand hand, Vec3 at, Operation<InteractionResult> op) {
        if (Hooks.interactEntity(p, target, hand, at)) return InteractionResult.PASS;
        return op.call(p, target, hand, at);
    }

    @WrapOperation(method = "handlePickItemFromBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;tryPickItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void bauhilfe$pickBlock(ServerGamePacketListenerImpl self, ItemStack stack, Operation<Void> op, @Local(argsOnly = true) ServerboundPickItemFromBlockPacket pkt) {
        if (!Hooks.pickBlock(player, pkt.pos())) op.call(self, stack);
    }

    @WrapOperation(method = "handlePickItemFromEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;tryPickItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void bauhilfe$pickEntity(ServerGamePacketListenerImpl self, ItemStack stack, Operation<Void> op, @Local(argsOnly = true) ServerboundPickItemFromEntityPacket pkt) {
        if (!Hooks.pickEntity(player, player.level().getEntity(pkt.id()))) op.call(self, stack);
    }

    @Inject(method = "handlePlayerPositionChange", at = @At("HEAD"))
    private void bauhilfe$moveFrom(double x, double y, double z, float yRot, float xRot, boolean onGround, boolean horizontalCollision, CallbackInfo ci) {
        bauhilfe$fx = player.getX();
        bauhilfe$fy = player.getY();
        bauhilfe$fz = player.getZ();
        bauhilfe$fyaw = player.getYRot();
        bauhilfe$fpitch = player.getXRot();
    }

    @Inject(method = "handlePlayerPositionChange", at = @At("TAIL"))
    private void bauhilfe$moveTo(double x, double y, double z, float yRot, float xRot, boolean onGround, boolean horizontalCollision, CallbackInfo ci) {
        Hooks.move(player, bauhilfe$fx, bauhilfe$fy, bauhilfe$fz, bauhilfe$fyaw, bauhilfe$fpitch);
    }
}
