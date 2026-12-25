package de.bauhilfe;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Eigene Stufen (halbe Bloecke) fuer Bloecke, die in Vanilla keine haben: Wolle, Terrakotta, Beton,
 * Staemme/Holz, Leuchtstein &amp; Co. (mit echtem Licht). Liste: {@link CustomMaterials}.
 *
 * Technik: Eine echte Holzstufe (Kollision, Form, Wasser) mit einem Block-Display darueber, das sie verdeckt.
 * Position, Material und oben/unten werden im Chunk gespeichert. Zwei passende Haelften ergeben den echten Block.
 * (Klassenname historisch - frueher nur Wolle. Alte Wollstufen werden automatisch uebernommen.)
 */
final class WoolSlabs implements Listener, Orphans {

    private static final DyeColor[] COLORS = DyeColor.values();
    private static final float E = 0.005f; // nicht zu knapp ueber der Holzstufe, sonst flackert es mit Shadern
    // 3 = aus halben Wuerfeln, 4 = ohne Flackern an der Oberseite, 5 = Wolle: Huelle nur fuer alte Clients,
    // 6 = Beton wie Wolle (echte 26.3-Stufe + Huelle nur fuer alte Clients)
    // 7 = Gras & Co.: verdeckte Teile als Erde
    private static final int DISPLAY_VERSION = 8; // 8: eine Entity pro Stufe (PackModels.spawnSingle)

    /** Namen fuer "die Wollstufe" (in DyeColor-Reihenfolge) und Kurznamen fuer den Befehl. */
    static final String[] NAMES = {
            "Weiße", "Orange", "Magenta", "Hellblaue", "Gelbe", "Hellgrüne", "Rosa", "Graue",
            "Hellgraue", "Türkise", "Violette", "Blaue", "Braune", "Grüne", "Rote", "Schwarze"};
    static final String[] IDS = {
            "weiss", "orange", "magenta", "hellblau", "gelb", "hellgruen", "rosa", "grau",
            "hellgrau", "tuerkis", "lila", "blau", "braun", "gruen", "rot", "schwarz"};

    private final BauHilfePlugin plugin;
    private final NamespacedKey itemKey;
    private final NamespacedKey legacyItemKey;
    private final NamespacedKey storeKey;
    private final NamespacedKey storeKeyV2;
    private final NamespacedKey legacyStoreKey;
    private final NamespacedKey displayKey;
    private final NamespacedKey versionKey;
    private final Set<NamespacedKey> recipeKeys = new HashSet<>();
    private boolean selfPlacing;

    WoolSlabs(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.itemKey = plugin.key("custom_slab");
        this.legacyItemKey = plugin.key("wool_slab");
        this.storeKey = plugin.key("custom_slabs");
        this.storeKeyV2 = plugin.key("custom_slabs_v2");
        this.legacyStoreKey = plugin.key("wool_slabs");
        this.displayKey = plugin.key("wool_slab_display");
        this.versionKey = plugin.key("v");
        registerRecipes();
        Bukkit.getScheduler().runTaskTimer(plugin, cache::prune, 600L, 600L);
    }

    static Material wool(DyeColor c) {
        return Material.valueOf(c.name() + "_WOOL");
    }

    /** Basis-Holzstufe je Farbe (grob passend fuer die Abbau-Partikel). */
    static Material base(DyeColor c) {
        return switch (c) {
            case WHITE, LIGHT_GRAY -> Material.PALE_OAK_SLAB;
            case ORANGE -> Material.ACACIA_SLAB;
            case MAGENTA, PURPLE -> Material.CRIMSON_SLAB;
            case LIGHT_BLUE, CYAN, BLUE -> Material.WARPED_SLAB;
            case YELLOW, LIME -> Material.BAMBOO_SLAB;
            case PINK -> Material.CHERRY_SLAB;
            case GREEN -> Material.JUNGLE_SLAB;
            case BROWN -> Material.SPRUCE_SLAB;
            case RED -> Material.MANGROVE_SLAB;
            case GRAY, BLACK -> Material.DARK_OAK_SLAB;
        };
    }

    // ------------------------------------------------------------------ Item + Rezepte

    ItemStack item(Material m, int amount) {
        Material vanilla = CustomMaterials.vanillaSlab(m);
        if (vanilla != null) return new ItemStack(vanilla, amount); // Wolle ab 26.3: echtes Item
        ItemStack it = new ItemStack(m, amount);
        it.editMeta(meta -> {
            meta.itemName(CustomMaterials.name(m, false));
            meta.lore(List.of(Lang.tr(NamedTextColor.GRAY, "slab.lore").decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            // Shulkerkisten stapeln sich nur bis 1: Rezept mit 4/6 Stueck waere sonst ungueltig (26.2 lehnt es ab)
            if (m.getMaxStackSize() < 64) meta.setMaxStackSize(64);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.INTEGER, CustomMaterials.indexOf(m));
        });
        return it;
    }

    ItemStack item(DyeColor c, int amount) {
        return item(wool(c), amount);
    }

    /** Material einer eigenen Stufe (auch alte Wollstufen-Items), sonst null. */
    Material materialOf(ItemStack it) {
        if (it == null || !it.hasItemMeta() || !CustomMaterials.contains(it.getType())) return null;
        PersistentDataContainer pdc = it.getItemMeta().getPersistentDataContainer();
        Integer idx = pdc.get(itemKey, PersistentDataType.INTEGER);
        if (idx != null) return CustomMaterials.get(idx);
        Byte old = pdc.get(legacyItemKey, PersistentDataType.BYTE);
        return old != null ? CustomMaterials.get(old) : null;
    }

    private void registerRecipes() {
        for (DyeColor c : COLORS) { // alte Rezept-Schluessel entfernen
            String id = c.name().toLowerCase();
            Bukkit.removeRecipe(plugin.key("wool_slab_" + id));
            Bukkit.removeRecipe(plugin.key("wool_from_slabs_" + id));
        }
        for (Material m : CustomMaterials.LIST) {
            String id = CustomMaterials.id(m);
            NamespacedKey k1 = plugin.key("custom_slab_" + id);
            Bukkit.removeRecipe(k1);
            if (CustomMaterials.vanillaBase(m) || !CustomMaterials.hasSlab(m)) continue; // Wolle/Beton ab 26.3: Vanilla-Rezepte; nur-Treppen-Bloecke
            ShapedRecipe slab = new ShapedRecipe(k1, item(m, 6));
            slab.shape("WWW");
            slab.setIngredient('W', new RecipeChoice.ExactChoice(new ItemStack(m)));
            slab.setGroup("bauhilfe_stufe");
            Bukkit.addRecipe(slab);
            recipeKeys.add(k1);

            NamespacedKey k2 = plugin.key("custom_slab_back_" + id);
            Bukkit.removeRecipe(k2);
            ShapelessRecipe back = new ShapelessRecipe(k2, new ItemStack(m));
            back.addIngredient(new RecipeChoice.ExactChoice(item(m, 1)));
            back.addIngredient(new RecipeChoice.ExactChoice(item(m, 1)));
            back.setGroup("bauhilfe_stufe_zurueck");
            Bukkit.addRecipe(back);
            recipeKeys.add(k2);
        }
        try {
            registerVanillaBack();
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Rezepte Stufen -> Block konnten nicht angelegt werden: " + ex);
        }
    }

    /** Voller Block zu einer Vanilla-Stufe, per Name: OAK_SLAB -> OAK_PLANKS, BRICK_SLAB -> BRICKS, QUARTZ_SLAB -> QUARTZ_BLOCK. */
    static Material fullBlockOf(Material slab) {
        String n = slab.name();
        if (!n.endsWith("_SLAB") || slab == Material.PETRIFIED_OAK_SLAB) return null;
        String base = n.substring(0, n.length() - 5);
        for (String c : new String[]{base + "_PLANKS", base, base + "S", base + "_BLOCK"}) {
            Material m = Material.getMaterial(c);
            if (m != null && m.isBlock() && m.isItem() && m.isSolid() && !org.bukkit.Tag.SLABS.isTagged(m)) return m;
        }
        return null;
    }

    /**
     * Zwei Vanilla-Stufen uebereinander im Werkbank-Raster ergeben wieder den vollen Block (Eichenstufen -> Eichenbretter).
     * Ist "uebereinander" in Vanilla schon belegt (z.B. zwei Steinziegelstufen -> gemeisselte Steinziegel), geht es
     * nebeneinander.
     */
    private void registerVanillaBack() {
        java.util.Map<Material, Material> full = new java.util.EnumMap<>(Material.class);
        for (Material slab : org.bukkit.Tag.SLABS.getValues()) {
            Material block = fullBlockOf(slab);
            if (block != null) full.put(slab, block);
        }
        World world = Bukkit.getWorlds().get(0);
        int vertical = 0, side = 0;
        for (var en : full.entrySet()) {
            Material slab = en.getKey();
            NamespacedKey k = plugin.key("slab_to_block_" + slab.name().toLowerCase(java.util.Locale.ROOT));
            Bukkit.removeRecipe(k);
            ItemStack s = new ItemStack(slab);
            String[] shape;
            if (Bukkit.getCraftingRecipe(new ItemStack[]{s, null, null, s, null, null, null, null, null}, world) == null) {
                shape = new String[]{"S", "S"};
                vertical++;
            } else if (Bukkit.getCraftingRecipe(new ItemStack[]{s, s, null, null, null, null, null, null, null}, world) == null) {
                shape = new String[]{"SS"};
                side++;
            } else continue;
            ShapedRecipe r = new ShapedRecipe(k, new ItemStack(en.getValue()));
            r.shape(shape);
            r.setIngredient('S', slab);
            r.setGroup("bauhilfe_stufe_zurueck");
            Bukkit.addRecipe(r);
            recipeKeys.add(k);
        }
        plugin.getLogger().info("Stufen -> Block: " + vertical + " uebereinander, " + side + " nebeneinander (Vanilla belegt)");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipes(recipeKeys);
    }

    /** Eigene Stufen sind technisch der volle Block -> nicht in Vanilla-Rezepten verwenden lassen. */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r instanceof org.bukkit.Keyed keyed && recipeKeys.contains(keyed.getKey())) return;
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (materialOf(it) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    // Aus 3 Bloecken werden 6 Stufen. Waeren die Stufen ueberall wie volle Bloecke verwendbar,
    // haette man doppelt so viel: im Ofen (Holzkohle, glasierte Keramik), als Brennstoff,
    // beim Schaefer (Wolle gegen Smaragde) und im Crafter. Das alles sperren.

    @EventHandler(ignoreCancelled = true)
    public void onCook(org.bukkit.event.block.BlockCookEvent e) {
        if (materialOf(e.getSource()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFuel(org.bukkit.event.inventory.FurnaceBurnEvent e) {
        if (materialOf(e.getFuel()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrade(io.papermc.paper.event.player.PlayerPurchaseEvent e) {
        if (!(e.getPlayer().getOpenInventory().getTopInventory() instanceof org.bukkit.inventory.MerchantInventory inv)) return;
        for (int slot = 0; slot <= 1; slot++) {
            if (materialOf(inv.getItem(slot)) != null) {
                e.setCancelled(true);
                e.getPlayer().sendActionBar(Lang.tr(NamedTextColor.RED, "slab.notrade"));
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(org.bukkit.event.block.CrafterCraftEvent e) {
        if (recipeKeys.contains(e.getRecipe().getKey())) return;
        if (!(e.getBlock().getState(false) instanceof org.bukkit.block.Crafter crafter)) return;
        for (ItemStack it : crafter.getInventory().getContents()) {
            if (materialOf(it) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }

    /** Steinschneider: aus 3 Endsteinen kaemen ueber 6 Stufen sonst 6 Endsteinziegel. */
    @EventHandler(ignoreCancelled = true)
    public void onStonecutter(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getRawSlot() == 1 && e.getInventory() instanceof org.bukkit.inventory.StonecutterInventory saw
                && materialOf(saw.getInputItem()) != null) e.setCancelled(true);
    }

    /** Trichter in den Komposter: eine Stufe zaehlt als halber Block (von Hand geht es gar nicht, siehe onInteract). */
    @EventHandler
    public void onCompost(io.papermc.paper.event.block.CompostItemEvent e) {
        if (e.willRaiseLevel() && materialOf(e.getItem()) != null && ThreadLocalRandom.current().nextBoolean()) e.setWillRaiseLevel(false);
    }

    /** Werfer wuerden das Item als echten Block benutzen (Shulkerkiste setzen, TNT zuenden ...): aus 3 Bloecken 6. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (e.getBlock().getType() == Material.DISPENSER && materialOf(e.getItem()) != null) e.setCancelled(true);
    }

    /** /bauhilfe wolle [farbe|alle] [anzahl] */
    void give(Player player, String colorArg, int amount) {
        List<Material> list = new ArrayList<>();
        if (colorArg == null || colorArg.equalsIgnoreCase("alle")) {
            for (DyeColor c : COLORS) list.add(wool(c));
        } else {
            for (int i = 0; i < IDS.length; i++) if (IDS[i].equalsIgnoreCase(colorArg) || COLORS[i].name().equalsIgnoreCase(colorArg)) list.add(wool(COLORS[i]));
            if (list.isEmpty()) {
                player.sendMessage(Lang.tr(NamedTextColor.RED, "unknown.color"));
                return;
            }
        }
        giveAll(player, list, amount);
    }

    void giveAll(Player player, List<Material> list, int amount) {
        for (Material m : list) {
            if (!CustomMaterials.hasSlab(m)) continue; // Stufe gibt es in Vanilla
            player.getInventory().addItem(item(m, amount)).values()
                    .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        }
        player.sendMessage(Lang.tr(NamedTextColor.GREEN, "slabs.given"));
    }

    // ------------------------------------------------------------------ Setzen

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) return;
        ItemStack item = e.getItem();
        Material mat = materialOf(item);
        if (mat == null && item != null) mat = CustomMaterials.vanillaWool(item.getType(), false); // echte 26.3-Wollstufe
        if (mat == null) return;
        if (e.useItemInHand() == Event.Result.DENY) return;
        Player player = e.getPlayer();
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;
        if (!player.isSneaking() && materialOf(item) != null
                && (clicked.getType() == Material.RESPAWN_ANCHOR || clicked.getType() == Material.COMPOSTER)) {
            e.setCancelled(true); // Ankerladen/Kompost wuerden die Stufe als ganzen Block verbrauchen
            return;
        }
        if (BuildCheck.noBuildMode(player)) return; // Vanilla entscheiden lassen
        if (CustomMaterials.usesClick(clicked.getType()) && !player.isSneaking()) return; // Truhen usw. normal oeffnen

        e.setCancelled(true); // nie den ganzen Block setzen lassen

        BlockFace face = e.getBlockFace();
        Vector hit = e.getClickedPosition();
        double hy = hit == null ? 0.25 : hit.getY() - Math.floor(hit.getY());
        boolean top = face == BlockFace.DOWN || (face != BlockFace.UP && hy > 0.5);

        // Auf die freie Haelfte einer passenden Stufe geklickt -> ganzer Block
        Slot cs = slotAt(clicked);
        if (cs != null && cs.mat == mat
                && ((face == BlockFace.UP && !cs.top) || (face == BlockFace.DOWN && cs.top))) {
            merge(clicked, cs, player, e.getHand(), item, clicked);
            return;
        }

        Block target = (cs == null && clicked.isReplaceable()) ? clicked : clicked.getRelative(face);
        Slot ts = slotAt(target);
        if (ts != null) {
            if (ts.mat == mat && ts.top != top) merge(target, ts, player, e.getHand(), item, clicked);
            return;
        }
        World world = target.getWorld();
        if (!target.isReplaceable() || target.getY() < world.getMinHeight() || target.getY() >= world.getMaxHeight()) return;

        double y0 = target.getY() + (top ? 0.5 : 0);
        BoundingBox space = new BoundingBox(target.getX(), y0, target.getZ(), target.getX() + 1, y0 + 0.5, target.getZ() + 1);
        if (!world.getNearbyEntities(space, en -> en instanceof LivingEntity && !en.getScoreboardTags().contains("bauhilfe")).isEmpty()) {
            return; // jemand steht im Weg
        }

        BlockState previous = target.getState();
        Slab data = (Slab) CustomMaterials.baseSlab(mat).createBlockData();
        data.setType(top ? Slab.Type.TOP : Slab.Type.BOTTOM);
        data.setWaterlogged(target.getType() == Material.WATER
                && target.getBlockData() instanceof Levelled lv && lv.getLevel() == 0);
        target.setBlockData(data, false);
        if (!callPlace(target, previous, clicked, item, player, e.getHand())) {
            previous.update(true, false);
            return;
        }

        track(target, mat, top);
        spawnDisplay(target, mat, top);
        CustomMaterials.placeLight(target, mat, top);
        finishPlace(target, mat, player, e.getHand());
    }

    /**
     * Echte Woll-Stufe, die nicht ueber BauHilfe gesetzt wurde (WorldEdit, Kreativ ...), uebernehmen:
     * Block bleibt, dazu Eintrag + Huelle fuer alte Clients. true = uebernommen.
     */
    boolean convertVanilla(Block b) {
        Material mat = CustomMaterials.vanillaWool(b.getType(), false);
        if (mat == null || !(b.getBlockData() instanceof Slab s) || slotAt(b) != null) return false;
        if (s.getType() == Slab.Type.DOUBLE) { // zwei Haelften = ganzer Wollblock (sehen alle Versionen gleich)
            b.setType(mat, false);
            return true;
        }
        boolean top = s.getType() == Slab.Type.TOP;
        track(b, mat, top);
        spawnDisplay(b, mat, top);
        CustomMaterials.placeLight(b, mat, top);
        return true;
    }

    /** Plugin-Stufe aus der Verwaltung nehmen (Anzeige, Licht, Eintrag), z.B. weil SlabCells den Block uebernimmt. */
    void forget(Block b) {
        Slot s = slotAt(b);
        if (s == null) return;
        CustomMaterials.removeLight(b, s.mat, s.top);
        untrack(b);
        removeDisplay(b);
    }

    private void merge(Block b, Slot slot, Player player, EquipmentSlot hand, ItemStack item, Block against) {
        double y0 = b.getY() + (slot.top ? 0 : 0.5);
        BoundingBox space = new BoundingBox(b.getX(), y0, b.getZ(), b.getX() + 1, y0 + 0.5, b.getZ() + 1);
        if (!b.getWorld().getNearbyEntities(space, en -> en instanceof LivingEntity && !en.getScoreboardTags().contains("bauhilfe")).isEmpty()) {
            return; // jemand steht in der freien Haelfte (wie Vanilla: keine Doppelstufe)
        }
        BlockState previous = b.getState();
        CustomMaterials.removeLight(b, slot.mat, slot.top);
        b.setBlockData(slot.mat.createBlockData(), false);
        if (!callPlace(b, previous, against, item, player, hand)) {
            previous.update(true, false);
            CustomMaterials.placeLight(b, slot.mat, slot.top);
            return;
        }
        untrack(b);
        removeDisplay(b);
        finishPlace(b, slot.mat, player, hand);
    }

    private boolean callPlace(Block b, BlockState previous, Block against, ItemStack item, Player player, EquipmentSlot hand) {
        selfPlacing = true;
        try {
            BlockPlaceEvent place = new BlockPlaceEvent(b, previous, against, item, player, true, hand);
            return place.callEvent() && place.canBuild();
        } finally {
            selfPlacing = false;
        }
    }

    private void finishPlace(Block b, Material mat, Player player, EquipmentSlot hand) {
        player.swingHand(hand);
        var sounds = mat.createBlockData().getSoundGroup();
        b.getWorld().playSound(CustomMaterials.center(b), sounds.getPlaceSound(), SoundCategory.BLOCKS,
                (sounds.getVolume() + 1f) / 2f, sounds.getPitch() * 0.8f);
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack inHand = player.getInventory().getItem(hand);
            inHand.setAmount(inHand.getAmount() - 1);
            player.getInventory().setItem(hand, inHand.getAmount() <= 0 ? null : inHand);
        }
    }

    /** Vanilla soll weder die Stufe als ganzen Block setzen noch eine Holzstufe in unsere Stufe "einbauen". */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVanillaPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        if (selfPlacing) return;
        // Vorher keine Stufe an der Stelle -> alter Eintrag (Block ohne Abbau weg, z.B. Wither, /fill) ist ungueltig
        if (!org.bukkit.Tag.SLABS.isTagged(e.getBlockReplacedState().getType()) && entryAt(e.getBlockPlaced()) != null) {
            untrack(e.getBlockPlaced());
        }
        if (materialOf(e.getItemInHand()) != null || slotAt(e.getBlockPlaced()) != null
                || CustomMaterials.vanillaWool(e.getBlockPlaced().getType(), false) != null) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Abbauen

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Slot s = slotAt(b);
        if (s == null) return;
        e.setDropItems(false);
        e.setExpToDrop(0);
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.CREATIVE) {
            BlockData data = s.mat.createBlockData();
            ItemStack tool = p.getInventory().getItemInMainHand();
            if (!data.requiresCorrectToolForDrops() || data.isPreferredTool(tool)) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(s.mat, 1));
            }
        }
        var sounds = s.mat.createBlockData().getSoundGroup();
        b.getWorld().playSound(CustomMaterials.center(b), sounds.getBreakSound(), SoundCategory.BLOCKS, sounds.getVolume(), sounds.getPitch());
        CustomMaterials.removeLight(b, s.mat, s.top);
        untrack(b);
        removeDisplay(b);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (destroys(e.getExplosionResult())) explode(e.blockList(), e.getYield());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (destroys(e.getExplosionResult())) explode(e.blockList(), e.getYield());
    }

    /** Nur echte Explosionen zerstoeren Bloecke (Windkugeln/Breeze: TRIGGER_BLOCK, mobGriefing aus: KEEP). */
    static boolean destroys(org.bukkit.ExplosionResult r) {
        return r == org.bukkit.ExplosionResult.DESTROY || r == org.bukkit.ExplosionResult.DESTROY_WITH_DECAY;
    }

    /** Sehr harte Materialien (Obsidian, Netherit, Anker ...) halten Explosionen aus, auch wenn die Basis Holz ist. */
    static boolean blastProof(Material m) {
        return m.getHardness() >= 30 || m.getHardness() < 0;
    }

    private void explode(List<Block> blocks, float yield) {
        for (Block b : new ArrayList<>(blocks)) {
            Slot s = slotAt(b);
            if (s == null) continue;
            blocks.remove(b); // selbst entfernen, damit keine Holzstufe droppt
            if (blastProof(s.mat)) continue;
            CustomMaterials.removeLight(b, s.mat, s.top);
            untrack(b);
            removeDisplay(b);
            b.setType(Material.AIR);
            if (ThreadLocalRandom.current().nextFloat() < yield) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(s.mat, 1));
            }
        }
    }

    /** Nicht brennbare Stufen (Terrakotta, Beton, Leuchtstein ...) duerfen nicht wegen der Holzbasis abbrennen. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        Slot s = slotAt(e.getBlock());
        if (s != null && !s.mat.isFlammable()) e.setCancelled(true);
    }

    /** Erst aufraeumen, wenn feststeht, dass der Block abbrennt (ein anderes Plugin koennte noch abbrechen). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurned(BlockBurnEvent e) {
        Slot s = slotAt(e.getBlock());
        if (s == null) return;
        CustomMaterials.removeLight(e.getBlock(), s.mat, s.top);
        untrack(e.getBlock());
        removeDisplay(e.getBlock());
    }

    /** Wither & Co. zerstoeren Bloecke ohne Abbau-Ereignis: sonst droppt die Basis-Stufe und der Eintrag bleibt. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (!e.getBlockData().getMaterial().isAir()) return;
        Block b = e.getBlock();
        Slot s = slotAt(b);
        if (s == null) return;
        e.setCancelled(true); // selbst abbauen
        if (s.mat == Material.REINFORCED_DEEPSLATE || s.mat.getHardness() < 0) return; // haelt der Wither aus
        boolean wet = b.getBlockData() instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged();
        CustomMaterials.removeLight(b, s.mat, s.top);
        untrack(b);
        removeDisplay(b);
        b.setType(wet ? Material.WATER : Material.AIR);
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(s.mat, 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (slotAt(b) != null) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (slotAt(b) != null) { e.setCancelled(true); return; }
    }

    // ------------------------------------------------------------------ Laden / Aufraeumen

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        cache.forget(e.getChunk()); // frisch aus dem Chunk lesen
        loadChunk(e.getChunk());
    }

    /** Auch beim Plugin-Start fuer schon geladene Chunks (Spawn, Force-Load) aufgerufen. */
    void loadChunk(Chunk chunk) {
        long[] data = load(chunk);
        if (data.length == 0) return;
        // Frueher war die Basis eine Holzstufe: Wolle/Beton -> echte 26.3-Stufe, durchsichtige -> unsichtbare Basis
        for (long p : data) {
            Material m = matOf(p);
            if (m == null || CustomMaterials.baseSlab(m) == CustomMaterials.legacyBaseSlab(m)) continue;
            Block b = blockOf(chunk, p);
            if (b.getType() != CustomMaterials.legacyBaseSlab(m) || !(b.getBlockData() instanceof Slab old)) continue;
            Slab now = (Slab) CustomMaterials.baseSlab(m).createBlockData();
            now.setType(old.getType());
            now.setWaterlogged(old.isWaterlogged());
            b.setBlockData(now, false);
        }
        long[] kept = Arrays.stream(data).filter(p -> {
            Material m = matOf(p);
            Block b = blockOf(chunk, p);
            return m != null && (b.getType() == CustomMaterials.baseSlab(m) || b.getType() == CustomMaterials.legacyBaseSlab(m)
                    || b.getType() == CustomMaterials.HIDDEN_SLAB);
        }).toArray();
        if (kept.length != data.length) save(chunk, kept);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        loadEntities(e.getEntities());
        respawnMissing(e.getChunk(), e.getEntities());
    }

    /**
     * Eingetragene Stufen ganz ohne Anzeige (Absturz zwischen Chunk- und Entity-Speichern, /kill) neu zeichnen,
     * sonst bleiben sie unsichtbar bzw. als Basis-Stufe stehen.
     */
    void respawnMissing(Chunk chunk, List<Entity> entities) {
        Set<Block> drawn = new HashSet<>();
        for (Entity en : entities) {
            if (en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey)) drawn.add(en.getLocation().getBlock());
        }
        World w = chunk.getWorld();
        int cx = chunk.getX(), cz = chunk.getZ();
        if (w.isChunkLoaded(cx, cz) && load(chunk).length == 0) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!w.isChunkLoaded(cx, cz)) return;
            Chunk c = w.getChunkAt(cx, cz);
            for (long p : load(c)) {
                Block b = blockOf(c, p);
                if (!drawn.contains(b) && slotAt(b) != null) redraw(b);
            }
        });
    }

    /** Auch beim Plugin-Start fuer schon geladene Entities aufgerufen. */
    void loadEntities(List<Entity> entities) {
        Set<Block> rebuild = new HashSet<>();
        Set<Block> seeThrough = new HashSet<>();
        Set<Block> hasNoPack = new HashSet<>();
        for (Entity en : entities) {
            if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) continue;
            Block b = en.getLocation().getBlock();
            Slot sl = slotAt(b);
            if (sl != null && (CustomMaterials.seeThrough(sl.mat) || PackModels.has(sl.mat))) {
                seeThrough.add(b);
                // fertig, wenn es den Teil fuer "ohne Paket" gibt (und das Modell, falls eins da ist)
                if (Paket.isNoPackOnly(en) && !PackModels.has(sl.mat)) hasNoPack.add(b);
                if (en instanceof org.bukkit.entity.ItemDisplay && PackModels.isCurrent(en)) hasNoPack.add(b);
            }
            if (sl == null) {
                en.remove();
            } else if (en.getPersistentDataContainer().getOrDefault(versionKey, PersistentDataType.INTEGER, 1) < DISPLAY_VERSION) {
                en.remove(); // alte Anzeige (zu knapp -> Shader-Flackern) neu bauen
                rebuild.add(b);
            }
        }
        // durchsichtige Stufen von vor dem Texturpaket: Teil fuer Spieler ohne Paket fehlt noch
        for (Block b : seeThrough) if (!hasNoPack.contains(b)) rebuild.add(b);
        if (rebuild.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Block b : rebuild) {
                Slot s = slotAt(b);
                if (s == null) continue;
                removeDisplay(b);
                spawnDisplay(b, s.mat, s.top);
            }
        });
    }

    // ------------------------------------------------------------------ Display

    private void spawnDisplay(Block b, Material mat, boolean top) {
        float y0 = top ? 0.5f : 0f;
        boolean see = CustomMaterials.seeThrough(mat);
        Material noPack = CustomMaterials.noPackLook(mat);
        java.util.function.Consumer<org.bukkit.entity.Display> mark = d -> {
            d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
            d.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, DISPLAY_VERSION);
        };
        if (CustomMaterials.vanillaBase(mat)) {
            // Wolle/Beton ab 26.3: echte Vanilla-Stufe, das Display ist nur die Huelle fuer alte Clients
            CustomMaterials.spawnBox(b, mat.createBlockData(), mat, 0f, y0, 0f, 1f, y0 + 0.5f, 1f, d -> {
                mark.accept(d);
                OldClients.hullOnly(d);
            });
            return;
        }
        if (PackModels.single(mat)) {
            Material look = PackModels.singleLook(b, mat, top);
            if (look != null) {
                PackModels.spawnSingle(b, look, top ? "u" : "d", 0f, y0, 0f, 1f, y0 + 0.5f, 1f, mark);
                return;
            }
        }
        boolean model = PackModels.has(mat);
        if (model) {
            int mask = PackModels.maskOf(0f, y0, 0f, 1f, y0 + 0.5f, 1f);
            PackModels.spawnShape(b, mat, top ? "u" : "d", mask, mask, mark);
        }
        // Wuerfel: ohne Modell fuer alle (bei Glas nur mit Paket), mit Modell nur ohne Paket (nicht bei Glas: dort Beton)
        if (!(model && see && noPack != null)) {
            CustomMaterials.spawnCubes(b, mat.createBlockData(), mat, 0f, y0, 0f, 1f, y0 + 0.5f, 1f, d -> {
                mark.accept(d);
                if (CustomMaterials.vanillaBase(mat)) OldClients.hullOnly(d);
                if (model) Paket.noPackOnly(d);
                else if (see && noPack != null) Paket.packOnly(d);
            });
        }
        if (!see) return;
        HiddenBases.spawnCaps(b, mark);
        // Ohne Texturpaket ist die Basis sichtbar: Glas -> Beton in Glasfarbe, sonst Kern in der frueheren Holzfarbe
        Material look = noPack != null ? noPack : CustomMaterials.noPackCore(mat);
        float e = noPack != null ? 0.005f : 0.0025f;
        CustomMaterials.spawnBox(b, look.createBlockData(), null, 0f, y0, 0f, 1f, y0 + 0.5f, 1f, e, d -> {
            mark.accept(d);
            Paket.noPackOnly(d);
        });
    }

    /** Nur fuer die Server-Konsole: Plugin-Stufe direkt setzen (zum Testen ohne Spieler). */
    String consoleTest(Block b, Material mat, boolean top) {
        Slab data = (Slab) CustomMaterials.baseSlab(mat).createBlockData();
        data.setType(top ? Slab.Type.TOP : Slab.Type.BOTTOM);
        b.setBlockData(data, false);
        track(b, mat, top);
        removeDisplay(b);
        spawnDisplay(b, mat, top);
        CustomMaterials.placeLight(b, mat, top);
        return "Stufe gesetzt: " + mat + (top ? " oben" : " unten") + " erkannt=" + (slotAt(b) != null);
    }

    /** Plugin-Stufe direkt setzen (z.B. die Haelfte, die von einer Zelle uebrig bleibt). */
    void placeAt(Block b, Material mat, boolean top) {
        consoleTest(b, mat, top);
    }

    /** Neu zeichnen (z.B. Nachbarblock geaendert: Abdeckung unter Glas). */
    void redraw(Block b) {
        Slot s = slotAt(b);
        if (s == null) return;
        removeDisplay(b);
        spawnDisplay(b, s.mat, s.top);
    }

    /** Neu zeichnen, z.B. weil sich der Block darueber geaendert hat (Gras -> Erde). */
    void refresh(Block b) {
        Slot s = slotAt(b);
        if (s == null || !CustomMaterials.grassLike(s.mat)) return;
        removeDisplay(b);
        spawnDisplay(b, s.mat, s.top);
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) return null;
        Block b = en.getLocation().getBlock();
        Slot s = slotAt(b);
        if (s != null) {
            Material t = b.getType();
            if (t == CustomMaterials.baseSlab(s.mat) || t == CustomMaterials.legacyBaseSlab(s.mat)
                    || t == CustomMaterials.HIDDEN_SLAB) return null;
        }
        return Orphans.key(b);
    }

    @Override
    public void drop(org.bukkit.World w, String key) {
        Block b = Orphans.block(w, key);
        Long p = entryAt(b); // roh: der Block selbst ist ja meist schon weg
        Material m = p == null ? null : matOf(p);
        if (m != null) CustomMaterials.removeLight(b, m, ((p >> 8) & 1) == 1);
        untrack(b);
        removeDisplay(b);
    }

    private void removeDisplay(Block b) {
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.1),
                en -> en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey))) {
            Location l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) en.remove();
        }
    }

    // ------------------------------------------------------------------ Speicher im Chunk
    // neu:  bits 0-3 x, 4-7 z, 8 oben, 9-16 Material-Index, ab 17 y (mit Vorzeichen)
    // alt (nur Wolle): bits 0-3 x, 4-7 z, 8-11 Farbe, 12 oben, ab 13 y

    record Slot(Material mat, boolean top) {
    }

    // Speicherformat v2 ("custom_slabs_v2", long): bits 0-3 x, 4-7 z, 8 oben, 9-24 Material-Index, ab 32 y.
    // v1 ("custom_slabs", int, max. 256 Materialien): bits 0-3 x, 4-7 z, 8 oben, 9-16 Index, ab 17 y.
    //    Wird einmal nach v2 uebernommen und bleibt danach unveraendert liegen (Rueckweg auf eine alte Version).
    // alt ("wool_slabs", nur Wolle): bits 0-3 x, 4-7 z, 8-11 Farbe, 12 oben, ab 13 y

    private static long posBits(Block b) {
        return (b.getX() & 15) | ((b.getZ() & 15) << 4) | ((long) b.getY() << 32);
    }

    private static long posMask(long packed) {
        return packed & ~(0x1FFFFL << 8);
    }

    private static Material matOf(long p) {
        return CustomMaterials.get((int) ((p >> 9) & 0xFFFF));
    }

    private static Block blockOf(Chunk chunk, long p) {
        return chunk.getBlock((int) (p & 15), (int) (p >> 32), (int) ((p >> 4) & 15));
    }

    /**
     * Plugin-Stufe an dieser Stelle. Der Block muss noch die passende Basis sein: Eintraege, deren Block ohne
     * BauHilfe verschwunden ist (/fill, WorldEdit), machen sonst aus einer spaeter gesetzten Holzstufe eine Plugin-Stufe.
     */
    Slot slotAt(Block b) {
        Material t = b.getType();
        if (!org.bukkit.Tag.SLABS.isTagged(t)) return null;
        Long p = entryAt(b);
        if (p == null) return null;
        Material m = matOf(p);
        if (m == null || (t != CustomMaterials.baseSlab(m) && t != CustomMaterials.legacyBaseSlab(m)
                && t != CustomMaterials.HIDDEN_SLAB)) return null;
        return new Slot(m, ((p >> 8) & 1) == 1);
    }

    /** Roher Eintrag an dieser Stelle (ohne Pruefung des Blocks), sonst null. */
    private Long entryAt(Block b) {
        TrackCache.Data d = cache.get(b.getWorld(), b.getX() >> 4, b.getZ() >> 4);
        if (d == null) {
            load(b.getChunk());
            d = cache.get(b.getWorld(), b.getX() >> 4, b.getZ() >> 4);
            if (d == null) return null;
        }
        return cache.find(d, posBits(b));
    }

    /** Ganz alte Wollstufen-Eintraege ("wool_slabs") ins v1-Format uebernehmen. */
    private void migrateLegacyWool(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        int[] old = pdc.get(legacyStoreKey, PersistentDataType.INTEGER_ARRAY);
        if (old == null) return;
        int[] cur = pdc.getOrDefault(storeKey, PersistentDataType.INTEGER_ARRAY, new int[0]);
        int[] merged = Arrays.copyOf(cur, cur.length + old.length);
        for (int i = 0; i < old.length; i++) {
            int p = old[i];
            int x = p & 15, z = (p >> 4) & 15, color = (p >> 8) & 15, top = (p >> 12) & 1, y = p >> 13;
            merged[cur.length + i] = x | (z << 4) | (top << 8) | (color << 9) | (y << 17);
        }
        pdc.set(storeKey, PersistentDataType.INTEGER_ARRAY, merged);
        pdc.remove(legacyStoreKey);
    }

    private final TrackCache cache = new TrackCache(WoolSlabs::posMask);

    /** Eintraege des Chunks. Nicht veraendern (liegt so im Zwischenspeicher)! */
    private long[] load(Chunk chunk) {
        TrackCache.Data d = cache.get(chunk.getWorld(), chunk.getX(), chunk.getZ());
        if (d != null) return d.all;
        long[] data = read(chunk);
        cache.put(chunk, data);
        return data;
    }

    private long[] read(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        long[] data = pdc.get(storeKeyV2, PersistentDataType.LONG_ARRAY);
        if (data != null) return data;
        migrateLegacyWool(chunk);
        int[] v1 = pdc.get(storeKey, PersistentDataType.INTEGER_ARRAY);
        if (v1 == null || v1.length == 0) return new long[0];
        long[] conv = new long[v1.length];
        for (int i = 0; i < v1.length; i++) {
            int p = v1[i];
            conv[i] = (p & 15) | (((p >> 4) & 15) << 4) | ((long) ((p >> 8) & 1) << 8)
                    | ((long) ((p >> 9) & 0xFF) << 9) | ((long) (p >> 17) << 32);
        }
        pdc.set(storeKeyV2, PersistentDataType.LONG_ARRAY, conv);
        return conv;
    }

    private void save(Chunk chunk, long[] data) {
        // auch leer speichern: Merker, dass v1 schon uebernommen ist
        chunk.getPersistentDataContainer().set(storeKeyV2, PersistentDataType.LONG_ARRAY, data);
        cache.put(chunk, data);
    }

    /** Alle Plugin-Stufen in einem Chunk (fuer die Bedrock-Ansicht). */
    void forEachTracked(Chunk chunk, java.util.function.BiConsumer<Block, Material> f) {
        for (long p : load(chunk)) {
            Material m = matOf(p);
            if (m != null) f.accept(blockOf(chunk, p), m);
        }
    }

    private void track(Block b, Material mat, boolean top) {
        untrack(b);
        long[] data = load(b.getChunk());
        long[] next = Arrays.copyOf(data, data.length + 1);
        next[data.length] = posBits(b) | ((top ? 1L : 0L) << 8) | ((long) CustomMaterials.indexOf(mat) << 9);
        save(b.getChunk(), next);
        BedrockView.changed(b);
    }

    private void untrack(Block b) {
        if (entryAt(b) != null) {
            long pos = posBits(b);
            long[] data = load(b.getChunk());
            save(b.getChunk(), Arrays.stream(data).filter(p -> posMask(p) != pos).toArray());
        }
        BedrockView.changed(b);
    }

    /**
     * Eintraege je Chunk im Speicher: PersistentDataContainer#get kopiert bei jedem Aufruf das ganze Feld, und
     * slotAt/materialAt laufen oft (Laden, Abdeckung, Bodeneffekte jeden Tick, Aufraeumen). Geschrieben wird nur
     * ueber save() (Chunk + hier). Beim Laden eines Chunks wird neu gelesen, entladene Chunks werden regelmaessig
     * vergessen (ohne ChunkUnloadEvent, das der Mod nicht kennt).
     */
    static final class TrackCache {
        static final class Data {
            long[] all;
            private java.util.Map<Long, Long> byPos; // Position (posMask) -> Eintrag, erst bei Bedarf gebaut

            private Long find(long pos, java.util.function.LongUnaryOperator mask) {
                if (all.length <= 8) { // wenige: einfach durchsuchen
                    for (long p : all) if (mask.applyAsLong(p) == pos) return p;
                    return null;
                }
                if (byPos == null) {
                    byPos = new java.util.HashMap<>(all.length * 2);
                    for (long p : all) byPos.putIfAbsent(mask.applyAsLong(p), p); // wie vorher: erster Treffer zaehlt
                }
                return byPos.get(pos);
            }
        }

        private final java.util.function.LongUnaryOperator mask;
        private final java.util.Map<World, java.util.Map<Long, Data>> worlds = new java.util.HashMap<>();

        TrackCache(java.util.function.LongUnaryOperator mask) {
            this.mask = mask;
        }

        private static long key(int cx, int cz) {
            return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
        }

        Data get(World w, int cx, int cz) {
            java.util.Map<Long, Data> m = worlds.get(w);
            return m == null ? null : m.get(key(cx, cz));
        }

        void put(Chunk c, long[] all) {
            Data d = worlds.computeIfAbsent(c.getWorld(), k -> new java.util.HashMap<>())
                    .computeIfAbsent(key(c.getX(), c.getZ()), k -> new Data());
            d.all = all;
            d.byPos = null;
        }

        void forget(Chunk c) {
            java.util.Map<Long, Data> m = worlds.get(c.getWorld());
            if (m != null) m.remove(key(c.getX(), c.getZ()));
        }

        Long find(Data d, long pos) {
            return d.find(pos, mask);
        }

        void prune() {
            List<World> loaded = Bukkit.getWorlds();
            worlds.entrySet().removeIf(en -> !loaded.contains(en.getKey()));
            for (var en : worlds.entrySet()) {
                World w = en.getKey();
                en.getValue().keySet().removeIf(k -> !w.isChunkLoaded((int) (k >> 32), (int) (long) k));
            }
        }
    }
}
