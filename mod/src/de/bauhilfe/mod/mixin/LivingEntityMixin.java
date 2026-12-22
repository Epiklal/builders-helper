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
import de.bauhilfe.mod.duck.EntityDuck;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow protected boolean dead;

    @Inject(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z", ordinal = 0), cancellable = true)
    private void bauhilfe$damage(ServerLevel level, DamageSource src, float amount, CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) LocalFloatRef damage) {
        float r = Hooks.damage((LivingEntity) (Object) this, src, damage.get());
        if (Float.isNaN(r)) cir.setReturnValue(false);
        else damage.set(r);
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void bauhilfe$die(DamageSource src, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isRemoved() || dead) return;
        if (Hooks.death(self)) ci.cancel();
    }

    // Vanilla setzt das Flag hier nach den Effekten neu (auch im ersten Tick); Paper haelt es mit persistentInvisibility.
    @Inject(method = "updateInvisibilityStatus", at = @At("RETURN"))
    private void bauhilfe$keepInvisible(CallbackInfo ci) {
        if (((EntityDuck) this).bauhilfe$keepInvisible()) ((LivingEntity) (Object) this).setInvisible(true);
    }

    @Inject(method = "isPushable", at = @At("RETURN"), cancellable = true)
    private void bauhilfe$pushable(CallbackInfoReturnable<Boolean> cir) {
        if (!((EntityDuck) this).bauhilfe$collidable()) cir.setReturnValue(false);
    }
}
