package de.bauhilfe;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class BauHilfePlugin extends JavaPlugin {
    private SlabCells slabCellsRef; // nur fuer den Konsolen-Test

    public enum Feature {
        LATERNE("laterne", "feature.laterne"),
        ZAUN("zaun", "feature.zaun"),
        SITZEN("sitzen", "feature.sitzen");

        final String id;
        final String label;

        Feature(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    private WoolSlabs woolSlabs;
    private WoolStairs woolStairs;

    static BauHilfePlugin instance;

    WoolStairs woolStairs() {
        return woolStairs;
    }

    WoolSlabs woolSlabs() {
        return woolSlabs;
    }

    VerticalStairs verticalStairs() {
        return verticalStairs;
    }

    // ---------------------------------------------------------------- Einstellungen (config.yml oder Settings-Plugin)

    Options options;
    /** Server: max. Brueckenteile pro Chunk (0 = kein Limit) */
    Opt<Integer> maxBridgePartsPerChunk;
    private Paket paket;
    private HiddenBases hiddenBases;

    @Override
    public void onEnable() {
        instance = this;
        if (!isPaper()) {
            getLogger().severe("Builder's Helper needs Paper (or a Paper fork like Purpur). Spigot/Bukkit is not supported.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        options = Options.load(this);
        maxBridgePartsPerChunk = options.maxBridgePartsPerChunk;
        HiddenBases.convert = options.convertHiddenBases;
        Lang.init(this);
        OldClients.init(this);
        PackModels.load(this);
        getServer().getPluginManager().registerEvents(new OldClients(), this);
        woolSlabs = new WoolSlabs(this);
        woolStairs = new WoolStairs(this);
        getServer().getPluginManager().registerEvents(woolStairs, this);
        WallLanterns wallLanterns = new WallLanterns(this);
        getServer().getPluginManager().registerEvents(wallLanterns, this);
        fences = new DiagonalFences(this);
        fences.startMiningCleanup();
        getServer().getPluginManager().registerEvents(fences, this);
        getServer().getPluginManager().registerEvents(woolSlabs, this);
        paket = new Paket(this, options.paketUrl, options.paketSha1, options.paketPflicht);
        getServer().getPluginManager().registerEvents(paket, this);
        hiddenBases = new HiddenBases(this, woolSlabs, woolStairs);
        getServer().getPluginManager().registerEvents(hiddenBases, this);
        // Chunks/Entities, die schon vor BauHilfe geladen waren (Spawn, Force-Load), einmal nachholen
        getServer().getScheduler().runTask(this, () -> {
            for (org.bukkit.World w : getServer().getWorlds()) {
                for (org.bukkit.Chunk c : w.getLoadedChunks()) {
                    woolSlabs.loadChunk(c);
                    woolStairs.loadChunk(c);
                    hiddenBases.scan(c);
                }
                java.util.List<org.bukkit.entity.Entity> all = w.getEntities();
                woolSlabs.loadEntities(all);
                woolStairs.loadEntities(all);
            }
        });
        vanillaWool = new VanillaWool(this, woolSlabs, woolStairs);
        if (vanillaWool.active()) {
            getServer().getPluginManager().registerEvents(vanillaWool, this);
            getServer().getScheduler().runTask(this, vanillaWool::scanLoaded);
        }
        bridges = new HangingBridges(this);
        getServer().getPluginManager().registerEvents(bridges, this);
        getServer().getPluginManager().registerEvents(new WoolMining(this, woolSlabs, woolStairs), this);
        getServer().getPluginManager().registerEvents(new RedstoneLamps(this), this);
        getServer().getPluginManager().registerEvents(new BlockEffects(this), this);
        getServer().getPluginManager().registerEvents(new KillGuard(this), this);
        getServer().getPluginManager().registerEvents(new Workstations(this), this);
        verticalStairs = new VerticalStairs(this);
        fences.setVerticalStairs(verticalStairs);
        verticalStairs.afterChange = fences::scheduleFix;
        getServer().getPluginManager().registerEvents(verticalStairs, this);
        SlabCells slabCells = new SlabCells(this, woolSlabs, verticalStairs);
        slabCellsRef = slabCells;
        getServer().getPluginManager().registerEvents(slabCells, this);
        orphanSweep = new OrphanSweep(this, java.util.List.of(woolSlabs, woolStairs, slabCells, verticalStairs, fences, wallLanterns));
        getServer().getScheduler().runTask(this, () -> {
            for (org.bukkit.World w : getServer().getWorlds()) {
                java.util.List<org.bukkit.entity.Entity> all = w.getEntities();
                verticalStairs.loadEntities(all);
                slabCells.loadEntities(all);
                fences.loadEntities(w, all);
                // Teile, deren Anzeige bei einem Absturz verloren ging; noch ladende Chunks: siehe onEntitiesLoad
                for (org.bukkit.Chunk c : w.getLoadedChunks()) {
                    if (!c.isEntitiesLoaded()) continue;
                    java.util.List<org.bukkit.entity.Entity> here = java.util.List.of(c.getEntities());
                    woolSlabs.respawnMissing(c, here);
                    woolStairs.respawnMissing(c, here);
                    verticalStairs.respawnMissing(c, here);
                    slabCells.respawnMissing(c, here);
                    wallLanterns.respawnMissing(c, here);
                }
            }
        });
        getServer().getPluginManager().registerEvents(new GrassCover(this, woolSlabs, woolStairs, slabCells, verticalStairs), this);
        getServer().getPluginManager().registerEvents(new BedrockView(this, woolSlabs, woolStairs, bridges, fences), this);
        getServer().getPluginManager().registerEvents(
                new PickBlocks(woolSlabs, woolStairs, verticalStairs, fences, bridges), this);
        seats = new Seats(this);
        getServer().getPluginManager().registerEvents(seats, this);
        getLogger().info("Builder's Helper " + getPluginMeta().getVersion() + " active on " + getServer().getMinecraftVersion()
                + " (" + CustomMaterials.LIST.size() + " block types, settings: "
                + (options.fromSettingsPlugin ? "Settings plugin" : "config.yml") + ").");
    }

    private HangingBridges bridges;
    private DiagonalFences fences;
    private OrphanSweep orphanSweep;
    private VanillaWool vanillaWool;
    private Seats seats;
    private VerticalStairs verticalStairs;

    /** /bauhilfe bruecke [breite 1-3] */
    private void bridgeCommand(Player player, String[] args) {
        if (args.length >= 3 && args[1].equalsIgnoreCase("breite")) {
            try {
                int w = Math.max(1, Math.min(HangingBridges.MAX_WIDTH, Integer.parseInt(args[2])));
                bridges.setWidth(player, w);
                player.sendMessage(Lang.tr(NamedTextColor.GREEN, "bridge.width.set", w));
            } catch (NumberFormatException ex) {
                player.sendMessage(Lang.tr(NamedTextColor.RED, "bridge.width.range"));
            }
            return;
        }
        if (player.hasPermission("buildershelper.give")) {
            player.getInventory().addItem(bridges.tool());
            player.sendMessage(Lang.tr(NamedTextColor.GREEN, "bridge.tool.given", bridges.width(player)));
        } else {
            player.sendMessage(Lang.tr(NamedTextColor.GRAY, "bridge.tool.recipe"));
        }
    }

    NamespacedKey key(String name) {
        return new NamespacedKey(this, name);
    }

    /** Standard: an. Spieler koennen es pro Feature abschalten (/bauhilfe <funktion>, mit Settings-Plugin auch /settings). */
    public boolean isEnabled(Player player, Feature feature) {
        if (!player.hasPermission("buildershelper.use")) return false;
        return options.features.get(feature).get(player.getUniqueId());
    }

    private void setEnabled(Player player, Feature feature, boolean on) {
        options.features.get(feature).set(player.getUniqueId(), on);
    }

    /** Paper oder ein Paper-Ableger (Purpur, Pufferfish, ...): Adventure und Paper-API vorhanden. */
    private static boolean isPaper() {
        try {
            Class.forName("io.papermc.paper.event.player.AsyncChatEvent");
            Class.forName("net.kyori.adventure.text.Component");
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] rawArgs) {
        String[] args = normalize(rawArgs);
        if (args.length >= 1 && args[0].equalsIgnoreCase("aufraeumen")) {
            // BauHilfe-Anzeigen ohne passenden Block (WorldEdit, /fill ...) in allen geladenen Chunks entfernen
            if (!sender.hasPermission("buildershelper.admin")) {
                sender.sendMessage(Lang.tr(NamedTextColor.RED, "admin.noperm"));
                return true;
            }
            sender.sendMessage(Lang.tr(NamedTextColor.GREEN, "admin.cleanup", orphanSweep.sweepAll()));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("wolle-umwandeln")) {
            // echte 26.3-Woll-Stufen/-Treppen in allen geladenen Chunks in BauHilfe-Bloecke umbauen (z.B. nach WorldEdit)
            if (!sender.hasPermission("buildershelper.give")) {
                sender.sendMessage(Lang.tr(NamedTextColor.RED, "admin.noperm"));
                return true;
            }
            if (!vanillaWool.active()) { // echte Woll-/Beton-Stufen gibt es erst ab Minecraft 26.3
                sender.sendMessage(Lang.tr(NamedTextColor.GRAY, "admin.convert.none"));
                return true;
            }
            sender.sendMessage(Lang.tr(NamedTextColor.GRAY, "admin.convert.start"));
            vanillaWool.rescanAll(n -> sender.sendMessage(Lang.tr(NamedTextColor.GREEN, "admin.convert.done", n)));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("paket") && sender.hasPermission("buildershelper.admin")) {
            // Paket an alle erneut schicken (Konsole und Admins im Spiel), mit geaenderten Werten aus config.yml
            reloadConfig();
            sender.sendMessage("Builder's Helper pack sent to " + paket.sendAll() + " players.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            if (!options.debug) {
                sender.sendMessage("Players only. Console: /bh cleanup | convert-wool | pack");
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && args[0].equalsIgnoreCase("testhochkant")) {
                try {
                    var w = getServer().getWorlds().get(0);
                    sender.sendMessage(verticalStairs.consoleTest(
                            w.getBlockAt(Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3])),
                            org.bukkit.Material.valueOf(args[4].toUpperCase()), Integer.parseInt(args[5])));
                } catch (RuntimeException ex) {
                    sender.sendMessage("testhochkant x y z MATERIAL rot(0-3)  (" + ex + ")");
                }
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 4 && args[0].equalsIgnoreCase("sicht")) {
                var w = getServer().getWorlds().get(0);
                var b = w.getBlockAt(Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
                for (org.bukkit.entity.Entity en : w.getNearbyEntities(org.bukkit.util.BoundingBox.of(b).expand(0.1),
                        x -> x instanceof org.bukkit.entity.Display)) {
                    var l = en.getLocation();
                    if (l.getBlockX() != b.getX() || l.getBlockY() != b.getY() || l.getBlockZ() != b.getZ()) continue;
                    StringBuilder sb = new StringBuilder(en.getType() + " " + (en instanceof org.bukkit.entity.BlockDisplay bd
                            ? bd.getBlock().getMaterial() : "") + " " + en.getPersistentDataContainer().getKeys()
                            + " default=" + en.isVisibleByDefault());
                    for (Player p : getServer().getOnlinePlayers()) sb.append(" ").append(p.getName()).append("=").append(p.canSee(en))
                            .append(Paket.hasPack(p) ? "(Paket)" : "");
                    sender.sendMessage(sb.toString());
                }
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 2
                    && args[0].equalsIgnoreCase("wiederbeleben")) {
                Player t = getServer().getPlayerExact(args[1]);
                if (t != null && t.isDead()) t.spigot().respawn();
                sender.sendMessage(t == null ? "Nicht online." : "Tot: " + t.isDead());
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && args[0].equalsIgnoreCase("rezepttest")) {
                var w = getServer().getWorlds().get(0);
                StringBuilder bad = new StringBuilder();
                int ok = 0;
                for (org.bukkit.Material m : CustomMaterials.LIST) {
                  try {
                    var full = new org.bukkit.inventory.ItemStack(m);
                    var st = getServer().getCraftingRecipe(new org.bukkit.inventory.ItemStack[]{full, null, null, full, full, null, full, full, full}, w);
                    org.bukkit.Material vanillaSt = CustomMaterials.vanillaStairs(m); // Wolle/Beton ab 26.3: echtes Rezept
                    boolean stairsOk = st != null && (vanillaSt != null ? st.getResult().getType() == vanillaSt
                            : woolStairs.materialOf(st.getResult()) == m);
                    boolean slabOk = !CustomMaterials.hasSlab(m) || CustomMaterials.vanillaBase(m);
                    if (!slabOk) {
                        var sl = getServer().getCraftingRecipe(new org.bukkit.inventory.ItemStack[]{full, full, full, null, null, null, null, null, null}, w);
                        slabOk = sl != null && woolSlabs.materialOf(sl.getResult()) == m;
                    }
                    if (stairsOk && slabOk) ok++;
                    else bad.append(m).append(stairsOk ? "" : "[Treppe]").append(slabOk ? "" : "[Stufe]").append(' ');
                  } catch (RuntimeException ex) {
                    bad.append(m).append("[Fehler:").append(ex.getMessage()).append("] ");
                  }
                }
                sender.sendMessage("Rezepte ok: " + ok + "/" + CustomMaterials.LIST.size() + " fehlerhaft: " + bad);
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 5
                    && args[0].equalsIgnoreCase("testzelle")) {
                var w = getServer().getWorlds().get(0);
                sender.sendMessage(slabCellsRef.consoleTest(w.getBlockAt(Integer.parseInt(args[1]), Integer.parseInt(args[2]),
                        Integer.parseInt(args[3])), java.util.Arrays.copyOfRange(args, 4, args.length)));
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && args[0].equalsIgnoreCase("testzaun")) {
                try {
                    var w = getServer().getWorlds().get(0);
                    sender.sendMessage(fences.consoleTest(w.getBlockAt(Integer.parseInt(args[1]), Integer.parseInt(args[2]),
                            Integer.parseInt(args[3])), org.bukkit.Material.valueOf(args[4].toUpperCase())));
                } catch (RuntimeException ex) {
                    sender.sendMessage("testzaun x y z ZAUN|MAUER|GITTER  (" + ex + ")");
                }
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && (args[0].equalsIgnoreCase("teststufe") || args[0].equalsIgnoreCase("testtreppe"))) {
                try {
                    var w = getServer().getWorlds().get(0);
                    var b = w.getBlockAt(Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
                    var mat = org.bukkit.Material.valueOf(args[4].toUpperCase());
                    if (args[0].equalsIgnoreCase("teststufe")) {
                        sender.sendMessage(woolSlabs.consoleTest(b, mat, args.length > 5 && args[5].equalsIgnoreCase("oben")));
                    } else {
                        sender.sendMessage(woolStairs.consoleTest(b, mat, org.bukkit.block.BlockFace.valueOf(args[5].toUpperCase()),
                                args.length > 6 && args[6].equalsIgnoreCase("oben")));
                    }
                } catch (RuntimeException ex) {
                    sender.sendMessage("teststufe x y z MATERIAL [oben|unten] / testtreppe x y z MATERIAL NORTH|EAST|SOUTH|WEST [oben|unten]  (" + ex + ")");
                }
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && args[0].equalsIgnoreCase("testsitzen")) {
                if (args.length >= 2) {
                    try {
                        Seats.OFFSET = Double.parseDouble(args[1]);
                    } catch (NumberFormatException ex) {
                        sender.sendMessage("testsitzen <hoehe>  (z.B. 0.1)");
                    }
                }
                sender.sendMessage("Sitzhoehe-Offset: " + Seats.OFFSET + " (gilt fuer neue Sitze)");
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 4
                    && args[0].equalsIgnoreCase("testlauf")) {
                // Test: schiebt einen Spieler (auch Bedrock) wie beim Laufen in Blickrichtung yaw und loggt die Position
                Player t = getServer().getPlayerExact(rawArgs[1]);
                if (t == null) { sender.sendMessage("Spieler nicht gefunden"); return true; }
                double yaw = Math.toRadians(Double.parseDouble(args[2]));
                int ticks = Integer.parseInt(args[3]);
                double speed = args.length > 4 ? Double.parseDouble(args[4]) : 0.2;
                double vx = -Math.sin(yaw) * speed, vz = Math.cos(yaw) * speed;
                double vy = args.length > 5 ? Double.parseDouble(args[5]) : -0.2;
                int[] n = {0};
                getServer().getScheduler().runTaskTimer(this, task -> {
                    if (!t.isOnline() || n[0]++ >= ticks) {
                        getLogger().info("testlauf ende " + fmt(t.getLocation()));
                        task.cancel();
                        return;
                    }
                    t.setVelocity(new org.bukkit.util.Vector(vx, vy, vz));
                    if (n[0] % 4 == 0) getLogger().info("testlauf " + n[0] + " " + fmt(t.getLocation()) + (((org.bukkit.entity.Entity) t).isOnGround() ? " boden" : " luft"));
                }, 1L, 1L);
                return true;
            }
            if (sender instanceof org.bukkit.command.ConsoleCommandSender && args.length >= 1
                    && args[0].equalsIgnoreCase("testbruecke")) {
                try {
                    sender.sendMessage(bridges.consoleTest(getServer().getWorlds().get(0), args));
                } catch (RuntimeException ex) {
                    sender.sendMessage("testbruecke x1 y1 z1 x2 y2 z2 MATERIAL breite | testbruecke weg  (" + ex + ")");
                }
                return true;
            }
            sender.sendMessage("Nur fuer Spieler.");
            return true;
        }
        if (args.length == 0) {
            player.sendMessage(Lang.tr(NamedTextColor.GOLD, "help.title"));
            for (Feature f : Feature.values()) {
                boolean on = isEnabled(player, f);
                player.sendMessage(Component.text(" - ", NamedTextColor.GRAY).append(Lang.tr(NamedTextColor.GRAY, f.label))
                        .append(Component.text(": ", NamedTextColor.GRAY))
                        .append(Lang.tr(on ? NamedTextColor.GREEN : NamedTextColor.RED, on ? "state.on" : "state.off"))
                        .append(Lang.tr(NamedTextColor.DARK_GRAY, "help.toggle." + f.id)));
            }
            player.sendMessage(Lang.tr(NamedTextColor.DARK_GRAY, "help.tip"));
            Component slabs = Lang.tr(NamedTextColor.DARK_GRAY, "help.slabs");
            if (player.hasPermission("buildershelper.give")) slabs = slabs.append(Lang.tr(NamedTextColor.DARK_GRAY, "help.slabs.give"));
            player.sendMessage(slabs);
            player.sendMessage(Lang.tr(NamedTextColor.DARK_GRAY, "help.vertical"));
            player.sendMessage(Lang.tr(NamedTextColor.DARK_GRAY, "help.bridge"));
            return true;
        }
        if (args[0].equalsIgnoreCase("stufe") || args[0].equalsIgnoreCase("treppe")) {
            if (!player.hasPermission("buildershelper.give")) {
                player.sendMessage(Lang.tr(NamedTextColor.RED, "noperm.slabs"));
                return true;
            }
            int amount = 64;
            if (args.length >= 3) {
                try {
                    amount = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                } catch (NumberFormatException ignored) {
                }
            }
            List<org.bukkit.Material> list = new java.util.ArrayList<>();
            if (args.length < 2 || args[1].equalsIgnoreCase("alle")) list.addAll(CustomMaterials.LIST);
            else {
                org.bukkit.Material m = CustomMaterials.byId(args[1]);
                if (m == null) {
                    player.sendMessage(Lang.tr(NamedTextColor.RED, "unknown.material"));
                    return true;
                }
                list.add(m);
            }
            if (args[0].equalsIgnoreCase("stufe")) woolSlabs.giveAll(player, list, amount);
            else woolStairs.giveAll(player, list, amount);
            return true;
        }
        if (args[0].equalsIgnoreCase("hochkant")) {
            boolean on = args.length >= 2 ? args[1].equalsIgnoreCase("an") : !verticalStairs.isOn(player);
            verticalStairs.setOn(player, on);
            player.sendMessage(Lang.tr(NamedTextColor.GOLD, on ? "vertical.cmd.on" : "vertical.cmd.off"));
            return true;
        }
        if (args[0].equalsIgnoreCase("bruecke") || args[0].equalsIgnoreCase("brücke")) {
            bridgeCommand(player, args);
            return true;
        }
        if (args[0].equalsIgnoreCase("wolle") || args[0].equalsIgnoreCase("wolltreppe")) {
            if (!player.hasPermission("buildershelper.give")) {
                player.sendMessage(Lang.tr(NamedTextColor.RED, "noperm.wool"));
                return true;
            }
            int amount = 64;
            if (args.length >= 3) {
                try {
                    amount = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                } catch (NumberFormatException ignored) {
                }
            }
            String color = args.length >= 2 ? args[1] : null;
            if (args[0].equalsIgnoreCase("wolle")) woolSlabs.give(player, color, amount);
            else woolStairs.give(player, color, amount);
            return true;
        }
        Feature feature = null;
        for (Feature f : Feature.values()) if (f.id.equalsIgnoreCase(args[0])) feature = f;
        if (feature == null) return onCommand(sender, command, label, new String[0]); // Hilfe in Spielersprache

        boolean on = args.length < 2 ? !isEnabled(player, feature) : args[1].equalsIgnoreCase("an");
        setEnabled(player, feature, on);
        player.sendMessage(Lang.tr(NamedTextColor.GOLD, feature.label).append(Component.text(": ", NamedTextColor.GOLD))
                .append(Lang.tr(on ? NamedTextColor.GREEN : NamedTextColor.RED, on ? "state.on" : "state.off")));
        return true;
    }

    /** Englische Befehlswoerter -> interne (deutsche). Beide funktionieren immer. */
    private static final java.util.Map<String, String> EN_ARGS = java.util.Map.ofEntries(
            java.util.Map.entry("lantern", "laterne"), java.util.Map.entry("sit", "sitzen"), java.util.Map.entry("fence", "zaun"),
            java.util.Map.entry("slab", "stufe"), java.util.Map.entry("stairs", "treppe"),
            java.util.Map.entry("wool", "wolle"), java.util.Map.entry("woolstairs", "wolltreppe"),
            java.util.Map.entry("bridge", "bruecke"), java.util.Map.entry("vertical", "hochkant"),
            java.util.Map.entry("on", "an"), java.util.Map.entry("off", "aus"),
            java.util.Map.entry("all", "alle"), java.util.Map.entry("width", "breite"),
            java.util.Map.entry("cleanup", "aufraeumen"), java.util.Map.entry("pack", "paket"),
            java.util.Map.entry("convert-wool", "wolle-umwandeln"));

    private static String[] normalize(String[] args) {
        String[] out = args.clone();
        for (int i = 0; i < out.length; i++) out[i] = EN_ARGS.getOrDefault(out[i].toLowerCase(java.util.Locale.ROOT), out[i]);
        return out;
    }

    @Override
    public void onDisable() {
        if (seats != null) seats.shutdown();
        Lang.shutdown();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] rawArgs) {
        boolean de = Lang.german(sender);
        String[] args = normalize(rawArgs);
        List<String> out = new java.util.ArrayList<>(tabOptions(args, de));
        if (args.length == 1 && sender.hasPermission("buildershelper.admin"))
            out.addAll(de ? List.of("aufraeumen", "paket") : List.of("cleanup", "pack"));
        if (args.length == 1 && sender.hasPermission("buildershelper.give")) out.add(de ? "wolle-umwandeln" : "convert-wool");
        String typed = rawArgs.length == 0 ? "" : rawArgs[rawArgs.length - 1].toLowerCase(java.util.Locale.ROOT);
        List<String> filtered = new java.util.ArrayList<>(out);
        filtered.removeIf(s -> !s.toLowerCase(java.util.Locale.ROOT).contains(typed));
        return filtered;
    }

    private static List<String> tabOptions(String[] args, boolean de) {
        String on = de ? "an" : "on", off = de ? "aus" : "off", all = de ? "alle" : "all";
        if (args.length == 1) return de
                ? List.of("laterne", "zaun", "sitzen", "stufe", "treppe", "wolle", "wolltreppe", "bruecke", "hochkant")
                : List.of("lantern", "fence", "sit", "slab", "stairs", "wool", "woolstairs", "bridge", "vertical");
        if (args.length == 2 && (args[0].equalsIgnoreCase("stufe") || args[0].equalsIgnoreCase("treppe"))) {
            List<String> ids = new java.util.ArrayList<>();
            ids.add(all);
            for (org.bukkit.Material m : CustomMaterials.LIST) ids.add(CustomMaterials.id(m));
            return ids;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("hochkant")) return List.of(on, off);
        if (args.length == 2 && args[0].equalsIgnoreCase("bruecke")) return List.of(de ? "breite" : "width");
        if (args.length == 3 && args[0].equalsIgnoreCase("bruecke")) return List.of("1", "2", "3", "4", "5");
        if (args.length == 2 && (args[0].equalsIgnoreCase("wolle") || args[0].equalsIgnoreCase("wolltreppe"))) {
            List<String> colors = new java.util.ArrayList<>();
            colors.add(all);
            if (de) colors.addAll(List.of(WoolSlabs.IDS));
            else for (org.bukkit.DyeColor c : org.bukkit.DyeColor.values()) colors.add(c.name().toLowerCase(java.util.Locale.ROOT));
            return colors;
        }
        if (args.length == 2) return List.of(on, off);
        return List.of();
    }

    private static String fmt(org.bukkit.Location l) {
        return String.format(java.util.Locale.ROOT, "%.3f %.4f %.3f", l.getX(), l.getY(), l.getZ());
    }
}
