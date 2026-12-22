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
import de.bauhilfe.mod.BauHilfeMod;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "loadLevel", at = @At("TAIL"))
    private void bauhilfe$loaded(CallbackInfo ci) { BauHilfeMod.serverStarted((MinecraftServer) (Object) this); }

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void bauhilfe$tick(BooleanSupplier hasTime, CallbackInfo ci) { BauHilfeMod.tick(); }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void bauhilfe$stop(CallbackInfo ci) { BauHilfeMod.serverStopping(); }

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void bauhilfe$save(boolean silent, boolean flush, boolean force, CallbackInfoReturnable<Boolean> cir) { BauHilfeMod.saveAll(); }
}
