package de.bauhilfe.mod.mixin;

import com.mojang.brigadier.CommandDispatcher;
import de.bauhilfe.mod.BauHilfeMod;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Shadow @Final private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void bauhilfe$register(Commands.CommandSelection sel, CommandBuildContext ctx, CallbackInfo ci) {
        BauHilfeMod.registerCommands(dispatcher);
    }
}
