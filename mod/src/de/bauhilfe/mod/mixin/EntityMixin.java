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
import de.bauhilfe.mod.Visibility;
import de.bauhilfe.mod.duck.EntityDuck;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

@Mixin(Entity.class)
public abstract class EntityMixin implements EntityDuck {
    @Shadow private Entity vehicle;
    @Shadow private Entity.RemovalReason removalReason;

    @Unique private CompoundTag bauhilfe$pdc;
    @Unique private Object bauhilfe$wrapper;
    @Unique private boolean bauhilfe$noPersist;
    @Unique private boolean bauhilfe$invisible;
    @Unique private boolean bauhilfe$noCollide;
    @Unique private boolean bauhilfe$keepInvisible;

    @Override public CompoundTag bauhilfe$pdc() {
        if (bauhilfe$pdc == null) bauhilfe$pdc = new CompoundTag();
        return bauhilfe$pdc;
    }

    @Override public CompoundTag bauhilfe$pdcOrNull() { return bauhilfe$pdc; }
    @Override public void bauhilfe$setPdc(CompoundTag pdc) { bauhilfe$pdc = pdc; }
    @Override public Object bauhilfe$wrapper() { return bauhilfe$wrapper; }
    @Override public void bauhilfe$setWrapper(Object w) { bauhilfe$wrapper = w; }
    @Override public boolean bauhilfe$persist() { return !bauhilfe$noPersist; }
    @Override public void bauhilfe$setPersist(boolean p) { bauhilfe$noPersist = !p; }
    @Override public boolean bauhilfe$visibleByDefault() { return !bauhilfe$invisible; }
    @Override public void bauhilfe$setVisibleByDefault(boolean v) { bauhilfe$invisible = !v; }
    @Override public boolean bauhilfe$collidable() { return !bauhilfe$noCollide; }
    @Override public void bauhilfe$setCollidable(boolean c) { bauhilfe$noCollide = !c; }
    @Override public boolean bauhilfe$keepInvisible() { return bauhilfe$keepInvisible; }
    @Override public void bauhilfe$setKeepInvisible(boolean k) { bauhilfe$keepInvisible = k; }

    @Inject(method = "saveWithoutId", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueOutput;)V", shift = At.Shift.AFTER))
    private void bauhilfe$save(ValueOutput out, CallbackInfo ci) {
        if (bauhilfe$pdc != null && !bauhilfe$pdc.isEmpty()) out.store("BukkitValues", CompoundTag.CODEC, bauhilfe$pdc);
        if (bauhilfe$invisible) out.putBoolean("BauHilfe.Invisible", true);
        if (bauhilfe$noCollide) out.putBoolean("BauHilfe.NoCollide", true);
        // Vanilla speichert das Unsichtbar-Flag nicht; Paper nutzt diesen Schluessel, damit bleiben Welten austauschbar.
        if (bauhilfe$keepInvisible) out.putBoolean("Bukkit.invisible", true);
    }

    @Inject(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;readAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueInput;)V", shift = At.Shift.AFTER))
    private void bauhilfe$load(ValueInput in, CallbackInfo ci) {
        in.read("BukkitValues", CompoundTag.CODEC).ifPresent(t -> bauhilfe$pdc = t);
        bauhilfe$invisible = in.getBooleanOr("BauHilfe.Invisible", false);
        bauhilfe$noCollide = in.getBooleanOr("BauHilfe.NoCollide", false);
        if (bauhilfe$invisible) Visibility.markInvisible();
        if (in.getBooleanOr("Bukkit.invisible", false)) {
            bauhilfe$keepInvisible = true;
            ((Entity) (Object) this).setInvisible(true);
        }
    }

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void bauhilfe$removed(Entity.RemovalReason reason, CallbackInfo ci) {
        if (removalReason == null) Hooks.removed((Entity) (Object) this, reason);
    }

    @Inject(method = "removeVehicle", at = @At("HEAD"))
    private void bauhilfe$dismount(CallbackInfo ci) { Hooks.dismount((Entity) (Object) this, vehicle); }

    @Inject(method = "shouldBeSaved", at = @At("RETURN"), cancellable = true)
    private void bauhilfe$persist(CallbackInfoReturnable<Boolean> cir) { if (bauhilfe$noPersist) cir.setReturnValue(false); }

    @Inject(method = "isPushable", at = @At("RETURN"), cancellable = true)
    private void bauhilfe$pushable(CallbackInfoReturnable<Boolean> cir) { if (bauhilfe$noCollide) cir.setReturnValue(false); }
}
