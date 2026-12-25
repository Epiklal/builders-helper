package de.bauhilfe;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Haengebruecken: Mit dem Brueckenseil zwei Bloecke anklicken -> durchhaengende, begehbare Bruecke dazwischen.
 *
 * - Boden aus dem Material in der zweiten Hand: Bretter (Holzsteg mit Luecken), Glas (Glasplatten) oder
 *   andere volle Bloecke. Breite 1-5 (/bauhilfe bruecke breite N).
 * - Ketten als Gelaender, senkrechte Haenger, Pfosten an den Enden.
 * - Begehbar: unsichtbare Shulker unter dem Steg (Oberkante = Steg) und als Gelaender an den Seiten.
 *   Sie stoeren beim Bauen nicht (blocksBuilding=false) und Rechtsklicks gehen an den Block dahinter.
 * - Entfernen: Linksklick mit dem Brueckenseil auf die Bruecke oder einen Ankerblock abbauen -> Material zurueck.
 *
 * Gespeichert wird jede Bruecke in der Welt (PersistentDataContainer); alle Teile tragen die Bruecken-ID.
 */
final class HangingBridges implements Listener {

    static final int MAX_LENGTH = 64;
    static final int MAX_WIDTH = 5;
    private static final double DECK_STEP = 0.6;   // Abstand der Boden-Kollision
    private static final double RAIL_STEP = 1.0;   // Abstand der Gelaender-Kollision
    private static final double RAIL_HEIGHT = 1.0; // Gelaender ueber dem Steg

    private final BauHilfePlugin plugin;
    private final NamespacedKey toolKey;
    private final NamespacedKey bridgeKey;
    private final NamespacedKey storeKey;
    private final NamespacedKey widthKey;
    private final NamespacedKey recipeKey;
    private final NamespacedKey versionKey;
    private final NamespacedKey railKey;
    private final NamespacedKey stepKey;
    private final NamespacedKey placedKey;
    private final NamespacedKey vpostKey;
    private final NamespacedKey linkKey;
    /** 2 = Gelaender passt sich der Richtung an; 3 = kleinere Kollision (Hitbox). */
    static final int VERSION = 19; // 19: auch Bodenkaesten auf dem Anker 1 mm tiefer, 18: Uebergaenge 1 mm unter Blockhoehe
    // 16: Neuaufbau nach Bedrock-Test, 15: Uebergaenge markiert
    static boolean DEBUG = Boolean.getBoolean("bauhilfe.debug");
    private final Map<UUID, Block> firstPoint = new HashMap<>();

    HangingBridges(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.toolKey = plugin.key("bridge_tool");
        this.bridgeKey = plugin.key("bridge");
        this.storeKey = plugin.key("bridges");
        this.widthKey = plugin.key("bridge_width");
        this.recipeKey = plugin.key("bridge_tool");
        this.versionKey = plugin.key("v");
        this.railKey = plugin.key("bridge_rail");
        this.stepKey = plugin.key("bridge_step");
        this.placedKey = plugin.key("bridge_blocks");
        this.vpostKey = plugin.key("bridge_virtual_posts");
        this.linkKey = plugin.key("bridge_link");
        Bukkit.removeRecipe(recipeKey);
        ShapelessRecipe r = new ShapelessRecipe(recipeKey, tool());
        r.addIngredient(Material.LEAD);
        r.addIngredient(Material.IRON_CHAIN);
        r.addIngredient(Material.IRON_CHAIN);
        Bukkit.addRecipe(r);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickSlimeEntities, 1L, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, this::checkAlreadyLoaded, 20L);
    }

    // ------------------------------------------------------------------ Item / Einstellungen

    ItemStack tool() {
        ItemStack it = new ItemStack(Material.LEAD);
        it.editMeta(meta -> {
            meta.itemName(Lang.tr("tool.name"));
            meta.lore(List.of(
                    line("tool.lore.1"), line("tool.lore.2"), line("tool.lore.3"),
                    line("tool.lore.4", MAX_WIDTH), line("tool.lore.5"), line("tool.lore.6"),
                    line("tool.lore.7"), line("tool.lore.8")));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(toolKey, PersistentDataType.BYTE, (byte) 1);
        });
        return it;
    }

    private static Component line(String s, Object... args) {
        return Lang.tr(NamedTextColor.GRAY, s, args).decoration(TextDecoration.ITALIC, false);
    }

    private boolean isTool(ItemStack it) {
        return it != null && it.getType() == Material.LEAD && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(toolKey);
    }

    int width(Player p) {
        Integer w = p.getPersistentDataContainer().get(widthKey, PersistentDataType.INTEGER);
        return w == null ? 1 : Math.max(1, Math.min(MAX_WIDTH, w));
    }

    void setWidth(Player p, int w) {
        p.getPersistentDataContainer().set(widthKey, PersistentDataType.INTEGER, Math.max(1, Math.min(MAX_WIDTH, w)));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipe(recipeKey);
    }

    /** Schleichen + Mausrad mit dem Brueckenseil in der Hand: Breite aendern statt Slot wechseln. */
    @EventHandler(ignoreCancelled = true)
    public void onScroll(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || !isTool(p.getInventory().getItem(e.getPreviousSlot()))) return;
        int step = Math.floorMod(e.getNewSlot() - e.getPreviousSlot(), 9);
        if (step != 1 && step != 8) return; // Zahlentasten normal lassen
        e.setCancelled(true);
        int w = width(p) + (step == 1 ? 1 : -1);
        if (w < 1) w = MAX_WIDTH;
        if (w > MAX_WIDTH) w = 1;
        setWidth(p, w);
        p.sendActionBar(Lang.tr(NamedTextColor.GRAY, "bridge.width.bar")
                .append(w == 1 ? Lang.tr(NamedTextColor.GOLD, "bridge.blocks.one") : Lang.tr(NamedTextColor.GOLD, "bridge.blocks.many", w)));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.4f, 1.0f + w * 0.1f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        firstPoint.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ Bruecke anlegen

    /**
     * Mit dem Seil in der Haupthand nie den Block aus der zweiten Hand setzen (der ist nur das Material).
     * Minecraft probiert nach der Haupthand sonst die zweite Hand aus.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onOffhandWhileTool(PlayerInteractEvent e) {
        if (e.getHand() == EquipmentSlot.OFF_HAND && isTool(e.getPlayer().getInventory().getItemInMainHand())
                && (e.getAction() == Action.RIGHT_CLICK_BLOCK || e.getAction() == Action.RIGHT_CLICK_AIR)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onOffhandPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        if (e.getHand() == EquipmentSlot.OFF_HAND && isTool(e.getPlayer().getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUseTool(PlayerInteractEvent e) {
        if (DEBUG) plugin.getLogger().info("[debug] interact action=" + e.getAction() + " hand=" + e.getHand()
                + " item=" + (e.getItem() == null ? null : e.getItem().getType()) + " tool=" + isTool(e.getItem())
                + " block=" + (e.getClickedBlock() == null ? null : e.getClickedBlock().getType()));
        if (e.getHand() != EquipmentSlot.HAND || !isTool(e.getItem())) return;
        if (handledTick.getOrDefault(e.getPlayer().getUniqueId(), -1) == Bukkit.getCurrentTick()) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR) return;
        e.setCancelled(true); // keine Leine an Zaeune binden
        Player p = e.getPlayer();
        if (!p.hasPermission("buildershelper.use") || BuildCheck.noBuildMode(p)) return;

        if (p.isSneaking() || e.getClickedBlock() == null) {
            if (firstPoint.remove(p.getUniqueId()) != null) p.sendActionBar(Lang.tr(NamedTextColor.YELLOW, "sel.cleared"));
            return;
        }
        Block clicked = e.getClickedBlock();
        Block first = firstPoint.get(p.getUniqueId());
        if (first == null || !first.getWorld().equals(clicked.getWorld())) {
            firstPoint.put(p.getUniqueId(), clicked);
            p.sendActionBar(Lang.tr(NamedTextColor.GREEN, "sel.start", MAX_LENGTH));
            p.playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 0.8f, 1.2f);
            return;
        }
        if (first.equals(clicked)) return;

        Vector a = first.getLocation().add(0.5, 1.0, 0.5).toVector();
        Vector b = clicked.getLocation().add(0.5, 1.0, 0.5).toVector();
        double horizontal = Math.hypot(b.getX() - a.getX(), b.getZ() - a.getZ());
        if (horizontal < 2) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.short"));
            return;
        }
        if (horizontal > MAX_LENGTH) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.far", MAX_LENGTH));
            return;
        }
        if (Math.abs(b.getY() - a.getY()) > horizontal * 0.5) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.steep"));
            return;
        }

        Material deck = deckMaterial(p.getInventory().getItemInOffHand());
        if (deck == null) {
            p.sendMessage(Lang.tr(NamedTextColor.RED, "err.material"));
            return;
        }
        int w = width(p);
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        int deckCost = (int) Math.ceil(horizontal) * w; // 1 Block pro Laenge und Reihe
        int chainCost = (int) Math.ceil(horizontal * 2 / 3.0);
        if (!creative) {
            if (!hasStacks(p, deck, deckCost) || !hasStacks(p, Material.IRON_CHAIN, chainCost)) {
                p.sendMessage(Lang.tr(NamedTextColor.RED, "err.cost", deckCost, niceName(deck),
                        chainCost, niceName(Material.IRON_CHAIN)));
                return;
            }
        }
        // Im Kreativ wird nichts bezahlt -> auch nichts gespeichert, was beim Abbauen erstattet wuerde
        Bridge bridge = new Bridge(UUID.randomUUID().toString(), first, clicked, deck, w,
                creative ? 0 : deckCost, creative ? 0 : chainCost, 0);
        if (!mayBuild(p, bridge)) {
            firstPoint.remove(p.getUniqueId());
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.protected"));
            return;
        }

        firstPoint.remove(p.getUniqueId());
        build(bridge);
        saveBridge(bridge);
        if (overChunkLimit(bridge)) {
            removeBridge(p.getWorld(), bridge.id(), bridge, null);
            p.sendMessage(Lang.tr(NamedTextColor.RED, "err.chunklimit", maxPartsPerChunk()));
            return;
        }
        if (!creative) {
            removeStacks(p, deck, deckCost);
            removeStacks(p, Material.IRON_CHAIN, chainCost);
        }
        p.swingMainHand();
        p.getWorld().playSound(clicked.getLocation(), Sound.BLOCK_CHAIN_PLACE, SoundCategory.BLOCKS, 1f, 0.8f);
        p.sendActionBar(Lang.tr(NamedTextColor.GREEN, "bridge.built"));
    }

    /** Erlaubt: Bretter, Glas aller Art, volle undurchsichtige Bloecke. Leere Hand im Kreativ = Fichte. */
    private static Material deckMaterial(ItemStack off) {
        if (off == null || off.getType().isAir()) return Material.SPRUCE_PLANKS;
        Material m = off.getType();
        if (!m.isBlock()) return null;
        if (isGlass(m) || Tag.PLANKS.isTagged(m) || m == Material.SLIME_BLOCK || m == Material.ICE || (m.isOccluding() && m.isSolid())) return m;
        return null;
    }

    private static boolean isGlass(Material m) {
        return m.name().endsWith("GLASS");
    }

    /** Name des Materials in der Sprache des Spielers. */
    private static Component niceName(Material m) {
        return Component.translatable(m.translationKey());
    }

    /** Nur fuer die Server-Konsole: Testbruecke bauen / alle entfernen. */
    String consoleTest(World world, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("weg")) {
            List<Bridge> all = loadBridges(world);
            for (Bridge br : all) removeBridge(world, br.id(), br, null);
            return all.size() + " Brücke(n) entfernt.";
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("aufraeumen")) {
            // jede Bruecke komplett neu bauen und Teile ohne Bruecke entfernen (nur geladene Chunks)
            java.util.Set<String> active = new java.util.HashSet<>();
            int rebuiltN = 0, orphans = 0;
            for (Bridge br : loadBridges(world)) {
                // neue ID: alte Teile in gerade ungeladenen Chunks gelten danach als verwaist und gehen beim Laden weg
                active.add(replaceBridge(br, br).id());
                rebuiltN++;
            }
            for (Entity en : world.getEntities()) {
                String id = en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
                if (id != null && !active.contains(id)) {
                    en.remove();
                    orphans++;
                }
            }
            return rebuiltN + " Brücke(n) neu gebaut, " + orphans + " verwaiste Teile entfernt.";
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("debug")) {
            DEBUG = !DEBUG;
            return "Debug " + (DEBUG ? "an" : "aus");
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("info")) {
            Map<String, Integer> count = new HashMap<>();
            Map<String, Location> where = new HashMap<>();
            for (Entity en : world.getEntities()) {
                String id = en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
                if (id == null) continue;
                count.merge(id, 1, Integer::sum);
                where.putIfAbsent(id, en.getLocation());
            }
            StringBuilder sb = new StringBuilder();
            java.util.Set<String> active = new java.util.HashSet<>();
            for (Bridge br : loadBridges(world)) {
                active.add(br.id());
                sb.append(br.id(), 0, 8).append(' ').append(br.deck()).append(" w").append(br.width())
                        .append(" shift ").append(br.shift()).append(" a=").append(br.a().getX()).append(',')
                        .append(br.a().getY()).append(',').append(br.a().getZ()).append(" teile=")
                        .append(count.getOrDefault(br.id(), 0)).append(" | ");
            }
            for (Map.Entry<String, Integer> c : count.entrySet()) {
                if (active.contains(c.getKey())) continue;
                Location l = where.get(c.getKey());
                sb.append("VERWAIST ").append(c.getKey(), 0, 8).append(" teile=").append(c.getValue()).append(" bei ")
                        .append(l.getBlockX()).append(',').append(l.getBlockY()).append(',').append(l.getBlockZ()).append(" | ");
            }
            return sb.length() == 0 ? "keine Brücken" : sb.toString();
        }
        if (args.length >= 3 && args[1].equalsIgnoreCase("breiter")) { // testbruecke breiter +1|-1
            int sign = Integer.parseInt(args[2]) >= 0 ? 1 : -1;
            StringBuilder sb = new StringBuilder();
            for (Bridge br : loadBridges(world)) {
                Bridge wider = new Bridge(br.id(), br.a(), br.b(), br.deck(), br.width() + 1,
                        br.deckCost(), br.chainCost(), br.shift() + 0.5 * sign);
                replaceBridge(br, wider);
                sb.append("Breite ").append(wider.width()).append(", Versatz ").append(wider.shift()).append(". ");
            }
            return sb.toString();
        }
        // testbruecke x1 y1 z1 x2 y2 z2 MATERIAL breite
        int[] c = new int[6];
        for (int i = 0; i < 6; i++) c[i] = Integer.parseInt(args[i + 1]);
        Material m = Material.valueOf(args[7].toUpperCase());
        int w = Integer.parseInt(args[8]);
        Block a = world.getBlockAt(c[0], c[1], c[2]), b = world.getBlockAt(c[3], c[4], c[5]);
        double h = Math.hypot(c[3] - c[0], c[5] - c[2]);
        Bridge br = new Bridge(UUID.randomUUID().toString(), a, b, m, w,
                0, 0, 0); // Konsole bezahlt nichts -> beim Abbauen auch nichts erstatten
        build(br);
        saveBridge(br);
        long n = world.getEntities().stream()
                .filter(en -> br.id().equals(en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING))).count();
        Vector mid = br.at(0.5);
        return "Brücke " + br.id().substring(0, 8) + ": " + n + " Teile, Länge " + String.format("%.1f", h)
                + ", Durchhang " + String.format("%.2f", br.sag()) + ", Mitte y=" + String.format("%.2f", mid.getY());
    }

    // ------------------------------------------------------------------ Schutz / Limit

    /** Darf der Spieler an allen Stellen bauen, die die Bruecke beruehrt? (fragt Schutz-Plugins wie Grundstuecke) */
    private boolean mayBuild(Player p, Bridge br) {
        return BuildCheck.canBuildAll(p, cells(br), new ItemStack(br.deck()));
    }

    /** Alle Blockzellen, durch die Steg, Gelaender und Pfosten laufen, dazu die Zellen ueber den Ankern. */
    private static java.util.Set<Block> cells(Bridge br) {
        World world = br.a().getWorld();
        java.util.Set<Block> out = new java.util.LinkedHashSet<>();
        out.add(br.a().getRelative(org.bukkit.block.BlockFace.UP));
        out.add(br.b().getRelative(org.bukkit.block.BlockFace.UP));
        double half = br.width() / 2.0;
        double lo = -half + br.shift() - 0.05, hi = half + br.shift() + 0.05;
        Vector side = br.side();
        int steps = Math.max(2, (int) Math.ceil(br.horizontal() / 0.25));
        int across = Math.max(1, (int) Math.ceil((hi - lo) / 0.25));
        for (int i = 0; i <= steps; i++) {
            Vector p = br.at((double) i / steps);
            for (int j = 0; j <= across; j++) {
                double o = lo + (hi - lo) * j / across;
                for (double dy : new double[]{-0.2, 0.5, RAIL_HEIGHT}) {
                    double x = p.getX() + side.getX() * o, y = p.getY() + dy, z = p.getZ() + side.getZ() * o;
                    out.add(world.getBlockAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
                }
            }
        }
        return out;
    }

    int maxPartsPerChunk() {
        return plugin.maxBridgePartsPerChunk.get();
    }

    /** Hat ein Chunk, durch den die Bruecke laeuft, jetzt mehr Brueckenteile als erlaubt? (0 = kein Limit) */
    private boolean overChunkLimit(Bridge br) {
        int max = maxPartsPerChunk();
        if (max <= 0) return false;
        java.util.Set<org.bukkit.Chunk> chunks = new java.util.HashSet<>();
        for (Block c : cells(br)) chunks.add(c.getChunk());
        for (org.bukkit.Chunk ch : chunks) {
            int n = 0;
            for (Entity en : ch.getEntities()) {
                if (en.getPersistentDataContainer().has(bridgeKey, PersistentDataType.STRING)) n++;
            }
            if (n > max) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Geometrie

    private record Bridge(String id, Block a, Block b, Material deck, int width, int deckCost, int chainCost, double shift) {
        Vector start() {
            return a.getLocation().add(0.5, 1.0, 0.5).toVector();
        }

        Vector end() {
            return b.getLocation().add(0.5, 1.0, 0.5).toVector();
        }

        double horizontal() {
            Vector s = start(), e = end();
            return Math.hypot(e.getX() - s.getX(), e.getZ() - s.getZ());
        }

        double sag() {
            return Math.max(0.15, Math.min(1.5, horizontal() * 0.06));
        }

        /** Punkt auf der Stegoberkante, t = 0..1 (Parabel als Naeherung der Kettenlinie). */
        Vector at(double t) {
            Vector s = start(), e = end();
            double x = s.getX() + (e.getX() - s.getX()) * t;
            double z = s.getZ() + (e.getZ() - s.getZ()) * t;
            double y = s.getY() + (e.getY() - s.getY()) * t - 4 * sag() * t * (1 - t);
            return new Vector(x, y, z);
        }

        /** Waagerechte Richtung (Einheitsvektor) und Querrichtung. */
        Vector dir() {
            Vector d = end().subtract(start());
            d.setY(0);
            return d.normalize();
        }

        Vector side() {
            Vector d = dir();
            return new Vector(-d.getZ(), 0, d.getX());
        }
    }

    private void build(Bridge br) {
        World world = br.a().getWorld();
        clearPlaced(world, br.id()); // echte Pfosten/Lichter einer frueheren Version dieser Bruecke weg
        List<Block> placed = new ArrayList<>();
        List<Block> virtualPosts = new ArrayList<>();
        double len = br.horizontal();
        Vector dir = br.dir(), side = br.side();
        float yaw = (float) Math.atan2(-dir.getZ(), dir.getX());
        double half = br.width() / 2.0;
        // Steg quer von lo bis hi (Versatz, wenn die Bruecke nur zu einer Seite verbreitert wurde)
        double lo = -half + br.shift(), hi = half + br.shift();
        boolean glass = isGlass(br.deck());
        boolean wood = Tag.PLANKS.isTagged(br.deck());
        BlockData deckData = br.deck().createBlockData();

        // --- Boden: Platten von je ca. 1x1 Block (Textur im Originalmassstab, nichts gestreckt).
        //     Holz mit kleinen Fugen zwischen den Brettern, sonst fast fugenlos.
        int tiles = Math.max(1, (int) Math.round(len));
        float thick = glass ? 0.0625f : 0.125f;
        float gap = wood ? 0.06f : 0.004f;
        for (int i = 0; i < tiles; i++) {
            Vector p0 = br.at((double) i / tiles), p1 = br.at((double) (i + 1) / tiles);
            double dh = Math.hypot(p1.getX() - p0.getX(), p1.getZ() - p0.getZ());
            float segLen = (float) Math.hypot(dh, p1.getY() - p0.getY());
            float pitch = (float) Math.atan2(p1.getY() - p0.getY(), dh);
            for (int j = 0; j < br.width(); j++) {
                float z0 = (float) (lo + j) + 0.002f;
                Matrix4f m = new Matrix4f()
                        .rotateY(yaw).rotateZ(pitch)
                        .translate(gap / 2f, -thick, z0)
                        .scale(segLen - gap, thick, 1f - 0.004f);
                display(world, p0, deckData, m, br.id());
            }
        }

        // --- Gelaender (Ketten), Haenger, Pfosten ---
        BlockData chain = Material.IRON_CHAIN.createBlockData();
        for (int s = -1; s <= 1; s += 2) {
            Vector off = side.clone().multiply(s < 0 ? lo - 0.05 : hi + 0.05);
            // Pfosten an beiden Enden (nur Optik, hoch wie das Gelaender). Gitter/Zaeune/Mauern daneben
            // verbinden sich trotzdem damit, siehe relink().
            for (int k = 0; k <= 1; k++) {
                Vector q = br.at(k).add(off);
                BlockData post = postData(br.deck());
                virtualPosts.add(postCell(world, br, q, k));
                float thickXZ = post.getMaterial() == Material.IRON_BARS ? 2f : 1f;
                Matrix4f m = new Matrix4f().translate(0, -0.25f, 0).scale(thickXZ, (float) (RAIL_HEIGHT + 0.55), thickXZ)
                        .translate(-0.5f, 0f, -0.5f);
                display(world, q, post, m, br.id());
            }
            int segs = (int) Math.ceil(len / 0.8);
            Vector[] pts = new Vector[segs + 1];
            for (int i = 0; i <= segs; i++) {
                pts[i] = br.at((double) i / segs).add(off).add(new Vector(0, RAIL_HEIGHT, 0));
            }
            for (int i = 0; i < segs; i++) {
                display(world, pts[i], chain, rod(pts[i + 1].clone().subtract(pts[i]), 1f), br.id());
            }
            int hangers = Math.max(2, (int) Math.round(len / 1.5));
            for (int i = 1; i < hangers; i++) {
                Vector q = br.at((double) i / hangers).add(off);
                display(world, q, chain, rod(new Vector(0, RAIL_HEIGHT, 0), 1f), br.id());
            }
        }

        // Kollisions-Kaesten sind immer achsenparallel (Minecraft). Bei schraeger Bruecke ragt ein Kasten
        // der halben Groesse h quer zur Bruecke um h*(|sx|+|sz|) heraus -> Abstaende danach ausrichten,
        // sonst ragen die Gelaender-Kaesten in den Steg (vorher: man blieb auf schraegen Bruecken stecken).
        double spread = Math.abs(side.getX()) + Math.abs(side.getZ()); // 1 (gerade) .. 1.41 (45 Grad)

        // --- Kollision: Boden. Kaesten sind Wuerfel (so tief wie breit) -> klein halten, damit die
        //     Hitbox nicht weit unter den Steg haengt: Breite 1 = 2x 0.5, sonst 1x1 je Reihe. Oberkante = Steg.
        int across = br.width() == 1 ? 2 : br.width();
        float box = (float) br.width() / across;
        // Abstand so waehlen, dass keine Stufe zwischen zwei Kaesten hoeher als 0.4 ist (Spieler steigt
        // nur 0.6 ohne Springen hoch). Steilste Stelle der Kurve ist an den Enden.
        double maxSlope = (Math.abs(br.end().getY() - br.start().getY()) + 4 * br.sag()) / len;
        double deckStep = Math.max(0.25, Math.min(Math.max(DECK_STEP, box), 0.4 / Math.max(maxSlope, 0.01)));
        int deckBoxes = (int) Math.ceil(len / deckStep);
        for (int i = 0; i <= deckBoxes; i++) {
            Vector p = br.at((double) i / deckBoxes);
            for (int j = 0; j < across; j++) {
                double offset = lo + box * (j + 0.5);
                Vector q = p.clone().add(side.clone().multiply(offset));
                q.setY(snap(q.getY()) - box); // Oberkante auf 1/64-Raster (siehe snap)
                // Kaesten auf dem Ankerblock 1 mm tiefer als die Blockkante: Bedrock meldet die Fuesse sonst ab
                // und zu minimal darunter, der Server sieht eine neue Kollision und setzt zurueck (getestet).
                if (i == 0 || i == deckBoxes) q.setY(q.getY() - 1.0 / 1024);
                blocker(world, q, box, br.id());
            }
        }
        // --- Kollision: Uebergang zu den Ankerbloecken. Minecraft laesst einen Spieler zwar von Kollisions-
        //     Kasten zu Kasten hochsteigen, aber NICHT von einem Kasten auf einen echten Block (getestet: man
        //     blieb am Bruecken-Ende vor einer 0.2er-Stufe haengen). Deshalb direkt vor jedem Anker ein Stueck
        //     Boden genau auf Blockhoehe -> der letzte Schritt auf den Block ist eben.
        for (int end = 0; end <= 1; end++) {
            Vector anchorTop = end == 0 ? br.start() : br.end();
            Vector inward = br.dir().clone().multiply(end == 0 ? 1 : -1);
            // Ganze Kaesten (Groesse 1) direkt hinter der Blockkante, Oberkante exakt auf Blockhoehe:
            // - Bedrock zeichnet kleinere Kaesten einige cm zu hoch und steigt dann nicht vom Block darauf; Kaesten
            //   der Groesse 1 sitzen dort genau richtig (wie der Brueckenboden).
            // - Liegt die Oberkante auch nur 1/64 ueber dem Block, wertet der Server den Schritt vom Block auf den
            //   Kasten als Kollision und setzt Bedrock-Spieler zurueck. Selbst exakt gleich hoch reicht nicht:
            //   Bedrock rechnet in float, die Fuesse liegen dann manchmal ~1e-5 im Kasten. Deshalb 1/1024 (1 mm)
            //   unter der Blockkante - die Mini-Stufe auf den Block nimmt jeder Spieler mit.
            // Positionen und Groesse sind exakt darstellbar (x.5 / ganze Zahlen) -> keine Rundungsstufe.
            for (double dist : new double[]{1.0}) {
                Vector base = anchorTop.clone().add(inward.clone().multiply(dist));
                int n = Math.max(1, (int) Math.ceil(br.width()));
                float size = (float) br.width() / n;
                for (int j = 0; j < n; j++) {
                    double offset = lo + size * (j + 0.5);
                    Vector q = base.clone().add(side.clone().multiply(offset));
                    q.setY(snap(anchorTop.getY()) - size - 1.0 / 1024);
                    Shulker st = blocker(world, q, size, br.id(), false);
                    st.getPersistentDataContainer().set(stepKey, PersistentDataType.BYTE, (byte) 1);
                }
            }
        }

        // --- Kollision: Gelaender, so duenn wie die Kette (0.2) und genau auf Kettenhoehe (0.8 bis 1.0 ueber
        //     dem Steg). Darunter passt kein Spieler durch (1.8 hoch), drueber steigen geht nicht (Spieler steigt
        //     0.6), und daneben kann man nicht mehr stehen. Luecken zwischen den Kaesten (0.3) sind schmaler als
        //     ein Spieler (0.6).
        float rail = 0.2f;
        int railBoxes = (int) Math.ceil(len / 0.5);
        for (int s = -1; s <= 1; s += 2) {
            Vector off = side.clone().multiply(s < 0 ? lo - 0.05 : hi + 0.05); // Mitte = Kettenlinie
            for (int i = 0; i <= railBoxes; i++) {
                Vector p = br.at((double) i / railBoxes).add(off).add(new Vector(0, RAIL_HEIGHT - rail, 0));
                blocker(world, p, rail, br.id(), true);
            }
        }

        // --- Leuchtende Boeden (Leuchtstein, Seelaterne, Froschlicht, Pilzlicht): unsichtbare Lichtbloecke
        //     entlang der Stegmitte, in freien Zellen auf Steghoehe.
        int light = CustomMaterials.lightOf(br.deck());
        if (light > 0) {
            int lights = Math.max(1, (int) Math.round(len / 3.0));
            for (int i = 0; i <= lights; i++) {
                Vector c = br.at((double) i / lights).add(side.clone().multiply(br.shift())).add(new Vector(0, 0.3, 0));
                Block cell = world.getBlockAt(c.getBlockX(), c.getBlockY(), c.getBlockZ());
                if (!cell.getType().isAir()) continue;
                BlockData ld = Material.LIGHT.createBlockData();
                if (ld instanceof org.bukkit.block.data.Levelled lv) lv.setLevel(Math.min(light, lv.getMaximumLevel()));
                cell.setBlockData(ld, false);
                placed.add(cell);
            }
        }
        savePlaced(world, br.id(), placed);
        savePlaced(world, br.id(), virtualPosts, vpostKey);
        relink(br);
    }

    // ------------------------------------------------------------------ Gitter/Zaeune an den Pfosten anschliessen
    // Die Pfosten sind nur Optik (kein Block). Steht neben einem Pfosten ein Gitter/Zaun/Scheibe/Mauer, bekommt
    // dieser seinen Arm zum Pfosten hin (wie zu einem festen Block), und ein kurzes Zwischenstueck aus demselben
    // Material laeuft von der Blockkante bis an den Pfosten (der steht nicht genau in der Blockmitte).

    private static final org.bukkit.block.BlockFace[] HORIZONTAL = {org.bukkit.block.BlockFace.NORTH,
            org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST};

    private record Post(Block cell, Vector q) {
    }

    private static Block postCell(World world, Bridge br, Vector q, int k) {
        return world.getBlockAt((int) Math.floor(q.getX()), (int) Math.floor(br.at(k).getY() + 0.001),
                (int) Math.floor(q.getZ()));
    }

    private static List<Post> posts(Bridge br) {
        World world = br.a().getWorld();
        Vector side = br.side();
        double half = br.width() / 2.0;
        double lo = -half + br.shift(), hi = half + br.shift();
        List<Post> out = new ArrayList<>();
        for (int s = -1; s <= 1; s += 2) {
            Vector off = side.clone().multiply(s < 0 ? lo - 0.05 : hi + 0.05);
            for (int k = 0; k <= 1; k++) {
                Vector q = br.at(k).add(off);
                out.add(new Post(postCell(world, br, q, k), q));
            }
        }
        return out;
    }

    private static boolean isConnectable(Material m) {
        String n = m.name();
        return Tag.FENCES.isTagged(m) || Tag.WALLS.isTagged(m) || n.endsWith("_PANE") || n.endsWith("_BARS");
    }

    /** Arm von b in Richtung face einschalten (ohne Physik, sonst nimmt Vanilla ihn sofort wieder weg). */
    private static void setFace(Block b, org.bukkit.block.BlockFace face) {
        BlockData d = b.getBlockData();
        if (d instanceof org.bukkit.block.data.type.Wall wall) {
            if (wall.getHeight(face) != org.bukkit.block.data.type.Wall.Height.NONE) return;
            wall.setHeight(face, org.bukkit.block.data.type.Wall.Height.LOW);
            b.setBlockData(wall, false);
        } else if (d instanceof org.bukkit.block.data.MultipleFacing mf) {
            if (mf.hasFace(face) || !mf.getAllowedFaces().contains(face)) return;
            mf.setFace(face, true);
            b.setBlockData(mf, false);
        }
    }

    /** Gerades Stueck (Nord-Sued) aus demselben Material, fuer das Zwischenstueck zum Pfosten. */
    private static BlockData armData(BlockData src) {
        BlockData d = src.clone();
        if (d instanceof org.bukkit.block.data.Waterlogged wl) wl.setWaterlogged(false);
        if (d instanceof org.bukkit.block.data.type.Wall wall) {
            for (org.bukkit.block.BlockFace f : HORIZONTAL) wall.setHeight(f, org.bukkit.block.data.type.Wall.Height.NONE);
            wall.setHeight(org.bukkit.block.BlockFace.NORTH, org.bukkit.block.data.type.Wall.Height.LOW);
            wall.setHeight(org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.data.type.Wall.Height.LOW);
            wall.setUp(false);
        } else if (d instanceof org.bukkit.block.data.MultipleFacing mf) {
            for (org.bukkit.block.BlockFace f : mf.getAllowedFaces()) mf.setFace(f, false);
            mf.setFace(org.bukkit.block.BlockFace.NORTH, true);
            mf.setFace(org.bukkit.block.BlockFace.SOUTH, true);
        }
        return d;
    }

    /** Zwischenstuecke dieser Bruecke neu setzen und alle Nachbar-Gitter mit ihren Pfosten verbinden. */
    private void relink(Bridge br) {
        World w = br.a().getWorld();
        BoundingBox area = BoundingBox.of(br.a().getLocation(), br.b().getLocation()).expand(6);
        w.getNearbyEntities(area, en -> br.id().equals(en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING))
                && en.getPersistentDataContainer().has(linkKey)).forEach(Entity::remove);
        for (Post p : posts(br)) {
            for (org.bukkit.block.BlockFace f : HORIZONTAL) {
                Block n = p.cell().getRelative(f);
                if (!isConnectable(n.getType())) continue;
                org.bukkit.block.BlockFace toPost = f.getOppositeFace();
                setFace(n, toPost);
                // von der Blockkante (Ende des Arms) bis zur Pfostenmitte
                Vector a = n.getLocation().add(0.5 + toPost.getModX() * 0.5, 0, 0.5 + toPost.getModZ() * 0.5).toVector();
                Vector v = new Vector(p.q().getX() - a.getX(), 0, p.q().getZ() - a.getZ());
                double len = v.length();
                if (len < 0.03) continue;
                float yaw = (float) Math.atan2(v.getX(), v.getZ()); // lokales +Z -> v
                Matrix4f m = new Matrix4f().rotateY(yaw).scale(1f, 1f, (float) len).translate(-0.5f, 0f, 0f);
                BlockData arm = armData(n.getBlockData());
                w.spawn(new Location(w, a.getX(), a.getY(), a.getZ()), BlockDisplay.class, d -> {
                    d.setBlock(arm);
                    d.setTransformationMatrix(m);
                    d.setViewRange(1.5f);
                    tag(d, br.id());
                    d.getPersistentDataContainer().set(linkKey, PersistentDataType.BYTE, (byte) 1);
                });
            }
        }
    }

    /** Bruecke weg: Nachbar-Gitter wieder normal (Vanilla) verbinden lassen. */
    private void unlink(List<Post> posts) {
        for (Post p : posts) {
            for (org.bukkit.block.BlockFace f : HORIZONTAL) {
                Block n = p.cell().getRelative(f);
                if (isConnectable(n.getType())) Nms.recomputeFromNeighbours(n);
            }
        }
    }

    // Pfosten-Zellen je Welt (Blockschluessel -> Bruecken-ID), aus "bridge_virtual_posts"
    private final Map<UUID, Map<Long, String>> postCache = new HashMap<>();

    private Map<Long, String> postCells(World w) {
        return postCache.computeIfAbsent(w.getUID(), id -> {
            Map<Long, String> out = new HashMap<>();
            String raw = w.getPersistentDataContainer().get(vpostKey, PersistentDataType.STRING);
            if (raw == null) return out;
            for (String line : raw.split("\n")) {
                String[] f = line.split(";", 2);
                if (f.length < 2 || f[1].isEmpty()) continue;
                for (String pos : f[1].split("\\|")) {
                    String[] c = pos.split(",");
                    try {
                        out.put(Block.getBlockKey(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2])), f[0]);
                    } catch (RuntimeException ignored) {
                    }
                }
            }
            return out;
        });
    }

    /** Bruecken-ID, wenn b direkt neben einem Pfosten steht. */
    private String postBridgeNear(Block b) {
        Map<Long, String> cells = postCells(b.getWorld());
        if (cells.isEmpty()) return null;
        for (org.bukkit.block.BlockFace f : HORIZONTAL) {
            String id = cells.get(b.getRelative(f).getBlockKey());
            if (id != null) return id;
        }
        return null;
    }

    private final java.util.Set<String> pendingRelink = new java.util.HashSet<>();

    private void scheduleRelink(World w, String id) {
        if (!pendingRelink.add(w.getUID() + ";" + id) || pendingRelink.size() > 1) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            List<String> todo = new ArrayList<>(pendingRelink);
            pendingRelink.clear();
            for (String key : todo) {
                String[] f = key.split(";", 2);
                World world = Bukkit.getWorld(UUID.fromString(f[0]));
                if (world == null) continue;
                Bridge br = findBridge(world, f[1]);
                if (br != null) relink(br);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceNearPost(org.bukkit.event.block.BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        Block b = e.getBlockPlaced();
        if (!isConnectable(b.getType())) return;
        String id = postBridgeNear(b);
        if (id != null) scheduleRelink(b.getWorld(), id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakNearPost(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!isConnectable(b.getType())) return;
        String id = postBridgeNear(b);
        if (id != null) scheduleRelink(b.getWorld(), id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplodeNearPost(EntityExplodeEvent e) {
        for (Block b : e.blockList()) {
            if (!isConnectable(b.getType())) continue;
            String id = postBridgeNear(b);
            if (id != null) scheduleRelink(b.getWorld(), id);
        }
    }

    /** Vanilla nimmt den Arm zum Pfosten bei jeder Nachbar-Aenderung wieder weg -> einen Tick spaeter neu setzen. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhysicsNearPost(org.bukkit.event.block.BlockPhysicsEvent e) {
        Block b = e.getBlock();
        if (postCells(b.getWorld()).isEmpty()) return; // keine Bruecken-Pfosten in dieser Welt (haeufigster Fall)
        if (!isConnectable(b.getType())) return;
        if (postBridgeNear(b) == null) return;
        pendingFace.add(b);
        if (pendingFace.size() > 1) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            List<Block> todo = new ArrayList<>(pendingFace);
            pendingFace.clear();
            for (Block x : todo) {
                if (!isConnectable(x.getType())) continue;
                Map<Long, String> cells = postCells(x.getWorld());
                for (org.bukkit.block.BlockFace f : HORIZONTAL) {
                    if (cells.containsKey(x.getRelative(f).getBlockKey())) setFace(x, f);
                }
            }
        });
    }

    private final java.util.Set<Block> pendingFace = new java.util.HashSet<>();

    // ------------------------------------------------------------------ echte Bloecke der Bruecke (Pfosten, Licht)
    // Welt-Speicher "bridge_blocks": je Zeile  id;x,y,z|x,y,z|...

    private List<Block> loadPlaced(World w, String id) {
        List<Block> out = new ArrayList<>();
        String raw = w.getPersistentDataContainer().get(placedKey, PersistentDataType.STRING);
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split(";", 2);
            if (f.length < 2 || !f[0].equals(id) || f[1].isEmpty()) continue;
            for (String pos : f[1].split("\\|")) {
                String[] c = pos.split(",");
                try {
                    out.add(w.getBlockAt(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2])));
                } catch (RuntimeException ignored) {
                }
            }
        }
        return out;
    }

    private void savePlaced(World w, String id, List<Block> blocks) {
        savePlaced(w, id, blocks, placedKey);
    }

    private void savePlaced(World w, String id, List<Block> blocks, NamespacedKey key) {
        String raw = w.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        StringBuilder sb = new StringBuilder();
        if (raw != null) {
            for (String line : raw.split("\n")) {
                if (line.isEmpty() || line.startsWith(id + ";")) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
            }
        }
        if (!blocks.isEmpty()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(id).append(';');
            for (int i = 0; i < blocks.size(); i++) {
                Block b = blocks.get(i);
                if (i > 0) sb.append('|');
                sb.append(b.getX()).append(',').append(b.getY()).append(',').append(b.getZ());
            }
        }
        if (key.equals(vpostKey)) postCache.remove(w.getUID());
        if (sb.length() == 0) w.getPersistentDataContainer().remove(key);
        else w.getPersistentDataContainer().set(key, PersistentDataType.STRING, sb.toString());
    }

    /** Echte Pfosten/Lichter dieser Bruecke entfernen (nur wenn dort noch unser Block steht). */
    private void clearPlaced(World w, String id) {
        for (Block b : loadPlaced(w, id)) {
            Material t = b.getType();
            if (t == Material.LIGHT) b.setType(Material.AIR, false);
            else if (Tag.FENCES.isTagged(t) || t == Material.IRON_BARS) b.setType(Material.AIR, true);
        }
        savePlaced(w, id, List.of());
        savePlaced(w, id, List.of(), vpostKey);
    }

    /** Gehoert der Block (Pfosten) zu einer Bruecke? Dann droppt er beim Abbauen nichts (sonst Gratis-Zaeune). */
    private boolean isPlacedBlock(Block b) {
        String raw = b.getWorld().getPersistentDataContainer().get(placedKey, PersistentDataType.STRING);
        if (raw == null) return false;
        String pos = b.getX() + "," + b.getY() + "," + b.getZ();
        for (String line : raw.split("\n")) {
            String[] f = line.split(";", 2);
            if (f.length < 2) continue;
            for (String p2 : f[1].split("\\|")) if (p2.equals(pos)) return true;
        }
        return false;
    }

    /**
     * Hoehe auf ein 1/64-Raster runden. Minecraft rechnet Stufenhoehen in float: liegen Kastenkanten auf
     * "krummen" Werten (z.B. 149.79), steht der Spieler nach dem Hochsteigen ein Milliardstel IM Kasten und
     * kommt nicht mehr weiter. Werte auf dem 1/64-Raster sind in float exakt -> kein Rundungsfehler.
     */
    private static double snap(double y) {
        return Math.round(y * 64.0) / 64.0;
    }

    private static BlockData postData(Material deck) {
        if (Tag.PLANKS.isTagged(deck)) {
            Material fence = Material.matchMaterial(deck.name().replace("_PLANKS", "_FENCE"));
            if (fence != null) return fence.createBlockData();
        }
        return Material.IRON_BARS.createBlockData();
    }

    /** Matrix fuer ein Modell, das entlang y von 0..1 laeuft (Kette, Gitterpfosten), ausgerichtet auf v. */
    private static Matrix4f rod(Vector v, float thicknessScale) {
        float length = (float) v.length();
        Vector3f dirV = new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ()).normalize();
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dirV);
        return new Matrix4f().rotate(q).scale(thicknessScale, length, thicknessScale).translate(-0.5f, 0f, -0.5f);
    }

    private void display(World world, Vector at, BlockData data, Matrix4f m, String id) {
        world.spawn(new Location(world, at.getX(), at.getY(), at.getZ()), BlockDisplay.class, d -> {
            d.setBlock(data);
            d.setTransformationMatrix(m);
            d.setViewRange(1.5f);
            CustomMaterials.applyGlow(d, data.getMaterial());
            tag(d, id);
        });
    }

    private void blocker(World world, Vector bottom, float scale, String id) {
        blocker(world, bottom, scale, id, false);
    }

    private Shulker blocker(World world, Vector bottom, float scale, String id, boolean rail) {
        Location loc = new Location(world, bottom.getX(), bottom.getY(), bottom.getZ());
        ItemDisplay seat = world.spawn(loc, ItemDisplay.class, d -> tag(d, id));
        Shulker s = world.spawn(loc, Shulker.class, sh -> {
            sh.setAI(false);
            sh.setInvisible(true);
            sh.setSilent(true);
            sh.setInvulnerable(true);
            sh.setGravity(false);
            sh.setCollidable(false);
            sh.setRemoveWhenFarAway(false);
            sh.setPeek(0f);
            AttributeInstance sc = sh.getAttribute(Attribute.SCALE);
            if (sc != null) sc.setBaseValue(scale);
            tag(sh, id);
            if (rail) sh.getPersistentDataContainer().set(railKey, PersistentDataType.BYTE, (byte) 1);
        });
        Nms.allowBuildingThrough(s);
        seat.addPassenger(s);
        return s;
    }

    private void tag(Entity en, String id) {
        en.setPersistent(true);
        en.addScoreboardTag("bauhilfe");
        en.getPersistentDataContainer().set(bridgeKey, PersistentDataType.STRING, id);
        en.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, VERSION);
    }

    /** Fuer den Mittelklick: Bodenmaterial der Bruecke, zu der dieses Teil gehoert (sonst null). */
    Material deckOf(Entity en) {
        String id = en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
        if (id == null) return null;
        Bridge br = findBridge(en.getWorld(), id);
        return br == null ? null : br.deck();
    }

    // ------------------------------------------------------------------ Entfernen

    /** Linksklick auf die Bruecke: mit Brueckenseil abbauen, sonst nichts tun. */
    @EventHandler(ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        String id = e.getAttacked().getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
        if (id == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!isTool(p.getInventory().getItemInMainHand())) {
            // Ohne Seil: so tun, als waere die Bruecke durchsichtig -> Block dahinter abbauen
            startProxyMining(p);
            return;
        }
        Bridge br = findBridge(p.getWorld(), id);
        hitWithTool(p, br, id, e.getAttacked());
    }

    /**
     * Mit dem Brueckenseil draufhauen: seitlich aufs Gelaender = eine Reihe auf dieser Seite abbauen,
     * von vorne/oben auf den Steg (oder die letzte Reihe) = ganze Bruecke abbauen. Das Material kommt ins Inventar.
     */
    private void hitWithTool(Player p, Bridge br, String id, Entity hit) {
        if (!p.hasPermission("buildershelper.use") || BuildCheck.noBuildMode(p)) return; // wie beim Anlegen
        int now = Bukkit.getCurrentTick();
        Integer last = lastHit.put(p.getUniqueId(), now);
        if (last != null && now - last < 4) return; // ein Schlag kann mehrere Events ausloesen
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (br != null && !mayBuild(p, br)) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.protected"));
            return;
        }
        if (br == null || !isRail(hit) || br.width() <= 1) {
            removeBridge(p.getWorld(), id, br, null);
            if (br != null && !creative) {
                giveStacks(p, br.deck(), br.deckCost());
                giveStacks(p, Material.IRON_CHAIN, br.chainCost());
            }
            p.sendActionBar(Lang.tr(NamedTextColor.YELLOW, "bridge.removed"));
            return;
        }
        double across = hit.getLocation().toVector().subtract(br.start()).dot(br.side());
        int sign = across >= br.shift() ? 1 : -1;
        // Rueckgabe: der Anteil einer Reihe (beim Verbreitern kostet eine Reihe 1 Block pro Laenge)
        int refund = Math.min(br.deckCost(), Math.max(1, br.deckCost() / br.width()));
        Bridge narrower = new Bridge(br.id(), br.a(), br.b(), br.deck(), br.width() - 1,
                br.deckCost() - refund, br.chainCost(), br.shift() - 0.5 * sign);
        replaceBridge(br, narrower);
        if (!creative) giveStacks(p, br.deck(), refund);
        World world = p.getWorld();
        var sounds = br.deck().createBlockData().getSoundGroup();
        world.playSound(hit.getLocation(), sounds.getBreakSound(), SoundCategory.BLOCKS, 1f, sounds.getPitch() * 0.8f);
        p.sendActionBar(creative ? Lang.tr(NamedTextColor.YELLOW, "bridge.now_wide", narrower.width())
                : Lang.tr(NamedTextColor.YELLOW, "bridge.now_wide.refund", narrower.width(), refund, niceName(br.deck())));
    }

    /**
     * Bruecke durch eine geaenderte Fassung ersetzen (breiter/schmaler). Die neue Fassung bekommt eine neue ID:
     * Teile der alten, die gerade nicht geladen sind, werden dann beim naechsten Laden als verwaist entfernt.
     */
    private Bridge replaceBridge(Bridge old, Bridge neu) {
        World world = old.a().getWorld();
        neu = new Bridge(UUID.randomUUID().toString(), neu.a(), neu.b(), neu.deck(), neu.width(),
                neu.deckCost(), neu.chainCost(), neu.shift());
        List<Post> oldPosts = posts(old);
        removeParts(world, old.id(), old);
        clearPlaced(world, old.id());
        deleteBridge(world, old.id());
        unlink(oldPosts); // Gitter an den alten Pfosten wieder normal; build() verbindet die neuen
        build(neu);
        saveBridge(neu);
        return neu;
    }

    /**
     * Alle geladenen Teile einer Bruecke entfernen. Ohne Bruecke (br == null) ueberall in der Welt suchen,
     * sonst nur im Bereich der Bruecke (Steg, Gelaender, Pfosten und Zwischenstuecke liegen alle darin).
     */
    private int removeParts(World world, String id, Bridge br) {
        java.util.Collection<Entity> candidates = br == null ? world.getEntities()
                : world.getNearbyEntities(BoundingBox.of(br.a().getLocation(), br.b().getLocation()).expand(8));
        int n = 0;
        for (Entity en : candidates) {
            if (id.equals(en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING))) {
                en.remove();
                n++;
            }
        }
        return n;
    }

    /** Ins Inventar geben, was nicht passt, faellt vor die Fuesse. */
    private static void giveStacks(Player p, Material m, int amount) {
        int max = m.getMaxStackSize();
        while (amount > 0) {
            int n = Math.min(max, amount);
            for (ItemStack rest : p.getInventory().addItem(new ItemStack(m, n)).values()) {
                p.getWorld().dropItem(p.getLocation(), rest);
            }
            amount -= n;
        }
    }

    // ------------------------------------------------------------------ Bloecke hinter der Bruecke abbauen

    /**
     * Linksklick auf die unsichtbare Kollision: den Block dahinter abbauen, wie bei den Diagonalen.
     * Auf Entities kann der Client nicht "gedrueckt halten" -> ein Klick startet, danach laeuft es jeden Tick
     * weiter, solange man weiter auf denselben Block (durch die Bruecke) zielt und dasselbe Item haelt.
     */
    private record ProxyMining(Block target, Material tool, float progress, int ticks) {
    }

    private final Map<UUID, ProxyMining> proxyMining = new HashMap<>();
    private boolean proxyTaskRunning;

    private Block blockBehind(Player p) {
        AttributeInstance range = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 4.5;
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(),
                reach, FluidCollisionMode.NEVER, true);
        return r == null ? null : r.getHitBlock();
    }

    private void startProxyMining(Player p) {
        Block target = blockBehind(p);
        if (target == null || target.getType().isAir()) return;
        if (p.getGameMode() == GameMode.CREATIVE) {
            p.breakBlock(target);
            return;
        }
        if (p.getGameMode() != GameMode.SURVIVAL) return;
        ProxyMining old = proxyMining.get(p.getUniqueId());
        if (old != null && old.target().equals(target)) return; // laeuft schon
        if (old != null) cracks(old.target(), 0f, p);
        float speed = target.getBreakSpeed(p);
        if (speed >= 1f) {
            p.breakBlock(target);
            return;
        }
        proxyMining.put(p.getUniqueId(), new ProxyMining(target, p.getInventory().getItemInMainHand().getType(), speed, 0));
        cracks(target, speed, p);
        if (!proxyTaskRunning) {
            proxyTaskRunning = true;
            Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                if (proxyMining.isEmpty()) {
                    proxyTaskRunning = false;
                    task.cancel();
                    return;
                }
                tickProxyMining();
            }, 1L, 1L);
        }
    }

    private void tickProxyMining() {
        var it = proxyMining.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            ProxyMining m = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            boolean ok = p != null && p.getGameMode() == GameMode.SURVIVAL && !m.target().getType().isAir()
                    && p.getInventory().getItemInMainHand().getType() == m.tool()
                    && m.target().equals(blockBehind(p)) && aimingAtBridge(p);
            if (!ok) {
                it.remove();
                if (p != null) cracks(m.target(), 0f, p);
                continue;
            }
            float progress = m.progress() + m.target().getBreakSpeed(p);
            int ticks = m.ticks() + 1;
            if (ticks % 4 == 0) {
                p.swingMainHand();
                var sounds = m.target().getBlockData().getSoundGroup();
                p.getWorld().playSound(m.target().getLocation().add(0.5, 0.5, 0.5), sounds.getHitSound(),
                        SoundCategory.BLOCKS, sounds.getVolume() * 0.25f, sounds.getPitch() * 0.5f);
            }
            if (progress >= 1f) {
                it.remove();
                cracks(m.target(), 0f, p);
                p.breakBlock(m.target());
            } else {
                en.setValue(new ProxyMining(m.target(), m.tool(), progress, ticks));
                cracks(m.target(), progress, p);
            }
        }
    }

    /** Zielt der Spieler (noch) durch die Bruecke? Sonst baut Vanilla normal ab. */
    private boolean aimingAtBridge(Player p) {
        AttributeInstance range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 3.0;
        RayTraceResult r = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(),
                reach + 0.5, 0.0, en -> en.getPersistentDataContainer().has(bridgeKey));
        return r != null;
    }

    private static void cracks(Block block, float progress, Player miner) {
        Location loc = block.getLocation();
        for (Player pl : block.getWorld().getPlayers()) {
            if (pl.getLocation().distanceSquared(loc) < 48 * 48) {
                pl.sendBlockDamage(loc, Math.min(progress, 1f), -2000 - miner.getEntityId());
            }
        }
    }

    // ------------------------------------------------------------------ Klicks auf 3-4,5 Bloecke

    private final Map<UUID, Integer> handledTick = new HashMap<>();
    private final Map<UUID, Integer> lastWiden = new HashMap<>();
    private final Map<UUID, Integer> lastHit = new HashMap<>();

    /**
     * Minecraft laesst Entities nur bis 3 Bloecke anklicken, Bloecke bis 4,5. Die Bruecken-Kollision besteht aus
     * Entities -> zwischen 3 und 4,5 Bloecken "sieht" der Client die Bruecke nicht und klickt den Block dahinter
     * (dann wurde z.B. Glas gesetzt statt verbreitert). Deshalb hier selbst pruefen, ob die Bruecke im Weg ist.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClickThroughReach(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        boolean right = a == Action.RIGHT_CLICK_BLOCK || a == Action.RIGHT_CLICK_AIR;
        // Nur echte Schlaege auf einen Block zaehlen: Paper meldet jedes Armschwingen als LEFT_CLICK_AIR
        // (auch nach einem Rechtsklick) - das hat sonst die Bruecke abgebaut.
        boolean left = a == Action.LEFT_CLICK_BLOCK;
        if (!right && !left) return;
        Player p = e.getPlayer();
        ItemStack main = p.getInventory().getItemInMainHand();
        boolean tool = isTool(main);
        if (!tool && !(right && main.getType().isBlock() && !main.getType().isAir())) return;

        Entity hit = bridgeInSight(p);
        if (DEBUG) plugin.getLogger().info("[debug] clickThroughReach action=" + a + " tool=" + tool + " hit=" + (hit != null));
        if (hit == null) return;
        Bridge br = findBridge(p.getWorld(), hit.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING));
        if (br == null) return;
        if (right && (tool || main.getType() == br.deck())) {
            e.setCancelled(true); // nie den Bodenblock setzen
            handledTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
            if (isRail(hit)) widen(p, br, hit);
            else p.sendActionBar(Lang.tr(NamedTextColor.GRAY, "hint.widen"));
        } else if (left && tool) {
            e.setCancelled(true);
            handledTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
            hitWithTool(p, br, br.id(), hit);
        }
    }

    /** Erstes Bruecken-Teil auf der Blicklinie (Block-Reichweite), sofern kein echter Block davor ist. */
    private Entity bridgeInSight(Player p) {
        AttributeInstance range = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 4.5;
        Location eye = p.getEyeLocation();
        RayTraceResult ent = p.getWorld().rayTraceEntities(eye, eye.getDirection(), reach, 0.0,
                en -> en.getPersistentDataContainer().has(bridgeKey) && en instanceof Shulker);
        if (ent == null || ent.getHitEntity() == null) return null;
        RayTraceResult blk = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER, true);
        if (blk != null && blk.getHitPosition().distanceSquared(eye.toVector())
                < ent.getHitPosition().distanceSquared(eye.toVector())) {
            return null;
        }
        return ent.getHitEntity();
    }

    /** Ankerblock weg -> Bruecke faellt (Material droppt am Anker). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        // Ankerbloecke duerfen abgebaut werden, die Bruecke bleibt (abbauen nur mit dem Brueckenseil).
    }

    /** Echte Bruecken-Pfosten droppen nichts (das Plugin hat sie gratis gesetzt). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakPost(BlockBreakEvent e) {
        Material t = e.getBlock().getType();
        if ((Tag.FENCES.isTagged(t) || t == Material.IRON_BARS) && isPlacedBlock(e.getBlock())) e.setDropItems(false);
    }

    // ------------------------------------------------------------------ Schleim-Bruecken federn

    /** Steht/landet der Spieler auf einer Bruecke aus diesem Material? */
    private boolean onBridgeOf(Entity p, Material deck) {
        return onBridgeOf(p, p.getLocation(), 0.2, deck);
    }

    private boolean onBridgeOf(Entity p, Location l, double depth, Material deck) {
        return deckUnder(p, l, depth) == deck;
    }

    /** Bodenmaterial der Bruecke direkt unter den Fuessen (oder null). */
    private Material deckUnder(Entity p, Location l, double depth) {
        double r = Math.min(0.6, Math.max(0.1, p.getWidth() / 2));
        BoundingBox feet = new BoundingBox(l.getX() - r, l.getY() - depth, l.getZ() - r, l.getX() + r, l.getY() + 0.05, l.getZ() + r);
        for (Entity en : p.getWorld().getNearbyEntities(feet, x -> x instanceof Shulker && !isRail(x)
                && x.getPersistentDataContainer().has(bridgeKey))) {
            Bridge br = findBridge(p.getWorld(), en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING));
            if (br != null) return br.deck();
        }
        return null;
    }

    private final Map<UUID, Float> lastFall = new HashMap<>();

    /** Wie ein Schleimblock: beim Landen hochfedern (ausser beim Schleichen), kein Fallschaden. */
    @EventHandler(ignoreCancelled = true)
    public void onSlimeLand(org.bukkit.event.player.PlayerMoveEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!inArea(slimeAreas, p)) { // nicht ueber einer Schleim-Bruecke -> keine Entity-Suche
            if (!lastFall.isEmpty()) lastFall.remove(id);
            return;
        }
        double drop = e.getFrom().getY() - e.getTo().getY();
        float now = p.getFallDistance();
        if (now > 0.6f) lastFall.put(id, now);
        // Schon VOR dem Aufprall federn: faellt und ist knapp ueber dem Schleim (Vorausschau ~ Fallweg pro Tick).
        // Sonst kaeme das Federn erst nach der Landung beim Server an und wirkt verzoegert.
        if (drop > 0.05 && now > 0.6f) {
            if (onBridgeOf(p, e.getTo(), 0.05 + drop * 0.5, Material.SLIME_BLOCK)) bounce(p, now);
            return;
        }
        // Falls die Landung doch schon passiert ist
        Float fallen = lastFall.remove(id);
        if (fallen != null && onBridgeOf(p, e.getTo(), 0.2, Material.SLIME_BLOCK)) bounce(p, fallen);
    }

    private final Map<UUID, Integer> lastBounce = new HashMap<>();

    private void bounce(Player p, float fall) {
        int tick = Bukkit.getCurrentTick();
        Integer last = lastBounce.get(p.getUniqueId());
        if (last != null && tick - last < 4) return;
        lastBounce.put(p.getUniqueId(), tick);
        lastFall.remove(p.getUniqueId());
        p.setFallDistance(0f);
        if (p.isSneaking()) return;
        double up = Math.min(2.5, 0.38 * Math.sqrt(fall)); // etwa so hoch, wie man gefallen ist
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(v.getX(), up, v.getZ()));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_SLIME_BLOCK_FALL, SoundCategory.BLOCKS, 1f, 1f);
    }

    // Mobs/Items haben kein Move-Event -> jeden Tick die Schleim-Bruecken absuchen (Server rechnet ihre Bewegung selbst).
    private final Map<UUID, List<BoundingBox>> slimeAreas = new HashMap<>();
    /** Bereiche von Bruecken mit besonderem Boden (Schleim, Seelensand, Eis) je Welt. */
    private final Map<UUID, List<BoundingBox>> surfaceAreas = new HashMap<>();
    private int slimeAreasTick = -1000;

    private void tickSlimeEntities() {
        int tick = Bukkit.getCurrentTick();
        if (tick - slimeAreasTick >= 20) {
            slimeAreasTick = tick;
            slimeAreas.clear();
            surfaceAreas.clear();
            for (World w : Bukkit.getWorlds()) {
                List<BoundingBox> boxes = new ArrayList<>();
                List<BoundingBox> special = new ArrayList<>();
                for (Bridge br : bridgeMap(w).values()) {
                    if (br.deck() != Material.SLIME_BLOCK && !isSlowDeck(br.deck()) && iceFriction(br.deck()) == 0) continue;
                    double dip = br.sag() + 1;
                    double side = br.width() / 2.0 + Math.abs(br.shift()) + 1;
                    BoundingBox box = BoundingBox.of(br.a().getLocation(), br.b().getLocation())
                            .expand(side, 0, side).expand(0, dip + 2, 0);
                    special.add(box);
                    if (br.deck() == Material.SLIME_BLOCK) boxes.add(box);
                }
                if (!boxes.isEmpty()) slimeAreas.put(w.getUID(), boxes);
                if (!special.isEmpty()) surfaceAreas.put(w.getUID(), special);
            }
        }
        tickSurfaces(tick);
        if (slimeAreas.isEmpty()) return;
        for (Map.Entry<UUID, List<BoundingBox>> en : slimeAreas.entrySet()) {
            World w = Bukkit.getWorld(en.getKey());
            if (w == null) continue;
            for (BoundingBox box : en.getValue()) {
                if (!w.isChunkLoaded((int) Math.floor(box.getCenterX()) >> 4, (int) Math.floor(box.getCenterZ()) >> 4)) continue;
                for (Entity x : w.getNearbyEntities(box, this::bouncesLikeSlime)) {
                    Vector v = x.getVelocity();
                    if (v.getY() > -0.15) continue; // laeuft nur drueber
                    // landet im naechsten Tick (bewegt sich um v.y) -> jetzt schon zurueckwerfen
                    if (!onBridgeOf(x, x.getLocation(), 0.1 - v.getY(), Material.SLIME_BLOCK)) continue;
                    Integer last = lastBounce.get(x.getUniqueId());
                    if (last != null && tick - last < 4) continue;
                    lastBounce.put(x.getUniqueId(), tick);
                    x.setFallDistance(0f);
                    double factor = x instanceof org.bukkit.entity.LivingEntity ? 1.0 : 0.8; // wie Vanilla
                    x.setVelocity(new Vector(v.getX(), Math.min(2.5, -v.getY() * factor), v.getZ()));
                    if (v.getY() < -0.3) w.playSound(x.getLocation(), Sound.BLOCK_SLIME_BLOCK_FALL, SoundCategory.BLOCKS, 0.6f, 1f);
                }
            }
        }
        if (lastBounce.size() > 500) lastBounce.values().removeIf(t -> tick - t > 40);
    }

    // ------------------------------------------------------------------ Seelensand bremst, Eis rutscht

    private static boolean isSlowDeck(Material m) {
        return m == Material.SOUL_SAND;
    }

    /** Reibung wie in Vanilla (0 = kein Eis). */
    private static float iceFriction(Material m) {
        return switch (m) {
            case ICE, PACKED_ICE, FROSTED_ICE -> 0.98f;
            case BLUE_ICE -> 0.989f;
            default -> 0f;
        };
    }

    private final NamespacedKey slowKey = new NamespacedKey("bauhilfe", "bridge_soul_sand");
    private final java.util.Set<UUID> slowed = new java.util.HashSet<>();
    private final Map<UUID, Vector> glide = new HashMap<>();   // simulierte Rutsch-Geschwindigkeit (pro Tick)
    private final java.util.Set<UUID> gliding = new java.util.HashSet<>();

    private void tickSurfaces(int tick) {
        java.util.Set<UUID> stillSlow = new java.util.HashSet<>();
        for (Map.Entry<UUID, List<BoundingBox>> en : surfaceAreas.entrySet()) {
            World w = Bukkit.getWorld(en.getKey());
            if (w == null) continue;
            for (BoundingBox box : en.getValue()) {
                if (!w.isChunkLoaded((int) Math.floor(box.getCenterX()) >> 4, (int) Math.floor(box.getCenterZ()) >> 4)) continue;
                for (Entity x : w.getNearbyEntities(box, e -> e instanceof org.bukkit.entity.LivingEntity
                        && !(e instanceof Shulker) && !(e instanceof org.bukkit.entity.ArmorStand)
                        && !e.getScoreboardTags().contains("bauhilfe"))) {
                    org.bukkit.entity.LivingEntity le = (org.bukkit.entity.LivingEntity) x;
                    if (stillSlow.contains(le.getUniqueId())) continue;
                    Material deck = deckUnder(le, le.getLocation(), 0.12);
                    if (deck != null && isSlowDeck(deck) && !hasSoulSpeed(le)) {
                        stillSlow.add(le.getUniqueId());
                        slow(le, true);
                    }
                }
            }
        }
        // wer nicht mehr auf Seelensand steht, wird wieder normal schnell
        for (java.util.Iterator<UUID> it = slowed.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            if (stillSlow.contains(id)) continue;
            Entity e = Bukkit.getEntity(id);
            if (e instanceof org.bukkit.entity.LivingEntity le) slow(le, false);
            it.remove();
        }
        // Spieler, die die Bereiche verlassen haben: Rutsch-Zustand vergessen
        if (!glide.isEmpty()) {
            glide.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
            gliding.retainAll(glide.keySet());
        }
    }

    private boolean inSurfaceArea(Player p) {
        return inArea(surfaceAreas, p);
    }

    private static boolean inArea(Map<UUID, List<BoundingBox>> areas, Player p) {
        if (areas.isEmpty()) return false;
        List<BoundingBox> boxes = areas.get(p.getWorld().getUID());
        if (boxes == null) return false;
        Vector v = p.getLocation().toVector();
        for (BoundingBox b : boxes) if (b.contains(v)) return true;
        return false;
    }

    private static boolean hasSoulSpeed(org.bukkit.entity.LivingEntity le) {
        if (le.getEquipment() == null) return false;
        ItemStack boots = le.getEquipment().getBoots();
        return boots != null && boots.containsEnchantment(org.bukkit.enchantments.Enchantment.SOUL_SPEED);
    }

    /** Wie Seelensand in Vanilla: nur 40 % der Laufgeschwindigkeit. Nicht gespeichert (verschwindet beim Neustart). */
    private void slow(org.bukkit.entity.LivingEntity le, boolean on) {
        AttributeInstance a = le.getAttribute(Attribute.MOVEMENT_SPEED);
        if (a == null) return;
        boolean has = a.getModifier(slowKey) != null;
        if (on && !has) {
            a.addTransientModifier(new org.bukkit.attribute.AttributeModifier(slowKey, -0.6,
                    org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1, org.bukkit.inventory.EquipmentSlotGroup.ANY));
            slowed.add(le.getUniqueId());
        } else if (!on && has) {
            a.removeModifier(slowKey);
        }
    }

    /**
     * Eis: Der Client haelt die Bruecke fuer einen Shulker und bremst normal. Laesst der Spieler los
     * (er wird schneller langsamer als auf Eis), schieben wir ihn mit Eis-Reibung weiter, bis er ausgerutscht ist.
     * Laeuft pro Bewegungs-Paket des Clients (= ein Client-Tick), damit es auch bei Server-Lag gleichmaessig ist.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIceMove(org.bukkit.event.player.PlayerMoveEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!inSurfaceArea(p)) {
            if (glide.remove(id) != null) gliding.remove(id);
            return;
        }
        Material deck = deckUnder(p, e.getTo(), 0.3);
        float fr = deck == null ? 0f : iceFriction(deck);
        if (p.isFlying() || p.isInsideVehicle()) {
            glide.remove(id);
            gliding.remove(id);
            return;
        }
        if (fr == 0f) {
            // bergab auf der durchhaengenden Bruecke ist man oft kurz in der Luft -> Zustand behalten, nur nicht schieben
            if (deck == null && !p.isOnGround() && glide.containsKey(id)) return;
            glide.remove(id);
            gliding.remove(id);
            return;
        }
        Vector d = e.getTo().toVector().subtract(e.getFrom().toVector()).setY(0);
        if (d.lengthSquared() > 4) { // Teleport
            glide.remove(id);
            gliding.remove(id);
            return;
        }
        double f = fr * 0.91;
        Vector v = glide.get(id);
        if (v == null) {
            glide.put(id, d);
            return;
        }
        boolean against = d.dot(v) < 0 && d.lengthSquared() > 0.0025;
        if (gliding.contains(id)) {
            // laeuft er selbst deutlich schneller oder dagegen -> er steuert wieder selbst
            // (grosszuegig, weil Pakete unregelmaessig kommen und unser Schub sich mit seiner Eingabe mischt)
            if (against || d.length() > v.length() * 1.6 + 0.08) {
                gliding.remove(id);
                glide.put(id, d);
                debugIce(p, "steuert", d, v);
                return;
            }
            v = v.clone().multiply(f);
        } else {
            // geglaettete Laufgeschwindigkeit, damit einzelne unregelmaessige Pakete kein Rutschen ausloesen
            Vector smooth = v.clone().multiply(0.5).add(d.clone().multiply(0.5));
            Vector expected = v.clone().multiply(f);
            if (d.length() >= expected.length() - 0.04 || against) {
                glide.put(id, smooth);
                return;
            }
            v = expected;
            gliding.add(id);
            debugIce(p, "rutscht los", d, v);
        }
        if (v.length() < 0.015) {
            gliding.remove(id);
            glide.put(id, d);
            return;
        }
        glide.put(id, v);
        Vector cur = p.getVelocity();
        p.setVelocity(new Vector(v.getX(), Math.min(0, cur.getY()), v.getZ()));
    }

    private void debugIce(Player p, String what, Vector d, Vector v) {
        if (DEBUG) plugin.getLogger().info(String.format("[eis] %s %s d=%.3f v=%.3f", p.getName(), what, d.length(), v.length()));
    }

    private boolean bouncesLikeSlime(Entity x) {
        if (x instanceof Player || x instanceof Shulker || x.getScoreboardTags().contains("bauhilfe")) return false;
        if (!x.hasGravity() || x.isInsideVehicle() || x.isOnGround()) return false;
        return x instanceof org.bukkit.entity.LivingEntity || x instanceof org.bukkit.entity.Item;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSlimeFallDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL
                && !(e.getEntity().getPersistentDataContainer().has(bridgeKey))
                && onBridgeOf(e.getEntity(), Material.SLIME_BLOCK)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        // Bruecke bleibt auch, wenn ein Anker weggesprengt wird
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        // Bruecke bleibt auch, wenn ein Anker weggesprengt wird
    }

    private void anchorGone(Block block, boolean drop) {
        for (Bridge br : loadBridges(block.getWorld())) {
            if (br.a().equals(block) || br.b().equals(block)) {
                removeBridge(block.getWorld(), br.id(), br, drop ? block.getLocation().add(0.5, 1, 0.5) : null);
            }
        }
    }

    private void removeBridge(World world, String id, Bridge br, Location refundAt) {
        removeParts(world, id, br);
        List<Post> posts = br != null ? posts(br) : List.of();
        clearPlaced(world, id);
        unlink(posts);
        deleteBridge(world, id);
        if (br != null && refundAt != null) {
            dropStacks(world, refundAt, br.deck(), br.deckCost());
            dropStacks(world, refundAt, Material.IRON_CHAIN, br.chainCost());
        }
    }

    /** Genug davon dabei? Mit zweiter Hand: dort liegt das Bodenmaterial, containsAtLeast laesst sie aus. */
    private static boolean hasStacks(Player p, Material m, int amount) {
        ItemStack want = new ItemStack(m), off = p.getInventory().getItemInOffHand();
        int n = want.isSimilar(off) ? off.getAmount() : 0;
        for (int i = 0; i < 36 && n < amount; i++) {
            ItemStack it = p.getInventory().getItem(i);
            if (it != null && want.isSimilar(it)) n += it.getAmount();
        }
        return n >= amount;
    }

    /** Menge aus dem Inventar nehmen, zuletzt aus der zweiten Hand (removeItem laesst sie aus). */
    private static void removeStacks(Player p, Material m, int amount) {
        int max = m.getMaxStackSize();
        while (amount > 0) { // in Stapeln: ItemStacks ueber der Stapelgroesse sind nicht erlaubt
            int n = Math.min(max, amount);
            for (ItemStack rest : p.getInventory().removeItem(new ItemStack(m, n)).values()) {
                ItemStack off = p.getInventory().getItemInOffHand();
                if (!rest.isSimilar(off)) continue;
                int left = off.getAmount() - rest.getAmount();
                off.setAmount(left);
                p.getInventory().setItemInOffHand(left <= 0 ? null : off);
            }
            amount -= n;
        }
    }

    /** Mehr als ein Stapel (z.B. 320 Bloecke bei 64 lang und 5 breit) -> in Stapel aufteilen. */
    private static void dropStacks(World world, Location at, Material m, int amount) {
        int max = m.getMaxStackSize();
        while (amount > 0) {
            int n = Math.min(max, amount);
            world.dropItemNaturally(at, new ItemStack(m, n));
            amount -= n;
        }
    }

    /** Teile von entfernten Bruecken (z.B. in damals ungeladenen Chunks) aufraeumen, Bau-Freigabe neu setzen. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        checkLoaded(e.getWorld(), e.getEntities());
    }

    /** Wie onEntitiesLoad, fuer Teile, die schon vor dem Plugin-Start geladen waren (Spawn-Chunks). */
    private void checkAlreadyLoaded() {
        for (World w : Bukkit.getWorlds()) checkLoaded(w, w.getEntities());
    }

    private void checkLoaded(World eventWorld, java.util.Collection<? extends Entity> entities) {
        Map<String, Bridge> active = bridgeMap(eventWorld);
        java.util.Set<String> outdated = new java.util.HashSet<>();
        for (Entity en : entities) {
            String id = en.getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
            if (id == null) continue;
            if (!active.containsKey(id)) {
                en.remove();
            } else if (en.getPersistentDataContainer().getOrDefault(versionKey, PersistentDataType.INTEGER, 1) < VERSION) {
                outdated.add(id);
            } else if (en instanceof Shulker) {
                Nms.allowBuildingThrough(en);
            }
        }
        if (outdated.isEmpty()) return;
        // Bruecken aus aelterer Plugin-Version (z.B. mit der alten Gelaender-Kollision) einmal neu bauen, unter
        // neuer ID: alte Teile in Chunks, die erst spaeter laden, gelten dann als verwaist und werden oben entfernt
        // (mit derselben ID blieben sie neben den neuen Teilen stehen).
        World world = eventWorld;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (String id : outdated) {
                Bridge br = findBridge(world, id);
                if (br == null) continue; // schon ersetzt
                replaceBridge(br, br);
            }
        });
    }

    // ------------------------------------------------------------------ Klicks durchreichen

    /** Rechtsklick auf die unsichtbare Kollision -> an den Block dahinter (wie bei den Diagonalen). */
    private final java.util.Map<java.util.UUID, Integer> entityClickTick = new java.util.HashMap<>();

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractBridge(PlayerInteractEntityEvent e) {
        if (DEBUG) plugin.getLogger().info("[debug] interactEntity " + e.getClass().getSimpleName() + " hand=" + e.getHand()
                + " ent=" + e.getRightClicked().getType() + " bridge=" + e.getRightClicked().getPersistentDataContainer().has(bridgeKey));
        if (!e.getRightClicked().getPersistentDataContainer().has(bridgeKey)) return;
        e.setCancelled(true);
        // Der Client schickt je nach Lage nur "interact_at" oder beide Pakete -> das erste zaehlt, pro Klick einmal
        if (e.getHand() != EquipmentSlot.HAND) return;
        int nowTick = Bukkit.getCurrentTick();
        Integer lastTick = entityClickTick.put(e.getPlayer().getUniqueId(), nowTick);
        if (lastTick != null && nowTick - lastTick < 2) return;
        Player p = e.getPlayer();

        // Mit dem Brueckenseil (oder dem Bodenmaterial) an die Seite klicken -> zu dieser Seite einen Block breiter.
        // Material kommt aus dem Inventar (z.B. zweite Hand), gesetzt wird nichts.
        String id = e.getRightClicked().getPersistentDataContainer().get(bridgeKey, PersistentDataType.STRING);
        Bridge br = findBridge(p.getWorld(), id);
        ItemStack main = p.getInventory().getItemInMainHand();
        if (br != null && (isTool(main) || main.getType() == br.deck())) {
            // Nur seitlich ans Gelaender geklickt = breiter. Von vorne/oben auf den Steg passiert nichts.
            if (isRail(e.getRightClicked())) widen(p, br, e.getRightClicked());
            else p.sendActionBar(Lang.tr(NamedTextColor.GRAY, "hint.widen"));
            return;
        }
        if (isTool(main)) return;

        AttributeInstance range = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 4.5;
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(),
                reach, FluidCollisionMode.NEVER, true);
        if (r == null || r.getHitBlock() == null || r.getHitBlockFace() == null) return;
        if (!Nms.useItemOn(p, EquipmentSlot.HAND, r.getHitBlock(), r.getHitBlockFace(), r.getHitPosition())) {
            Nms.useItemOn(p, EquipmentSlot.OFF_HAND, r.getHitBlock(), r.getHitBlockFace(), r.getHitPosition());
        }
    }

    /**
     * Bruecke zu einer Seite verbreitern. Welche Seite: wo der Klick die (unsichtbare) Kollision trifft,
     * links oder rechts von der Stegmitte. Der Block wird nicht gesetzt, sondern als Material verbraucht.
     */
    private boolean isRail(Entity en) {
        return en.getPersistentDataContainer().has(railKey);
    }

    /**
     * Kasten direkt vor einem Ankerblock (Uebergang Kasten -> Block). Java braucht ihn, Bedrock nicht: dort liegen
     * kleine Kollisions-Kaesten etwas hoeher, und an dieser Stufe blieben Bedrock-Spieler haengen (getestet).
     */
    boolean isAnchorStep(Entity en) {
        return en.getPersistentDataContainer().has(stepKey);
    }

    private void widen(Player p, Bridge br, Entity clicked) {
        if (!p.hasPermission("buildershelper.use") || BuildCheck.noBuildMode(p)) return; // wie beim Anlegen
        // Ein Klick kann mehrere Events ausloesen (Entity + Luft) -> nur einmal pro kurzer Zeit verbreitern
        int now = Bukkit.getCurrentTick();
        Integer last = lastWiden.get(p.getUniqueId());
        if (last != null && now - last < 4) return;
        lastWiden.put(p.getUniqueId(), now);
        if (DEBUG) plugin.getLogger().info("[debug] widen width=" + br.width());
        if (br.width() >= MAX_WIDTH) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.maxwidth", MAX_WIDTH));
            return;
        }
        Vector eye = p.getEyeLocation().toVector();
        RayTraceResult hit = clicked.getBoundingBox().rayTrace(eye, p.getEyeLocation().getDirection(), 8);
        Vector point = hit != null ? hit.getHitPosition() : clicked.getLocation().toVector();
        double across = clicked.getLocation().toVector().subtract(br.start()).dot(br.side());
        int sign = across >= br.shift() ? 1 : -1;

        int cost = (int) Math.ceil(br.horizontal()); // eine Reihe mehr = 1 Block pro Laenge
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (!creative && !hasStacks(p, br.deck(), cost)) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.rowcost", cost, niceName(br.deck())));
            return;
        }
        Bridge wider = new Bridge(br.id(), br.a(), br.b(), br.deck(), br.width() + 1,
                br.deckCost() + (creative ? 0 : cost), br.chainCost(), br.shift() + 0.5 * sign);
        if (!mayBuild(p, wider)) {
            p.sendActionBar(Lang.tr(NamedTextColor.RED, "err.protected"));
            return;
        }
        World world = br.a().getWorld();
        Bridge built = replaceBridge(br, wider);
        if (overChunkLimit(built)) {
            replaceBridge(built, br); // zurueck auf die alte Breite
            p.sendMessage(Lang.tr(NamedTextColor.RED, "err.chunklimit", maxPartsPerChunk()));
            return;
        }
        if (!creative) removeStacks(p, br.deck(), cost);

        p.swingMainHand();
        var sounds = br.deck().createBlockData().getSoundGroup();
        world.playSound(point.toLocation(world), sounds.getPlaceSound(), SoundCategory.BLOCKS, 1f, sounds.getPitch() * 0.8f);
        p.sendActionBar(Lang.tr(NamedTextColor.GREEN, "bridge.now_wide", wider.width()));
    }

    // ------------------------------------------------------------------ Speicher (pro Welt)
    // Zeile: id;x1,y1,z1;x2,y2,z2;MATERIAL;breite;bodenKosten;kettenKosten

    private List<Bridge> loadBridges(World world) {
        String raw = world.getPersistentDataContainer().get(storeKey, PersistentDataType.STRING);
        List<Bridge> list = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return list;
        for (String line : raw.split("\n")) {
            try {
                String[] f = line.split(";");
                String[] p1 = f[1].split(","), p2 = f[2].split(",");
                Block a = world.getBlockAt(Integer.parseInt(p1[0]), Integer.parseInt(p1[1]), Integer.parseInt(p1[2]));
                Block b = world.getBlockAt(Integer.parseInt(p2[0]), Integer.parseInt(p2[1]), Integer.parseInt(p2[2]));
                list.add(new Bridge(f[0], a, b, Material.valueOf(f[3]), Integer.parseInt(f[4]),
                        Integer.parseInt(f[5]), Integer.parseInt(f[6]), f.length > 7 ? Double.parseDouble(f[7]) : 0));
            } catch (RuntimeException ignored) {
            }
        }
        return list;
    }

    private void writeBridges(World world, List<Bridge> list) {
        StringBuilder sb = new StringBuilder();
        for (Bridge br : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(br.id()).append(';')
                    .append(br.a().getX()).append(',').append(br.a().getY()).append(',').append(br.a().getZ()).append(';')
                    .append(br.b().getX()).append(',').append(br.b().getY()).append(',').append(br.b().getZ()).append(';')
                    .append(br.deck().name()).append(';').append(br.width()).append(';')
                    .append(br.deckCost()).append(';').append(br.chainCost()).append(';').append(br.shift());
        }
        if (sb.length() == 0) world.getPersistentDataContainer().remove(storeKey);
        else world.getPersistentDataContainer().set(storeKey, PersistentDataType.STRING, sb.toString());
        BedrockView.bridgesChanged(world);
    }

    // ------------------------------------------------------------------ Bedrock-Ansicht

    /**
     * Echte Bloecke fuer Bedrock-Spieler (die keine Block-Displays sehen) entlang aller Bruecken dieser Welt:
     * der Steg als Stufen (je nach Hoehe oben oder unten im Block), die Pfosten an den Enden als Zaun/Gitter.
     * slabOf: Boden-Material -> Stufe, die Bedrock zeigen soll (null = kein Steg).
     */
    Map<Block, BlockData> bedrockFakes(World world, java.util.function.Function<Material, Material> slabOf) {
        Map<Block, BlockData> out = new HashMap<>();
        for (Bridge br : loadBridges(world)) {
            Material slabMat = slabOf.apply(br.deck());
            double len = br.horizontal();
            Vector side = br.side();
            double lo = -br.width() / 2.0 + br.shift(), hi = lo + br.width();
            int n = Math.max(2, (int) Math.ceil(len * 4));
            if (slabMat != null) {
                for (int i = 0; i <= n; i++) {
                    Vector base = br.at((double) i / n);
                    for (int j = 0; j < br.width(); j++) {
                        Vector q = base.clone().add(side.clone().multiply(lo + j + 0.5));
                        // Oberkante der Stufe NIE unter dem Steg: Der Server prueft die Bewegung gegen die Kollisions-
                        // Shulker (Oberkante = Steg, an den Enden +1/64). Laege die Stufe tiefer, steckte der Bedrock-
                        // Spieler fuer den Server im Shulker und kaeme nicht vom Fleck -> immer auf 0,5 aufrunden.
                        double y = snap(q.getY()) + 1.0 / 64;
                        int cy = (int) Math.floor(y);
                        double frac = y - cy;
                        org.bukkit.block.data.type.Slab.Type type;
                        if (frac < 0.001) {
                            cy -= 1;
                            type = org.bukkit.block.data.type.Slab.Type.TOP;
                        } else {
                            type = frac <= 0.5 ? org.bukkit.block.data.type.Slab.Type.BOTTOM : org.bukkit.block.data.type.Slab.Type.TOP;
                        }
                        Block cell = world.getBlockAt(q.getBlockX(), cy, q.getBlockZ());
                        // Anker und das Feld direkt darauf frei lassen (dort steht man, bevor man die Bruecke betritt)
                        if (cell.equals(br.a()) || cell.equals(br.b()) || cell.equals(br.a().getRelative(0, 1, 0))
                                || cell.equals(br.b().getRelative(0, 1, 0)) || out.containsKey(cell)) continue;
                        BlockData d = slabMat.createBlockData();
                        if (d instanceof org.bukkit.block.data.type.Slab s) {
                            s.setType(type);
                            s.setWaterlogged(false);
                        }
                        out.put(cell, d);
                    }
                }
            }
            BlockData post = postData(br.deck());
            for (int s = -1; s <= 1; s += 2) {
                Vector off = side.clone().multiply(s < 0 ? lo - 0.05 : hi + 0.05);
                for (int k = 0; k <= 1; k++) {
                    Vector q = br.at(k).add(off);
                    Block cell = world.getBlockAt(q.getBlockX(), (int) Math.floor(q.getY() + 0.01), q.getBlockZ());
                    out.putIfAbsent(cell, post.clone());
                }
            }
        }
        return out;
    }

    private void saveBridge(Bridge br) {
        List<Bridge> list = loadBridges(br.a().getWorld());
        list.add(br);
        writeBridges(br.a().getWorld(), list);
    }

    private void deleteBridge(World world, String id) {
        List<Bridge> list = loadBridges(world);
        list.removeIf(b -> b.id().equals(id));
        writeBridges(world, list);
    }

    // findBridge wird pro Tick oft gerufen (Schleim/Eis/Seelensand) -> geparste Liste merken, solange sich nichts aendert
    private final Map<UUID, String> bridgeRaw = new HashMap<>();
    private final Map<UUID, Map<String, Bridge>> bridgeById = new HashMap<>();

    private Bridge findBridge(World world, String id) {
        if (id == null) return null;
        return bridgeMap(world).get(id);
    }

    /** Alle Bruecken der Welt nach ID (gemerkt, nicht veraendern). */
    private Map<String, Bridge> bridgeMap(World world) {
        String raw = world.getPersistentDataContainer().get(storeKey, PersistentDataType.STRING);
        UUID w = world.getUID();
        if (!java.util.Objects.equals(raw, bridgeRaw.get(w)) || !bridgeById.containsKey(w)) {
            Map<String, Bridge> m = new HashMap<>();
            for (Bridge br : loadBridges(world)) m.put(br.id(), br);
            bridgeById.put(w, m);
            bridgeRaw.put(w, raw);
        }
        return bridgeById.get(w);
    }
}
