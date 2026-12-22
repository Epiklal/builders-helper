package de.bauhilfe.mod.mixin;

import com.mojang.brigadier.CommandDispatcher;
import de.bauhilfe.mod.BauHilfeMod;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ab 26.4 haelt Commands den Dispatcher nicht mehr als Feld; die Befehle kommen in registerVanillaCommands dazu. */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Inject(method = "registerVanillaCommands", at = @At("TAIL"))
    private static void bauhilfe$register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection sel,
            CommandBuildContext ctx, CallbackInfo ci) {
        BauHilfeMod.registerCommands(dispatcher);
    }
}
