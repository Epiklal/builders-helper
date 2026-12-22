package de.bauhilfe;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Plugin-Stufen und -Treppen verhalten sich wie ihr Block: Schleim federt, Heu und Honig daempfen den Fall,
 * Seelensand und Honig bremsen, Eis rutscht.
 *
 * Darunter liegt ein anderer Block (Holzstufe, unsichtbare Basis, Barriere), deshalb macht der Client das nicht
 * selbst. Der Server erkennt, auf welchem Plugin-Material ein Spieler steht, und gleicht es aus: Federn und Rutschen
 * ueber Geschwindigkeit, Bremsen ueber Attribute, Fallschaden im Schadens-Ereignis.
 */
final class BlockEffects implements Listener {

    private final BauHilfePlugin plugin;
    private final NamespacedKey slowKey, jumpKey, soulKey;
    /** Letzte senkrechte Bewegung je Spieler (fuer die Federung beim Aufkommen). */
    private final Map<UUID, Double> lastDy = new HashMap<>();
    /** Waagerechte Bewegung im letzten Tick (fuer das Rutschen). */
    /** Hoechste Startgeschwindigkeit beim Gleiten (Bloecke pro Tick), etwa Laufen auf Vanilla-Eis. */
    private static final double MAX_GLIDE = 0.3;
    private final Map<UUID, java.util.ArrayDeque<Vector>> history = new HashMap<>();
    private final Map<UUID, Vector> lastVel = new HashMap<>(), sliding = new HashMap<>();

    BlockEffects(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.slowKey = plugin.key("boden_langsam");
        this.jumpKey = plugin.key("boden_sprung");
        this.soulKey = plugin.key("boden_seelenlaeufer");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ------------------------------------------------------------------ Worauf steht man?

    /** Plugin-Material an diesem Punkt (Stufe, Treppe, Hochkant, Zelle), sonst null. */
    Material materialAt(Location p) {
        Block b = p.getBlock();
        Material t = b.getType();
        if (t.isAir()) return null;
        if (plugin.woolSlabs() != null) {
            WoolSlabs.Slot s = plugin.woolSlabs().slotAt(b);
            if (s != null) return s.mat();
        }
        if (plugin.woolStairs() != null) {
            Material m = plugin.woolStairs().materialAt(b);
            if (m != null) return m;
        }
        if (t == Material.BARRIER) {
            int x = p.getX() - b.getX() >= 0.5 ? 1 : 0, y = p.getY() - b.getY() >= 0.5 ? 1 : 0, z = p.getZ() - b.getZ() >= 0.5 ? 1 : 0;
            SlabCells cells = SlabCells.instance();
            if (cells != null && !cells.halves(b).isEmpty()) {
                Material m = cells.materialAt(b, x, y, z);
                if (m != null) return m;
                return cells.materialAt(b, x, 0, z) != null ? cells.materialAt(b, x, 0, z) : null;
            }
            VerticalStairs vs = plugin.verticalStairs();
            if (vs != null && vs.isCustom(b)) return vs.trackedType(b);
        }
        return null;
    }

    /** Material unter den Fuessen: Mitte, sonst die Ecken der Hitbox (wie Vanilla am Rand). */
    Material ground(LivingEntity e) {
        Location f = e.getLocation().subtract(0, 0.05, 0);
        Material m = materialAt(f);
        if (m != null) return m;
        double r = e.getWidth() / 2 - 0.01;
        for (double[] c : new double[][]{{r, r}, {-r, r}, {r, -r}, {-r, -r}}) {
            m = materialAt(f.clone().add(c[0], 0, c[1]));
            if (m != null) return m;
        }
        return null;
    }

    private static boolean ice(Material m) {
        return m == Material.ICE || m == Material.PACKED_ICE || m == Material.BLUE_ICE || m == Material.FROSTED_ICE;
    }

    private static boolean slow(Material m) {
        return m == Material.SOUL_SAND || m == Material.HONEY_BLOCK;
    }

    // ------------------------------------------------------------------ Fallen und Federn

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof LivingEntity le)) return;
        Material m = ground(le);
        if (m == null) return;
        if (m == Material.SLIME_BLOCK && !(le instanceof Player p && p.isSneaking())) e.setCancelled(true);
        else if (m == Material.HAY_BLOCK || m == Material.HONEY_BLOCK) e.setDamage(e.getDamage() * 0.2);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastDy.remove(id);
        history.remove(id);
        lastVel.remove(id);
        sliding.remove(id);
        setModifier(e.getPlayer(), Attribute.MOVEMENT_SPEED, slowKey, 0);
        setModifier(e.getPlayer(), Attribute.JUMP_STRENGTH, jumpKey, 0);
        setModifier(e.getPlayer(), Attribute.MOVEMENT_SPEED, soulKey, 0);
    }

    // ------------------------------------------------------------------ Bremsen und Rutschen

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Material g = p.isFlying() ? null : ground(p);
            // Seelensand/Honig: 40 % Tempo wie Vanilla, Honig auch halbe Sprunghoehe
            int soul = g == Material.SOUL_SAND || g == Material.SOUL_SOIL ? soulSpeed(p) : 0;
            setModifier(p, Attribute.MOVEMENT_SPEED, slowKey, slow(g) && soul == 0 ? -0.6 : 0);
            // Seelenlaeufer wie Vanilla: kein Bremsen, dafuer schneller (+0,03 * (1 + 0,35 * Stufe))
            setModifier(p, Attribute.MOVEMENT_SPEED, soulKey, soul > 0 ? 0.03 * (1 + 0.35 * soul) : 0,
                    AttributeModifier.Operation.ADD_NUMBER);
            setModifier(p, Attribute.JUMP_STRENGTH, jumpKey, g == Material.HONEY_BLOCK ? -0.5 : 0);
            slide(p, g);
            bounce(p, g);
            magma(p, g);
            honeyWall(p);
        }
    }

    /** Magma: 1 Schaden wie Vanilla (nicht beim Schleichen, mit Feuerschutz-Trank oder Eislaeufer). */
    private void magma(Player p, Material g) {
        if (g != Material.MAGMA_BLOCK || p.isSneaking() || p.isFlying() || !p.isOnGround()) return;
        if (p.hasPotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE)) return;
        org.bukkit.inventory.ItemStack boots = p.getInventory().getBoots();
        if (boots != null && boots.containsEnchantment(org.bukkit.enchantments.Enchantment.FROST_WALKER)) return;
        p.damage(1.0, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.HOT_FLOOR).build());
    }

    /** Honig an der Seite: wer daran herunterfaellt, rutscht langsam (wie Vanilla etwa 0,05 Bloecke pro Tick). */
    private void honeyWall(Player p) {
        if (p.isOnGround() || p.isFlying() || p.isGliding()) return;
        Vector v = p.getVelocity();
        if (v.getY() >= -0.08) return;
        Location l = p.getLocation();
        double r = p.getWidth() / 2 + 0.05;
        boolean touch = false;
        for (double[] d : new double[][]{{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
            for (double y : new double[]{0.1, 0.9}) {
                if (materialAt(l.clone().add(d[0], y, d[1])) == Material.HONEY_BLOCK) touch = true;
            }
        }
        if (!touch) return;
        p.setVelocity(new Vector(v.getX(), -0.05, v.getZ()));
        p.setFallDistance(0);
    }

    /**
     * Schleim: Wer gerade aus einer Hoehe gefallen ist und jetzt auf einer Schleim-Stufe steht, wird wieder
     * hochgeworfen, etwa so hoch wie in Vanilla (Schleichen verhindert das). Gemessen wird ueber die Fallhoehe des
     * Servers, nicht ueber Positionen, weil der Server manchmal zwei Schritte des Clients in einem Tick sieht.
     */
    private void bounce(Player p, Material g) {
        UUID id = p.getUniqueId();
        double fall = p.getFallDistance();
        Double before = lastDy.put(id, fall);
        if (before == null || before < 0.8 || fall > 0.01) return; // nicht gerade gelandet
        if (g != Material.SLIME_BLOCK || p.isSneaking() || p.isFlying() || p.isGliding()) return;
        double rise = before * 0.8; // Vanilla verliert pro Sprung etwa ein Fuenftel
        double vy = Math.min(Math.sqrt(2 * 0.08 * rise) * 1.08, 3.0);
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(v.getX(), vy, v.getZ()));
    }

    /**
     * Eis: Laesst der Spieler alle Laufrichtungstasten los, gleitet er weiter und wird pro Tick um die
     * Vanilla-Reibung langsamer (0,98 * 0,91, Blaueis 0,989 * 0,91). Drueckt er wieder eine Taste, endet das Gleiten.
     */
    private void slide(Player p, Material g) {
        UUID id = p.getUniqueId();
        Vector pos = p.getLocation().toVector();
        // Mittel ueber 3 Ticks: der Server sieht manchmal zwei Client-Schritte in einem Tick
        java.util.ArrayDeque<Vector> hist = history.computeIfAbsent(id, k -> new java.util.ArrayDeque<>());
        hist.addLast(pos);
        if (hist.size() > 4) hist.removeFirst();
        Vector vel = hist.size() < 4 ? new Vector() : pos.clone().subtract(hist.peekFirst()).multiply(1.0 / 3).setY(0);
        org.bukkit.Input in = p.getCurrentInput();
        boolean keys = in.isForward() || in.isBackward() || in.isLeft() || in.isRight();
        if (!ice(g) || in.isSneak() || p.isFlying() || keys) {
            if (DEBUG && sliding.containsKey(id)) plugin.getLogger().info("Gleiten ende eis=" + ice(g) + " tasten=" + keys + " v=" + vel.length());
            sliding.remove(id);
            if (keys && vel.length() > 0.02) lastVel.put(id, vel);
            else if (!keys) lastVel.remove(id);
            return;
        }
        double keep = g == Material.BLUE_ICE ? 0.989 * 0.91 : 0.98 * 0.91;
        Vector glide = sliding.get(id);
        if (glide == null) {
            Vector before = lastVel.remove(id); // Tempo kurz vor dem Loslassen
            if (before == null || before.length() < 0.05) return;
            // Auf Vanilla-Eis wird man schneller als auf Stein (etwa 0,28 statt 0,22 Bloecke pro Tick)
            glide = before.clone().normalize().multiply(Math.min(before.length() * 1.3, MAX_GLIDE));
            sliding.put(id, glide);
            if (DEBUG) plugin.getLogger().info("Gleiten start " + glide.length() + " vor=" + before.length());
        }
        glide.multiply(keep);
        if (glide.length() < 0.01) {
            sliding.remove(id);
            return;
        }
        p.setVelocity(new Vector(glide.getX(), p.getVelocity().getY(), glide.getZ()));
        if (DEBUG) plugin.getLogger().info("Gleiten " + glide.length() + " ist=" + vel.length() + " x=" + pos.getX());
    }

    static boolean DEBUG = false;

    private static int soulSpeed(Player p) {
        var boots = p.getInventory().getBoots();
        return boots == null ? 0 : boots.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SOUL_SPEED);
    }

    private static void setModifier(Player p, Attribute a, NamespacedKey key, double amount) {
        setModifier(p, a, key, amount, AttributeModifier.Operation.ADD_SCALAR);
    }

    private static void setModifier(Player p, Attribute a, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        AttributeModifier cur = inst.getModifier(key);
        if (amount == 0) {
            if (cur != null) inst.removeModifier(key);
            return;
        }
        if (cur != null && cur.getAmount() == amount) return;
        if (cur != null) inst.removeModifier(key);
        inst.addTransientModifier(new AttributeModifier(key, amount, op, EquipmentSlotGroup.ANY));
    }
}
