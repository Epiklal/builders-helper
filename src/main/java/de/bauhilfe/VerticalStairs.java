package de.bauhilfe;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hochkant-Treppen: Treppen, die auf der Seite liegen (von oben gesehen eine L-Form ueber die volle Hoehe).
 *
 * - Umschalten: Treppe in der Hand + F (Hand tauschen) oder /bauhilfe hochkant.
 * - Technik: Das echte Treppenmodell als Block-Display, um 90 Grad gekippt. Darunter ein unsichtbarer
 *   Barriere-Block, damit die Stelle belegt ist (Kollision = voller Block).
 * - Abbauen: Barrieren sind normal unzerstoerbar, aber der Client meldet Start/Abbruch des Abbauens.
 *   Dazwischen rechnet das Plugin jeden Tick den Fortschritt wie bei der echten Treppe (Werkzeug,
 *   Effizienz, Eile, Wasser, in der Luft) und zeigt Risse. Drop nur mit passendem Werkzeug.
 * - Ausrichtung: Die offene Ecke (fehlendes Viertel) zeigt zum Spieler.
 */
final class VerticalStairs implements Listener, Orphans {

    private final BauHilfePlugin plugin;
    /** Wird nach dem Setzen einer Hochkant-Treppe aufgerufen (Verbindungen der Nachbarn auffrischen). */
    java.util.function.Consumer<Block> afterChange;
    private final NamespacedKey modeKey;
    private final NamespacedKey displayKey;

    VerticalStairs(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.modeKey = plugin.key("vertical_stairs_mode");
        this.displayKey = plugin.key("vertical_stairs");
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickMining, 1L, 1L);
    }

    // ------------------------------------------------------------------ Modus

    boolean isOn(Player p) {
        return p.getPersistentDataContainer().has(modeKey);
    }

    void setOn(Player p, boolean on) {
        if (on) p.getPersistentDataContainer().set(modeKey, PersistentDataType.BYTE, (byte) 1);
        else p.getPersistentDataContainer().remove(modeKey);
        p.sendActionBar(Lang.tr(NamedTextColor.GRAY, "vertical.bar")
                .append(Lang.tr(on ? NamedTextColor.GOLD : NamedTextColor.WHITE, on ? "vertical.bar.on" : "vertical.bar.off")));
    }

    /** F mit einer Treppe in der Hand schaltet um (statt Haende zu tauschen). */
    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        boolean custom = plugin.woolStairs() != null && plugin.woolStairs().materialOf(hand) != null;
        boolean slab = SlabCells.instance() != null && SlabCells.instance().isSlabItem(hand);
        if (!Tag.STAIRS.isTagged(hand.getType()) && !custom && !slab) return;
        if (!p.hasPermission("buildershelper.use")) return;
        e.setCancelled(true);
        setOn(p, !isOn(p));
    }

    // ------------------------------------------------------------------ Setzen

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        Block b = e.getBlockPlaced();
        Material type = b.getType();
        Player p = e.getPlayer();
        if (!Tag.STAIRS.isTagged(type) || !isOn(p)) return;
        // Eigene Treppen (Wolle, Keramik ...) setzt WoolStairs selbst hochkant (placeCustom)
        if (plugin.woolStairs() != null && plugin.woolStairs().materialOf(e.getItemInHand()) != null) return;
        int rot = rotFor(p, b);
        // Einen Tick spaeter umbauen, damit Vanilla mit dem Setzen fertig ist
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (b.getType() != type) return;
            Material wool = CustomMaterials.vanillaWool(type, true);
            if (wool != null) { // echte 26.3-Wolltreppe: wie Plugin-Treppe zeichnen (alte Clients sehen sonst Holz)
                placeCustom(b, wool, p);
                return;
            }
            b.setType(Material.BARRIER, true);
            track(b, type, rot);
            spawnDisplay(b, type, rot);
            if (afterChange != null) afterChange.accept(b); // Zaeune/Scheiben/Mauern daneben verbinden
        });
    }

    /** Zu welchem Viertel steht der Spieler? Dorthin zeigt die offene Ecke. */
    private static int rotFor(Player p, Block b) {
        double dx = p.getLocation().getX() - (b.getX() + 0.5);
        double dz = p.getLocation().getZ() - (b.getZ() + 0.5);
        int sx = dx >= 0 ? 1 : -1, sz = dz >= 0 ? 1 : -1;
        return sx < 0 && sz > 0 ? 0 : sx > 0 && sz > 0 ? 1 : sx > 0 ? 2 : 3;
    }

    /**
     * Plugin-Treppe (Wolle, Keramik ...) hochkant setzen: Barriere + Anzeige aus dem Material selbst.
     * Der Bau-Test (BlockPlaceEvent) ist schon gelaufen.
     */
    void placeCustom(Block b, Material look, Player p) {
        int rot = rotFor(p, b);
        b.setType(Material.BARRIER, true);
        b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, look.name() + ";" + rot + ";c");
        BedrockView.changed(b);
        spawnCustomDisplay(b, look, rot);
        if (afterChange != null) afterChange.accept(b);
    }

    /**
     * Ganzer Block ohne eine senkrechte Viertel-Saeule (Ecke wie bei rot in spawnDisplay), aus sechs halben
     * Wuerfeln: so bleibt die Textur ueberall gleichmaessig statt in eine Richtung gestaucht.
     */
    private void spawnCustomDisplay(Block b, Material look, int rot) {
        int mxi = rot == 1 || rot == 2 ? 1 : 0, mzi = rot == 0 || rot == 1 ? 1 : 0;   // fehlende Ecke
        int fill = fillBit(b, rot);
        float e = 0.005f;                              // nur nach aussen ueberstehen, innen buendig (kein Flackern)
        BlockData data = look.createBlockData();
        boolean model = PackModels.hasAny(look);
        int mask = 0xff;
        for (int y = 0; y < 2; y++) mask &= ~PackModels.bit(mxi, y, mzi);
        mask |= fill;
        if (model) {
            String key = fill == 0 ? "v" + rot : PackModels.innerKey(mxi, (fill & PackModels.bit(mxi, 0, mzi)) != 0 ? 1 : 0, mzi);
            PackModels.spawnShape(b, look, key, mask, mask,
                    d -> d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1));
        }
        final int shape = mask;
        for (float cx = 0f; cx < 1f; cx += 0.5f) {
            for (float cz = 0f; cz < 1f; cz += 0.5f) {
                for (float cy = 0f; cy < 1f; cy += 0.5f) {
                    int ix = cx > 0 ? 1 : 0, iy = cy > 0 ? 1 : 0, iz = cz > 0 ? 1 : 0;
                    if ((shape & PackModels.bit(ix, iy, iz)) == 0) continue;
                    boolean onTop = (shape & PackModels.bit(ix, 1, iz)) != 0;
                    float x0 = cx == 0f ? -e : cx, y0 = cy == 0f ? -e : cy, z0 = cz == 0f ? -e : cz;
                    float x1 = cx == 0.5f ? 1 + e : 0.5f, y1 = cy == 0.5f ? 1 + e : 0.5f, z1 = cz == 0.5f ? 1 + e : 0.5f;
                    Matrix4f m = new Matrix4f().translate(x0, y0, z0).scale(x1 - x0, y1 - y0, z1 - z0);
                    BlockData cube = CustomMaterials.cubeLook(b, data, cx, cy + 0.5f, cz, cy == 0f && onTop);
                    b.getWorld().spawn(b.getLocation(), BlockDisplay.class, d -> {
                        d.setBlock(cube);
                        d.setTransformationMatrix(m);
                        d.setPersistent(true);
                        d.addScoreboardTag("bauhilfe");
                        CustomMaterials.applyGlow(d, look);
                        d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
                        if (model) Paket.noPackOnly(d);
                    });
                }
            }
        }
        storeFill(b, fill);
    }

    // ------------------------------------------------------------------ Verbinden mit normalen Treppen

    /**
     * Steht an der offenen Ecke eine normale Treppe, deren Stufe dort nur unten (bzw. nur oben) ist, wird die
     * Luecke unten (bzw. oben) gefuellt: die Stufe laeuft weiter, die Hochkant-Treppe wird zur Innenecke.
     * Rueckgabe: Bit des gefuellten Halbwuerfels, 0 = keine Verbindung.
     */
    int fillBit(Block b, int rot) {
        int mx = rot == 1 || rot == 2 ? 1 : 0, mz = rot == 0 || rot == 1 ? 1 : 0;
        int fx = neighbourStep(b.getRelative(mx == 1 ? 1 : -1, 0, 0), 1 - mx, mz);
        int fz = neighbourStep(b.getRelative(0, 0, mz == 1 ? 1 : -1), mx, 1 - mz);
        if (fx != 0 && fz != 0 && fx != fz) return 0;
        int f = fx != 0 ? fx : fz;
        if (f == 0) return 0;
        return PackModels.bit(mx, f == 1 ? 0 : 1, mz);
    }

    /** Normale Treppe im Nachbarblock: Saeule (x, z) nur unten belegt -> 1, nur oben -> 2, sonst 0. */
    private static int neighbourStep(Block n, int x, int z) {
        if (!(n.getBlockData() instanceof Stairs st)) return 0;
        int cells = PackModels.stairCells(st);
        boolean lo = (cells & PackModels.bit(x, 0, z)) != 0, hi = (cells & PackModels.bit(x, 1, z)) != 0;
        return lo && !hi ? 1 : hi && !lo ? 2 : 0;
    }

    private NamespacedKey fillKey(Block b) {
        return plugin.key("vsf_" + (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15));
    }

    private void storeFill(Block b, int fill) {
        if (fill == 0) b.getChunk().getPersistentDataContainer().remove(fillKey(b));
        else b.getChunk().getPersistentDataContainer().set(fillKey(b), PersistentDataType.INTEGER, fill);
    }

    /** Neben einem Block hat sich etwas geaendert: Hochkant-Treppen in der Naehe neu verbinden. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNearPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        if (barrierNear(e.getBlock())) reconnectAround(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNearBreak(BlockBreakEvent e) {
        if (barrierNear(e.getBlock())) reconnectAround(e.getBlock());
    }

    /** Ohne Barriere in Reichweite gibt es dort keine Hochkant-Treppe (spart die Aufgabe bei jedem Setzen/Abbauen). */
    private static boolean barrierNear(Block c) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 2 && c.getRelative(dx, 0, dz).getType() == Material.BARRIER) return true;
            }
        }
        return false;
    }

    void reconnectAround(Block c) {
        // 2 Ticks spaeter: Vanilla-Treppen haben dann ihre Ecken-Form, Plugin-Treppen ihre Basis
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > 2) continue;
                    Block n = c.getRelative(dx, 0, dz);
                    int rot = rotationAt(n);
                    if (rot < 0) continue;
                    int stored = n.getChunk().getPersistentDataContainer().getOrDefault(fillKey(n), PersistentDataType.INTEGER, 0);
                    if (fillBit(n, rot) != stored) redraw(n);
                }
            }
        }, 2L);
    }

    /** Hochkant-Treppe neu zeichnen (Form, Verbindung, Gras). */
    void redraw(Block b) {
        Material t = trackedType(b);
        int rot = rotationAt(b);
        if (t == null || rot < 0) return;
        removeDisplay(b);
        if (isCustom(b)) spawnCustomDisplay(b, t, rot);
        else spawnDisplay(b, t, rot);
    }

    /** Neu zeichnen, weil sich der Block darueber geaendert hat (Gras -> Erde). */
    void refresh(Block b) {
        Material t = trackedType(b);
        if (t == null || !isCustom(b) || !CustomMaterials.grassLike(t)) return;
        redraw(b);
    }

    /** Ist die Hochkant-Treppe eine Plugin-Treppe (Wolle, Keramik ...)? */
    boolean isCustom(Block b) {
        if (b.getType() != Material.BARRIER) return false;
        String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
        return v != null && v.endsWith(";c");
    }

    /** Item, das diese Hochkant-Treppe droppt bzw. per Mausrad-Klick gibt. */
    ItemStack itemFor(Block b) {
        Material m = trackedType(b);
        if (m == null) return null;
        if (isCustom(b) && plugin.woolStairs() != null) return plugin.woolStairs().item(m, 1);
        return new ItemStack(m);
    }

    /** Nur fuer die Server-Konsole: Hochkant-Treppe direkt setzen (zum Testen ohne Spieler). */
    String consoleTest(Block b, Material stairs, int rot) {
        if (!Tag.STAIRS.isTagged(stairs)) {
            // Plugin-Treppe (Gold, Wolle ...): wie placeCustom, nur mit fester Drehung
            b.setType(Material.BARRIER, true);
            b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, stairs.name() + ";" + rot + ";c");
            spawnCustomDisplay(b, stairs, rot);
            if (afterChange != null) afterChange.accept(b);
            return "Hochkant-Treppe (Plugin) gesetzt: " + stairs + " rot=" + rot + " erkannt=" + (trackedType(b) != null);
        }
        b.setType(Material.BARRIER, true);
        track(b, stairs, rot);
        spawnDisplay(b, stairs, rot);
        if (afterChange != null) afterChange.accept(b);
        return "Hochkant-Treppe gesetzt: " + stairs + " rot=" + rot + " erkannt=" + (trackedType(b) != null);
    }

    private void spawnDisplay(Block b, Material stairs, int rot) {
        int mx = rot == 1 || rot == 2 ? 1 : 0, mz = rot == 0 || rot == 1 ? 1 : 0;
        int fill = fillBit(b, rot);
        int my = (fill & PackModels.bit(mx, 0, mz)) != 0 ? 1 : 0;   // welcher Halbwuerfel bei Verbindung fehlt
        boolean model = PackModels.hasShape(stairs);
        if (model) {
            // Modell mit ungedrehter Textur: Fugen/Bretter laufen wie beim Block daneben weiter
            PackModels.spawn(b, stairs, fill == 0 ? "v" + rot : PackModels.innerKey(mx, my, mz),
                    d -> d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1));
        }
        float e = 0.005f; // nicht zu knapp, sonst flackert es mit Shadern
        BlockData data;
        Matrix4f m;
        if (fill != 0) {
            // verbunden: aufrechte Vanilla-Innenecke
            data = PackModels.innerStairs(stairs, mx, my, mz);
            m = new Matrix4f().translate(0.5f, 0.5f, 0.5f).scale(1 + 2 * e).translate(-0.5f, -0.5f, -0.5f);
        } else {
            Stairs st = (Stairs) stairs.createBlockData();
            st.setFacing(BlockFace.EAST);   // hohe Seite Osten: fehlt das Viertel oben-West
            st.setHalf(Bisected.Half.BOTTOM);
            st.setShape(Stairs.Shape.STRAIGHT);
            data = st;
            // Um X kippen (Profil liegt danach waagerecht -> fehlendes Viertel Suedwest), dann um Y drehen
            m = new Matrix4f()
                    .translate(0.5f, 0.5f, 0.5f)
                    .rotateY((float) (rot * Math.PI / 2))
                    .rotateX((float) (Math.PI / 2))
                    .scale(1 + 2 * e)
                    .translate(-0.5f, -0.5f, -0.5f);
        }
        final BlockData look = data;
        final Matrix4f tf = m;
        b.getWorld().spawn(b.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(look);
            d.setTransformationMatrix(tf);
            d.setPersistent(true);
            d.addScoreboardTag("bauhilfe");
            d.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
            if (model) Paket.noPackOnly(d);
        });
        storeFill(b, fill);
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) return null;
        Block b = en.getLocation().getBlock();
        return trackedType(b) == null ? Orphans.key(b) : null;
    }

    @Override
    public void drop(org.bukkit.World w, String key) {
        Block b = Orphans.block(w, key);
        removeDisplay(b);
        forgetData(b);
    }

    /** Gespeicherte Hochkant-Treppe ohne Barriere (Block wurde ohne Abbau ersetzt) vergessen. */
    private void forgetData(Block b) {
        if (b.getType() == Material.BARRIER) return;
        var pdc = b.getChunk().getPersistentDataContainer();
        if (pdc.has(posKey(b))) untrack(b);
        if (pdc.has(fillKey(b))) pdc.remove(fillKey(b));
    }

    private void removeDisplay(Block b) {
        for (Entity en : b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(0.1),
                en -> en instanceof org.bukkit.entity.Display && en.getPersistentDataContainer().has(displayKey))) {
            Location l = en.getLocation();
            if (l.getBlockX() == b.getX() && l.getBlockY() == b.getY() && l.getBlockZ() == b.getZ()) en.remove();
        }
    }

    // ------------------------------------------------------------------ Abbauen

    private record Mining(Block block, Material stairs, Material tool, float progress, int ticks) {
    }

    private final Map<UUID, Mining> mining = new HashMap<>();

    /** Weitere Barriere-Bloecke mit eigenem Abbau (z.B. SlabCells): Block -> Material fuer Abbau-Dauer, sonst null. */
    java.util.function.BiFunction<Player, Block, Material> extraBarrierType;

    @EventHandler(ignoreCancelled = true)
    public void onStartDig(BlockDamageEvent e) {
        Block b = e.getBlock();
        Material stairs = trackedType(b);
        if (stairs == null && extraBarrierType != null && b.getType() == Material.BARRIER) stairs = extraBarrierType.apply(e.getPlayer(), b);
        if (stairs == null) return;
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL) return; // Kreativ: Barriere geht sofort kaputt
        float speed = speedPerTick(p, stairs.createBlockData(), p.getInventory().getItemInMainHand());
        if (speed >= 1f) {
            p.breakBlock(b);
            return;
        }
        mining.put(p.getUniqueId(), new Mining(b, stairs, p.getInventory().getItemInMainHand().getType(), speed, 0));
    }

    @EventHandler
    public void onAbortDig(BlockDamageAbortEvent e) {
        Mining m = mining.remove(e.getPlayer().getUniqueId());
        if (m != null) cracks(m.block(), 0f, e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        mining.remove(e.getPlayer().getUniqueId());
    }

    private void tickMining() {
        if (mining.isEmpty()) return;
        var it = mining.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Mining m = entry.getValue();
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || p.getGameMode() != GameMode.SURVIVAL || m.block().getType() != Material.BARRIER
                    || p.getInventory().getItemInMainHand().getType() != m.tool()) {
                it.remove();
                if (p != null) cracks(m.block(), 0f, p);
                continue;
            }
            float progress = m.progress() + speedPerTick(p, m.stairs().createBlockData(), p.getInventory().getItemInMainHand());
            int ticks = m.ticks() + 1;
            if (ticks % 4 == 0) {
                var sounds = m.stairs().createBlockData().getSoundGroup();
                p.getWorld().playSound(m.block().getLocation().add(0.5, 0.5, 0.5), sounds.getHitSound(),
                        SoundCategory.BLOCKS, sounds.getVolume() * 0.25f, sounds.getPitch() * 0.5f);
            }
            if (progress >= 1f) {
                it.remove();
                cracks(m.block(), 0f, p);
                p.breakBlock(m.block());
            } else {
                entry.setValue(new Mining(m.block(), m.stairs(), m.tool(), progress, ticks));
                cracks(m.block(), progress, p);
            }
        }
    }

    /** Wie Vanilla (Player#getDestroySpeed + Block#getDestroyProgress), aber fuer die Treppe statt der Barriere. */
    private static float speedPerTick(Player p, BlockData data, ItemStack tool) {
        float hardness = data.getMaterial().getHardness();
        if (hardness < 0) return 0f;
        if (hardness == 0) return 1f;
        float f = data.getDestroySpeed(tool, false);
        if (f > 1f) f += (float) attr(p, Attribute.MINING_EFFICIENCY, 0);
        PotionEffect haste = p.getPotionEffect(PotionEffectType.HASTE);
        if (haste != null) f *= 1f + (haste.getAmplifier() + 1) * 0.2f;
        PotionEffect fatigue = p.getPotionEffect(PotionEffectType.MINING_FATIGUE);
        if (fatigue != null) {
            f *= switch (fatigue.getAmplifier()) {
                case 0 -> 0.3f;
                case 1 -> 0.09f;
                case 2 -> 0.0027f;
                default -> 8.1e-4f;
            };
        }
        f *= (float) attr(p, Attribute.BLOCK_BREAK_SPEED, 1);
        if (p.getEyeLocation().getBlock().getType() == Material.WATER) f *= (float) attr(p, Attribute.SUBMERGED_MINING_SPEED, 0.2);
        if (!p.isOnGround()) f /= 5f;
        boolean canHarvest = !data.requiresCorrectToolForDrops() || data.isPreferredTool(tool);
        return f / hardness / (canHarvest ? 30f : 100f);
    }

    private static double attr(Player p, Attribute a, double fallback) {
        AttributeInstance i = p.getAttribute(a);
        return i == null ? fallback : i.getValue();
    }

    private static void cracks(Block b, float progress, Player miner) {
        Location loc = b.getLocation();
        for (Player p : b.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) < 48 * 48) {
                // eigene ID (nicht die des Spielers), sonst ueberschreibt der Client die Anzeige mit "0"
                p.sendBlockDamage(loc, Math.min(progress, 1f), -1000 - miner.getEntityId());
            }
        }
    }

    /** Barriere einer Hochkant-Treppe kaputt -> Treppe droppen (Survival, passendes Werkzeug), Anzeige weg. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Material stairs = trackedType(b);
        if (stairs == null) return;
        Player p = e.getPlayer();
        e.setDropItems(false);
        if (p.getGameMode() != GameMode.CREATIVE) {
            BlockData data = stairs.createBlockData();
            ItemStack tool = p.getInventory().getItemInMainHand();
            if (!data.requiresCorrectToolForDrops() || data.isPreferredTool(tool)) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), itemFor(b));
            }
        }
        var sounds = stairs.createBlockData().getSoundGroup();
        b.getWorld().playSound(b.getLocation().add(0.5, 0.5, 0.5), sounds.getBreakSound(), SoundCategory.BLOCKS,
                sounds.getVolume(), sounds.getPitch());
        untrack(b);
        removeDisplay(b);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        loadEntities(e.getEntities());
        respawnMissing(e.getChunk(), e.getEntities());
    }

    void respawnMissing(org.bukkit.Chunk chunk, java.util.List<Entity> entities) {
        Orphans.respawnMissing(plugin, chunk, entities, displayKey, c -> Orphans.stored(c, plugin.key("vs_")), this::redraw);
    }

    /** Auch fuer Entities, die schon vor BauHilfe geladen waren (Spawn-Chunks). */
    void loadEntities(java.util.List<Entity> entities) {
        java.util.Set<Block> fix = new java.util.HashSet<>();
        java.util.Set<Block> custom = new java.util.HashSet<>();
        java.util.Set<Block> withModel = new java.util.HashSet<>();
        for (Entity en : entities) {
            if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) continue;
            Block b = en.getLocation().getBlock();
            Material t = trackedType(b);
            if (t == null) {
                en.remove();
                forgetData(b);
            } else if (!isCustom(b) && CustomMaterials.vanillaWool(t, true) != null) fix.add(b);
            else if (isCustom(b)) custom.add(b);
            if (en instanceof org.bukkit.entity.ItemDisplay && PackModels.isCurrent(en)) withModel.add(b);
        }
        // Plugin-Treppen hochkant von vor dem Texturpaket: Modell fehlt noch -> neu zeichnen
        java.util.List<Block> redraw = new java.util.ArrayList<>();
        for (Block b : custom) if (!withModel.contains(b) && PackModels.hasAny(trackedType(b))) redraw.add(b);
        java.util.List<Block> plain = new java.util.ArrayList<>();
        for (Entity en : entities) {
            if (!(en instanceof org.bukkit.entity.Display) || !en.getPersistentDataContainer().has(displayKey)) continue;
            Block b = en.getLocation().getBlock();
            Material t = trackedType(b);
            if (t != null && !isCustom(b) && !withModel.contains(b) && PackModels.hasShape(t) && !plain.contains(b)) plain.add(b);
        }
        if (!plain.isEmpty()) Bukkit.getScheduler().runTask(plugin, () -> plain.forEach(this::redraw));
        if (!redraw.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Block b : redraw) {
                    Material t = trackedType(b);
                    if (t == null || !isCustom(b)) continue;
                    String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
                    int rot;
                    try {
                        rot = Integer.parseInt(v.split(";")[1]);
                    } catch (RuntimeException ex) {
                        rot = 0;
                    }
                    removeDisplay(b);
                    spawnCustomDisplay(b, t, rot);
                }
            });
        }
        if (fix.isEmpty()) return;
        // Echte 26.3-Wolltreppen hochkant wie Plugin-Treppen zeichnen (Wuerfel aus dem Wollblock): alte Clients
        // sehen das Treppenmodell sonst als Holz, und es passt nicht zu Wollstufen daneben.
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Block b : fix) {
                Material t = trackedType(b);
                Material wool = t == null || isCustom(b) ? null : CustomMaterials.vanillaWool(t, true);
                if (wool == null) continue;
                String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
                int rot;
                try {
                    rot = Integer.parseInt(v.split(";")[1]);
                } catch (RuntimeException ex) {
                    rot = 0;
                }
                b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, wool.name() + ";" + rot + ";c");
                BedrockView.changed(b);
                removeDisplay(b);
                spawnCustomDisplay(b, wool, rot);
                if (afterChange != null) afterChange.accept(b);
            }
        });
    }

    // ------------------------------------------------------------------ Speicher im Chunk (ein Eintrag je Block)

    private NamespacedKey posKey(Block b) {
        return plugin.key("vs_" + (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15));
    }

    /** Drehung (0-3) einer Hochkant-Treppe, -1 wenn keine. */
    int rotationAt(Block b) {
        if (trackedType(b) == null) return -1;
        String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
        try {
            return Integer.parseInt(v.split(";")[1]);
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    Material trackedType(Block b) {
        if (b.getType() != Material.BARRIER) return null;
        String v = b.getChunk().getPersistentDataContainer().get(posKey(b), PersistentDataType.STRING);
        if (v == null) return null;
        Material m = Material.matchMaterial(v.split(";")[0]);
        if (m == null) return null;
        return Tag.STAIRS.isTagged(m) || v.endsWith(";c") ? m : null;
    }

    private void track(Block b, Material stairs, int rot) {
        b.getChunk().getPersistentDataContainer().set(posKey(b), PersistentDataType.STRING, stairs.name() + ";" + rot);
        BedrockView.changed(b);
    }

    private void untrack(Block b) {
        b.getChunk().getPersistentDataContainer().remove(posKey(b));
        BedrockView.changed(b);
    }
}
