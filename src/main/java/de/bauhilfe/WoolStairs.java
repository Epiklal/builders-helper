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
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Stairs;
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
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Eigene Treppen fuer Bloecke ohne Vanilla-Treppen (Wolle, Terrakotta, Beton, Staemme, Leuchtstein ...).
 * Liste: {@link CustomMaterials}.
 *
 * Technik wie bei den Stufen: eine echte Holztreppe (Kollision, Form, Ecken, Wasser) mit Block-Displays
 * darueber. Die Form kommt von der echten Treppe; aendert sie sich, wird die Verkleidung neu gebaut.
 * (Klassenname historisch - frueher nur Wolle. Alte Wolltreppen werden automatisch uebernommen.)
 */
final class WoolStairs implements Listener, Orphans {

    private static final DyeColor[] COLORS = DyeColor.values();
    private static final float E = 0.005f; // nicht zu knapp, sonst flackert es mit Shadern

    private final BauHilfePlugin plugin;
    private final NamespacedKey itemKey;
    private final NamespacedKey legacyItemKey;
    private final NamespacedKey storeKey;
    private final NamespacedKey storeKeyV2;
    private final NamespacedKey legacyStoreKey;
    private final NamespacedKey displayKey;
    private final Set<NamespacedKey> recipeKeys = new HashSet<>();
    private final Set<Block> pendingRebuild = new HashSet<>();
    private final Set<Block> forcedRebuild = new HashSet<>();
    /** Gezeichnete Form je Treppe (siehe stateOf): Physik-Ereignisse ohne Formaenderung zeichnen nichts neu. */
    private final java.util.Map<Block, Integer> drawn = new java.util.HashMap<>();
    private final NamespacedKey shapeKey;
    private boolean rebuildScheduled;
    private boolean selfPlacing;

    WoolStairs(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.itemKey = plugin.key("custom_stairs");
        this.legacyItemKey = plugin.key("wool_stairs");
        this.storeKey = plugin.key("custom_stairs_blocks");
        this.storeKeyV2 = plugin.key("custom_stairs_v2");
        this.legacyStoreKey = plugin.key("wool_stairs_blocks");
        this.displayKey = plugin.key("wool_stairs_display");
        this.shapeKey = plugin.key("treppe_form");
        registerRecipes();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            cache.prune();
            drawn.keySet().removeIf(b -> !b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4));
        }, 600L, 600L);
    }

    // ------------------------------------------------------------------ Item + Rezepte

    ItemStack item(Material m, int amount) {
        Material vanilla = CustomMaterials.vanillaStairs(m);
        if (vanilla != null) return new ItemStack(vanilla, amount); // Wolle ab 26.3: echtes Item
        ItemStack it = new ItemStack(m, amount);
        it.editMeta(meta -> {
            meta.itemName(CustomMaterials.name(m, true));
            meta.lore(List.of(Lang.tr(NamedTextColor.GRAY, "stairs.lore").decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            // Shulkerkisten stapeln sich nur bis 1: Rezept mit 4/6 Stueck waere sonst ungueltig (26.2 lehnt es ab)
            if (m.getMaxStackSize() < 64) meta.setMaxStackSize(64);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.INTEGER, CustomMaterials.indexOf(m));
        });
        return it;
    }

    Material materialOf(ItemStack it) {
        if (it == null || !it.hasItemMeta() || !CustomMaterials.contains(it.getType())) return null;
        PersistentDataContainer pdc = it.getItemMeta().getPersistentDataContainer();
        Integer idx = pdc.get(itemKey, PersistentDataType.INTEGER);
        if (idx != null) return CustomMaterials.get(idx);
        Byte old = pdc.get(legacyItemKey, PersistentDataType.BYTE);
        return old != null ? CustomMaterials.get(old) : null;
    }

    private void registerRecipes() {
        for (DyeColor c : COLORS) Bukkit.removeRecipe(plugin.key("wool_stairs_" + c.name().toLowerCase()));
        for (Material m : CustomMaterials.LIST) {
            // Wie Vanilla-Treppen: 6 Bloecke -> 4 Treppen
            NamespacedKey k = plugin.key("custom_stairs_" + CustomMaterials.id(m));
            Bukkit.removeRecipe(k);
            ShapedRecipe r = new ShapedRecipe(k, item(m, 4));
            r.shape("W  ", "WW ", "WWW");
            r.setIngredient('W', new RecipeChoice.ExactChoice(new ItemStack(m)));
            r.setGroup("bauhilfe_treppe");
            Bukkit.addRecipe(r);
            recipeKeys.add(k);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipes(recipeKeys);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastPlaceTick.remove(e.getPlayer().getUniqueId());
    }

    /** Werfer wuerden das Item als echten Block benutzen (Shulkerkiste setzen, TNT zuenden ...). */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (e.getBlock().getType() == Material.DISPENSER && materialOf(e.getItem()) != null) e.setCancelled(true);
    }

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

    /** /bauhilfe wolltreppe [farbe|alle] [anzahl] */
    void give(Player player, String colorArg, int amount) {
        List<Material> list = new ArrayList<>();
        if (colorArg == null || colorArg.equalsIgnoreCase("alle")) {
            for (DyeColor c : COLORS) list.add(WoolSlabs.wool(c));
        } else {
            for (int i = 0; i < WoolSlabs.IDS.length; i++) {
                if (WoolSlabs.IDS[i].equalsIgnoreCase(colorArg) || COLORS[i].name().equalsIgnoreCase(colorArg)) list.add(WoolSlabs.wool(COLORS[i]));
            }
            if (list.isEmpty()) {
                player.sendMessage(Lang.tr(NamedTextColor.RED, "unknown.color"));
                return;
            }
        }
        giveAll(player, list, amount);
    }

    void giveAll(Player player, List<Material> list, int amount) {
        for (Material m : list) {
            player.getInventory().addItem(item(m, amount)).values()
                    .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        }
        player.sendMessage(Lang.tr(NamedTextColor.GREEN, "stairs.given"));
    }

    // ------------------------------------------------------------------ Setzen

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) return;
        ItemStack item = e.getItem();
        Material mat = materialOf(item);
        if (mat == null && item != null) mat = CustomMaterials.vanillaWool(item.getType(), true); // echte 26.3-Wolltreppe
        if (mat == null) return;
        if (e.useItemInHand() == Event.Result.DENY) return;
        Player player = e.getPlayer();
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;
        if (!player.isSneaking() && materialOf(item) != null
                && (clicked.getType() == Material.RESPAWN_ANCHOR || clicked.getType() == Material.COMPOSTER)) {
            e.setCancelled(true); // Ankerladen/Kompost wuerden die Treppe als ganzen Block verbrauchen
            return;
        }
        if (BuildCheck.noBuildMode(player)) return; // Vanilla entscheiden lassen
        if (CustomMaterials.usesClick(clicked.getType()) && !player.isSneaking()) return;

        e.setCancelled(true); // nie den ganzen Block setzen lassen
        // Ein Klick kann zweimal ankommen (z.B. an Bruecken: weitergereichter Klick + eigenes Paket) -> nur einmal setzen
        Integer last = lastPlaceTick.get(player.getUniqueId());
        if (last != null && Bukkit.getCurrentTick() - last <= 1) return;

        BlockFace face = e.getBlockFace();
        Vector hit = e.getClickedPosition();
        double hy = hit == null ? 0.25 : hit.getY() - Math.floor(hit.getY());
        boolean top = face == BlockFace.DOWN || (face != BlockFace.UP && hy > 0.5);

        Block target = (clicked.isReplaceable() && materialAt(clicked) == null) ? clicked : clicked.getRelative(face);
        World world = target.getWorld();
        if (!target.isReplaceable() || target.getY() < world.getMinHeight() || target.getY() >= world.getMaxHeight()) return;
        if (!world.getNearbyEntities(BoundingBox.of(target), en -> en instanceof LivingEntity
                && !en.getScoreboardTags().contains("bauhilfe")).isEmpty()) {
            return; // jemand steht im Weg
        }

        VerticalStairs vertical = plugin.verticalStairs();
        if (vertical != null && vertical.isOn(player)) { // Hochkant-Modus (F): als senkrechte Treppe setzen
            BlockState previous = target.getState();
            target.setType(Material.BARRIER, false);
            if (!callPlace(target, previous, clicked, item, player, e.getHand())) {
                previous.update(true, false);
                return;
            }
            vertical.placeCustom(target, mat, player);
            finishPlace(player, e.getHand(), target, mat);
            return;
        }

        Stairs data = (Stairs) CustomMaterials.baseStairs(mat).createBlockData();
        data.setFacing(player.getFacing());
        data.setHalf(top ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
        data.setWaterlogged(target.getType() == Material.WATER
                && target.getBlockData() instanceof Levelled lv && lv.getLevel() == 0);
        data.setShape(shapeFor(target, data));

        BlockState previous = target.getState();
        target.setBlockData(data, true); // mit Physik -> Nachbartreppen passen ihre Ecken an
        if (!callPlace(target, previous, clicked, item, player, e.getHand())) {
            previous.update(true, true);
            return;
        }

        Nms.recomputeFromNeighbours(target); // Ecken exakt wie Vanilla (Fallback: shapeFor oben)
        track(target, mat);
        spawnDisplays(target, mat);
        CustomMaterials.placeLight(target, mat, top);
        finishPlace(player, e.getHand(), target, mat);
    }

    /**
     * Echte Woll-Treppe, die nicht ueber BauHilfe gesetzt wurde (WorldEdit, Kreativ ...), uebernehmen:
     * Block bleibt, dazu Eintrag + Huelle fuer alte Clients. true = uebernommen.
     */
    boolean convertVanilla(Block b) {
        Material mat = CustomMaterials.vanillaWool(b.getType(), true);
        if (mat == null || !(b.getBlockData() instanceof Stairs s) || materialAt(b) != null) return false;
        track(b, mat);
        spawnDisplays(b, mat);
        CustomMaterials.placeLight(b, mat, s.getHalf() == Bisected.Half.TOP);
        return true;
    }

    /** Arm schwingen, Ton, ein Item verbrauchen (nicht im Kreativ). */
    private void finishPlace(Player player, EquipmentSlot hand, Block target, Material mat) {
        lastPlaceTick.put(player.getUniqueId(), Bukkit.getCurrentTick());
        player.swingHand(hand);
        var sounds = mat.createBlockData().getSoundGroup();
        target.getWorld().playSound(CustomMaterials.center(target), sounds.getPlaceSound(), SoundCategory.BLOCKS,
                (sounds.getVolume() + 1f) / 2f, sounds.getPitch() * 0.8f);
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack inHand = player.getInventory().getItem(hand);
            inHand.setAmount(inHand.getAmount() - 1);
            player.getInventory().setItem(hand, inHand.getAmount() <= 0 ? null : inHand);
        }
    }

    private final java.util.Map<java.util.UUID, Integer> lastPlaceTick = new java.util.HashMap<>();

    private boolean callPlace(Block b, BlockState previous, Block against, ItemStack item, Player player, EquipmentSlot hand) {
        selfPlacing = true;
        try {
            BlockPlaceEvent place = new BlockPlaceEvent(b, previous, against, item, player, true, hand);
            return place.callEvent() && place.canBuild();
        } finally {
            selfPlacing = false;
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVanillaPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        // Vorher keine Treppe an der Stelle -> alter Eintrag (Block ohne Abbau weg, z.B. Wither, /fill) ist ungueltig
        if (!selfPlacing && !Tag.STAIRS.isTagged(e.getBlockReplacedState().getType()) && entryAt(e.getBlockPlaced()) != null) {
            untrack(e.getBlockPlaced());
        }
        if (!selfPlacing && (materialOf(e.getItemInHand()) != null
                || CustomMaterials.vanillaWool(e.getBlockPlaced().getType(), true) != null)) e.setCancelled(true);
    }

    private static boolean isTop(Block b) {
        return b.getBlockData() instanceof Stairs st && st.getHalf() == Bisected.Half.TOP;
    }

    // ------------------------------------------------------------------ Treppenform wie Vanilla (StairBlock)

    private static Stairs.Shape shapeFor(Block pos, Stairs st) {
        BlockFace facing = st.getFacing();
        if (pos.getRelative(facing).getBlockData() instanceof Stairs front && front.getHalf() == st.getHalf()) {
            BlockFace ff = front.getFacing();
            if (isX(ff) != isX(facing) && canTakeShape(pos, st, ff.getOppositeFace())) {
                return ff == ccw(facing) ? Stairs.Shape.OUTER_LEFT : Stairs.Shape.OUTER_RIGHT;
            }
        }
        if (pos.getRelative(facing.getOppositeFace()).getBlockData() instanceof Stairs back && back.getHalf() == st.getHalf()) {
            BlockFace bf = back.getFacing();
            if (isX(bf) != isX(facing) && canTakeShape(pos, st, bf)) {
                return bf == ccw(facing) ? Stairs.Shape.INNER_LEFT : Stairs.Shape.INNER_RIGHT;
            }
        }
        return Stairs.Shape.STRAIGHT;
    }

    private static boolean canTakeShape(Block pos, Stairs st, BlockFace face) {
        return !(pos.getRelative(face).getBlockData() instanceof Stairs n)
                || n.getFacing() != st.getFacing() || n.getHalf() != st.getHalf();
    }

    private static boolean isX(BlockFace f) {
        return f == BlockFace.EAST || f == BlockFace.WEST;
    }

    private static BlockFace ccw(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            default -> BlockFace.NORTH;
        };
    }

    // ------------------------------------------------------------------ Verkleidung

    /** Form aendert sich (Nachbartreppe gesetzt/abgebaut) -> Verkleidung neu bauen. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        Block b = e.getBlock();
        if (Tag.STAIRS.isTagged(b.getType())) scheduleRebuildAround(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        if (Tag.STAIRS.isTagged(e.getBlockPlaced().getType())) scheduleRebuildAround(e.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyBreak(BlockBreakEvent e) {
        if (Tag.STAIRS.isTagged(e.getBlock().getType())) scheduleRebuildAround(e.getBlock());
    }

    private void scheduleRebuildAround(Block center) {
        scheduleRebuild(center);
        for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            scheduleRebuild(center.getRelative(f));
        }
    }

    /** Nur fuer die Server-Konsole: Plugin-Treppe direkt setzen (zum Testen ohne Spieler). */
    String consoleTest(Block b, Material mat, BlockFace facing, boolean top) {
        Stairs data = (Stairs) CustomMaterials.baseStairs(mat).createBlockData();
        data.setFacing(facing);
        data.setHalf(top ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
        b.setBlockData(data, true);
        track(b, mat);
        removeDisplays(b);
        spawnDisplays(b, mat);
        return "Treppe gesetzt: " + mat + " " + facing + (top ? " oben" : " unten") + " erkannt=" + (materialAt(b) != null);
    }

    /** Neu zeichnen, z.B. weil sich der Block darueber geaendert hat (Gras -> Erde). */
    void refresh(Block b) {
        Material m = materialAt(b);
        if (m != null && CustomMaterials.grassLike(m)) scheduleRebuild(b, true);
    }

    /** Neu zeichnen (z.B. Nachbarblock geaendert: Abdeckung unter Glas). */
    void redraw(Block b) {
        if (materialAt(b) != null) scheduleRebuild(b, true);
    }

    private void scheduleRebuild(Block b) {
        scheduleRebuild(b, false);
    }

    /** force = auch bei gleicher Form neu zeichnen (Nachbarn/Gras); sonst nur, wenn sich die Form geaendert hat. */
    private void scheduleRebuild(Block b, boolean force) {
        pendingRebuild.add(b);
        if (force) forcedRebuild.add(b);
        if (rebuildScheduled) return;
        rebuildScheduled = true;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            rebuildScheduled = false;
            List<Block> todo = new ArrayList<>(pendingRebuild);
            Set<Block> forced = new HashSet<>(forcedRebuild);
            pendingRebuild.clear();
            forcedRebuild.clear();
            for (Block x : todo) {
                Material m = materialAt(x);
                if (m == null) continue;
                Integer was = drawn.get(x);
                // Form gleich und Anzeige noch da (nicht per /kill o.ae. weg): nichts zu tun
                if (!forced.contains(x) && was != null && was == stateOf(x) && hasDisplay(x)) continue;
                removeDisplays(x);
                spawnDisplays(x, m);
                BedrockView.changed(x); // Treppenform kann sich geaendert haben
            }
        });
    }

    /** Material genau auf die echte Form der Treppe legen (Kaesten direkt vom Server). */
    /** Version der Treppen-Anzeige + Ausrichtung/Haelfte/Form der echten Treppe (beim Zeichnen am Display gemerkt). */
    private static final int STATE_VERSION = 2; // 2: zwei bis drei Entities pro Treppe (PackModels.spawnSingle)

    private static int stateOf(Block b) {
        if (!(b.getBlockData() instanceof Stairs st)) return -1;
        return (STATE_VERSION << 10) | (st.getFacing().ordinal() << 4) | (st.getHalf().ordinal() << 3) | st.getShape().ordinal();
    }

    private void spawnDisplays(Block b, Material mat) {
        if (!(b.getBlockData() instanceof Stairs)) return;
        int state = stateOf(b);
        drawn.put(b, state);
        java.util.function.Consumer<org.bukkit.entity.Display> mark = d -> {
            d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
            d.getPersistentDataContainer().set(shapeKey, PersistentDataType.INTEGER, state);
        };
        BlockData look = mat.createBlockData();
        Location loc = b.getLocation();
        List<float[]> boxes = new ArrayList<>();
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            double ox = 0, oy = 0, oz = 0;
            if (box.getMaxX() > 1.001 || box.getMaxY() > 1.001 || box.getMaxZ() > 1.001
                    || box.getMinX() < -0.001 || box.getMinY() < -0.001 || box.getMinZ() < -0.001) {
                ox = b.getX(); oy = b.getY(); oz = b.getZ(); // falls absolute Koordinaten
            }
            float x0 = (float) (box.getMinX() - ox), y0 = (float) (box.getMinY() - oy), z0 = (float) (box.getMinZ() - oz);
            float x1 = (float) (box.getMaxX() - ox), y1 = (float) (box.getMaxY() - oy), z1 = (float) (box.getMaxZ() - oz);
            // auf halbe Bloecke runden (Treppenformen bestehen nur daraus)
            x0 = Math.round(x0 * 2) / 2f; y0 = Math.round(y0 * 2) / 2f; z0 = Math.round(z0 * 2) / 2f;
            x1 = Math.round(x1 * 2) / 2f; y1 = Math.round(y1 * 2) / 2f; z1 = Math.round(z1 * 2) / 2f;
            boxes.add(new float[]{x0, y0, z0, x1, y1, z1});
        }
        if (CustomMaterials.vanillaBase(mat)) {
            // Wolle/Beton ab 26.3: echte Vanilla-Treppe, Displays nur als Huelle fuer alte Clients
            for (float[] q : boxes) {
                CustomMaterials.spawnBox(b, look, mat, q[0], q[1], q[2], q[3], q[4], q[5], d -> {
                    mark.accept(d);
                    OldClients.hullOnly(d);
                });
            }
            return;
        }
        if (PackModels.single(mat)) {
            Material single = PackModels.singleLook(b, mat, (Stairs) b.getBlockData());
            if (single != null) {
                spawnSingle(b, (Stairs) b.getBlockData(), single, mark);
                return;
            }
        }
        boolean see = CustomMaterials.seeThrough(mat);
        Material noPack = CustomMaterials.noPackLook(mat);
        boolean model = PackModels.has(mat);
        if (model) {
            int mask = 0;
            for (float[] q : boxes) mask |= PackModels.maskOf(q[0], q[1], q[2], q[3], q[4], q[5]);
            PackModels.spawnShape(b, mat, PackModels.stairsKey((Stairs) b.getBlockData()), mask, mask, mark);
        }
        if (see) HiddenBases.spawnCaps(b, mark);
        for (float[] q : boxes) {
            if (!(model && see && noPack != null)) {
                CustomMaterials.spawnCubes(b, look, mat, q[0], q[1], q[2], q[3], q[4], q[5],
                        (cx, top, cz) -> CustomMaterials.insideAny(boxes, cx, top, cz), d -> {
                    mark.accept(d);
                    if (CustomMaterials.vanillaBase(mat)) OldClients.hullOnly(d);
                    if (model) Paket.noPackOnly(d);
                    else if (see && noPack != null) Paket.packOnly(d);
                });
            }
            if (!see) continue;
            // Ohne Texturpaket ist die Basis sichtbar: Glas -> Beton in Glasfarbe, sonst Kern in der frueheren Holzfarbe
            BlockData other = (noPack != null ? noPack : CustomMaterials.noPackCore(mat)).createBlockData();
            CustomMaterials.spawnBox(b, other, null, q[0], q[1], q[2], q[3], q[4], q[5], noPack != null ? 0.005f : 0.0025f, d -> {
                mark.accept(d);
                Paket.noPackOnly(d);
            });
        }
    }

    /**
     * Treppe mit 2-3 Entities: die Stufen-Haelfte zeigt mit Paket die ganze Treppe, ohne Paket einen flachen Block;
     * die Kaesten der oberen (bzw. unteren) Stufe sind nur ohne Paket sichtbar (Paket: leeres Modell).
     */
    private static void spawnSingle(Block b, Stairs s, Material mat, java.util.function.Consumer<org.bukkit.entity.Display> mark) {
        boolean topHalf = s.getHalf() == org.bukkit.block.data.Bisected.Half.TOP;
        float sy = topHalf ? 0.5f : 0f;
        PackModels.spawnSingle(b, mat, PackModels.stairsKey(s), 0f, sy, 0f, 1f, sy + 0.5f, 1f, mark);
        int cells = PackModels.stairCells(s), stepY = topHalf ? 0 : 1;
        boolean[][] q = new boolean[2][2];
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) q[x][z] = (cells & PackModels.bit(x, stepY, z)) != 0;
        List<int[]> rects = new ArrayList<>(); // x0, z0, x1, z1 in halben Bloecken
        for (int z = 0; z < 2; z++) if (q[0][z] && q[1][z]) { rects.add(new int[]{0, z, 2, z + 1}); q[0][z] = q[1][z] = false; }
        for (int x = 0; x < 2; x++) if (q[x][0] && q[x][1]) { rects.add(new int[]{x, 0, x + 1, 2}); q[x][0] = q[x][1] = false; }
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) if (q[x][z]) rects.add(new int[]{x, z, x + 1, z + 1});
        float y0 = stepY * 0.5f;
        for (int[] r : rects) {
            PackModels.spawnSingle(b, mat, "0", r[0] / 2f, y0, r[1] / 2f, r[2] / 2f, y0 + 0.5f, r[3] / 2f, mark);
        }
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) return null;
        Block b = en.getLocation().getBlock();
        Material m = materialAt(b);
        if (m != null) {
            Material t = b.getType();
            if (t == CustomMaterials.baseStairs(m) || t == CustomMaterials.legacyBaseStairs(m)
                    || t == CustomMaterials.HIDDEN_STAIRS) return null;
        }
        return Orphans.key(b);
    }

    @Override
    public void drop(org.bukkit.World w, String key) {
        Block b = Orphans.block(w, key);
        Long p = entryAt(b); // roh: der Block selbst ist ja meist schon weg
        Material m = p == null ? null : matOf(p);
        Integer shape = drawn.get(b); // die Haelfte steht nur noch in der gezeichneten Form (siehe stateOf)
        if (m != null && shape != null) CustomMaterials.removeLight(b, m, ((shape >> 3) & 1) == Bisected.Half.TOP.ordinal());
        untrack(b);
        removeDisplays(b);
    }

    private boolean hasDisplay(Block b) {
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.1),
                en -> en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey))) {
            Location l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) return true;
        }
        return false;
    }

    private void removeDisplays(Block b) {
        drawn.remove(b);
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.1),
                en -> en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey))) {
            Location l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) en.remove();
        }
    }

    // ------------------------------------------------------------------ Abbauen

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Material m = materialAt(b);
        if (m == null) return;
        e.setDropItems(false);
        e.setExpToDrop(0);
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.CREATIVE) {
            BlockData data = m.createBlockData();
            ItemStack tool = p.getInventory().getItemInMainHand();
            if (!data.requiresCorrectToolForDrops() || data.isPreferredTool(tool)) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(m, 1));
            }
        }
        var sounds = m.createBlockData().getSoundGroup();
        b.getWorld().playSound(CustomMaterials.center(b), sounds.getBreakSound(), SoundCategory.BLOCKS, sounds.getVolume(), sounds.getPitch());
        CustomMaterials.removeLight(b, m, isTop(b));
        untrack(b);
        removeDisplays(b);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (WoolSlabs.destroys(e.getExplosionResult())) explode(e.blockList(), e.getYield());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (WoolSlabs.destroys(e.getExplosionResult())) explode(e.blockList(), e.getYield());
    }

    private void explode(List<Block> blocks, float yield) {
        for (Block b : new ArrayList<>(blocks)) {
            Material m = materialAt(b);
            if (m == null) continue;
            blocks.remove(b);
            if (WoolSlabs.blastProof(m)) continue; // Obsidian & Co. halten das aus
            CustomMaterials.removeLight(b, m, isTop(b));
            untrack(b);
            removeDisplays(b);
            b.setType(Material.AIR);
            if (ThreadLocalRandom.current().nextFloat() < yield) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(m, 1));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        Material m = materialAt(e.getBlock());
        if (m != null && !m.isFlammable()) e.setCancelled(true);
    }

    /** Erst aufraeumen, wenn feststeht, dass der Block abbrennt (ein anderes Plugin koennte noch abbrechen). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurned(BlockBurnEvent e) {
        Material m = materialAt(e.getBlock());
        if (m == null) return;
        CustomMaterials.removeLight(e.getBlock(), m, isTop(e.getBlock()));
        untrack(e.getBlock());
        removeDisplays(e.getBlock());
    }

    /** Wither & Co. zerstoeren Bloecke ohne Abbau-Ereignis: sonst droppt die Basis-Treppe und der Eintrag bleibt. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (!e.getBlockData().getMaterial().isAir()) return;
        Block b = e.getBlock();
        Material m = materialAt(b);
        if (m == null) return;
        e.setCancelled(true); // selbst abbauen
        if (m == Material.REINFORCED_DEEPSLATE || m.getHardness() < 0) return; // haelt der Wither aus
        boolean wet = b.getBlockData() instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged();
        CustomMaterials.removeLight(b, m, isTop(b));
        untrack(b);
        removeDisplays(b);
        b.setType(wet ? Material.WATER : Material.AIR);
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.25, 0.5), item(m, 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (materialAt(b) != null) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (materialAt(b) != null) { e.setCancelled(true); return; }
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
        // Frueher war die Basis eine Holztreppe: Wolle/Beton -> echte 26.3-Treppe, durchsichtige -> unsichtbare Basis
        for (long p : data) {
            Material m = matOf(p);
            if (m == null || CustomMaterials.baseStairs(m) == CustomMaterials.legacyBaseStairs(m)) continue;
            Block b = blockOf(chunk, p);
            if (b.getType() != CustomMaterials.legacyBaseStairs(m) || !(b.getBlockData() instanceof Stairs old)) continue;
            Stairs now = (Stairs) CustomMaterials.baseStairs(m).createBlockData();
            now.setFacing(old.getFacing());
            now.setHalf(old.getHalf());
            now.setShape(old.getShape());
            now.setWaterlogged(old.isWaterlogged());
            b.setBlockData(now, false);
        }
        long[] kept = Arrays.stream(data).filter(p -> {
            Material m = matOf(p);
            Block b = blockOf(chunk, p);
            return m != null && (b.getType() == CustomMaterials.baseStairs(m) || b.getType() == CustomMaterials.legacyBaseStairs(m)
                    || b.getType() == CustomMaterials.HIDDEN_STAIRS);
        }).toArray();
        if (kept.length != data.length) save(chunk, kept);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        loadEntities(e.getEntities());
        respawnMissing(e.getChunk(), e.getEntities());
    }

    /**
     * Auch beim Plugin-Start fuer schon geladene Entities aufgerufen. Neu gezeichnet wird nur, was nicht mehr passt:
     * Form der echten Treppe anders als gezeichnet, alte Anzeige (ohne gemerkte Form) oder veraltetes Paket-Modell.
     */
    void loadEntities(List<Entity> entities) {
        java.util.Map<Block, Boolean> ok = new java.util.HashMap<>();
        Set<Block> withModel = new HashSet<>();
        for (Entity en : entities) {
            if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) continue;
            Block b = en.getLocation().getBlock();
            if (materialAt(b) == null) {
                en.remove();
                continue;
            }
            int state = en.getPersistentDataContainer().getOrDefault(shapeKey, PersistentDataType.INTEGER, -1);
            boolean good = state == stateOf(b);
            if (en instanceof org.bukkit.entity.ItemDisplay) {
                withModel.add(b);
                if (!PackModels.isCurrent(en)) good = false;
            }
            ok.merge(b, good, Boolean::logicalAnd);
        }
        for (var en : ok.entrySet()) {
            Block b = en.getKey();
            // Paket-Modell da, wo eins hingehoert (und keins, wo keins mehr hingehoert)
            if (en.getValue() && withModel.contains(b) == PackModels.has(materialAt(b))) drawn.put(b, stateOf(b));
            else scheduleRebuild(b, true);
        }
    }

    /** Eingetragene Treppen ganz ohne Anzeige (Absturz zwischen Chunk- und Entity-Speichern, /kill) neu zeichnen. */
    void respawnMissing(Chunk chunk, List<Entity> entities) {
        Set<Block> seen = new HashSet<>();
        for (Entity en : entities) {
            if (en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey)) seen.add(en.getLocation().getBlock());
        }
        World w = chunk.getWorld();
        int cx = chunk.getX(), cz = chunk.getZ();
        if (w.isChunkLoaded(cx, cz) && load(chunk).length == 0) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!w.isChunkLoaded(cx, cz)) return;
            Chunk c = w.getChunkAt(cx, cz);
            for (long p : load(c)) {
                Block b = blockOf(c, p);
                if (!seen.contains(b) && materialAt(b) != null) scheduleRebuild(b, true);
            }
        });
    }

    // ------------------------------------------------------------------ Speicher im Chunk
    // v2 ("custom_stairs_v2", long): bits 0-3 x, 4-7 z, 8-23 Material-Index, ab 32 y.
    // v1 ("custom_stairs_blocks", int, max. 256 Materialien): bits 0-3 x, 4-7 z, 8-15 Index, ab 16 y.
    //    Wird einmal nach v2 uebernommen und bleibt danach unveraendert liegen (Rueckweg auf eine alte Version).
    // alt ("wool_stairs_blocks", nur Wolle): bits 0-3 x, 4-7 z, 8-11 Farbe, ab 13 y

    private static long posBits(Block b) {
        return (b.getX() & 15) | ((b.getZ() & 15) << 4) | ((long) b.getY() << 32);
    }

    private static long posMask(long packed) {
        return packed & ~(0xFFFFL << 8);
    }

    private static Material matOf(long p) {
        return CustomMaterials.get((int) ((p >> 8) & 0xFFFF));
    }

    private static Block blockOf(Chunk chunk, long p) {
        return chunk.getBlock((int) (p & 15), (int) (p >> 32), (int) ((p >> 4) & 15));
    }

    /** Material der Plugin-Treppe; der Block muss noch die passende Basis sein (siehe WoolSlabs#slotAt). */
    Material materialAt(Block b) {
        Material t = b.getType();
        if (!Tag.STAIRS.isTagged(t)) return null;
        Long p = entryAt(b);
        if (p == null) return null;
        Material m = matOf(p);
        if (m == null || (t != CustomMaterials.baseStairs(m) && t != CustomMaterials.legacyBaseStairs(m)
                && t != CustomMaterials.HIDDEN_STAIRS)) return null;
        return m;
    }

    /** Roher Eintrag an dieser Stelle (ohne Pruefung des Blocks), sonst null. */
    private Long entryAt(Block b) {
        WoolSlabs.TrackCache.Data d = cache.get(b.getWorld(), b.getX() >> 4, b.getZ() >> 4);
        if (d == null) {
            load(b.getChunk());
            d = cache.get(b.getWorld(), b.getX() >> 4, b.getZ() >> 4);
            if (d == null) return null;
        }
        return cache.find(d, posBits(b));
    }

    private void migrateLegacyWool(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        int[] old = pdc.get(legacyStoreKey, PersistentDataType.INTEGER_ARRAY);
        if (old == null) return;
        int[] cur = pdc.getOrDefault(storeKey, PersistentDataType.INTEGER_ARRAY, new int[0]);
        int[] merged = Arrays.copyOf(cur, cur.length + old.length);
        for (int i = 0; i < old.length; i++) {
            int p = old[i];
            int x = p & 15, z = (p >> 4) & 15, color = (p >> 8) & 15, y = p >> 13;
            merged[cur.length + i] = x | (z << 4) | (color << 8) | (y << 16);
        }
        pdc.set(storeKey, PersistentDataType.INTEGER_ARRAY, merged);
        pdc.remove(legacyStoreKey);
    }

    private final WoolSlabs.TrackCache cache = new WoolSlabs.TrackCache(WoolStairs::posMask);

    /** Eintraege des Chunks. Nicht veraendern (liegt so im Zwischenspeicher)! */
    private long[] load(Chunk chunk) {
        WoolSlabs.TrackCache.Data d = cache.get(chunk.getWorld(), chunk.getX(), chunk.getZ());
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
            conv[i] = (p & 15) | (((p >> 4) & 15) << 4) | ((long) ((p >> 8) & 0xFF) << 8) | ((long) (p >> 16) << 32);
        }
        pdc.set(storeKeyV2, PersistentDataType.LONG_ARRAY, conv);
        return conv;
    }

    private void save(Chunk chunk, long[] data) {
        chunk.getPersistentDataContainer().set(storeKeyV2, PersistentDataType.LONG_ARRAY, data);
        cache.put(chunk, data);
    }

    /** Alle Plugin-Treppen in einem Chunk (fuer die Bedrock-Ansicht). */
    void forEachTracked(Chunk chunk, java.util.function.BiConsumer<Block, Material> f) {
        for (long p : load(chunk)) {
            Material m = matOf(p);
            if (m != null) f.accept(blockOf(chunk, p), m);
        }
    }

    private void track(Block b, Material m) {
        untrack(b);
        long[] data = load(b.getChunk());
        long[] next = Arrays.copyOf(data, data.length + 1);
        next[data.length] = posBits(b) | ((long) CustomMaterials.indexOf(m) << 8);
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
}
