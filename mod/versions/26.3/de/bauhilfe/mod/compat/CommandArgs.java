package de.bauhilfe.mod.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.Entity;

/** Text-Argument fuer Befehle; ab 26.4 nimmt Minecraft nur noch eigene Argument-Typen an. */
public final class CommandArgs {
    private CommandArgs() {}

    public static ArgumentType<String> greedyString() { return com.mojang.brigadier.arguments.StringArgumentType.greedyString(); }

    public static String getString(CommandContext<?> ctx, String name) { return com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, name); }

    /** Vorschlaege fuer den Befehl; bekommt die ausfuehrende Entity (null = Konsole). */
    public interface Suggest {
        CompletableFuture<Suggestions> suggest(Entity sender, SuggestionsBuilder b);
    }

    public static SuggestionProvider<CommandSourceStack> suggestions(Suggest fn) {
        return (c, b) -> fn.suggest(c.getSource() instanceof net.minecraft.commands.CommandSourceStack s ? s.getEntity() : null, b);
    }

    /** Bedingung fuer den Befehlsbaum. Ab 26.4 sind nur serialisierbare Rechte-Pruefungen erlaubt. */
    public static java.util.function.Predicate<CommandSourceStack> requirement(java.util.function.Predicate<CommandSourceStack> check) {
        return check;
    }
}
