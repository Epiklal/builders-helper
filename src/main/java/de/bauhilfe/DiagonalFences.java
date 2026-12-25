package de.bauhilfe;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Wall;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Zaeune und Mauern:
 * - Zaun und Mauer verbinden sich gerade miteinander (in Vanilla nicht).
 * - Zaeune/Mauern verbinden sich diagonal, wenn in der Ecke dazwischen nichts Passendes steht.
 *   Jedes Ende bringt seine eigene Haelfte mit (Zaun: zwei Latten, Mauer: Mauerstueck), Treffen in der Mitte.
 * - Klick auf die Diagonale baut den naeheren Pfosten ab.
 *
 * Optik: Block-Displays mit echten Zaun-/Mauer-Modellen, dadurch stimmt die Textur.
 * Kollision: unsichtbare, kleine Shulker (reiten auf einem leeren Item-Display bzw. aufeinander,
 * damit sie nicht wegteleportieren) als feine Treppe entlang der Diagonale, 1,5 Bloecke hoch.
 */
final class DiagonalFences implements Listener, Orphans {

    static final int VERSION = 5;

    private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final BlockFace[] HORIZONTAL = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    // Vanilla-Zaunlatten: unten y 6-9, oben y 12-15 (in 1/16), 2px breit -> Mittelpunkte 7.5 und 13.5
    private static final float[] BAR_CENTER_Y = {7.5f / 16f, 13.5f / 16f};
    private static final float SQRT2 = (float) Math.sqrt(2);
    private static final float HALF_LEN = SQRT2 / 2f; // Pfostenmitte bis Mitte der Diagonale
    // Kollision: Minecraft kennt nur achsenparallele Kaesten -> feine Treppe aus 0.25er-Wuerfeln.
    // Drei Saeulen bei 1/4, 1/2, 3/4 der Strecke beruehren sich genau an den Ecken (und an den Pfosten),
    // ragen nur ~0.18 seitlich ueber die Linie hinaus (Vanilla-Zaun: 0.125). 6 Schichten = 1.5 hoch.
    private static final float BLOCKER_SCALE = 0.25f;
    private static final int BLOCKER_LAYERS = 6;
    private static final float[] BLOCKER_COLUMNS = {0.25f, 0.5f, 0.75f};

    private final BauHilfePlugin plugin;
    private final NamespacedKey linkKey;
    private final NamespacedKey versionKey;

    DiagonalFences(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.linkKey = plugin.key("fence_link");
        this.versionKey = plugin.key("v");
    }

    private static boolean isFence(Material m) {
        return Tag.FENCES.isTagged(m);
    }

    private static boolean isWall(Material m) {
        return Tag.WALLS.isTagged(m);
    }

    /** Glasscheiben (auch gefaerbt) und Gitter (Eisen, Kupfer) - in Vanilla verbinden sich alle untereinander. */
    private static boolean isPane(Material m) {
        String n = m.name();
        return n.endsWith("_PANE") || n.endsWith("_BARS");
    }

    private static boolean isPost(Material m) {
        return isFence(m) || isWall(m) || isPane(m);
    }

    private VerticalStairs verticalStairs;

    void setVerticalStairs(VerticalStairs vs) {
        this.verticalStairs = vs;
    }

    /** Hochkant-Treppe? (Barriere darunter -> Vanilla wuerde nie verbinden.) */
    private boolean isVerticalStair(Block b) {
        return verticalStairs != null && verticalStairs.trackedType(b) != null;
    }

    /**
     * Was verbindet sich miteinander: Holzzaeune untereinander, Netherziegelzaun mit sich selbst,
     * alle Mauern untereinander, Scheiben/Gitter untereinander, Mauer mit Scheibe/Gitter (wie Vanilla)
     * und (neu) jeder Zaun mit jeder Mauer.
     */
    private static boolean compatible(Material a, Material b) {
        if (isFence(a) && isFence(b)) {
            return a == b || (Tag.WOODEN_FENCES.isTagged(a) && Tag.WOODEN_FENCES.isTagged(b));
        }
        if (isWall(a) && isWall(b)) return true;
        if (isPane(a) && isPane(b)) return true;
        if ((isWall(a) && isPane(b)) || (isPane(a) && isWall(b))) return true;
        return (isFence(a) && isWall(b)) || (isWall(a) && isFence(b));
    }

    // ------------------------------------------------------------------ Setzen

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        Block q = e.getBlockPlaced();
        Material type = q.getType();
        if (!isPost(type)) return;
        scheduleFix(q);

        // Neuer Pfosten fuellt eine Ecke -> vorhandene Diagonale daneben ist ueberfluessig
        for (int[] d : DIAGONALS) {
            Block a = q.getRelative(d[0], 0, 0);
            Block b = q.getRelative(0, 0, d[1]);
            if (compatible(type, a.getType()) && compatible(type, b.getType())) removeLink(a, b);
        }

        if (e.getPlayer().isSneaking() || !plugin.isEnabled(e.getPlayer(), BauHilfePlugin.Feature.ZAUN)) return;

        for (int[] d : DIAGONALS) {
            Block other = q.getRelative(d[0], 0, d[1]);
            if (!compatible(type, other.getType())) continue;
            Block cornerA = q.getRelative(d[0], 0, 0);
            Block cornerB = q.getRelative(0, 0, d[1]);
            // schon ueber eine Ecke verbunden -> keine Diagonale noetig
            if ((compatible(type, cornerA.getType()) && compatible(other.getType(), cornerA.getType()))
                    || (compatible(type, cornerB.getType()) && compatible(other.getType(), cornerB.getType()))) {
                continue;
            }
            if (hasLink(q, other)) continue;
            // Die Diagonale reicht in beide Ecken und bis zum anderen Pfosten -> dort muss der Spieler auch bauen duerfen
            if (!BuildCheck.canBuildAll(e.getPlayer(), List.of(other, cornerA, cornerB), e.getItemInHand())) continue;
            createLink(q, other);
        }
    }

    // ------------------------------------------------------------------ Zaun <-> Mauer (gerade)

    private final Set<Block> pendingFix = new HashSet<>();
    private boolean fixScheduled;

    /**
     * Vanilla entfernt die Zaun-Mauer-Verbindung bei jeder Nachbar-Aenderung wieder.
     * Jede Aenderung an einem Zaun/einer Mauer loest ein Physik-Event aus -> einen Tick spaeter neu verbinden.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        if (isPost(e.getBlock().getType())) scheduleFix(e.getBlock());
    }

    void scheduleFix(Block b) {
        pendingFix.add(b);
        for (BlockFace f : HORIZONTAL) pendingFix.add(b.getRelative(f));
        if (fixScheduled) return;
        fixScheduled = true;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            fixScheduled = false;
            List<Block> todo = new ArrayList<>(pendingFix);
            pendingFix.clear();
            for (Block x : todo) fixConnections(x);
        });
    }

    private void fixConnections(Block b) {
        if (!b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return;
        if (isPost(b.getType())) BedrockView.changed(b); // Vanilla-Update ueberschreibt den Bedrock-Arm
        Material t = b.getType();
        if (isPane(t)) {
            // Scheiben/Gitter: nur zu Hochkant-Treppen nachhelfen (Mauern macht Vanilla selbst)
            MultipleFacing data = (MultipleFacing) b.getBlockData();
            boolean changed = false;
            for (BlockFace f : HORIZONTAL) {
                if (!data.hasFace(f) && isVerticalStair(b.getRelative(f))) {
                    data.setFace(f, true);
                    changed = true;
                }
            }
            if (changed) b.setBlockData(data, false);
        } else if (isFence(t)) {
            MultipleFacing data = (MultipleFacing) b.getBlockData();
            boolean changed = false;
            for (BlockFace f : HORIZONTAL) {
                Block n = b.getRelative(f);
                if (!data.hasFace(f) && (isWall(n.getType()) || isVerticalStair(n))) {
                    data.setFace(f, true);
                    changed = true;
                }
            }
            if (changed) b.setBlockData(data, false); // ohne Physik -> keine Endlosschleife
        } else if (isWall(t)) {
            Wall data = (Wall) b.getBlockData();
            Block above = b.getRelative(BlockFace.UP);
            boolean changed = false;
            for (BlockFace f : HORIZONTAL) {
                Block n = b.getRelative(f);
                if (data.getHeight(f) == Wall.Height.NONE && (isFence(n.getType()) || isVerticalStair(n))) {
                    data.setHeight(f, above.getType().isOccluding() ? Wall.Height.TALL : Wall.Height.LOW);
                    changed = true;
                }
            }
            if (!changed) return;
            // Mittelpfosten wie in Vanilla: weg bei gerader Linie, ausser etwas darueber braucht ihn
            boolean n = data.getHeight(BlockFace.NORTH) != Wall.Height.NONE;
            boolean s = data.getHeight(BlockFace.SOUTH) != Wall.Height.NONE;
            boolean ea = data.getHeight(BlockFace.EAST) != Wall.Height.NONE;
            boolean w = data.getHeight(BlockFace.WEST) != Wall.Height.NONE;
            boolean straight = (n && s && !ea && !w) || (ea && w && !n && !s);
            boolean forcePost = Tag.WALL_POST_OVERRIDE.isTagged(above.getType())
                    || (above.getBlockData() instanceof Wall aw && aw.isUp());
            data.setUp(!straight || forcePost);
            b.setBlockData(data, false);
        }
    }

    // ------------------------------------------------------------------ Diagonale per Klick abbauen


    /**
     * Abbauen ueber die Diagonale wie normales Abbauen.
     *
     * Problem: Die unsichtbare Kollision ist ein Entity, und bei Entities meldet der Client "gedrueckt halten"
     * nicht an den Server (nur bei Bloecken). Loesung: Der erste Linksklick startet das Abbauen, danach laeuft
     * es jeden Tick weiter, solange der Spieler auf diese Diagonale zielt und dasselbe Item haelt.
     * Wegschauen / Item wechseln / etwas anderes abbauen = abbrechen (wie Loslassen in Vanilla).
     * Tempo jeden Tick per Block#getBreakSpeed (Werkzeug, Effizienz, Eile, unter Wasser ...),
     * Drops nur mit passendem Werkzeug (Player#breakBlock).
     */
    private record Mining(Block target, String link, boolean behind, Material tool, float progress, int ticks) {
    }

    private final Map<UUID, Mining> mining = new HashMap<>();

    void startMiningCleanup() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickMining, 1L, 1L);
    }

    private void tickMining() {
        if (mining.isEmpty()) return;
        var it = mining.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Mining m = entry.getValue();
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (!stillMining(p, m)) {
                it.remove();
                showCracks(m.target(), 0f, p);
                continue;
            }
            float progress = m.progress() + m.target().getBreakSpeed(p);
            int ticks = m.ticks() + 1;
            if (ticks % 4 == 0) {
                p.swingMainHand(); // Arm schwingt wie beim normalen Abbauen
                var sounds = m.target().getBlockData().getSoundGroup();
                p.getWorld().playSound(m.target().getLocation().add(0.5, 0.5, 0.5), sounds.getHitSound(),
                        SoundCategory.BLOCKS, sounds.getVolume() * 0.25f, sounds.getPitch() * 0.5f);
            }
            if (progress >= 1f) {
                it.remove();
                showCracks(m.target(), 0f, p);
                p.breakBlock(m.target());
            } else {
                entry.setValue(new Mining(m.target(), m.link(), m.behind(), m.tool(), progress, ticks));
                showCracks(m.target(), progress, p);
            }
        }
    }

    /** Zielt der Spieler noch auf dieselbe Diagonale, mit demselben Item, im Survival? */
    private boolean stillMining(Player p, Mining m) {
        if (p.getGameMode() != GameMode.SURVIVAL || !p.isValid()) return false;
        if (p.getInventory().getItemInMainHand().getType() != m.tool()) return false;
        if (m.target().getType().isAir()) return false;
        if (m.behind()) {
            Block behind = blockBehind(p);
            if (behind == null || !behind.equals(m.target())) return false;
        }
        AttributeInstance range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 3.0;
        var eye = p.getEyeLocation();
        RayTraceResult ent = p.getWorld().rayTraceEntities(eye, eye.getDirection(), reach + 0.5, 0.0,
                en -> m.link().equals(en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING)));
        if (ent == null) return false;
        // Ein echter Block davor? Dann zielt er auf den Block, nicht auf die Diagonale
        RayTraceResult blk = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach + 0.5, FluidCollisionMode.NEVER, true);
        if (!m.behind() && blk != null && blk.getHitBlock() != null && !blk.getHitBlock().equals(m.target())
                && blk.getHitPosition().distanceSquared(eye.toVector()) < ent.getHitPosition().distanceSquared(eye.toVector())) {
            return false;
        }
        return true;
    }

    /** Wer normal einen Block abbaut, hoert mit der Diagonale auf. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRealDamage(BlockDamageEvent e) {
        Mining m = mining.remove(e.getPlayer().getUniqueId());
        if (m != null) showCracks(m.target(), 0f, e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttackBlocker(PrePlayerAttackEntityEvent e) {
        Entity hit = e.getAttacked();
        String link = hit.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING);
        int[] c = parse(link);
        if (c == null) return;
        e.setCancelled(true);

        Player player = e.getPlayer();
        World w = hit.getWorld();
        Block a = w.getBlockAt(c[0], c[1], c[2]);
        Block b = w.getBlockAt(c[3], c[4], c[5]);
        Block target;
        boolean behind;
        // Wo genau getroffen? Nur wo die Diagonale sichtbar ist, zaehlt der Klick fuer den Zaun/die Mauer.
        // Darueber (ueber 1 Block) und bei Zaeunen unter der unteren Latte ist nichts zu sehen -> Block dahinter.
        Vector eye = player.getEyeLocation().toVector();
        Vector dir = player.getEyeLocation().getDirection();
        RayTraceResult onBlocker = hit.getBoundingBox().rayTrace(eye, dir, 8);
        double visibleFrom = (isFence(a.getType()) || isFence(b.getType())) ? 5.0 / 16.0 : 0.0;
        double relY = onBlocker == null ? 0.5 : onBlocker.getHitPosition().getY() - c[1];
        if (relY >= 1.0 || relY < visibleFrom) {
            target = blockBehind(player);
            behind = true;
            if (target == null) return;
        } else {
            Location at = hit.getLocation();
            double da = horizontalDist(at, a), db = horizontalDist(at, b);
            if (Math.abs(da - db) < 0.05) { // Mitte -> den, der naeher am Spieler ist
                target = horizontalDist(player.getLocation(), a) <= horizontalDist(player.getLocation(), b) ? a : b;
            } else {
                target = da < db ? a : b;
            }
            behind = false;
            if (!isPost(target.getType())) return;
        }

        if (player.getGameMode() == GameMode.CREATIVE) { // wie Vanilla: sofort
            player.breakBlock(target);
            return;
        }
        if (player.getGameMode() != GameMode.SURVIVAL) return;

        Mining old = mining.get(player.getUniqueId());
        if (old != null && old.target().equals(target)) return; // laeuft schon, der Tick-Task macht weiter
        if (old != null) showCracks(old.target(), 0f, player);

        float progress = target.getBreakSpeed(player);
        if (progress >= 1f) { // sofort abbaubar
            mining.remove(player.getUniqueId());
            player.breakBlock(target);
            return;
        }
        Material tool = player.getInventory().getItemInMainHand().getType();
        mining.put(player.getUniqueId(), new Mining(target, link, behind, tool, progress, 0));
        showCracks(target, progress, player);
    }


    /** Fuer den Mittelklick: Material des naeheren Pfostens dieser Diagonale (sonst null). */
    Material pickMaterial(Entity en, Player player) {
        int[] c = parse(en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING));
        if (c == null) return null;
        World w = en.getWorld();
        Block a = w.getBlockAt(c[0], c[1], c[2]);
        Block b = w.getBlockAt(c[3], c[4], c[5]);
        Block near = horizontalDist(en.getLocation(), a) <= horizontalDist(en.getLocation(), b) ? a : b;
        return isPost(near.getType()) ? near.getType() : null;
    }

    /** Der Block, auf den der Spieler zielt, wenn man die unsichtbare Kollision ignoriert. */
    private static RayTraceResult traceBehind(Player player) {
        AttributeInstance range = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = range != null ? range.getValue() : 4.5;
        return player.getWorld().rayTraceBlocks(player.getEyeLocation(), player.getEyeLocation().getDirection(),
                reach, FluidCollisionMode.NEVER, true);
    }

    private static Block blockBehind(Player player) {
        RayTraceResult r = traceBehind(player);
        return r == null ? null : r.getHitBlock();
    }

    /**
     * Rechtsklick auf die unsichtbare Kollision -> an den Block dahinter weitergeben, als waere sie nicht da
     * (Bloecke setzen, Truhen oeffnen, ...). Wollstufen, Wand-Laternen usw. funktionieren dabei mit.
     */
    private final java.util.Map<java.util.UUID, Integer> entityClickTick = new java.util.HashMap<>();

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractBlocker(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getPersistentDataContainer().has(linkKey)) return;
        e.setCancelled(true);
        // Der Client schickt pro Klick "interact_at" + "interact" und je Hand ein Paket -> nur einmal handeln
        // Der Client schickt je nach Lage nur "interact_at" oder beide Pakete -> das erste zaehlt, pro Klick einmal
        if (e.getHand() != EquipmentSlot.HAND) return;
        int nowTick = Bukkit.getCurrentTick();
        Integer lastTick = entityClickTick.put(e.getPlayer().getUniqueId(), nowTick);
        if (lastTick != null && nowTick - lastTick < 2) return;

        Player player = e.getPlayer();
        RayTraceResult r = traceBehind(player);
        if (r == null || r.getHitBlock() == null || r.getHitBlockFace() == null) return;
        if (!Nms.useItemOn(player, EquipmentSlot.HAND, r.getHitBlock(), r.getHitBlockFace(), r.getHitPosition())) {
            Nms.useItemOn(player, EquipmentSlot.OFF_HAND, r.getHitBlock(), r.getHitBlockFace(), r.getHitPosition());
        }
    }

    /** Riss-Animation fuer alle Spieler in der Naehe (progress 0 = entfernen). */
    private static void showCracks(Block block, float progress, Player miner) {
        Location loc = block.getLocation();
        for (Player p : block.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) < 48 * 48) {
                p.sendBlockDamage(loc, Math.min(progress, 1f), miner.getEntityId());
            }
        }
    }

    private static double horizontalDist(Location l, Block b) {
        double dx = l.getX() - (b.getX() + 0.5), dz = l.getZ() - (b.getZ() + 0.5);
        return dx * dx + dz * dz;
    }

    // ------------------------------------------------------------------ Entfernen

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        removeLinksAt(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        removeLinksAt(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return; // Windkugel: Bloecke bleiben
        for (Block b : e.blockList()) removeLinksAt(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return;
        for (Block b : e.blockList()) removeLinksAt(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) removeLinksAt(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) removeLinksAt(b);
    }

    /**
     * Beim Laden: kaputte Verbindungen entfernen (z.B. nach /fill) und Verbindungen aus
     * aelteren Plugin-Versionen im neuen Look neu bauen.
     */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        loadEntities(e.getWorld(), e.getEntities());
    }

    /** Auch fuer Entities, die schon vor BauHilfe geladen waren (Spawn, Force-Load, /reload). */
    void loadEntities(World world, java.util.Collection<Entity> entities) {
        Set<String> rebuild = new HashSet<>();
        for (Entity en : entities) {
            PersistentDataContainer pdc = en.getPersistentDataContainer();
            String link = pdc.get(linkKey, PersistentDataType.STRING);
            if (link == null) continue;
            int[] c = parse(link);
            if (c == null) {
                en.remove();
                continue;
            }
            World w = en.getWorld();
            // wird nicht gespeichert -> nach jedem Laden neu setzen (auch wenn der andere Pfosten noch nicht geladen ist)
            if (en instanceof Shulker) Nms.allowBuildingThrough(en);
            if (!w.isChunkLoaded(c[0] >> 4, c[2] >> 4) || !w.isChunkLoaded(c[3] >> 4, c[5] >> 4)) continue;
            Material a = w.getBlockAt(c[0], c[1], c[2]).getType();
            Material b = w.getBlockAt(c[3], c[4], c[5]).getType();
            if (!compatible(a, b)) {
                en.remove();
            } else if (pdc.getOrDefault(versionKey, PersistentDataType.INTEGER, 1) < VERSION) {
                en.remove();
                rebuild.add(link);
            }
        }
        if (rebuild.isEmpty()) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (String link : rebuild) {
                int[] c = parse(link);
                Block a = world.getBlockAt(c[0], c[1], c[2]);
                Block b = world.getBlockAt(c[3], c[4], c[5]);
                if (compatible(a.getType(), b.getType()) && !hasLink(a, b)) createLink(a, b);
            }
        });
    }

    // ------------------------------------------------------------------ Diagonale bauen

    private void createLink(Block a, Block b) {
        BedrockView.changedArea(a);
        BedrockView.changedArea(b);
        int dx = b.getX() - a.getX();
        int dz = b.getZ() - a.getZ();
        String link = linkId(a, b);
        World world = a.getWorld();
        Location origin = a.getLocation();

        // Jede Seite bringt ihre halbe Verbindung mit (Positionen relativ zur Ecke von a)
        float ux = dx / SQRT2, uz = dz / SQRT2;
        spawnHalf(world, origin, a.getType(), 0.5f, 0.5f, ux, uz, link);
        spawnHalf(world, origin, b.getType(), 0.5f + dx, 0.5f + dz, -ux, -uz, link);

        // Kollision entlang der Diagonale (siehe BLOCKER_*): Saeulen aus kleinen, gestapelten Shulkern.
        // Scheiben/Gitter sind nur 1 Block hoch (Kollision 1.0), Zaeune/Mauern 1.5.
        int layers = (isPane(a.getType()) && isPane(b.getType())) ? 4 : BLOCKER_LAYERS;
        for (float t : BLOCKER_COLUMNS) {
            Location at = origin.clone().add(0.5 + dx * t, 0, 0.5 + dz * t);
            Entity below = world.spawn(at, ItemDisplay.class, d -> tag(d, link));
            for (int i = 0; i < layers; i++) {
                Location pos = at.clone().add(0, i * BLOCKER_SCALE, 0);
                Shulker shulker = world.spawn(pos, Shulker.class, s -> {
                    s.setAI(false);
                    s.setInvisible(true);
                    s.setSilent(true);
                    s.setInvulnerable(true);
                    s.setGravity(false);
                    s.setCollidable(false);
                    s.setRemoveWhenFarAway(false);
                    s.setPeek(0f);
                    AttributeInstance scale = s.getAttribute(Attribute.SCALE);
                    if (scale != null) scale.setBaseValue(BLOCKER_SCALE);
                    tag(s, link);
                });
                Nms.allowBuildingThrough(shulker); // Bloecke daneben/darueber duerfen gesetzt werden
                below.addPassenger(shulker); // reitet -> teleportiert nicht weg; Shulker stapeln sich aufeinander
                below = shulker;
            }
        }
    }

    /**
     * Halbe Verbindung vom Pfosten-Mittelpunkt (ex, ez) in Richtung (ux, uz) bis zur Mitte der Diagonale.
     */
    private void spawnHalf(World world, Location origin, Material type, float ex, float ez, float ux, float uz, String link) {
        List<BlockData> data = new ArrayList<>();
        List<Matrix4f> matrices = new ArrayList<>();
        if (isFence(type)) {
            // Zaun ohne Verbindungen = nur der Pfosten (4x16x4 px, Holztextur im Originalmassstab).
            // Hingelegt (y-Achse -> x-Achse), auf Lattenmass (3px hoch, 2px breit), diagonal gedreht.
            BlockData post = type.createBlockData();
            float angle = (float) Math.atan2(-uz, ux);
            float cx = ex + ux * HALF_LEN / 2f, cz = ez + uz * HALF_LEN / 2f;
            for (float y : BAR_CENTER_Y) {
                data.add(post);
                matrices.add(new Matrix4f()
                        .translate(cx, y, cz)
                        .rotateY(angle)
                        .scale(HALF_LEN, 0.75f, 0.5f)
                        .translate(-0.5f, 0f, 0f)
                        .rotateZ((float) (-Math.PI / 2))
                        .translate(-0.5f, 0f, -0.5f));
            }
        } else if (isWall(type)) {
            // Mauer mit nur dem Nord-Arm (niedrig, ohne Pfosten): Arm von der Mitte bis zur Kante (8px),
            // um sqrt(2) verlaengert und in Richtung der Diagonale gedreht.
            Wall wall = (Wall) type.createBlockData();
            wall.setUp(false);
            for (BlockFace f : HORIZONTAL) wall.setHeight(f, Wall.Height.NONE);
            wall.setHeight(BlockFace.NORTH, Wall.Height.LOW);
            data.add(wall);
            matrices.add(new Matrix4f()
                    .translate(ex, 0f, ez)
                    .rotateY((float) Math.atan2(-ux, -uz)) // Nord (-z) zeigt danach in Richtung (ux, uz)
                    .scale(1f, 1f, SQRT2)
                    .translate(-0.5f, 0f, -0.5f));
        } else if (isPane(type)) {
            // Scheibe/Gitter mit nur der Nord-Seite: 2px duenne Scheibe von der Mitte bis zur Kante,
            // um sqrt(2) verlaengert und in Richtung der Diagonale gedreht (wie bei der Mauer).
            BlockData pane = type.createBlockData();
            if (pane instanceof MultipleFacing mf) {
                for (BlockFace f : HORIZONTAL) mf.setFace(f, false);
                mf.setFace(BlockFace.NORTH, true);
            }
            data.add(pane);
            matrices.add(new Matrix4f()
                    .translate(ex, 0f, ez)
                    .rotateY((float) Math.atan2(-ux, -uz))
                    .scale(1f, 1f, SQRT2)
                    .translate(-0.5f, 0f, -0.5f));
        }
        for (int i = 0; i < data.size(); i++) {
            BlockData bd = data.get(i);
            Matrix4f m = matrices.get(i);
            world.spawn(origin, BlockDisplay.class, d -> {
                d.setBlock(bd);
                d.setTransformationMatrix(m);
                tag(d, link);
            });
        }
    }

    private void tag(Entity en, String link) {
        en.setPersistent(true);
        en.addScoreboardTag("bauhilfe");
        en.getPersistentDataContainer().set(linkKey, PersistentDataType.STRING, link);
        en.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, VERSION);
    }

    private List<Entity> linksNear(Block b) {
        return new ArrayList<>(b.getWorld().getNearbyEntities(BoundingBox.of(b).expand(1.1),
                en -> en.getPersistentDataContainer().has(linkKey)));
    }

    /** Nur fuer die Server-Konsole: zwei Pfosten diagonal setzen und verbinden (zum Testen ohne Spieler). */
    String consoleTest(Block a, Material post) {
        Block b = a.getRelative(1, 0, 1);
        a.setType(post, false);
        b.setType(post, false);
        if (!hasLink(a, b)) createLink(a, b);
        return "Diagonale gesetzt: " + post + " " + a.getX() + "," + a.getY() + "," + a.getZ() + " -> +1,+1";
    }

    // ------------------------------------------------------------------ Bedrock-Ansicht

    /**
     * Bedrock-Spieler sehen die Diagonalen (Block-Displays) nicht. Ersatz nur fuer sie: ein Zaun-/Mauerstueck in
     * einer freien Ecke, und beide Pfosten bekommen einen Arm dorthin -> sieht aus wie ein Knick.
     */
    Map<Block, BlockData> bedrockFakes(java.util.Collection<Entity> entities) {
        Map<Block, BlockData> out = new java.util.HashMap<>();
        Set<String> seen = new HashSet<>();
        for (Entity en : entities) {
            if (!(en instanceof BlockDisplay)) continue;
            String id = en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING);
            int[] c = parse(id);
            if (c == null || !seen.add(id)) continue;
            World w = en.getWorld();
            Block a = w.getBlockAt(c[0], c[1], c[2]), b = w.getBlockAt(c[3], c[4], c[5]);
            if (!isPost(a.getType()) || !isPost(b.getType())) continue;
            int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
            Block corner = a.getRelative(dx, 0, 0);
            if (!corner.getType().isAir()) corner = a.getRelative(0, 0, dz);
            if (!corner.getType().isAir()) continue;
            BlockData cd = a.getType().createBlockData();
            connect(cd, faceTo(corner, a));
            connect(cd, faceTo(corner, b));
            out.put(corner, cd);
            for (Block p : new Block[]{a, b}) {
                BlockData pd = out.containsKey(p) ? out.get(p) : p.getBlockData().clone();
                connect(pd, faceTo(p, corner));
                out.put(p, pd);
            }
        }
        return out;
    }

    private static BlockFace faceTo(Block from, Block to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        if (dx > 0) return BlockFace.EAST;
        if (dx < 0) return BlockFace.WEST;
        return dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }

    private static void connect(BlockData d, BlockFace f) {
        if (d instanceof Wall w) w.setHeight(f, Wall.Height.LOW);
        else if (d instanceof MultipleFacing m && m.getAllowedFaces().contains(f)) m.setFace(f, true);
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        String link = en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING);
        if (link == null) return null;
        int[] c = parse(link);
        if (c == null) return link;
        World w = en.getWorld();
        if (!w.isChunkLoaded(c[0] >> 4, c[2] >> 4) || !w.isChunkLoaded(c[3] >> 4, c[5] >> 4)) return null;
        return compatible(w.getBlockAt(c[0], c[1], c[2]).getType(), w.getBlockAt(c[3], c[4], c[5]).getType()) ? null : link;
    }

    @Override
    public void drop(World w, String key) {
        int[] c = parse(key);
        Block a = c == null ? null : w.getBlockAt(c[0], c[1], c[2]);
        if (a == null) return;
        Block b = w.getBlockAt(c[3], c[4], c[5]);
        BedrockView.changedArea(a);
        BedrockView.changedArea(b);
        for (Entity en : linksNear(a)) {
            if (key.equals(en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING))) en.remove();
        }
    }

    private void removeLinksAt(Block b) {
        BedrockView.changedArea(b);
        if (!isPost(b.getType())) return;
        for (Entity en : linksNear(b)) {
            int[] c = parse(en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING));
            if (c == null || at(c, 0, b) || at(c, 3, b)) en.remove();
        }
    }

    private void removeLink(Block a, Block b) {
        BedrockView.changedArea(a);
        BedrockView.changedArea(b);
        String id1 = linkId(a, b), id2 = linkId(b, a);
        for (Entity en : linksNear(a)) {
            String id = en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING);
            if (id1.equals(id) || id2.equals(id)) en.remove();
        }
    }

    private boolean hasLink(Block a, Block b) {
        String id1 = linkId(a, b), id2 = linkId(b, a);
        for (Entity en : linksNear(a)) {
            if (!(en instanceof BlockDisplay)) continue;
            String id = en.getPersistentDataContainer().get(linkKey, PersistentDataType.STRING);
            if (id1.equals(id) || id2.equals(id)) return true;
        }
        return false;
    }

    private static String linkId(Block a, Block b) {
        return a.getX() + "," + a.getY() + "," + a.getZ() + ";" + b.getX() + "," + b.getY() + "," + b.getZ();
    }

    private static int[] parse(String s) {
        if (s == null) return null;
        try {
            String[] parts = s.replace(';', ',').split(",");
            if (parts.length != 6) return null;
            int[] r = new int[6];
            for (int i = 0; i < 6; i++) r[i] = Integer.parseInt(parts[i]);
            return r;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static boolean at(int[] c, int off, Block b) {
        return c[off] == b.getX() && c[off + 1] == b.getY() && c[off + 2] == b.getZ();
    }
}
