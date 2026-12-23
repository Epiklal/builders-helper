package de.bauhilfe;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.math.Position;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

/**
 * Bedrock-Spieler (ueber Geyser/Floodgate) sehen keine Block-Displays. Damit sie trotzdem etwas Passendes sehen,
 * bekommen nur sie an den Stellen von BauHilfe-Bloecken echte Bloecke geschickt (nur Anzeige, der Server aendert nichts):
 * - Plugin-Stufen/-Treppen: die Vanilla-Stufe/-Treppe mit der aehnlichsten Farbe (bedrock-ersatz.properties,
 *   erzeugt mit tools/bedrock-farben.py aus den Client-Texturen), gleiche Form, also gleiche Kollision.
 * - Hochkant-Treppen/-Stufen und gemischte Stufen-Bloecke (Barriere): der volle Block des Materials statt einer
 *   unsichtbaren Wand.
 * Geschickt wird, wenn der Chunk beim Spieler ankommt (PlayerChunkLoadEvent) und nach jeder Aenderung (changed()).
 */
final class BedrockView implements Listener {

    private static BedrockView instance;

    private final BauHilfePlugin plugin;
    private final WoolSlabs slabs;
    private final WoolStairs stairs;
    private final HangingBridges bridges;
    private final DiagonalFences fences;
    /** Zuletzt berechnete Bruecken-Ersatzbloecke je Welt (um nach Aenderungen alte Stellen zurueckzusetzen). */
    private final Map<UUID, Map<Block, BlockData>> bridgeFakes = new HashMap<>();
    /** Dieselben Ersatzbloecke nach Chunk (chunkKey -> Bloecke): ein gesendeter Chunk geht nur seine eigenen durch. */
    private final Map<UUID, Map<Long, Map<Block, BlockData>>> bridgeFakesByChunk = new HashMap<>();
    /** Namensraum der BauHilfe-Schluessel (einmal statt bei jedem Aufruf ein NamespacedKey). */
    private final String ns;
    private final Map<Material, Material> slabFor = new EnumMap<>(Material.class);
    private final Map<Material, Material> stairsFor = new EnumMap<>(Material.class);
    private final Set<UUID> bedrock = new HashSet<>();
    /**
     * Liegt die Geyser-Erweiterung GeyserDisplayEntity bereit, zeichnet sie die Block-Displays selbst fuer Bedrock.
     * Dann kein Ersatz und keine ausgeblendeten Shulker (Bedrock kollidiert wie Java mit ihnen).
     */
    private final boolean displayExtension;
    private final Set<Block> pending = new HashSet<>();

    BedrockView(BauHilfePlugin plugin, WoolSlabs slabs, WoolStairs stairs, HangingBridges bridges, DiagonalFences fences) {
        this.plugin = plugin;
        this.slabs = slabs;
        this.stairs = stairs;
        this.bridges = bridges;
        this.fences = fences;
        this.ns = plugin.key("x").getNamespace();
        load();
        java.io.File ext = new java.io.File(plugin.getDataFolder().getParentFile(), "Geyser-Spigot/extensions");
        String[] jars = ext.list((d, n) -> n.toLowerCase(Locale.ROOT).contains("displayentity") && n.endsWith(".jar"));
        displayExtension = jars != null && jars.length > 0;
        plugin.getLogger().info(displayExtension
                ? "Bedrock: GeyserDisplayEntity gefunden - Displays zeichnet die Erweiterung, kein Block-Ersatz"
                : "Bedrock: Block-Ersatz fuer Stufen/Treppen/Hochkant/Bruecken/Zaeune aktiv");
        for (Player p : Bukkit.getOnlinePlayers()) if (detect(p)) bedrock.add(p.getUniqueId());
        instance = this;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (org.bukkit.World w : Bukkit.getWorlds()) for (org.bukkit.entity.Shulker sh : w.getEntitiesByClass(org.bukkit.entity.Shulker.class)) tint(sh);
        });
        // Ersatzbloecke sind nur beim Client: klickt/baut ein Bedrock-Spieler daran, schickt der Server den echten
        // Block (Luft) zurueck und der Steg hat ein Loch. Deshalb Bruecken/Zaeune in der Naehe alle 2 s auffrischen.
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshNear, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::guardBlockers, 100L, 100L);
    }

    private void refreshNear() {
        if (bedrock.isEmpty() || displayExtension) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isBedrock(p)) continue;
            org.bukkit.Location l = p.getLocation();
            Map<Position, BlockData> send = new HashMap<>();
            if (bridges != null) {
                // nur die Chunks im Umkreis von 24 Bloecken statt aller Ersatzbloecke der Welt
                Map<Long, Map<Block, BlockData>> chunks = bridgeChunks(l.getWorld());
                if (!chunks.isEmpty()) {
                    int bx = l.getBlockX(), bz = l.getBlockZ();
                    for (int cx = (bx - 24) >> 4; cx <= (bx + 24) >> 4; cx++) {
                        for (int cz = (bz - 24) >> 4; cz <= (bz + 24) >> 4; cz++) {
                            Map<Block, BlockData> bm = chunks.get(chunkKey(cx, cz));
                            if (bm == null) continue;
                            for (var en : bm.entrySet()) {
                                Block b = en.getKey();
                                if (Math.abs(b.getX() - l.getX()) > 24 || Math.abs(b.getZ() - l.getZ()) > 24 || Math.abs(b.getY() - l.getY()) > 16) continue;
                                if (b.getType().isAir() || b.getType() == Material.LIGHT) put(send, b, en.getValue());
                            }
                        }
                    }
                }
            }
            if (fences != null) {
                for (var en : fences.bedrockFakes(l.getWorld().getNearbyEntities(l, 16, 8, 16,
                        en -> en instanceof org.bukkit.entity.BlockDisplay)).entrySet()) {
                    put(send, en.getKey(), en.getValue());
                }
            }
            if (!send.isEmpty()) p.sendMultiBlockChange(send);
        }
    }

    private void load() {
        Properties pr = new Properties();
        try (InputStream in = plugin.getResource("bedrock-ersatz.properties")) {
            if (in != null) pr.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            plugin.getLogger().warning("bedrock-ersatz.properties nicht lesbar: " + ex);
        }
        for (String k : pr.stringPropertyNames()) {
            Material m = Material.matchMaterial(k);
            String[] v = pr.getProperty(k).split(",");
            if (m == null || v.length < 2) continue;
            Material s = Material.matchMaterial(v[0].trim()), t = Material.matchMaterial(v[1].trim());
            if (s != null) slabFor.put(m, s);
            if (t != null) stairsFor.put(m, t);
        }
        plugin.getLogger().info("Bedrock-Ersatz: " + slabFor.size() + " Stufen, " + stairsFor.size() + " Treppen");
    }

    // ------------------------------------------------------------------ Bedrock-Spieler erkennen

    /** Floodgate per Reflection, damit BauHilfe auch ohne Floodgate laeuft. */
    static boolean detect(Player p) {
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object inst = api.getMethod("getInstance").invoke(null);
            return (Boolean) api.getMethod("isFloodgatePlayer", UUID.class).invoke(inst, p.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    boolean isBedrock(Player p) {
        return bedrock.contains(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!detect(p)) return;
        bedrock.add(p.getUniqueId());
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            for (org.bukkit.entity.Shulker s : w.getEntitiesByClass(org.bukkit.entity.Shulker.class)) {
                if (hiddenForBedrock(s)) p.hideEntity(plugin, s);
            }
        }
    }

    // ------------------------------------------------------------------ Kollisions-Shulker ausblenden
    // Bruecken und Diagonal-Zaeune bekommen ihre Kollision von unsichtbaren Shulkern. Bedrock zeigt sie trotzdem
    // (gelbliche Wuerfel). Fuer Bedrock-Spieler ausblenden - dort sorgen die Ersatzbloecke fuer den Halt.

    private boolean isBlocker(org.bukkit.entity.Entity en) {
        if (!(en instanceof org.bukkit.entity.Shulker)) return false;
        if (en.getScoreboardTags().contains("bauhilfe")) return true; // schneller Weg, ohne die PDC-Schluessel zu kopieren
        for (NamespacedKey k : en.getPersistentDataContainer().getKeys()) if (k.getNamespace().equals(ns)) return true;
        return false;
    }

    /**
     * Ohne Erweiterung: alle Kollisions-Shulker (die Ersatzbloecke tragen). Mit Erweiterung nur die Uebergaenge vor
     * den Brueckenankern - an denen blieben Bedrock-Spieler haengen, ohne sie laufen sie glatt ueber die Bruecke.
     */
    private boolean hiddenForBedrock(org.bukkit.entity.Entity en) {
        if (!isBlocker(en)) return false;
        // Mit Erweiterung bleibt alles sichtbar: ausgeblendete Kaesten wertet der Server trotzdem als Hindernis
        // und setzt Bedrock-Spieler zurueck (getestet). Die Uebergaenge liegen dafuer exakt auf Blockhoehe.
        return !displayExtension;
    }

    private void hideFromBedrock(org.bukkit.entity.Entity en) {
        if (bedrock.isEmpty() || !hiddenForBedrock(en)) return;
        for (Player p : Bukkit.getOnlinePlayers()) if (isBedrock(p)) p.hideEntity(plugin, en);
    }

    /**
     * Kollisions-Shulker braun faerben: Das Bedrock-Paket NextLvL-BauHilfe-Shulker (Geyser packs/) blendet braune
     * Shulker aus, die Kollision bleibt. Java sieht nichts davon (die Shulker sind unsichtbar). Wilde Shulker sind lila.
     */
    static final org.bukkit.DyeColor BLOCKER_COLOR = org.bukkit.DyeColor.BROWN;

    private void tint(org.bukkit.entity.Entity en) {
        if (!isBlocker(en)) return;
        org.bukkit.entity.Shulker sh = (org.bukkit.entity.Shulker) en;
        if (sh.getColor() != BLOCKER_COLOR) sh.setColor(BLOCKER_COLOR);
        // Ein offener Deckel macht den Kollisions-Kasten hoeher (Peek 30 = +0,3): Spieler blieben in der
        // Brueckenmitte haengen. Kommt trotz ausgeschalteter KI vor -> immer wieder schliessen.
        if (sh.getPeek() > 0f) sh.setPeek(0f);
    }

    /** Alle 5 s: Kollisions-Shulker in geladenen Chunks pruefen (Farbe, Deckel zu). */
    private void guardBlockers() {
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            for (org.bukkit.entity.Shulker sh : w.getEntitiesByClass(org.bukkit.entity.Shulker.class)) tint(sh);
        }
    }

    @EventHandler
    public void onEntitiesLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
        for (org.bukkit.entity.Entity en : e.getEntities()) {
            tint(en);
            hideFromBedrock(en);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(org.bukkit.event.entity.EntitySpawnEvent e) {
        // PDC wird erst nach dem Spawnen gesetzt -> einen Tick spaeter pruefen
        org.bukkit.entity.Entity en = e.getEntity();
        if (en instanceof org.bukkit.entity.Shulker) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!en.isValid()) return;
                tint(en);
                hideFromBedrock(en);
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        bedrock.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ Senden

    @EventHandler
    public void onChunkSent(PlayerChunkLoadEvent e) {
        if (displayExtension || !isBedrock(e.getPlayer())) return;
        Map<Position, BlockData> fakes = fakes(e.getChunk());
        if (!fakes.isEmpty()) e.getPlayer().sendMultiBlockChange(fakes);
    }

    /** Wie changed(), fuer den Block und seine 8 Nachbarn (Diagonalen, Ecken). */
    static void changedArea(Block b) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) changed(b.getRelative(x, 0, z));
    }

    /** Bruecken dieser Welt haben sich geaendert: alte und neue Stellen neu schicken. */
    static void bridgesChanged(org.bukkit.World world) {
        BedrockView v = instance;
        if (v == null || v.bridges == null || v.displayExtension) return;
        Bukkit.getScheduler().runTaskLater(v.plugin, () -> {
            Map<Block, BlockData> old = v.bridgeFakes.getOrDefault(world.getUID(), Map.of());
            Map<Block, BlockData> now = v.bridgeMap(world);
            if (v.bedrock.isEmpty()) return;
            for (Block b : old.keySet()) changed(b);
            for (Block b : now.keySet()) changed(b);
        }, 2L);
    }

    private Map<Block, BlockData> bridgeMap(org.bukkit.World world) {
        Map<Block, BlockData> m = bridges.bedrockFakes(world, this::deckSlab);
        bridgeFakes.put(world.getUID(), m);
        Map<Long, Map<Block, BlockData>> byChunk = new HashMap<>();
        for (var en : m.entrySet()) {
            Block b = en.getKey();
            byChunk.computeIfAbsent(chunkKey(b.getX() >> 4, b.getZ() >> 4), k -> new HashMap<>()).put(b, en.getValue());
        }
        bridgeFakesByChunk.put(world.getUID(), byChunk);
        return m;
    }

    /** Bruecken-Ersatzbloecke der Welt nach Chunk (beim ersten Mal berechnen). */
    private Map<Long, Map<Block, BlockData>> bridgeChunks(org.bukkit.World world) {
        Map<Long, Map<Block, BlockData>> m = bridgeFakesByChunk.get(world.getUID());
        if (m == null) {
            bridgeMap(world);
            m = bridgeFakesByChunk.get(world.getUID());
        }
        return m;
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cz << 32) | (cx & 0xFFFFFFFFL);
    }

    /** Boden-Material einer Bruecke -> Stufe fuer Bedrock: passende Vanilla-Stufe, sonst die Ersatz-Stufe. */
    private Material deckSlab(Material deck) {
        for (Material s : org.bukkit.Tag.SLABS.getValues()) if (WoolSlabs.fullBlockOf(s) == deck) return s;
        return slabFor.get(deck);
    }

    /** Nach einer Aenderung an einem BauHilfe-Block: Bedrock-Spielern in der Naehe den neuen Stand schicken. */
    static void changed(Block b) {
        BedrockView v = instance;
        if (v == null || v.bedrock.isEmpty() || v.displayExtension) return;
        if (v.pending.add(b) && v.pending.size() == 1) {
            Bukkit.getScheduler().runTaskLater(v.plugin, v::flush, 2L);
        }
    }

    private void flush() {
        Map<Block, BlockData> now = new HashMap<>();
        for (Block b : pending) {
            BlockData f = fake(b);
            now.put(b, f != null ? f : b.getBlockData());
        }
        pending.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isBedrock(p)) continue;
            int range = (p.getClientViewDistance() + 1) * 16;
            Map<Position, BlockData> send = new HashMap<>();
            for (var en : now.entrySet()) {
                Block b = en.getKey();
                if (b.getWorld() != p.getWorld()) continue;
                if (Math.abs(b.getX() - p.getLocation().getX()) > range || Math.abs(b.getZ() - p.getLocation().getZ()) > range) continue;
                send.put(Position.block(b.getX(), b.getY(), b.getZ()), en.getValue());
            }
            if (!send.isEmpty()) p.sendMultiBlockChange(send);
        }
    }

    // ------------------------------------------------------------------ Ersatz berechnen

    private Map<Position, BlockData> fakes(Chunk chunk) {
        Map<Position, BlockData> out = new HashMap<>();
        if (slabs != null) slabs.forEachTracked(chunk, (b, m) -> put(out, b, slabFake(b, m)));
        if (stairs != null) stairs.forEachTracked(chunk, (b, m) -> put(out, b, stairsFake(b, m)));
        if (bridges != null) {
            Map<Block, BlockData> bm = bridgeChunks(chunk.getWorld()).get(chunkKey(chunk.getX(), chunk.getZ()));
            if (bm != null) {
                for (var en : bm.entrySet()) {
                    Block b = en.getKey();
                    if (b.getType().isAir() || b.getType() == Material.LIGHT) put(out, b, en.getValue());
                }
            }
        }
        if (fences != null) {
            // Diagonalen, deren Displays bis 2 Bloecke neben dem Chunk stehen (Ersatz liegt hoechstens 1 Block
            // vom Pfosten entfernt). Nur Block-Displays, statt die Entities von 9 Chunks zu kopieren.
            org.bukkit.World w = chunk.getWorld();
            int x0 = chunk.getX() << 4, z0 = chunk.getZ() << 4;
            org.bukkit.util.BoundingBox box = new org.bukkit.util.BoundingBox(x0 - 2, w.getMinHeight(), z0 - 2,
                    x0 + 18, w.getMaxHeight(), z0 + 18);
            java.util.Collection<org.bukkit.entity.Entity> ents = w.getNearbyEntities(box,
                    en -> en instanceof org.bukkit.entity.BlockDisplay);
            if (!ents.isEmpty()) {
                for (var en : fences.bedrockFakes(ents).entrySet()) put(out, en.getKey(), en.getValue());
            }
        }
        for (NamespacedKey k : chunk.getPersistentDataContainer().getKeys()) {
            if (!k.getNamespace().equals(ns)) continue;
            String n = k.getKey();
            if (!n.startsWith("vs_") && !n.startsWith("sc_")) continue;
            String[] f = n.split("_");
            if (f.length != 4) continue;
            try {
                Block b = chunk.getBlock(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]));
                put(out, b, barrierFake(b));
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    private static void put(Map<Position, BlockData> out, Block b, BlockData d) {
        if (d != null) out.put(Position.block(b.getX(), b.getY(), b.getZ()), d);
    }

    /** Ersatz fuer genau diesen Block, oder null (kein BauHilfe-Block / sieht Bedrock schon richtig). */
    private BlockData fake(Block b) {
        if (slabs != null) {
            WoolSlabs.Slot s = slabs.slotAt(b);
            if (s != null) return slabFake(b, s.mat());
        }
        if (stairs != null) {
            Material m = stairs.materialAt(b);
            if (m != null) return stairsFake(b, m);
        }
        BlockData bf = barrierFake(b);
        if (bf != null) return bf;
        if (fences != null) {
            BlockData f = fences.bedrockFakes(b.getWorld().getNearbyEntities(
                    org.bukkit.util.BoundingBox.of(b).expand(2.1))).get(b);
            if (f != null) return f;
        }
        if (bridges != null && (b.getType().isAir() || b.getType() == Material.LIGHT)) {
            Map<Block, BlockData> bm = bridgeFakes.get(b.getWorld().getUID());
            if (bm != null && bm.containsKey(b)) return bm.get(b);
        }
        return null;
    }

    private BlockData slabFake(Block b, Material mat) {
        if (CustomMaterials.vanillaBase(mat) || !(b.getBlockData() instanceof Slab real)) return null;
        Material to = slabFor.get(mat);
        if (to == null || !(to.createBlockData() instanceof Slab s)) return null;
        s.setType(real.getType());
        s.setWaterlogged(real.isWaterlogged());
        return s;
    }

    private BlockData stairsFake(Block b, Material mat) {
        if (CustomMaterials.vanillaBase(mat) || !(b.getBlockData() instanceof Stairs real)) return null;
        Material to = stairsFor.get(mat);
        if (to == null || !(to.createBlockData() instanceof Stairs s)) return null;
        s.setFacing(real.getFacing());
        s.setHalf(real.getHalf());
        s.setShape(real.getShape());
        s.setWaterlogged(real.isWaterlogged());
        return s;
    }

    /** Hochkant-Treppe/-Stufe oder gemischter Stufen-Block (Barriere): der volle Block des Materials. */
    private BlockData barrierFake(Block b) {
        if (b.getType() != Material.BARRIER) return null;
        var pdc = b.getChunk().getPersistentDataContainer();
        String pos = (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15);
        String vs = pdc.get(plugin.key("vs_" + pos), PersistentDataType.STRING);
        Material full = null;
        if (vs != null) {
            String[] f = vs.split(";");
            Material m = Material.matchMaterial(f[0]);
            if (m != null) full = f.length > 2 && f[2].equals("c") ? m : fullOf(m);
        } else {
            String sc = pdc.get(plugin.key("sc_" + pos), PersistentDataType.STRING);
            if (sc != null) {
                String[] h = sc.split("\\|")[0].split(":");
                Material m = h.length == 3 ? Material.matchMaterial(h[2]) : null;
                if (m != null) full = h[1].equals("c") ? m : fullOf(m);
            }
        }
        if (full == null || !full.isBlock()) return null;
        BlockData d = full.createBlockData();
        if (d instanceof Waterlogged w) w.setWaterlogged(false);
        return d;
    }

    /** Vanilla-Stufe/-Treppe -> voller Block (OAK_STAIRS -> OAK_PLANKS), sonst das Material selbst. */
    private static Material fullOf(Material m) {
        String n = m.name();
        if (n.endsWith("_STAIRS")) {
            Material slab = Material.getMaterial(n.substring(0, n.length() - 7) + "_SLAB");
            Material full = slab != null ? WoolSlabs.fullBlockOf(slab) : null;
            if (full != null) return full;
            Material plain = Material.getMaterial(n.substring(0, n.length() - 7).toUpperCase(Locale.ROOT));
            return plain != null && plain.isBlock() ? plain : null;
        }
        if (n.endsWith("_SLAB")) return WoolSlabs.fullBlockOf(m);
        return m;
    }
}
