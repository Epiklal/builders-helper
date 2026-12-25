package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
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
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hochkant-Stufen und zwei verschiedene Stufen in einem Block (normale und Plugin-Stufen gemischt).
 *
 * Technik wie bei den Hochkant-Treppen: unsichtbare Barriere im Block, die Haelften sind Block-Displays.
 * Pro Block werden bis zu zwei Haelften im Chunk gespeichert ("D", "U", "N", "S", "E", "W" = unten, oben,
 * Nord ... ; "v" = normale Minecraft-Stufe, "c" = Plugin-Stufe aus {@link CustomMaterials}).
 * Hochkant schaltet man wie bei Treppen mit F um. Einzelne waagerechte Stufen bleiben normale Stufen
 * (Vanilla bzw. {@link WoolSlabs}); erst wenn eine andere Stufe dazukommt, uebernimmt diese Klasse den Block.
 */
final class SlabCells implements Listener, Orphans {

    private static SlabCells instance;

    static SlabCells instance() {
        return instance;
    }

    record Half(char side, boolean custom, Material mat) {
        String encode() {
            return side + ":" + (custom ? "c" : "v") + ":" + mat.name();
        }

        static Half decode(String s) {
            String[] f = s.split(":");
            if (f.length != 3 || f[0].length() != 1) return null;
            Material m = Material.matchMaterial(f[2]);
            if (m == null) return null;
            return norm(new Half(f[0].charAt(0), f[1].equals("c"), m));
        }

        /**
         * Echte 26.3-Woll-/Betonstufe wie die Plugin-Stufe behandeln (Wuerfel aus dem vollen Block): sonst sind
         * zwei Wollstufen uebereinander zwei verschiedene Stufen (unten Wuerfel, oben Stufenmodell) und alte
         * Clients sehen das Stufenmodell als Holz.
         */
        static Half norm(Half h) {
            if (h.custom()) return h;
            Material w = CustomMaterials.vanillaWool(h.mat(), false);
            return w == null ? h : new Half(h.side(), true, w);
        }
    }

    private final BauHilfePlugin plugin;
    private final WoolSlabs woolSlabs;
    private final VerticalStairs vertical;
    private final NamespacedKey displayKey;
    private final Map<UUID, Integer> lastPlaceTick = new HashMap<>();
    /** Beim Abbau-Start angeschaute Haelfte: genau die geht kaputt, auch wenn der Spieler danach woanders hinschaut. */
    private record Dig(Block block, Half half) {
    }
    private final Map<UUID, Dig> digging = new HashMap<>();

    SlabCells(BauHilfePlugin plugin, WoolSlabs woolSlabs, VerticalStairs vertical) {
        this.plugin = plugin;
        this.woolSlabs = woolSlabs;
        this.vertical = vertical;
        this.displayKey = plugin.key("slab_cell");
        instance = this;
        if (vertical != null) vertical.extraBarrierType = this::miningType;
    }

    // ------------------------------------------------------------------ Seiten

    private static boolean horizontal(char side) {
        return side == 'U' || side == 'D';
    }

    private static char opposite(char c) {
        return switch (c) {
            case 'D' -> 'U';
            case 'U' -> 'D';
            case 'N' -> 'S';
            case 'S' -> 'N';
            case 'E' -> 'W';
            default -> 'E';
        };
    }

    private static BlockFace faceOf(char c) {
        return switch (c) {
            case 'D' -> BlockFace.DOWN;
            case 'U' -> BlockFace.UP;
            case 'N' -> BlockFace.NORTH;
            case 'S' -> BlockFace.SOUTH;
            case 'E' -> BlockFace.EAST;
            default -> BlockFace.WEST;
        };
    }

    private static char sideOf(BlockFace f) {
        return switch (f) {
            case DOWN -> 'D';
            case UP -> 'U';
            case NORTH -> 'N';
            case SOUTH -> 'S';
            case EAST -> 'E';
            default -> 'W';
        };
    }

    /** Raum, den eine Haelfte im Block einnimmt (0..1). */
    private static float[] box(char side) {
        return switch (side) {
            case 'D' -> new float[]{0, 0, 0, 1, 0.5f, 1};
            case 'U' -> new float[]{0, 0.5f, 0, 1, 1, 1};
            case 'N' -> new float[]{0, 0, 0, 1, 1, 0.5f};
            case 'S' -> new float[]{0, 0, 0.5f, 1, 1, 1};
            case 'W' -> new float[]{0, 0, 0, 0.5f, 1, 1};
            default -> new float[]{0.5f, 0, 0, 1, 1, 1};
        };
    }

    // ------------------------------------------------------------------ Items

    /** Stufe in der Hand -> (Plugin-Stufe?, Material) oder null. */
    private Half slabItem(ItemStack it) {
        if (it == null || it.getType().isAir()) return null;
        Material custom = woolSlabs != null ? woolSlabs.materialOf(it) : null;
        if (custom != null) return new Half('D', true, custom);
        if (Tag.SLABS.isTagged(it.getType())) return Half.norm(new Half('D', false, it.getType()));
        return null;
    }

    boolean isSlabItem(ItemStack it) {
        return slabItem(it) != null;
    }

    private ItemStack itemFor(Half h) {
        return h.custom() && woolSlabs != null ? woolSlabs.item(h.mat(), 1) : new ItemStack(h.mat());
    }

    /** Fuer den Mausrad-Klick: Item der Haelfte, die der Spieler anschaut. */
    ItemStack itemFor(Player p, Block b) {
        Half h = targeted(p, b);
        return h == null ? null : itemFor(h);
    }

    /**
     * Welche Haelfte schaut der Spieler an? Strahl aus dem Auge gegen die sichtbaren Teile (bei einer L-Form
     * gehoert das gemeinsame Viertel der zuerst gezeichneten Haelfte). Kein Treffer -> naechste Haelfte.
     */
    Half targeted(Player p, Block b) {
        List<Half> hs = halves(b);
        if (hs.isEmpty()) return null;
        if (hs.size() == 1 || p == null) return hs.get(0);
        List<Half> order = renderOrder(hs);
        org.bukkit.util.Vector eye = p.getEyeLocation().toVector(), dir = p.getEyeLocation().getDirection();
        Half best = null;
        double bestDist = Double.MAX_VALUE;
        int before = 0;
        for (Half h : order) {
            int mask = maskOf(h.side()) & ~before;
            before |= maskOf(h.side());
            if (mask == 0) continue;
            float[] x = boxOfMask(mask);
            BoundingBox box = new BoundingBox(b.getX() + x[0], b.getY() + x[1], b.getZ() + x[2],
                    b.getX() + x[3], b.getY() + x[4], b.getZ() + x[5]);
            var hit = box.rayTrace(eye, dir, 8);
            double d = hit != null ? hit.getHitPosition().distance(eye) : 100 + box.getCenter().distance(eye);
            if (d < bestDist) {
                bestDist = d;
                best = h;
            }
        }
        return best != null ? best : hs.get(0);
    }

    // ------------------------------------------------------------------ Speicher im Chunk

    private NamespacedKey posKey(Block b) {
        return plugin.key("sc_" + (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15));
    }

    List<Half> halves(Block b) {
        List<Half> out = new ArrayList<>(2);
        if (b.getType() != Material.BARRIER) return out;
        String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
        if (v == null) return out;
        for (String part : v.split("\\|")) {
            Half h = Half.decode(part);
            if (h != null) out.add(h);
        }
        return out;
    }

    private void save(Block b, List<Half> hs) {
        if (hs.isEmpty()) {
            b.getChunk().getPersistentDataContainer().remove(posKey(b));
            BedrockView.changed(b);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Half h : hs) {
            if (sb.length() > 0) sb.append('|');
            sb.append(h.encode());
        }
        b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, sb.toString());
        BedrockView.changed(b);
    }

    /** Material fuer Abbau-Dauer und Toene: die angeschaute Haelfte (fuer die Barriere, siehe VerticalStairs). */
    private Material miningType(Player p, Block b) {
        Half h = targeted(p, b);
        if (h == null) return null;
        if (p != null) digging.put(p.getUniqueId(), new Dig(b, h));
        return h.mat();
    }

    @EventHandler
    public void onAbortDig(BlockDamageAbortEvent e) {
        digging.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        digging.remove(e.getPlayer().getUniqueId());
        lastPlaceTick.remove(e.getPlayer().getUniqueId());
    }

    /** Eine einzelne Haelfte in diesem Block (Zelle, normale Stufe oder Plugin-Stufe)? */
    private Half single(Block b) {
        List<Half> hs = halves(b);
        if (!hs.isEmpty()) return hs.size() == 1 ? hs.get(0) : null;
        if (woolSlabs != null) {
            WoolSlabs.Slot s = woolSlabs.slotAt(b);
            if (s != null) return new Half(s.top() ? 'U' : 'D', true, s.mat());
        }
        if (Tag.SLABS.isTagged(b.getType()) && b.getBlockData() instanceof Slab slab && slab.getType() != Slab.Type.DOUBLE) {
            return Half.norm(new Half(slab.getType() == Slab.Type.TOP ? 'U' : 'D', false, b.getType()));
        }
        return null;
    }

    // ------------------------------------------------------------------ Anzeige

    private void spawnDisplays(Block b, List<Half> hs) {
        List<Half> order = renderOrder(hs);
        for (Half h : order) spawnDisplay(b, h, order);
    }

    private void spawnDisplay(Block b, Half h) {
        List<Half> order = renderOrder(halves(b));
        spawnDisplay(b, h, order);
    }

    /**
     * Reihenfolge beim Zeichnen: normale Stufen zuerst. Ueberschneiden sich zwei Haelften (waagerecht + hochkant =
     * L-Form wie eine Treppe), gehoert das gemeinsame Viertel der fruehereren; die spaetere zeichnet nur den Rest.
     */
    private static List<Half> renderOrder(List<Half> hs) {
        List<Half> out = new ArrayList<>();
        for (Half h : hs) if (!h.custom()) out.add(h);
        for (Half h : hs) if (h.custom()) out.add(h);
        return out;
    }

    /** Material der Haelfte, die den Halbwuerfel (x, y, z) belegt; null = frei oder keine Zelle. */
    Material materialAt(Block b, int x, int y, int z) {
        for (Half h : halves(b)) if ((maskOf(h.side()) & PackModels.bit(x, y, z)) != 0) return h.mat();
        return null;
    }

    private static int maskOf(char side) {
        float[] x = box(side);
        return PackModels.maskOf(x[0], x[1], x[2], x[3], x[4], x[5]);
    }

    /** Quader um die Halbwuerfel einer Maske (Rest einer Haelfte ist immer quaderfoermig). */
    private static float[] boxOfMask(int mask) {
        float[] r = {1, 1, 1, 0, 0, 0};
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
            if ((mask & PackModels.bit(x, y, z)) == 0) continue;
            r[0] = Math.min(r[0], x * 0.5f); r[1] = Math.min(r[1], y * 0.5f); r[2] = Math.min(r[2], z * 0.5f);
            r[3] = Math.max(r[3], x * 0.5f + 0.5f); r[4] = Math.max(r[4], y * 0.5f + 0.5f); r[5] = Math.max(r[5], z * 0.5f + 0.5f);
        }
        return r;
    }

    private void spawnDisplay(Block b, Half h, List<Half> order) {
        int full = maskOf(h.side()), before = 0, occupied = 0;
        for (Half o : order) {
            if (o == h) break;
            before |= maskOf(o.side());
        }
        for (Half o : order) occupied |= maskOf(o.side());
        int mask = full & ~before;
        if (mask == 0) return;
        float[] x = boxOfMask(mask);
        if (h.custom()) {
            boolean model = PackModels.hasAny(h.mat());
            if (model) {
                // Oberseite verdeckt (von einer anderen Haelfte darueber oder vom Block darueber)? -> Erde
                String key = mask == full ? PackModels.halfKey(h.side()) : String.format("m%02x", mask);
                PackModels.spawnShape(b, h.mat(), key, mask, occupied,
                        d -> d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1));
            }
            List<float[]> others = new ArrayList<>();
            for (Half o : order) if (o != h && o.side() != h.side()) others.add(box(o.side()));
            CustomMaterials.spawnCubes(b, h.mat().createBlockData(), h.mat(), x[0], x[1], x[2], x[3], x[4], x[5],
                    (cx, top, cz) -> CustomMaterials.insideAny(others, cx, top, cz), d -> {
                d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
                if (model) Paket.noPackOnly(d);
            });
            return;
        }
        // normale Stufe: mit Paket Modell mit ungedrehter Textur (Fugen laufen wie beim Block daneben),
        // ohne Paket das echte Stufen-Modell, fuer hochkant gedreht
        boolean shapeModel = PackModels.hasShape(h.mat());
        if (shapeModel) {
            PackModels.spawn(b, h.mat(), mask == full ? PackModels.halfKey(h.side()) : String.format("m%02x", mask),
                    d -> d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1));
        }
        BlockData data = h.mat().createBlockData();
        if (data instanceof Waterlogged wl) wl.setWaterlogged(false);
        if (data instanceof Slab slab) slab.setType(h.side() == 'U' ? Slab.Type.TOP : Slab.Type.BOTTOM);
        float e = 0.005f;
        float half = (float) (Math.PI / 2);
        Matrix4f m = new Matrix4f();
        if (mask != full) {
            // nur der Rest neben einer anderen Haelfte: die Stufe in diesen Quader stauchen
            float[] fb = box(h.side());
            m.translate(x[0], x[1], x[2]).scale((x[3] - x[0]) / (fb[3] - fb[0]), (x[4] - x[1]) / (fb[4] - fb[1]),
                    (x[5] - x[2]) / (fb[5] - fb[2])).translate(-fb[0], -fb[1], -fb[2]);
        }
        m.translate(0.5f, 0.5f, 0.5f);
        switch (h.side()) {
            case 'N' -> m.rotateX(half);
            case 'S' -> m.rotateX(-half);
            case 'E' -> m.rotateZ(half);
            case 'W' -> m.rotateZ(-half);
            default -> {
            }
        }
        m.scale(1 + 2 * e).translate(-0.5f, -0.5f, -0.5f);
        b.getWorld().spawn(b.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(data);
            d.setTransformationMatrix(m);
            d.setPersistent(true);
            d.addScoreboardTag("bauhilfe");
            d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
            if (shapeModel) Paket.noPackOnly(d);
        });
    }

    /** Neu zeichnen, z.B. weil sich der Block darueber geaendert hat (Gras -> Erde). */
    void refresh(Block b) {
        List<Half> hs = halves(b);
        if (hs.stream().noneMatch(h -> h.custom() && CustomMaterials.grassLike(h.mat()))) return;
        removeDisplays(b);
        spawnDisplays(b, hs);
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) return null;
        Block b = en.getLocation().getBlock();
        return halves(b).isEmpty() ? Orphans.key(b) : null;
    }

    @Override
    public void drop(org.bukkit.World w, String key) {
        Block b = Orphans.block(w, key);
        removeDisplays(b);
        forgetData(b);
    }

    /** Gespeicherte Zelle ohne Barriere (Block wurde ohne Abbau ersetzt) vergessen. */
    private void forgetData(Block b) {
        if (b.getType() == Material.BARRIER) return;
        if (b.getChunk().getPersistentDataContainer().has(posKey(b))) {
            b.getChunk().getPersistentDataContainer().remove(posKey(b));
            BedrockView.changed(b);
        }
    }

    private void removeDisplays(Block b) {
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.1),
                en -> en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey))) {
            var l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) en.remove();
        }
    }

    // ------------------------------------------------------------------ Setzen

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) return;
        if (e.useItemInHand() == Event.Result.DENY) return;
        Half proto = slabItem(e.getItem());
        if (proto == null) return;
        Player p = e.getPlayer();
        if (BuildCheck.noBuildMode(p)) return; // Vanilla entscheiden lassen
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;
        if (CustomMaterials.usesClick(clicked.getType()) && !p.isSneaking()) return;
        if (!p.hasPermission("buildershelper.use")) return;
        boolean upright = vertical != null && vertical.isOn(p);

        BlockFace face = e.getBlockFace();
        Vector hit = e.getClickedPosition();
        double hy = hit == null ? 0.25 : hit.getY() - Math.floor(hit.getY());
        char want = upright ? sideOf(p.getFacing()) : (face == BlockFace.DOWN || (face != BlockFace.UP && hy > 0.5) ? 'U' : 'D');

        // 1) In die freie Haelfte des angeklickten Blocks
        Half ex = single(clicked);
        Block target = null;
        char side = 0;
        if (ex != null && face == faceOf(opposite(ex.side()))) {
            target = clicked;
            // gleiche Ausrichtung -> Gegenstueck; quer dazu (waagerecht + hochkant) -> L-Form wie eine Treppe
            side = horizontal(want) == horizontal(ex.side()) ? opposite(ex.side()) : want;
        } else {
            // 2) Block davor: freie Haelfte passt zur gewuenschten Seite -> dazu; sonst neu (nur hochkant)
            Block t = clicked.isReplaceable() && halves(clicked).isEmpty() ? clicked : clicked.getRelative(face);
            Half ex2 = single(t);
            if (ex2 != null) {
                char free = opposite(ex2.side());
                target = t;
                ex = ex2;
                side = want == ex2.side() || horizontal(want) == horizontal(ex2.side()) ? free : want;
            } else if (upright) {
                if (!t.isReplaceable() || !halves(t).isEmpty()) return;
                target = t;
                side = want;
                ex = null;
            } else {
                return; // waagerecht neu setzen: normale Stufen bzw. WoolSlabs
            }
        }
        Half neu = new Half(side, proto.custom(), proto.mat());

        // gleiche Stufe waagerecht dazu -> das machen Vanilla (Doppelstufe) bzw. WoolSlabs (ganzer Block)
        if (ex != null && halves(target).isEmpty() && ex.custom() == neu.custom() && ex.mat() == neu.mat()
                && (side == 'U' || side == 'D')) {
            return;
        }

        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        Integer last = lastPlaceTick.get(p.getUniqueId());
        if (last != null && Bukkit.getCurrentTick() - last <= 1) return; // ein Klick kann doppelt ankommen
        if (target.getY() < target.getWorld().getMinHeight() || target.getY() >= target.getWorld().getMaxHeight()) return;

        float[] bx = box(side);
        BoundingBox space = new BoundingBox(target.getX() + bx[0], target.getY() + bx[1], target.getZ() + bx[2],
                target.getX() + bx[3], target.getY() + bx[4], target.getZ() + bx[5]);
        if (!target.getWorld().getNearbyEntities(space, en -> en instanceof LivingEntity
                && !en.getScoreboardTags().contains("bauhilfe")).isEmpty()) {
            return; // jemand steht im Weg
        }
        if (!BuildCheck.canBuild(p, target, e.getItem())) return;

        List<Half> hs = new ArrayList<>(halves(target));
        if (hs.isEmpty() && ex != null) {
            // bisher normale bzw. Plugin-Stufe -> Zelle daraus machen
            if (ex.custom() && woolSlabs != null) woolSlabs.forget(target);
            hs.add(ex);
        }
        hs.add(neu);
        removeDisplays(target);
        if (fullPair(hs) != null) { // zwei gleiche Plugin-Haelften uebereinander -> ganzer Block (wie WoolSlabs)
            save(target, List.of());
            target.setType(fullPair(hs), false);
            lastPlaceTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
            finishPlace(p, e.getHand(), target, neu);
            return;
        }
        target.setType(Material.BARRIER, false);
        save(target, hs);
        spawnDisplays(target, hs);
        lastPlaceTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
        finishPlace(p, e.getHand(), target, neu);
    }

    private void finishPlace(Player p, EquipmentSlot hand, Block target, Half h) {
        p.swingHand(hand);
        BlockData look = h.mat().createBlockData();
        var sounds = look.getSoundGroup();
        target.getWorld().playSound(CustomMaterials.center(target), sounds.getPlaceSound(), SoundCategory.BLOCKS,
                (sounds.getVolume() + 1f) / 2f, sounds.getPitch() * 0.8f);
        if (p.getGameMode() != GameMode.CREATIVE) {
            ItemStack inHand = p.getInventory().getItem(hand);
            inHand.setAmount(inHand.getAmount() - 1);
            p.getInventory().setItem(hand, inHand.getAmount() <= 0 ? null : inHand);
        }
    }

    /** Vanilla soll nicht zusaetzlich eine Stufe in die Barriere "einbauen". */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlaceInto(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return;
        if (!halves(e.getBlockPlaced()).isEmpty() && e.getBlockPlaced().getType() != Material.BARRIER) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Abbauen

    /**
     * Barriere einer Zelle kaputt -> nur die angeschaute Haelfte abbauen und droppen. Die andere bleibt: als
     * normale bzw. Plugin-Stufe (waagerecht) oder als einzelne Hochkant-Stufe.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        List<Half> hs = halves(b);
        if (hs.isEmpty()) return;
        Player p = e.getPlayer();
        Dig dig = digging.remove(p.getUniqueId());
        // die Haelfte, deren Abbau-Tempo gezaehlt hat (sonst geht z.B. Obsidian im Wolle-Tempo kaputt)
        Half gone = dig != null && dig.block().equals(b) && hs.contains(dig.half()) ? dig.half() : targeted(p, b);
        e.setDropItems(false);
        if (p.getGameMode() != GameMode.CREATIVE) {
            ItemStack tool = p.getInventory().getItemInMainHand();
            BlockData data = gone.mat().createBlockData();
            if (!data.requiresCorrectToolForDrops() || data.isPreferredTool(tool)) {
                b.getWorld().dropItemNaturally(CustomMaterials.center(b), itemFor(gone));
            }
        }
        var sounds = gone.mat().createBlockData().getSoundGroup();
        b.getWorld().playSound(CustomMaterials.center(b), sounds.getBreakSound(), SoundCategory.BLOCKS,
                sounds.getVolume(), sounds.getPitch());
        List<Half> rest = new ArrayList<>(hs);
        rest.remove(gone);
        removeDisplays(b);
        if (rest.isEmpty()) {
            save(b, List.of());
            return;
        }
        // Der Block bleibt: Vanilla soll die Barriere nicht entfernen
        e.setCancelled(true);
        Half h = rest.get(0);
        if (h.side() == 'U' || h.side() == 'D') {
            save(b, List.of());
            boolean top = h.side() == 'U';
            if (h.custom() && woolSlabs != null) {
                woolSlabs.placeAt(b, h.mat(), top);
            } else {
                BlockData data = h.mat().createBlockData();
                if (data instanceof Slab slab) slab.setType(top ? Slab.Type.TOP : Slab.Type.BOTTOM);
                b.setBlockData(data, true);
            }
        } else {
            save(b, rest);
            spawnDisplays(b, rest);
        }
        lastPlaceTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
    }

    /** Nur fuer die Server-Konsole: Zelle mit rohen Eintraegen (z.B. "D:c:WHITE_WOOL" "U:v:WHITE_WOOL_SLAB") setzen. */
    String consoleTest(Block b, String[] raw) {
        removeDisplays(b);
        b.setType(Material.BARRIER, false);
        b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, String.join("|", raw));
        BedrockView.changed(b);
        spawnDisplays(b, halves(b));
        return "Zelle gesetzt: " + String.join("|", raw) + " -> " + halves(b);
    }

    /** Unten + oben aus derselben Plugin-Stufe -> Material des ganzen Blocks, sonst null. */
    private static Material fullPair(List<Half> hs) {
        if (hs.size() != 2) return null;
        Half a = hs.get(0), b = hs.get(1);
        if (!a.custom() || !b.custom() || a.mat() != b.mat()) return null;
        boolean upDown = (a.side() == 'D' && b.side() == 'U') || (a.side() == 'U' && b.side() == 'D');
        return upDown ? a.mat() : null;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        loadEntities(e.getEntities());
        respawnMissing(e.getChunk(), e.getEntities());
    }

    void respawnMissing(org.bukkit.Chunk chunk, List<Entity> entities) {
        Orphans.respawnMissing(plugin, chunk, entities, displayKey, c -> Orphans.stored(c, plugin.key("sc_")), b -> {
            removeDisplays(b);
            spawnDisplays(b, halves(b));
        });
    }

    /** Auch fuer Entities, die schon vor BauHilfe geladen waren (Spawn-Chunks). */
    void loadEntities(List<Entity> entities) {
        java.util.Set<Block> fix = new java.util.HashSet<>();
        java.util.Set<Block> seen = new java.util.HashSet<>();
        Map<Block, Integer> withModel = new HashMap<>();
        for (Entity en : entities) {
            if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) continue;
            Block b = en.getLocation().getBlock();
            if (halves(b).isEmpty()) {
                en.remove();
                forgetData(b);
            } else if (hasRawVanillaWool(b)) fix.add(b);
            else seen.add(b);
            if (en instanceof org.bukkit.entity.ItemDisplay && PackModels.isCurrent(en)) withModel.merge(b, 1, Integer::sum);
        }
        // Zellen von vor dem Texturpaket: ein Modell je Plugin-Haelfte fehlt noch -> neu zeichnen
        List<Block> redraw = new ArrayList<>();
        for (Block b : seen) {
            long need = halves(b).stream().filter(h -> h.custom() ? PackModels.hasAny(h.mat()) : PackModels.hasShape(h.mat())).count();
            if (withModel.getOrDefault(b, 0) < need) redraw.add(b);
        }
        if (!redraw.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Block b : redraw) {
                    List<Half> hs = halves(b);
                    if (hs.isEmpty()) continue;
                    removeDisplays(b);
                    spawnDisplays(b, hs);
                }
            });
        }
        if (fix.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Block b : fix) {
                if (!hasRawVanillaWool(b)) continue;
                List<Half> hs = halves(b); // schon umgestellt (decode)
                removeDisplays(b);
                Material full = fullPair(hs);
                if (full != null) {
                    save(b, List.of());
                    b.setType(full, false);
                } else {
                    save(b, hs);
                    spawnDisplays(b, hs);
                }
                plugin.getLogger().info("Stufen-Zelle " + b.getX() + " " + b.getY() + " " + b.getZ()
                        + " (" + b.getWorld().getName() + "): echte Wollstufe umgestellt" + (full != null ? " -> ganzer Block" : ""));
            }
        });
    }

    /** Steht im Speicher noch eine echte Woll-/Betonstufe als "v" (von vor dem Umstellen)? */
    private boolean hasRawVanillaWool(Block b) {
        if (b.getType() != Material.BARRIER) return false;
        String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
        if (v == null) return false;
        for (String part : v.split("\\|")) {
            String[] f = part.split(":");
            if (f.length == 3 && f[1].equals("v") && CustomMaterials.vanillaWool(Material.matchMaterial(f[2]), false) != null) return true;
        }
        return false;
    }
}
