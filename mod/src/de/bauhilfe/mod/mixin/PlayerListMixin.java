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
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.bukkit.craftbukkit.entity.CraftEntity;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void bauhilfe$join(Connection c, ServerPlayer p, CommonListenerCookie cookie, CallbackInfo ci) { Hooks.join(p); }

    @Inject(method = "remove", at = @At("HEAD"))
    private void bauhilfe$quit(ServerPlayer p, CallbackInfo ci) { Hooks.quit(p); }

    @Inject(method = "respawn", at = @At("RETURN"))
    private void bauhilfe$respawn(ServerPlayer old, boolean alive, Entity.RemovalReason reason, CallbackInfoReturnable<ServerPlayer> cir) {
        ServerPlayer neu = cir.getReturnValue();
        if (neu == null || neu == old) return;
        // Vanilla kopiert beim Respawn (Tod, Rueckkehr aus dem End) nur eigene Daten: Spieler-PDC
        // (Einstellungen, Modus senkrechte Treppen, Brueckenbreite) selbst mitnehmen.
        var pdc = ((EntityDuck) old).bauhilfe$pdcOrNull();
        if (pdc != null) ((EntityDuck) neu).bauhilfe$setPdc(pdc.copy());
        if (((EntityDuck) old).bauhilfe$wrapper() instanceof CraftEntity ce) ce.rebind(neu);
    }
}
