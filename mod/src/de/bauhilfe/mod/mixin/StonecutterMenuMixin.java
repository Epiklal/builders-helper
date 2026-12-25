package de.bauhilfe.mod.mixin;

import de.bauhilfe.mod.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.StonecutterMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Klick auf das Ergebnis des Steinschneiders (clicked steht nur in der Oberklasse). */
@Mixin(AbstractContainerMenu.class)
public abstract class StonecutterMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void bauhilfe$cut(int slot, int button, ContainerInput input, Player p, CallbackInfo ci) {
        if (slot == StonecutterMenu.RESULT_SLOT && (Object) this instanceof StonecutterMenu saw
                && p instanceof ServerPlayer sp && Hooks.stonecutter(sp, saw)) ci.cancel();
    }
}
