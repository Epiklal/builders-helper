package de.bauhilfe;

import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Display;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Alle Bloecke, aus denen es eigene Stufen/Treppen gibt (in Vanilla fehlen sie).
 *
 * WICHTIG: Die Reihenfolge ist gespeichert (Index in Chunks und Items) -> neue Materialien NUR HINTEN anhaengen.
 * Index 0-15 = Wolle in DyeColor-Reihenfolge (kompatibel zu den alten Wollstufen/-treppen).
 */
final class CustomMaterials {

    /** Alle auf diesem Server vorhandenen Materialien (zum Durchgehen). */
    static final List<Material> LIST;
    /** Gespeicherte Nummer -> Material; null, wenn es den Block in dieser Minecraft-Version nicht gibt. */
    private static final List<Material> SLOTS;
    private static final java.util.Map<Material, Integer> INDEX = new java.util.EnumMap<>(Material.class);
    /** Bloecke, die schon eine Vanilla-Stufe haben: hier gibt es nur die Treppe. */
    static final java.util.Set<Material> STAIRS_ONLY = java.util.EnumSet.of(Material.CUT_SANDSTONE, Material.CUT_RED_SANDSTONE, Material.SMOOTH_STONE);
    private static final String[] WOODS = {"OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK"};
    private static final List<DyeColor> COLORS_LONGEST_FIRST;

    static {
        List<Material> l = new ArrayList<>();
        for (DyeColor c : DyeColor.values()) l.add(mat(c.name() + "_WOOL"));           // 0-15
        l.add(Material.TERRACOTTA);                                                                     // 16
        for (DyeColor c : DyeColor.values()) l.add(mat(c.name() + "_TERRACOTTA"));     // 17-32
        for (String w : WOODS) l.add(mat(w + "_LOG"));
        l.add(Material.CRIMSON_STEM);
        l.add(Material.WARPED_STEM);
        for (String w : WOODS) l.add(mat("STRIPPED_" + w + "_LOG"));
        l.add(Material.STRIPPED_CRIMSON_STEM);
        l.add(Material.STRIPPED_WARPED_STEM);
        for (String w : WOODS) l.add(mat(w + "_WOOD"));
        l.add(Material.CRIMSON_HYPHAE);
        l.add(Material.WARPED_HYPHAE);
        for (String w : WOODS) l.add(mat("STRIPPED_" + w + "_WOOD"));
        l.add(Material.STRIPPED_CRIMSON_HYPHAE);
        l.add(Material.STRIPPED_WARPED_HYPHAE);
        l.add(Material.GLOWSTONE);
        l.add(Material.SEA_LANTERN);
        l.add(Material.SHROOMLIGHT);
        l.add(Material.OCHRE_FROGLIGHT);
        l.add(Material.VERDANT_FROGLIGHT);
        l.add(Material.PEARLESCENT_FROGLIGHT);
        for (DyeColor c : DyeColor.values()) l.add(mat(c.name() + "_CONCRETE"));
        // ab hier: Version 2 (Minecraft 26.3) - alle uebrigen vollen Bloecke ohne Vanilla-Stufe
        for (String n : new String[]{
                "GRASS_BLOCK", "DIRT", "COARSE_DIRT", "PODZOL", "SAND", "SUSPICIOUS_SAND",
                "RED_SAND", "GRAVEL", "SUSPICIOUS_GRAVEL", "GOLD_ORE", "DEEPSLATE_GOLD_ORE", "IRON_ORE",
                "DEEPSLATE_IRON_ORE", "COAL_ORE", "DEEPSLATE_COAL_ORE", "NETHER_GOLD_ORE", "POPLAR_LOG", "MANGROVE_ROOTS",
                "MUDDY_MANGROVE_ROOTS", "BAMBOO_BLOCK", "STRIPPED_POPLAR_LOG", "STRIPPED_BAMBOO_BLOCK", "POPLAR_WOOD", "STRIPPED_POPLAR_WOOD",
                "OAK_LEAVES", "SPRUCE_LEAVES", "BIRCH_LEAVES", "JUNGLE_LEAVES", "ACACIA_LEAVES", "CHERRY_LEAVES",
                "DARK_OAK_LEAVES", "PALE_OAK_LEAVES", "MANGROVE_LEAVES", "RED_POPLAR_LEAVES", "ORANGE_POPLAR_LEAVES", "YELLOW_POPLAR_LEAVES",
                "AZALEA_LEAVES", "FLOWERING_AZALEA_LEAVES", "SPONGE", "WET_SPONGE", "GLASS", "LAPIS_ORE",
                "DEEPSLATE_LAPIS_ORE", "LAPIS_BLOCK", "DISPENSER", "CHISELED_SANDSTONE", "NOTE_BLOCK", "STICKY_PISTON",
                "PISTON", "GOLD_BLOCK", "IRON_BLOCK", "TNT", "BOOKSHELF", "CHISELED_BOOKSHELF",
                "OBSIDIAN", "SPAWNER", "CREAKING_HEART", "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE", "DIAMOND_BLOCK",
                "CRAFTING_TABLE", "FURNACE", "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE", "ICE", "SNOW_BLOCK",
                "CLAY", "JUKEBOX", "NETHERRACK", "SOUL_SOIL", "BASALT", "POLISHED_BASALT",
                "CARVED_PUMPKIN", "JACK_O_LANTERN", "WHITE_STAINED_GLASS", "ORANGE_STAINED_GLASS", "MAGENTA_STAINED_GLASS", "LIGHT_BLUE_STAINED_GLASS",
                "YELLOW_STAINED_GLASS", "LIME_STAINED_GLASS", "PINK_STAINED_GLASS", "GRAY_STAINED_GLASS", "LIGHT_GRAY_STAINED_GLASS", "CYAN_STAINED_GLASS",
                "PURPLE_STAINED_GLASS", "BLUE_STAINED_GLASS", "BROWN_STAINED_GLASS", "GREEN_STAINED_GLASS", "RED_STAINED_GLASS", "BLACK_STAINED_GLASS",
                "CRACKED_STONE_BRICKS", "CHISELED_STONE_BRICKS", "PACKED_MUD", "BROWN_MUSHROOM_BLOCK", "RED_MUSHROOM_BLOCK", "MUSHROOM_STEM",
                "PUMPKIN", "MELON", "MYCELIUM", "RESIN_BLOCK", "CHISELED_RESIN_BRICKS", "END_STONE",
                "REDSTONE_LAMP", "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE", "EMERALD_BLOCK", "BEACON", "REDSTONE_BLOCK",
                "NETHER_QUARTZ_ORE", "CHISELED_QUARTZ_BLOCK", "QUARTZ_PILLAR", "DROPPER", "SLIME_BLOCK", "HAY_BLOCK",
                "COAL_BLOCK", "PACKED_ICE", "CHISELED_RED_SANDSTONE", "CHORUS_FLOWER", "PURPUR_PILLAR", "MAGMA_BLOCK",
                "NETHER_WART_BLOCK", "BONE_BLOCK", "OBSERVER", "SHULKER_BOX", "WHITE_SHULKER_BOX", "ORANGE_SHULKER_BOX",
                "MAGENTA_SHULKER_BOX", "LIGHT_BLUE_SHULKER_BOX", "YELLOW_SHULKER_BOX", "LIME_SHULKER_BOX", "PINK_SHULKER_BOX", "GRAY_SHULKER_BOX",
                "LIGHT_GRAY_SHULKER_BOX", "CYAN_SHULKER_BOX", "PURPLE_SHULKER_BOX", "BLUE_SHULKER_BOX", "BROWN_SHULKER_BOX", "GREEN_SHULKER_BOX",
                "RED_SHULKER_BOX", "BLACK_SHULKER_BOX", "WHITE_GLAZED_TERRACOTTA", "ORANGE_GLAZED_TERRACOTTA", "MAGENTA_GLAZED_TERRACOTTA", "LIGHT_BLUE_GLAZED_TERRACOTTA",
                "YELLOW_GLAZED_TERRACOTTA", "LIME_GLAZED_TERRACOTTA", "PINK_GLAZED_TERRACOTTA", "GRAY_GLAZED_TERRACOTTA", "LIGHT_GRAY_GLAZED_TERRACOTTA", "CYAN_GLAZED_TERRACOTTA",
                "PURPLE_GLAZED_TERRACOTTA", "BLUE_GLAZED_TERRACOTTA", "BROWN_GLAZED_TERRACOTTA", "GREEN_GLAZED_TERRACOTTA", "RED_GLAZED_TERRACOTTA", "BLACK_GLAZED_TERRACOTTA",
                "WHITE_CONCRETE_POWDER", "ORANGE_CONCRETE_POWDER", "MAGENTA_CONCRETE_POWDER", "LIGHT_BLUE_CONCRETE_POWDER", "YELLOW_CONCRETE_POWDER", "LIME_CONCRETE_POWDER",
                "PINK_CONCRETE_POWDER", "GRAY_CONCRETE_POWDER", "LIGHT_GRAY_CONCRETE_POWDER", "CYAN_CONCRETE_POWDER", "PURPLE_CONCRETE_POWDER", "BLUE_CONCRETE_POWDER",
                "BROWN_CONCRETE_POWDER", "GREEN_CONCRETE_POWDER", "RED_CONCRETE_POWDER", "BLACK_CONCRETE_POWDER", "DRIED_KELP_BLOCK", "DEAD_TUBE_CORAL_BLOCK",
                "DEAD_BRAIN_CORAL_BLOCK", "DEAD_BUBBLE_CORAL_BLOCK", "DEAD_FIRE_CORAL_BLOCK", "DEAD_HORN_CORAL_BLOCK", "TUBE_CORAL_BLOCK", "BRAIN_CORAL_BLOCK",
                "BUBBLE_CORAL_BLOCK", "FIRE_CORAL_BLOCK", "HORN_CORAL_BLOCK", "BLUE_ICE", "LOOM", "BARREL",
                "SMOKER", "BLAST_FURNACE", "CARTOGRAPHY_TABLE", "FLETCHING_TABLE", "SMITHING_TABLE", "WARPED_NYLIUM",
                "WARPED_WART_BLOCK", "CRIMSON_NYLIUM", "TARGET", "BEE_NEST", "BEEHIVE", "HONEYCOMB_BLOCK",
                "NETHERITE_BLOCK", "ANCIENT_DEBRIS", "CRYING_OBSIDIAN", "RESPAWN_ANCHOR", "LODESTONE", "CRACKED_POLISHED_BLACKSTONE_BRICKS",
                "CHISELED_POLISHED_BLACKSTONE", "GILDED_BLACKSTONE", "CHISELED_NETHER_BRICKS", "CRACKED_NETHER_BRICKS", "QUARTZ_BRICKS", "AMETHYST_BLOCK",
                "BUDDING_AMETHYST", "CHISELED_TUFF", "CHISELED_TUFF_BRICKS", "POTENT_SULFUR", "CHISELED_SULFUR", "CHISELED_CINNABAR",
                "CALCITE", "TINTED_GLASS", "SCULK", "SCULK_CATALYST", "COPPER_BLOCK", "EXPOSED_COPPER",
                "WEATHERED_COPPER", "OXIDIZED_COPPER", "WAXED_COPPER_BLOCK", "WAXED_EXPOSED_COPPER", "WAXED_WEATHERED_COPPER", "WAXED_OXIDIZED_COPPER",
                "COPPER_ORE", "DEEPSLATE_COPPER_ORE", "CHISELED_COPPER", "EXPOSED_CHISELED_COPPER", "WEATHERED_CHISELED_COPPER", "OXIDIZED_CHISELED_COPPER",
                "WAXED_CHISELED_COPPER", "WAXED_EXPOSED_CHISELED_COPPER", "WAXED_WEATHERED_CHISELED_COPPER", "WAXED_OXIDIZED_CHISELED_COPPER", "COPPER_GRATE", "EXPOSED_COPPER_GRATE",
                "WEATHERED_COPPER_GRATE", "OXIDIZED_COPPER_GRATE", "WAXED_COPPER_GRATE", "WAXED_EXPOSED_COPPER_GRATE", "WAXED_WEATHERED_COPPER_GRATE", "WAXED_OXIDIZED_COPPER_GRATE",
                "COPPER_BULB", "EXPOSED_COPPER_BULB", "WEATHERED_COPPER_BULB", "OXIDIZED_COPPER_BULB", "WAXED_COPPER_BULB", "WAXED_EXPOSED_COPPER_BULB",
                "WAXED_WEATHERED_COPPER_BULB", "WAXED_OXIDIZED_COPPER_BULB", "DRIPSTONE_BLOCK", "MOSS_BLOCK", "ROOTED_DIRT", "DEEPSLATE",
                "CHISELED_DEEPSLATE", "CRACKED_DEEPSLATE_BRICKS", "CRACKED_DEEPSLATE_TILES", "SMOOTH_BASALT", "RAW_IRON_BLOCK", "RAW_COPPER_BLOCK",
                "RAW_GOLD_BLOCK", "REINFORCED_DEEPSLATE", "CRAFTER", "TRIAL_SPAWNER", "VAULT", "PALE_MOSS_BLOCK"
        }) l.add(mat(n));
        // nur Treppen (Stufe gibt es in Vanilla, Treppe nicht)
        for (String n : new String[]{"CUT_SANDSTONE", "CUT_RED_SANDSTONE", "SMOOTH_STONE"}) l.add(mat(n));
        // Version 3: Seelensand, Schlamm
        for (String n : new String[]{"SOUL_SAND", "MUD"}) l.add(mat(n));
        // Version 4: Honig
        for (String n : new String[]{"HONEY_BLOCK"}) l.add(mat(n));
        // -> neue Materialien hier hinten anhaengen
        // Auf aelteren Minecraft-Versionen fehlen manche Bloecke: Platz bleibt frei (null), damit die
        // gespeicherten Nummern auf allen Versionen gleich bleiben.
        SLOTS = Collections.unmodifiableList(new ArrayList<>(l));
        List<Material> present = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i) == null) continue;
            present.add(l.get(i));
            INDEX.put(l.get(i), i);
        }
        LIST = Collections.unmodifiableList(present);

        List<DyeColor> cs = new ArrayList<>(List.of(DyeColor.values()));
        cs.sort(Comparator.comparingInt((DyeColor c) -> c.name().length()).reversed());
        COLORS_LONGEST_FIRST = cs;
    }

    private CustomMaterials() {
    }

    /** Material nach Namen; null, wenn es den Block in dieser Minecraft-Version nicht gibt. */
    private static Material mat(String name) {
        return Material.getMaterial(name);
    }

    static int indexOf(Material m) {
        return INDEX.getOrDefault(m, -1);
    }

    static boolean contains(Material m) {
        return m != null && INDEX.containsKey(m);
    }

    /** Gibt es dafuer eine Plugin-Stufe? (Bei Wolle/Beton ab 26.3 ist es die echte Stufe.) */
    static boolean hasSlab(Material m) {
        return contains(m) && !STAIRS_ONLY.contains(m);
    }

    static Material get(int index) {
        return index >= 0 && index < SLOTS.size() ? SLOTS.get(index) : null;
    }

    /**
     * Echte Woll- oder Beton-Stufe/-Treppe aus Minecraft 26.3 (z.B. RED_WOOL_SLAB, RED_CONCRETE_STAIRS)
     * -> passende Wolle/Beton, sonst null. Diese Bloecke bekommen eine Huelle fuer alte Clients.
     * (Name historisch - frueher nur Wolle.)
     */
    static Material vanillaWool(Material type, boolean stairs) {
        if (type == null) return null;
        String n = type.name();
        String suffix = stairs ? "_STAIRS" : "_SLAB";
        if (!n.endsWith(suffix)) return null;
        Material base = Material.getMaterial(n.substring(0, n.length() - suffix.length()));
        return base != null && contains(base) && isNew263(base) ? base : null;
    }

    static boolean isConcrete(Material m) {
        return m.name().endsWith("_CONCRETE");
    }

    /** Wolle und Beton: deren Stufen/Treppen gibt es erst ab 26.3 auch in Vanilla. */
    private static boolean isNew263(Material m) {
        return isWool(m) || isConcrete(m);
    }

    static boolean isWool(Material m) {
        return m.name().endsWith("_WOOL");
    }

    static DyeColor colorOf(Material m) {
        for (DyeColor c : COLORS_LONGEST_FIRST) {
            if (m.name().startsWith(c.name() + "_")) return c;
        }
        return null;
    }

    /** Holzart (OAK, CRIMSON, ...) bei Staemmen/Holz, sonst null. */
    private static String woodOf(Material m) {
        String n = m.name().replace("STRIPPED_", "");
        for (String suffix : new String[]{"_LOG", "_WOOD", "_STEM", "_HYPHAE"}) {
            if (n.endsWith(suffix)) return n.substring(0, n.length() - suffix.length());
        }
        return null;
    }

    /**
     * Unsichtbare Basis-Stufe (Kollision, Form). Holz passend zur Farbe/Holzart (Abbau-Partikel kommen von ihr).
     * Das Abbautempo wird ohnehin auf das echte Material umgerechnet (siehe WoolMining).
     */
    /**
     * Unsichtbare Basis (mit Paket): durchsichtige Materialien und alle mit Modell im Paket. Das Modell liegt dann
     * buendig auf der Blockgrenze; bei einer sichtbaren Basis muesste es ueberstehen und flackert an den Fugen.
     */
    static boolean hiddenBase(Material m) {
        return seeThrough(m) || PackModels.has(m);
    }

    static Material baseSlab(Material m) {
        Material v = vanillaSlab(m);
        if (v != null) return v;
        return hiddenBase(m) ? HIDDEN_SLAB : legacyBaseSlab(m);
    }

    static Material baseStairs(Material m) {
        Material v = vanillaStairs(m);
        if (v != null) return v;
        return hiddenBase(m) ? HIDDEN_STAIRS : legacyBaseStairs(m);
    }

    // ------------------------------------------------------------------ Durchsichtige Materialien

    /**
     * Basis unter durchsichtigen Stufen/Treppen. Das BauHilfe-Texturpaket macht beide unsichtbar.
     * Echte Bloecke davon stellt HiddenBases auf gleich aussehende um (Eichenstufe, oxidierte Kupfertreppe).
     */
    static final Material HIDDEN_SLAB = Material.PETRIFIED_OAK_SLAB;
    static final Material HIDDEN_STAIRS = Material.WAXED_OXIDIZED_CUT_COPPER_STAIRS;

    /** Durch diese Materialien sieht man durch: ohne unsichtbare Basis saehe man das Holz darunter. */
    static boolean seeThrough(Material m) {
        if (m == null || !contains(m) || isNew263(m)) return false;
        String n = m.name();
        return isGlass(m) || n.endsWith("_LEAVES") || n.contains("COPPER_GRATE")
                || m == Material.ICE || m == Material.SLIME_BLOCK || m == Material.SPAWNER
                || m == Material.TRIAL_SPAWNER || m == Material.VAULT || m == Material.BEACON
                || m == Material.MANGROVE_ROOTS || m == Material.CHORUS_FLOWER;
    }

    static boolean isGlass(Material m) {
        return m != null && m.name().endsWith("GLASS");
    }

    /**
     * Was Spieler OHNE Texturpaket sehen: Glas -> Beton in Glasfarbe (statt Glas, damit kein Holz durchscheint).
     * Andere durchsichtige Materialien -> null (Material fuer alle, darin ein Kern in der frueheren Holzfarbe).
     */
    static Material noPackLook(Material m) {
        if (!isGlass(m)) return null;
        if (m == Material.GLASS) return Material.WHITE_CONCRETE;
        if (m == Material.TINTED_GLASS) return Material.GRAY_CONCRETE;
        DyeColor c = colorOf(m);
        return c == null ? Material.WHITE_CONCRETE : Material.valueOf(c.name() + "_CONCRETE");
    }

    /** Kern fuer Spieler ohne Paket bei durchsichtigen Nicht-Glas-Materialien: Bretter der frueheren Basis. */
    static Material noPackCore(Material m) {
        Material planks = Material.getMaterial(legacyBaseSlab(m).name().replace("_SLAB", "_PLANKS"));
        return planks != null ? planks : Material.BIRCH_PLANKS;
    }

    /** Echte Woll-/Beton-Stufe ab 26.3 (z.B. RED_WOOL_SLAB), sonst null (aeltere Server, andere Materialien). */
    static Material vanillaSlab(Material m) {
        return isNew263(m) ? Material.getMaterial(m.name() + "_SLAB") : null;
    }

    static Material vanillaStairs(Material m) {
        return isNew263(m) ? Material.getMaterial(m.name() + "_STAIRS") : null;
    }

    /** true = Basis ist der echte Vanilla-Block; die Woll-Huelle ist dann nur fuer alte Clients (OldClients). */
    static boolean vanillaBase(Material m) {
        return vanillaSlab(m) != null;
    }

    /** Fruehere Holz-Basis (vor 26.3 auch fuer Wolle). Alte Clients sehen sie per ViaBackwards-Zuordnung weiterhin. */
    static Material legacyBaseStairs(Material m) {
        return Material.valueOf(legacyBaseSlab(m).name().replace("_SLAB", "_STAIRS"));
    }

    static Material legacyBaseSlab(Material m) {
        String wood = woodOf(m);
        if (wood != null) {
            Material s = Material.matchMaterial(wood + "_SLAB");
            if (s != null) return s;
        }
        DyeColor c = colorOf(m);
        if (c != null) return WoolSlabs.base(c);
        if (m == Material.TERRACOTTA) return Material.SPRUCE_SLAB;
        if (m == Material.SEA_LANTERN || m == Material.PEARLESCENT_FROGLIGHT) return Material.PALE_OAK_SLAB;
        if (m == Material.VERDANT_FROGLIGHT) return Material.BAMBOO_SLAB;
        return Material.BIRCH_SLAB; // Leuchtstein, Pilzlicht, Ockerfroschlicht
    }

    /** Name im Spiel, in der Sprache des Spielers (z.B. "Terrakotta-Stufe"). Wolle wie bisher "Weiße Wollstufe". */
    static Component name(Material m, boolean stairs) {
        if (isWool(m)) {
            DyeColor c = colorOf(m);
            return Lang.tr(stairs ? "item.wool_stairs" : "item.wool_slab", Lang.tr("color." + c.name().toLowerCase(Locale.ROOT)));
        }
        return Lang.tr(stairs ? "item.stairs" : "item.slab", Component.translatable(m.translationKey()));
    }

    static String id(Material m) {
        return m.name().toLowerCase(Locale.ROOT);
    }

    static Material byId(String id) {
        Material m = Material.matchMaterial(id);
        return contains(m) ? m : null;
    }

    // ------------------------------------------------------------------ Licht

    static int lightOf(Material m) {
        BlockData d = m.createBlockData();
        return d.getLightEmission();
    }

    /** Leuchtende Materialien: Display immer hell darstellen. */
    static void applyGlow(Display d, Material m) {
        if (lightOf(m) > 0) d.setBrightness(new Display.Brightness(15, 15));
    }

    /**
     * Stufen/Treppen koennen selbst kein Licht abgeben -> unsichtbaren Lichtblock in die freie Zelle
     * daneben setzen (ueber der Stufe, bei oberen Stufen darunter).
     */
    static void placeLight(Block block, Material m, boolean below) {
        int level = lightOf(m);
        if (level <= 0) return;
        Block cell = block.getRelative(0, below ? -1 : 1, 0);
        if (!cell.getType().isAir()) return;
        BlockData light = Material.LIGHT.createBlockData();
        if (light instanceof Levelled lv) lv.setLevel(Math.min(level, lv.getMaximumLevel()));
        cell.setBlockData(light, false);
    }

    static void removeLight(Block block, Material m, boolean below) {
        if (lightOf(m) <= 0 && !RedstoneLamps.isLamp(m)) return;
        Block cell = block.getRelative(0, below ? -1 : 1, 0);
        if (cell.getType() == Material.LIGHT) cell.setType(Material.AIR, false);
    }

    /**
     * Macht ein Rechtsklick mit einer Stufe/Treppe in der Hand etwas mit diesem Block (Truhe, Tuer, Hebel ...)?
     * isInteractable() zaehlt auch Bloecke mit, die nur auf ein bestimmtes Item reagieren (Zaun: Leine, TNT:
     * Feuerzeug, Kuerbis: Schere ...). An die setzt Vanilla andere Bloecke ganz normal an.
     */
    static boolean usesClick(Material m) {
        if (!m.isInteractable()) return false;
        return switch (m) {
            case TNT, PUMPKIN, REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, BEEHIVE, BEE_NEST, CAMPFIRE, SOUL_CAMPFIRE,
                 IRON_DOOR, IRON_TRAPDOOR -> false;
            default -> !Tag.FENCES.isTagged(m) && !Tag.CANDLES.isTagged(m);
        };
    }

    static Location center(Block b) {
        return b.getLocation().add(0.5, 0.5, 0.5);
    }

    /**
     * Quader (Blockkoordinaten 0..1, Vielfache von 0,5) aus halben Wuerfeln zeichnen: so bleibt die Textur
     * ueberall gleichmaessig statt in eine Richtung gestaucht. Aussenflaechen minimal groesser,
     * innen buendig, damit nichts flackert.
     */
    /** Ein einziges Block-Display ueber den ganzen Kasten (Textur gestaucht), Aussenflaechen e groesser. */
    static void spawnBox(org.bukkit.block.Block b, BlockData look, Material glow, float x0, float y0, float z0,
                         float x1, float y1, float z1, java.util.function.Consumer<org.bukkit.entity.BlockDisplay> tag) {
        spawnBox(b, look, glow, x0, y0, z0, x1, y1, z1, 0.005f, tag);
    }

    static void spawnBox(org.bukkit.block.Block b, BlockData look, Material glow, float x0, float y0, float z0,
                         float x1, float y1, float z1, float e, java.util.function.Consumer<org.bukkit.entity.BlockDisplay> tag) {
        org.joml.Matrix4f m = new org.joml.Matrix4f().translate(x0 - e, y0 - e, z0 - e)
                .scale(x1 - x0 + 2 * e, y1 - y0 + 2 * e, z1 - z0 + 2 * e);
        b.getWorld().spawn(b.getLocation(), org.bukkit.entity.BlockDisplay.class, d -> {
            d.setBlock(look);
            d.setTransformationMatrix(m);
            d.setPersistent(true);
            d.addScoreboardTag("bauhilfe");
            if (glow != null) applyGlow(d, glow);
            tag.accept(d);
        });
    }

    static void spawnCubes(org.bukkit.block.Block b, BlockData look, Material glow, float x0, float y0, float z0,
                           float x1, float y1, float z1, java.util.function.Consumer<org.bukkit.entity.BlockDisplay> tag) {
        spawnCubes(b, look, glow, x0, y0, z0, x1, y1, z1, null, tag);
    }

    // ------------------------------------------------------------------ Gras: verdeckte Teile als Erde

    /** Bloecke mit eigener Oberseite (Gras-Streifen an den Seiten): verdeckte Teile zeigen den Boden darunter. */
    static boolean grassLike(Material m) {
        return m == Material.GRASS_BLOCK || m == Material.PODZOL || m == Material.MYCELIUM
                || m == Material.CRIMSON_NYLIUM || m == Material.WARPED_NYLIUM;
    }

    /** Boden unter der Gras-Schicht: Erde, bei Nyzel Netherrack. */
    static Material soilOf(Material m) {
        return m == Material.CRIMSON_NYLIUM || m == Material.WARPED_NYLIUM ? Material.NETHERRACK : Material.DIRT;
    }

    /** Wird die Oberseite eines halben Wuerfels (x/z-Ecke cx,cz, Oberkante top) vom Block darueber verdeckt? */
    static boolean coveredFromAbove(Block b, float cx, float top, float cz) {
        if (top < 0.999f) return false;
        Block above = b.getRelative(0, 1, 0);
        Material t = above.getType();
        if (t.isAir()) return false;
        int ix = cx >= 0.49f ? 1 : 0, iz = cz >= 0.49f ? 1 : 0;
        BauHilfePlugin plugin = BauHilfePlugin.instance;
        if (t == Material.BARRIER) {
            // Zelle oder Hochkant-Treppe: deren echte Form zaehlt, nicht die volle Barriere
            SlabCells cells = SlabCells.instance();
            if (cells != null && !cells.halves(above).isEmpty()) {
                Material m = cells.materialAt(above, ix, 0, iz);
                return m != null && !lightThrough(m);
            }
            VerticalStairs vs = plugin == null ? null : plugin.verticalStairs();
            int rot = vs == null ? -1 : vs.rotationAt(above);
            if (rot >= 0) {
                int mx = rot == 1 || rot == 2 ? 1 : 0, mz = rot == 0 || rot == 1 ? 1 : 0;
                return !(ix == mx && iz == mz) && !lightThrough(vs.trackedType(above));
            }
            return false; // echte Barriere: Licht geht durch, Gras bleibt (wie Vanilla)
        }
        if (plugin != null && plugin.woolSlabs() != null) {
            WoolSlabs.Slot slot = plugin.woolSlabs().slotAt(above);
            if (slot != null) return !slot.top() && !lightThrough(slot.mat());
        }
        if (plugin != null && plugin.woolStairs() != null) {
            Material m = plugin.woolStairs().materialAt(above);
            if (m != null && lightThrough(m)) return false;
        }
        if (lightThrough(t)) return false;
        if (t.isOccluding()) return true;
        double px = cx + 0.25, pz = cz + 0.25;
        for (org.bukkit.util.BoundingBox box : above.getCollisionShape().getBoundingBoxes()) {
            boolean abs = box.getMaxX() > 1.001 || box.getMaxY() > 1.001 || box.getMaxZ() > 1.001
                    || box.getMinX() < -0.001 || box.getMinY() < -0.001 || box.getMinZ() < -0.001;
            double ox = abs ? above.getX() : 0, oy = abs ? above.getY() : 0, oz = abs ? above.getZ() : 0;
            if (box.getMinY() - oy < 0.001 && box.getMinX() - ox <= px && px <= box.getMaxX() - ox
                    && box.getMinZ() - oz <= pz && pz <= box.getMaxZ() - oz) return true;
        }
        return false;
    }

    /** Laesst Licht durch wie in Vanilla (Glas, Laub, Eis ...): Gras darunter bleibt Gras. */
    static boolean lightThrough(Material m) {
        if (m == null) return false;
        String n = m.name();
        if (m == Material.TINTED_GLASS) return false;
        return n.endsWith("GLASS") || n.endsWith("GLASS_PANE") || n.endsWith("_LEAVES") || n.contains("GLASS_SLAB")
                || n.contains("GLASS_STAIRS") || n.contains("COPPER_GRATE") || m == Material.ICE
                || m == Material.FROSTED_ICE || m == Material.SLIME_BLOCK || m == Material.HONEY_BLOCK
                || m == Material.BEACON || m == Material.SPAWNER || m == Material.TRIAL_SPAWNER
                || m == Material.MANGROVE_ROOTS || m == Material.CHORUS_FLOWER || m == Material.BARRIER;
    }

    /** Aussehen eines halben Wuerfels: bei Gras & Co. Erde, wenn seine Oberseite verdeckt ist. */
    static BlockData cubeLook(Block b, BlockData look, float cx, float top, float cz, boolean coveredInside) {
        if (!grassLike(look.getMaterial())) return look;
        if (coveredInside || coveredFromAbove(b, cx, top, cz)) return soilOf(look.getMaterial()).createBlockData();
        return look;
    }

    /**
     * Wie oben, mit Test, ob ein halber Wuerfel von einem anderen Teil desselben Blocks verdeckt ist
     * (Parameter: x-Ecke, Oberkante, z-Ecke; null = nur innerhalb dieses Quaders pruefen).
     */
    static void spawnCubes(org.bukkit.block.Block b, BlockData look, Material glow, float x0, float y0, float z0,
                           float x1, float y1, float z1, CoverTest covered,
                           java.util.function.Consumer<org.bukkit.entity.BlockDisplay> tag) {
        spawnCubes(b, look, glow, x0, y0, z0, x1, y1, z1, covered, 0.005f, tag);
    }

    /** e = wie weit die Aussenflaechen ueber die echte Form hinausragen (Kern ohne Paket: weniger als die Huelle). */
    static void spawnCubes(org.bukkit.block.Block b, BlockData look, Material glow, float x0, float y0, float z0,
                           float x1, float y1, float z1, CoverTest covered, float e,
                           java.util.function.Consumer<org.bukkit.entity.BlockDisplay> tag) {
        for (float cx = x0; cx < x1 - 0.01f; cx += 0.5f) {
            for (float cy = y0; cy < y1 - 0.01f; cy += 0.5f) {
                for (float cz = z0; cz < z1 - 0.01f; cz += 0.5f) {
                    // Aussenflaechen des ganzen Quaders minimal groesser (verdecken die echte Stufe/Treppe darunter,
                    // sonst flackert z.B. deren Oberseite bei y=0,5 durch), Flaechen zwischen den Wuerfeln buendig
                    float ax = cx <= x0 + 0.001f ? cx - e : cx;
                    float ay = cy <= y0 + 0.001f ? cy - e : cy;
                    float az = cz <= z0 + 0.001f ? cz - e : cz;
                    float bx = cx + 0.5f >= x1 - 0.001f ? cx + 0.5f + e : cx + 0.5f;
                    float by = cy + 0.5f >= y1 - 0.001f ? cy + 0.5f + e : cy + 0.5f;
                    float bz = cz + 0.5f >= z1 - 0.001f ? cz + 0.5f + e : cz + 0.5f;
                    org.joml.Matrix4f m = new org.joml.Matrix4f().translate(ax, ay, az).scale(bx - ax, by - ay, bz - az);
                    float top = cy + 0.5f;
                    boolean inside = top < y1 - 0.001f || (covered != null && covered.test(cx, top, cz));
                    BlockData cube = cubeLook(b, look, cx, top, cz, inside);
                    b.getWorld().spawn(b.getLocation(), org.bukkit.entity.BlockDisplay.class, d -> {
                        d.setBlock(cube);
                        d.setTransformationMatrix(m);
                        d.setPersistent(true);
                        d.addScoreboardTag("bauhilfe");
                        if (glow != null) applyGlow(d, glow);
                        tag.accept(d);
                    });
                }
            }
        }
    }

    @FunctionalInterface
    interface CoverTest {
        boolean test(float cx, float top, float cz);
    }

    /** Liegt der Punkt knapp ueber (cx+0,25 | top | cz+0,25) in einem der Quader (je x0,y0,z0,x1,y1,z1)? */
    static boolean insideAny(java.util.List<float[]> boxes, float cx, float top, float cz) {
        float px = cx + 0.25f, py = top + 0.01f, pz = cz + 0.25f;
        for (float[] q : boxes) {
            if (q[0] <= px && px <= q[3] && q[1] <= py && py <= q[4] && q[2] <= pz && pz <= q[5]) return true;
        }
        return false;
    }
}
