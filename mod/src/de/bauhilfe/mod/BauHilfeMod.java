package de.bauhilfe.mod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.io.File;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Startet die Plugin-Logik von BauHilfe auf Fabric, NeoForge und Forge. */
public final class BauHilfeMod {
    public static final Logger LOG = LoggerFactory.getLogger("BuildersHelper");
    public static String loader = "?";
    private static de.bauhilfe.BauHilfePlugin plugin;
    private static boolean enabled;

    private BauHilfeMod() {}

    public static void init(String loaderName) {
        loader = loaderName;
        LOG.info("Builder's Helper {} loaded on {}", version(), loaderName);
    }

    private static String version;

    public static String version() {
        if (version == null) {
            try (var in = BauHilfeMod.class.getResourceAsStream("/bauhilfe-version.txt")) {
                version = in == null ? "dev" : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
            } catch (java.io.IOException e) {
                version = "dev";
            }
        }
        return version;
    }

    public static boolean pluginEnabled() { return enabled; }

    // ------------------------------------------------------------------ Lebenszyklus

    /** Welten sind geladen: Plugin starten. */
    public static void serverStarted(MinecraftServer server) {
        if (plugin != null) return;
        if (Boolean.getBoolean("bauhilfe.audit")) { // Test: alle Mixins sofort anwenden statt beim ersten Laden der Klasse
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
            LOG.info("Mixin audit done");
        }
        CraftServer.start(server);
        File folder = server.getServerDirectory().resolve("config").resolve("buildershelper").toFile();
        folder.mkdirs();
        plugin = new de.bauhilfe.BauHilfePlugin();
        plugin.init(folder);
        enabled = true;
        plugin.setEnabled(true);
        try {
            plugin.onEnable();
        } catch (Throwable t) {
            LOG.error("Builder's Helper could not start", t);
            disable();
        }
    }

    public static void tick() {
        CraftServer s = CraftServer.getOrNull();
        if (s != null && enabled) {
            Hooks.flushPending();
            s.tick();
        }
    }

    public static void serverStopping() {
        if (plugin != null && enabled) {
            try {
                plugin.onDisable();
            } catch (Throwable t) {
                LOG.error("Error while stopping Builder's Helper", t);
            }
        }
        CraftServer s = CraftServer.getOrNull();
        if (s != null) s.shutdown(); // speichert auch die Welt-PDC
        enabled = false;
        plugin = null;
        Visibility.clear();
        Hooks.reset();
        org.bukkit.craftbukkit.CraftWorld.clear();
        CraftServer.stop();
    }

    public static void saveAll() {
        if (CraftServer.getOrNull() != null) org.bukkit.craftbukkit.CraftWorld.saveAll();
    }

    public static void disable() {
        if (plugin != null) plugin.setEnabled(false);
        enabled = false;
    }

    /** Events nur feuern, wenn BauHilfe laeuft und jemand zuhoert. */
    public static boolean active(Class<? extends org.bukkit.event.Event> type) {
        CraftServer s = CraftServer.getOrNull();
        return enabled && s != null && s.hasListeners(type);
    }

    // ------------------------------------------------------------------ Rechte

    public static boolean isOperator(ServerPlayer p) {
        return Permissions.isOperator(p);
    }

    /** null = keine Rechte-Mod gefunden, Standard verwenden. */
    public static Boolean checkPermission(ServerPlayer p, String permission) {
        return Permissions.check(p, permission);
    }

    // ------------------------------------------------------------------ Befehle

    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        for (String label : List.of("buildershelper", "bh", "bauhilfe")) {
            LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label)
                    .requires(de.bauhilfe.mod.compat.CommandArgs.requirement(src -> mayUse(src.getEntity())))
                    .executes(c -> run(c, label, ""))
                    .then(Commands.argument("args", de.bauhilfe.mod.compat.CommandArgs.greedyString())
                            .suggests(de.bauhilfe.mod.compat.CommandArgs.suggestions(BauHilfeMod::suggest))
                            .executes(c -> run(c, label, de.bauhilfe.mod.compat.CommandArgs.getString(c, "args"))));
            d.register(root);
        }
        if (Boolean.getBoolean("bauhilfe.diag")) {
            d.register(Commands.literal("bauhilfe-diag").requires(de.bauhilfe.mod.compat.CommandArgs.requirement(src -> src.getEntity() == null))
                    .then(Commands.argument("args", de.bauhilfe.mod.compat.CommandArgs.greedyString()).executes(c -> {
                        if (c.getSource().getEntity() != null) return 0;
                        String[] a = de.bauhilfe.mod.compat.CommandArgs.getString(c, "args").split(" ");
                        if (a[0].equals("pdc")) {
                            var ch = c.getSource().getServer().overworld().getChunk(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                            c.getSource().sendSystemMessage(net.minecraft.network.chat.Component.literal("pdc " + ((de.bauhilfe.mod.duck.ChunkDuck) ch).bauhilfe$pdcRaw()));
                            return 1;
                        }
                        var server = c.getSource().getServer();
                        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(a[0]));
                        var e = net.minecraft.world.item.ItemStack.EMPTY;
                        var f = new net.minecraft.world.item.ItemStack(item);
                        java.util.List<net.minecraft.world.item.ItemStack> grid = a[1].equals("stairs")
                                ? java.util.List.of(f, e, e, f, f, e, f, f, f) : java.util.List.of(f, f, f, e, e, e, e, e, e);
                        var in = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid);
                        var level = server.overworld();
                        server.getRecipeManager().getRecipes().forEach(h -> {
                            if (h.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe cr && cr.matches(in, level)) {
                                c.getSource().sendSystemMessage(net.minecraft.network.chat.Component.literal("match " + h.id().identifier() + " -> " + cr.assemble(in)));
                            }
                        });
                        var first = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, in, level);
                        c.getSource().sendSystemMessage(net.minecraft.network.chat.Component.literal("first " + first.map(h -> h.id().identifier().toString()).orElse("-")));
                        return 1;
                    })));
        }
    }

    private static CommandSender sender(CommandSourceStack src) {
        if (src.getEntity() instanceof ServerPlayer p) return (CommandSender) CraftEntity.of(p);
        return new ConsoleSender(src);
    }

    private static String[] split(String args) {
        String t = args.trim();
        return t.isEmpty() ? new String[0] : t.split("\\s+");
    }

    /** bauhilfe.use: Spieler brauchen das Recht (Standard: alle), Konsole und Befehlsbloecke immer. */
    private static boolean mayUse(net.minecraft.world.entity.Entity who) {
        return !(who instanceof ServerPlayer p) || CraftServer.getOrNull() == null || CraftServer.get().hasPermission(p, "buildershelper.use");
    }

    private static int run(CommandContext<CommandSourceStack> c, String label, String args) {
        if (plugin == null || !enabled) {
            c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("Builder's Helper is not running."));
            return 0;
        }
        if (!mayUse(c.getSource().getEntity())) {
            c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("You don't have permission to use Builder's Helper."));
            return 0;
        }
        boolean ok = plugin.onCommand(sender(c.getSource()), new Command("buildershelper"), label, split(args));
        return ok ? 1 : 0;
    }

    private static CompletableFuture<Suggestions> suggest(net.minecraft.world.entity.Entity who, SuggestionsBuilder b) {
        if (plugin == null || !enabled || !mayUse(who)) return b.buildFuture();
        String input = b.getRemaining();
        String[] a = input.isEmpty() ? new String[]{""} : input.split(" ", -1);
        CommandSender sender = who instanceof ServerPlayer p ? (CommandSender) CraftEntity.of(p)
                : new ConsoleSender(CraftServer.get().handle().createCommandSourceStack());
        List<String> opts = plugin.onTabComplete(sender, new Command("buildershelper"), "buildershelper", a);
        if (opts == null) return b.buildFuture();
        int start = input.lastIndexOf(' ') + 1;
        SuggestionsBuilder sb = b.createOffset(b.getStart() + start);
        for (String o : opts) sb.suggest(o);
        return sb.buildFuture();
    }

    /** Konsole und Befehlsbloecke. */
    static final class ConsoleSender implements org.bukkit.command.ConsoleCommandSender {
        private final CommandSourceStack src;

        ConsoleSender(CommandSourceStack src) { this.src = src; }

        @Override public String getName() { return src.getTextName(); }
        @Override public boolean hasPermission(String permission) { return true; }
        @Override public void sendMessage(String message) { src.sendSystemMessage(net.minecraft.network.chat.Component.literal(message)); }

        @Override public void sendMessage(net.kyori.adventure.text.Component message) {
            src.sendSystemMessage(net.kyori.adventure.text.Component.toVanilla(message, java.util.Locale.ENGLISH));
        }
    }
}
