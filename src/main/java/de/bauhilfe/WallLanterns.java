package de.bauhilfe;

import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Laternen an Waenden: Rechtsklick mit einer Laterne auf die Seite eines Blocks setzt eine
 * haengende Laterne davor, die nicht abfaellt. Eine kleine Kette (Display-Entity) haelt sie optisch an der Wand.
 *
 * Positionen werden im Chunk gespeichert, damit die Laternen auch nach einem Neustart halten.
 */
final class WallLanterns implements Listener, Orphans {

    private static final BlockFace[] HORIZONTAL = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final BauHilfePlugin plugin;
    private final NamespacedKey storeKey;
    private final NamespacedKey bracketKey;
    private final NamespacedKey versionKey;
    private final Set<Material> lanterns = EnumSet.noneOf(Material.class);
    static final int VERSION = 3;

    WallLanterns(BauHilfePlugin plugin) {
        this.plugin = plugin;
        this.storeKey = plugin.key("wall_lanterns");
        this.bracketKey = plugin.key("lantern_bracket");
        this.versionKey = plugin.key("v");
        for (Material m : Material.values()) {
            if (!m.isBlock() || m.name().startsWith("LEGACY_")) continue;
            try {
                if (m.createBlockData() instanceof Lantern) lanterns.add(m);
            } catch (Exception ignored) {
            }
        }
    }

    private boolean isLantern(Material m) {
        return lanterns.contains(m);
    }

    // ------------------------------------------------------------------ Platzieren

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) return;
        if (e.useItemInHand() == Event.Result.DENY) return;
        ItemStack item = e.getItem();
        if (item == null || !isLantern(item.getType())) return;

        BlockFace face = e.getBlockFace();
        if (!face.isCartesian() || face == BlockFace.UP || face == BlockFace.DOWN) return;

        Player player = e.getPlayer();
        // Abenteuer/Zuschauer duerfen nicht frei bauen -> Vanilla entscheiden lassen
        if (player.getGameMode() == GameMode.ADVENTURE || player.getGameMode() == GameMode.SPECTATOR) return;
        if (!plugin.isEnabled(player, BauHilfePlugin.Feature.LATERNE)) return;

        Block wall = e.getClickedBlock();
        if (wall == null) return;
        // Truhen, Tueren usw. normal benutzen lassen (ausser beim Schleichen)
        if (wall.getType().isInteractable() && !player.isSneaking()) return;
        if (!wall.getBlockData().isFaceSturdy(face, BlockSupport.CENTER)) return;

        Block target = wall.getRelative(face);
        if (!target.isReplaceable()) return;

        // Wenn Vanilla die Laterne normal setzen kann (Block drueber/drunter), nur beim Schleichen eingreifen.
        boolean vanillaWorks = target.getRelative(BlockFace.UP).getBlockData().isFaceSturdy(BlockFace.DOWN, BlockSupport.CENTER)
                || target.getRelative(BlockFace.DOWN).getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.CENTER);
        if (vanillaWorks && !player.isSneaking()) return;

        if (!target.getWorld().getNearbyEntities(BoundingBox.of(target).expand(-0.3), en -> en instanceof org.bukkit.entity.LivingEntity).isEmpty()) {
            return; // jemand steht im Weg
        }

        e.setCancelled(true);

        BlockState previous = target.getState();
        Lantern data = (Lantern) item.getType().createBlockData();
        data.setHanging(true);
        data.setWaterlogged(target.getType() == Material.WATER
                && target.getBlockData() instanceof Levelled lv && lv.getLevel() == 0);
        target.setBlockData(data, false);

        // Andere Plugins (z.B. Grundstuecksschutz) fragen
        BlockPlaceEvent place = new BlockPlaceEvent(target, previous, wall, item, player, true, e.getHand());
        if (!place.callEvent() || !place.canBuild()) {
            previous.update(true, false);
            return;
        }

        track(target, face);
        spawnBracket(target, face);

        player.swingHand(e.getHand());
        SoundGroup sounds = data.getSoundGroup();
        target.getWorld().playSound(target.getLocation().add(0.5, 0.5, 0.5), sounds.getPlaceSound(),
                SoundCategory.BLOCKS, (sounds.getVolume() + 1f) / 2f, sounds.getPitch() * 0.8f);

        if (player.getGameMode() != GameMode.CREATIVE) {
            EquipmentSlot hand = e.getHand();
            ItemStack inHand = player.getInventory().getItem(hand);
            inHand.setAmount(inHand.getAmount() - 1);
            player.getInventory().setItem(hand, inHand.getAmount() <= 0 ? null : inHand);
        }
    }

    // ------------------------------------------------------------------ Halten (kein Abfallen)

    @EventHandler(ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        Block b = e.getBlock();
        // Paper feuert das Event fuer den Block, der sich geaendert hat. Die Laterne haengt am Block darueber.
        if (isLantern(b.getType()) && isTracked(b)) {
            e.setCancelled(true);
            return;
        }
        // Nur abfangen, wenn sich der Block darueber selbst aendert (Quelle = Block) und die Laterne danach nicht mehr
        // halten wuerde. Sonst laufen die Nachbar-Updates dieses Blocks normal weiter (Zaun, Redstone, Tueren ...).
        Block source = e.getSourceBlock();
        if (source == null || !source.equals(b)) return;
        if (e.getChangedBlockData().isFaceSturdy(BlockFace.DOWN, BlockSupport.CENTER)) return;
        Block below = b.getRelative(BlockFace.DOWN);
        if (isLantern(below.getType()) && isTracked(below)) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ Entfernen

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        handleRemoved(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        handleRemoved(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return; // Windkugel: Bloecke bleiben
        for (Block b : new ArrayList<>(e.blockList())) handleRemoved(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!WoolSlabs.destroys(e.getExplosionResult())) return;
        for (Block b : new ArrayList<>(e.blockList())) handleRemoved(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceOver(BlockPlaceEvent e) {
        if (e instanceof BuildCheck.Probe) return; // nur ein Bau-Test, nichts wird gesetzt
        Block b = e.getBlock();
        if (!isLantern(b.getType()) && isTracked(b)) untrack(b);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (touchesWallLantern(e.getBlocks())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (touchesWallLantern(e.getBlocks())) e.setCancelled(true);
    }

    private boolean touchesWallLantern(List<Block> blocks) {
        for (Block b : blocks) {
            if (isLantern(b.getType()) && isTracked(b)) return true;
            if (!lanternsOnWall(b).isEmpty()) return true;
        }
        return false;
    }

    /** Ein Block verschwindet: war es eine Wand-Laterne -> aufraeumen; war es die Wand -> Laterne faellt ab. */
    private void handleRemoved(Block b) {
        if (isTracked(b)) {
            untrack(b);
            removeBracket(b);
        }
        for (Block lantern : lanternsOnWall(b)) {
            untrack(lantern);
            removeBracket(lantern);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (isLantern(lantern.getType())) lantern.breakNaturally();
            });
        }
    }

    /** Alle Wand-Laternen, die an diesem Block befestigt sind. */
    private List<Block> lanternsOnWall(Block wall) {
        List<Block> result = new ArrayList<>(1);
        for (BlockFace face : HORIZONTAL) {
            Block n = wall.getRelative(face);
            if (!isLantern(n.getType())) continue;
            BlockFace stored = trackedFace(n);
            if (stored == face) result.add(n);
        }
        return result;
    }

    // ------------------------------------------------------------------ Aufraeumen beim Laden

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        Chunk chunk = e.getChunk();
        int[] data = chunk.getPersistentDataContainer().get(storeKey, PersistentDataType.INTEGER_ARRAY);
        if (data == null) return;
        int[] kept = new int[data.length];
        int n = 0;
        for (int packed : data) {
            Block b = chunk.getBlock(packed & 15, (packed >> 10), (packed >> 4) & 15);
            if (isLantern(b.getType())) kept[n++] = packed;
        }
        if (n != data.length) save(chunk, java.util.Arrays.copyOf(kept, n));
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        respawnMissing(e.getChunk(), e.getEntities());
        Set<Block> rebuild = new java.util.HashSet<>();
        for (Entity en : e.getEntities()) {
            if (!(en instanceof BlockDisplay) || !en.getPersistentDataContainer().has(bracketKey)) continue;
            Block b = en.getLocation().getBlock();
            if (!isLantern(b.getType())) {
                en.remove();
            } else if (en.getPersistentDataContainer().getOrDefault(versionKey, PersistentDataType.INTEGER, 1) < VERSION) {
                en.remove(); // Halter aus alter Plugin-Version -> neu bauen
                rebuild.add(b);
            }
        }
        if (rebuild.isEmpty()) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (Block b : rebuild) {
                BlockFace face = trackedFace(b);
                if (face != null && isLantern(b.getType())) {
                    removeBracket(b);
                    spawnBracket(b, face);
                }
            }
        });
    }

    void respawnMissing(Chunk chunk, List<Entity> entities) {
        Orphans.respawnMissing(plugin, chunk, entities, bracketKey, c -> {
            List<Block> out = new ArrayList<>();
            for (int packed : load(c)) out.add(c.getBlock(packed & 15, packed >> 10, (packed >> 4) & 15));
            return out;
        }, b -> {
            BlockFace face = trackedFace(b);
            if (face == null || !isLantern(b.getType())) return;
            removeBracket(b);
            spawnBracket(b, face);
        });
    }

    // ------------------------------------------------------------------ Wandhalter (wie echte Wandlaternen)

    /**
     * Material fuer den Halter: Gitterstaebe, weil deren einzelner Pfosten ein duenner Stab (2px)
     * mit Originaltextur ist -> nichts wird gestreckt. Kupferlaterne -> Kupfergitter gleicher Stufe.
     */
    private static Material bracketMaterial(Material lantern) {
        String n = lantern.name();
        if (n.contains("COPPER")) {
            Material m = Material.matchMaterial(n.replace("_LANTERN", "_BARS")); // z.B. WAXED_EXPOSED_COPPER_BARS
            if (m != null) return m;
        }
        return Material.IRON_BARS;
    }

    /**
     * Baut den Halter aus Gitterstab-Pfosten. Koordinaten in Pixeln (1/16) im "Laternen-Raum":
     * u = von der Wand weg (0 = Wand, 8 = Mitte ueber der Laterne), v = Hoehe; seitlich immer mittig.
     */
    private void spawnBracket(Block lantern, BlockFace face) {
        BlockData metal = bracketMaterial(lantern.getType()).createBlockData(); // ohne Verbindungen = Pfosten
        float yaw = switch (face) {
            case SOUTH -> (float) (-Math.PI / 2);
            case WEST -> (float) Math.PI;
            case NORTH -> (float) (Math.PI / 2);
            default -> 0f; // EAST
        };
        Matrix4f frame = new Matrix4f().translate(0.5f, 0f, 0.5f).rotateY(yaw).translate(-0.5f, 0f, -0.5f);

        List<Matrix4f> parts = new ArrayList<>();
        parts.add(rod(frame, 1f, 8f, 1f, 16f));      // senkrechte Stange an der Wand
        parts.add(rod(frame, 0f, 15f, 9.5f, 15f));   // Arm oben bis ueber die Laterne
        parts.add(rod(frame, 1f, 9.5f, 6.5f, 15f));  // schraege Strebe
        parts.add(rod(frame, 9.5f, 15f, 9.5f, 13f)); // kleiner Abschluss am Armende

        Location loc = lantern.getLocation();
        for (Matrix4f m : parts) {
            lantern.getWorld().spawn(loc, BlockDisplay.class, d -> {
                d.setBlock(metal);
                d.setTransformationMatrix(m);
                d.setPersistent(true);
                d.addScoreboardTag("bauhilfe");
                d.getPersistentDataContainer().set(bracketKey, PersistentDataType.BYTE, (byte) 1);
                d.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, VERSION);
            });
        }
    }

    /**
     * Ein Gitterpfosten (Modell: 2px Stab entlang y, mittig im Block) als Stange von (u0,v0) nach (u1,v1).
     */
    private static Matrix4f rod(Matrix4f frame, float u0, float v0, float u1, float v1) {
        float du = u1 - u0, dv = v1 - v0;
        float len = (float) Math.sqrt(du * du + dv * dv);
        return new Matrix4f(frame)
                .translate(u0 / 16f, v0 / 16f, 0.5f)
                .rotateZ((float) Math.atan2(-du, dv)) // y-Achse in Stangenrichtung drehen
                .scale(1f, len / 16f, 1f)
                .translate(-0.5f, 0f, -0.5f);
    }

    // ------------------------------------------------------------------ Verwaist (WorldEdit, /fill ...)

    @Override
    public String orphan(Entity en) {
        if (!(en instanceof BlockDisplay) || !en.getPersistentDataContainer().has(bracketKey)) return null;
        Block b = en.getLocation().getBlock();
        return isLantern(b.getType()) ? null : Orphans.key(b);
    }

    @Override
    public void drop(org.bukkit.World w, String key) {
        Block b = Orphans.block(w, key);
        removeBracket(b);
        untrack(b);
    }

    private void removeBracket(Block lantern) {
        for (Entity en : lantern.getWorld().getNearbyEntities(BoundingBox.of(lantern).expand(0.1),
                en -> en instanceof BlockDisplay && en.getPersistentDataContainer().has(bracketKey))) {
            Location l = en.getLocation();
            if (l.getBlockX() == lantern.getX() && l.getBlockY() == lantern.getY() && l.getBlockZ() == lantern.getZ()) {
                en.remove();
            }
        }
    }

    // ------------------------------------------------------------------ Speicher im Chunk
    // gepackt: bits 0-3 x, 4-7 z, 8-9 Richtung, ab 10 y (mit Vorzeichen)

    private static int pack(Block b, int faceIdx) {
        return (b.getX() & 15) | ((b.getZ() & 15) << 4) | (faceIdx << 8) | (b.getY() << 10);
    }

    private static int posBits(int packed) {
        return packed & ~(3 << 8);
    }

    private int[] load(Chunk chunk) {
        int[] data = chunk.getPersistentDataContainer().get(storeKey, PersistentDataType.INTEGER_ARRAY);
        return data == null ? new int[0] : data;
    }

    private void save(Chunk chunk, int[] data) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (data.length == 0) pdc.remove(storeKey);
        else pdc.set(storeKey, PersistentDataType.INTEGER_ARRAY, data);
    }

    private BlockFace trackedFace(Block b) {
        int pos = posBits(pack(b, 0));
        for (int packed : load(b.getChunk())) {
            if (posBits(packed) == pos) return HORIZONTAL[(packed >> 8) & 3];
        }
        return null;
    }

    private boolean isTracked(Block b) {
        return trackedFace(b) != null;
    }

    private void track(Block b, BlockFace face) {
        int idx = java.util.Arrays.asList(HORIZONTAL).indexOf(face);
        untrack(b);
        int[] data = load(b.getChunk());
        int[] next = java.util.Arrays.copyOf(data, data.length + 1);
        next[data.length] = pack(b, idx);
        save(b.getChunk(), next);
    }

    private void untrack(Block b) {
        int pos = posBits(pack(b, 0));
        int[] data = load(b.getChunk());
        int[] next = java.util.Arrays.stream(data).filter(p -> posBits(p) != pos).toArray();
        if (next.length != data.length) save(b.getChunk(), next);
    }
}
