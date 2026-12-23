package de.bauhilfe;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Echte Stufen-/Treppenmodelle aus dem BauHilfe-Texturpaket (paket/erzeugen.py). Spieler mit Paket sehen
 * ein Item-Display mit diesem Modell (Textur angeschnitten wie bei Vanilla-Stufen, Pixel in Blockgroesse);
 * Spieler ohne Paket weiter die Wuerfel aus Block-Displays.
 */
final class PackModels {

    private static final Set<Material> WITH_MODEL = EnumSet.noneOf(Material.class);
    /** Normale Minecraft-Stufen/-Treppen mit Modell (hochkant und in Zellen mit ungedrehter Textur). */
    private static final Set<Material> SHAPES = EnumSet.noneOf(Material.class);
    /** Drehung des Blockzustands (x, y in Grad), mit der das Modell gezeichnet wird (z.B. Fass liegt). */
    private static final java.util.Map<Material, int[]> ROTATION = new java.util.EnumMap<>(Material.class);
    /** Gestrecktes Modell im Paket (eine Entity fuer Spieler mit und ohne Paket, siehe spawnSingle). */
    private static final Set<Material> SINGLE = EnumSet.noneOf(Material.class);

    private PackModels() {
    }

    /** Version der Modell-Displays: aeltere werden beim Laden neu gezeichnet. */
    static final int VERSION = 7;
    private static NamespacedKey versionKey;

    static boolean isCurrent(org.bukkit.entity.Entity en) {
        return versionKey != null && en.getPersistentDataContainer().getOrDefault(versionKey,
                org.bukkit.persistence.PersistentDataType.INTEGER, 1) >= VERSION;
    }

    static void load(BauHilfePlugin plugin) {
        versionKey = plugin.key("modell_v");
        WITH_MODEL.clear();
        SHAPES.clear();
        ROTATION.clear();
        SINGLE.clear();
        try (InputStream in = plugin.getResource("paket-modelle.txt")) {
            if (in == null) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\s+");
                Material m = Material.getMaterial(p[0]);
                if (m == null) continue;
                if (org.bukkit.Tag.SLABS.isTagged(m) || org.bukkit.Tag.STAIRS.isTagged(m)) SHAPES.add(m);
                else WITH_MODEL.add(m);
                if (p.length >= 3) ROTATION.put(m, new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2])});
                if (p.length >= 4 && p[3].equals("1") && m.isItem()) SINGLE.add(m);
            }
        } catch (java.io.IOException ex) {
            plugin.getLogger().warning("paket-modelle.txt nicht lesbar: " + ex);
        }
        plugin.getLogger().info("Texturpaket: " + WITH_MODEL.size() + " Materialien mit Stufen-/Treppenmodell, "
                + SHAPES.size() + " normale Stufen/Treppen");
    }

    /** Gibt es ein Modell? (Wolle/Beton haben ab 26.3 echte Bloecke - dort keins noetig.) */
    static boolean has(Material m) {
        return m != null && WITH_MODEL.contains(m) && !CustomMaterials.vanillaBase(m);
    }

    /** Modell vorhanden, auch fuer Wolle/Beton (hochkant und in Zellen gibt es dafuer keine Vanilla-Bloecke). */
    static boolean hasAny(Material m) {
        return m != null && WITH_MODEL.contains(m);
    }

    /**
     * Eine Entity statt Modell + Wuerfel: das Display zeigt den Block-Gegenstand, gestaucht auf die Form (ohne Paket
     * ein flacher Block), mit Paket das echte Modell. Nicht bei durchsichtigen Materialien (dort sieht man ohne Paket
     * die Basis, eigene Darstellung) und nicht bei Lampen (wechseln die Anzeige).
     */
    static boolean single(Material m) {
        return SINGLE.contains(m) && !CustomMaterials.seeThrough(m) && !CustomMaterials.vanillaBase(m);
    }

    /** Wie in paket/modelle.py: Aussenflaechen 0,005 groesser, damit ohne Paket die Basis darunter verdeckt ist. */
    static final float SINGLE_E = 0.005f;

    /**
     * Display fuer Stufen-Haelfte (key "d"/"u"/Treppe) oder fuer einen Kasten ohne Paket-Modell (key "0").
     * Kasten in Blockkoordinaten; das Paket-Modell "x"+key ist in paket/modelle.py passend vorgestreckt.
     */
    static ItemDisplay spawnSingle(Block b, Material look, String key, float x0, float y0, float z0, float x1, float y1,
                                   float z1, Consumer<Display> tag) {
        ItemStack item = new ItemStack(look);
        ItemMeta meta = item.getItemMeta();
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of("x" + key));
        meta.setCustomModelDataComponent(cmd);
        item.setItemMeta(meta);
        float e = SINGLE_E;
        org.joml.Vector3f scale = new org.joml.Vector3f(x1 - x0 + 2 * e, y1 - y0 + 2 * e, z1 - z0 + 2 * e);
        org.joml.Vector3f shift = new org.joml.Vector3f((x0 + x1) / 2 - 0.5f, (y0 + y1) / 2 - 0.5f, (z0 + z1) / 2 - 0.5f);
        return b.getWorld().spawn(b.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new org.bukkit.util.Transformation(shift, new org.joml.Quaternionf(), scale, rotation(look)));
            d.setPersistent(true);
            d.addScoreboardTag("bauhilfe");
            CustomMaterials.applyGlow(d, look);
            d.getPersistentDataContainer().set(versionKey, org.bukkit.persistence.PersistentDataType.INTEGER, VERSION);
            tag.accept(d);
        });
    }

    /**
     * Gras & Co. als Ganzes: Erde, wenn die ganze Oberseite verdeckt ist, Gras, wenn keins der Viertel verdeckt ist,
     * null bei gemischt (dann zwei Teilmodelle ueber spawnShape).
     */
    static Material singleLook(Block b, Material m, boolean top) {
        if (!CustomMaterials.grassLike(m) || !top) return m;
        int covered = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) if (CustomMaterials.coveredFromAbove(b, x * 0.5f, 1f, z * 0.5f)) covered++;
        if (covered == 0) return m;
        Material soil = CustomMaterials.soilOf(m);
        return covered == 4 && single(soil) ? soil : null;
    }

    /** Wie singleLook fuer Stufen: Gras-Treppe ganz frei -> Gras, alle Oberseiten bedeckt -> Erde, sonst null. */
    static Material singleLook(Block b, Material m, org.bukkit.block.data.type.Stairs s) {
        if (!CustomMaterials.grassLike(m)) return m;
        int cells = stairCells(s), cols = 0, covered = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            cols++;
            if ((cells & bit(x, 1, z)) != 0 && CustomMaterials.coveredFromAbove(b, x * 0.5f, 1f, z * 0.5f)) covered++;
        }
        if (covered == 0) return m;
        Material soil = CustomMaterials.soilOf(m);
        return covered == cols && single(soil) ? soil : null;
    }

    /** Normale Stufe/Treppe mit Modell im Paket? */
    static boolean hasShape(Material m) {
        return m != null && SHAPES.contains(m);
    }

    /** Treppe mit Innenecke, der nur der Halbwuerfel (mx, my, mz) fehlt (Schluessel wie paket/modelle.py). */
    static String innerKey(int mx, int my, int mz) {
        return "st_" + (mz == 1 ? "n" : "s") + "_" + (my == 1 ? "b" : "t") + "_" + (mx == mz ? "il" : "ir");
    }

    /** Dasselbe als Vanilla-Treppe (ohne Paket). */
    static org.bukkit.block.data.type.Stairs innerStairs(Material stairs, int mx, int my, int mz) {
        var d = (org.bukkit.block.data.type.Stairs) stairs.createBlockData();
        d.setFacing(mz == 1 ? org.bukkit.block.BlockFace.NORTH : org.bukkit.block.BlockFace.SOUTH);
        d.setHalf(my == 1 ? org.bukkit.block.data.Bisected.Half.BOTTOM : org.bukkit.block.data.Bisected.Half.TOP);
        d.setShape(mx == mz ? org.bukkit.block.data.type.Stairs.Shape.INNER_LEFT : org.bukkit.block.data.type.Stairs.Shape.INNER_RIGHT);
        return d;
    }

    /** Belegte Halbwuerfel einer Treppe (Maske wie bit). */
    static int stairCells(org.bukkit.block.data.type.Stairs s) {
        int slabY = s.getHalf() == org.bukkit.block.data.Bisected.Half.TOP ? 1 : 0, stepY = 1 - slabY;
        org.bukkit.block.BlockFace f = s.getFacing();
        int q = switch (s.getShape()) {
            case STRAIGHT -> quarters(f);
            case OUTER_LEFT -> quarters(f) & quarters(ccw(f));
            case OUTER_RIGHT -> quarters(f) & quarters(ccw(ccw(ccw(f))));
            case INNER_LEFT -> quarters(f) | quarters(ccw(f));
            case INNER_RIGHT -> quarters(f) | quarters(ccw(ccw(ccw(f))));
        };
        int m = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            m |= bit(x, slabY, z);
            if ((q & (1 << (x | z << 1))) != 0) m |= bit(x, stepY, z);
        }
        return m;
    }

    /** Viertel (Bit x | z<<1) der Blockhaelfte zur Seite f. */
    private static int quarters(org.bukkit.block.BlockFace f) {
        int q = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            boolean in = switch (f) {
                case NORTH -> z == 0;
                case SOUTH -> z == 1;
                case WEST -> x == 0;
                default -> x == 1;
            };
            if (in) q |= 1 << (x | z << 1);
        }
        return q;
    }

    private static org.bukkit.block.BlockFace ccw(org.bukkit.block.BlockFace f) {
        return switch (f) {
            case NORTH -> org.bukkit.block.BlockFace.WEST;
            case WEST -> org.bukkit.block.BlockFace.SOUTH;
            case SOUTH -> org.bukkit.block.BlockFace.EAST;
            default -> org.bukkit.block.BlockFace.NORTH;
        };
    }

    /** Halbe Stufe: d (unten), u (oben), n/s/w/e (hochkant an dieser Seite). */
    static String halfKey(char side) {
        return String.valueOf(Character.toLowerCase(side));
    }

    static String stairsKey(Stairs s) {
        String f = switch (s.getFacing()) {
            case NORTH -> "n";
            case EAST -> "e";
            case SOUTH -> "s";
            default -> "w";
        };
        String h = s.getHalf() == org.bukkit.block.data.Bisected.Half.TOP ? "t" : "b";
        String sh = switch (s.getShape()) {
            case STRAIGHT -> "s";
            case INNER_LEFT -> "il";
            case INNER_RIGHT -> "ir";
            case OUTER_LEFT -> "ol";
            default -> "or";
        };
        return "st_" + f + "_" + h + "_" + sh;
    }

    /** Sieht man die Oberseite nicht (Block darueber)? Dann bei Gras & Co. das Erd-Modell. */
    static Material lookFor(Block b, Material m, boolean topCovered) {
        if (!CustomMaterials.grassLike(m)) return m;
        Material soil = CustomMaterials.soilOf(m);
        return topCovered && has(soil) ? soil : m;
    }

    /**
     * Item-Displays zeichnen ihr Modell um 180 Grad um die Hochachse gedreht -> zurueckdrehen. Dazu die Drehung des
     * Blockzustands wie in Vanilla: Welt = Ry(-y) * Rx(-x) * Modell.
     */
    private static org.joml.Quaternionf rotation(Material m) {
        int[] r = ROTATION.getOrDefault(m, new int[]{0, 0});
        return new org.joml.Quaternionf().rotateY((float) Math.toRadians(-r[1])).rotateX((float) Math.toRadians(-r[0]))
                .rotateY((float) Math.PI);
    }

    /** Redstone- bzw. Kupferlampe: Modelle im Block auf an/aus (und bei Kupfer "bestromt") stellen. */
    static void setLit(Block b, Material mat, boolean on, boolean powered) {
        NamespacedKey lamp = new NamespacedKey("nextlvl", "bh/" + mat.name().toLowerCase(Locale.ROOT));
        for (org.bukkit.entity.Entity en : b.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(b).expand(0.05),
                en -> en instanceof ItemDisplay && en.getScoreboardTags().contains("bauhilfe"))) {
            var l = en.getLocation();
            if (l.getBlockX() != b.getX() || l.getBlockY() != b.getY() || l.getBlockZ() != b.getZ()) continue;
            ItemDisplay d = (ItemDisplay) en;
            ItemStack item = d.getItemStack();
            ItemMeta meta = item.getItemMeta();
            if (meta == null || !lamp.equals(meta.getItemModel())) continue;
            CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
            if (cmd.getStrings().isEmpty()) continue;
            String key = cmd.getStrings().get(0);
            for (String suffix : new String[]{"_an_p", "_an", "_p"}) {
                if (key.endsWith(suffix)) {
                    key = key.substring(0, key.length() - suffix.length());
                    break;
                }
            }
            cmd.setStrings(List.of(key + (on ? "_an" : "") + (powered ? "_p" : "")));
            meta.setCustomModelDataComponent(cmd);
            item.setItemMeta(meta);
            d.setItemStack(item);
            int level = Math.max(1, mat.createBlockData(x -> ((org.bukkit.block.data.Lightable) x).setLit(true)).getLightEmission());
            d.setBrightness(on ? new org.bukkit.entity.Display.Brightness(level, 15) : null);
        }
    }

    /** Item-Display mit dem Modell; nur fuer Spieler mit Paket sichtbar. */
    /** Bit eines Halbwuerfels (x, y, z jeweils 0/1) in einer Form-Maske. */
    static int bit(int x, int y, int z) {
        return 1 << (x | (y << 1) | (z << 2));
    }

    /** Halbwuerfel innerhalb eines Quaders (Blockkoordinaten 0..1, auf Haelften). */
    static int maskOf(float x0, float y0, float z0, float x1, float y1, float z1) {
        int m = 0;
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
            float cx = x * 0.5f + 0.25f, cy = y * 0.5f + 0.25f, cz = z * 0.5f + 0.25f;
            if (cx > x0 && cx < x1 && cy > y0 && cy < y1 && cz > z0 && cz < z1) m |= bit(x, y, z);
        }
        return m;
    }

    /**
     * Wie spawn, aber bei Gras & Co. pro Viertel-Saeule: Erde nur dort, wo die Oberseite verdeckt ist (vom Block
     * darueber oder von einem anderen Teil im selben Block), sonst Gras. Gemischt -> zwei Modelle mit Teilformen.
     * mask: Halbwuerfel dieses Teils; occupied: alle belegten Halbwuerfel im Block (mindestens mask).
     */
    static void spawnShape(Block b, Material m, String key, int mask, int occupied, Consumer<Display> tag) {
        Material soil = CustomMaterials.grassLike(m) ? CustomMaterials.soilOf(m) : null;
        if (soil == null || !has(soil) || mask == 0) {
            spawn(b, m, key, tag);
            return;
        }
        occupied |= mask;
        int soilMask = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            int col = bit(x, 0, z) | bit(x, 1, z);
            if ((mask & col) == 0) continue;
            int top = (occupied & bit(x, 1, z)) != 0 ? 1 : 0;
            boolean covered = (mask & bit(x, top, z)) == 0                       // anderes Teil im Block darueber
                    || top == 1 && CustomMaterials.coveredFromAbove(b, x * 0.5f, 1f, z * 0.5f);
            if (covered) soilMask |= mask & col;
        }
        int grassMask = mask & ~soilMask;
        if (soilMask == 0) spawn(b, m, key, tag);
        else if (grassMask == 0) spawn(b, soil, key, tag);
        else {
            spawn(b, m, String.format("m%02x", grassMask), tag);
            spawn(b, soil, String.format("m%02x", soilMask), tag);
        }
    }

    static ItemDisplay spawn(Block b, Material m, String key, Consumer<Display> tag) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("nextlvl", "bh/" + m.name().toLowerCase(Locale.ROOT)));
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(key));
        meta.setCustomModelDataComponent(cmd);
        item.setItemMeta(meta);
        return b.getWorld().spawn(b.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), rotation(m),
                    new org.joml.Vector3f(1, 1, 1), new org.joml.Quaternionf()));
            d.setPersistent(true);
            d.addScoreboardTag("bauhilfe");
            CustomMaterials.applyGlow(d, m);
            d.getPersistentDataContainer().set(versionKey, org.bukkit.persistence.PersistentDataType.INTEGER, VERSION);
            tag.accept(d);
            Paket.packOnly(d);
        });
    }
}
