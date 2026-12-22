package org.bukkit.craftbukkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

/**
 * Rezepte der Shim. Sie liegen ausserhalb des Datapacks und werden bei jedem
 * RecipeManager.finalizeRecipeLoading (Start, /reload) in die RecipeMap gemischt.
 */
public final class CraftRecipes {
    private final MinecraftServer server;
    private final Map<ResourceKey<net.minecraft.world.item.crafting.Recipe<?>>, RecipeHolder<?>> custom = new LinkedHashMap<>();
    private boolean dirty;

    CraftRecipes(MinecraftServer server) { this.server = server; }

    /** Fuer den Mixin: aktuelle eigene Rezepte. */
    public static Map<ResourceKey<net.minecraft.world.item.crafting.Recipe<?>>, RecipeHolder<?>> current() {
        CraftServer s = CraftServer.getOrNull();
        return s == null ? Map.of() : s.recipes.custom;
    }

    boolean add(Recipe r) {
        RecipeHolder<?> h = convert(r);
        if (h == null) return false;
        if (custom.containsKey(h.id())) return false;
        custom.put(h.id(), h);
        dirty = true;
        return true;
    }

    boolean remove(NamespacedKey key) {
        boolean removed = custom.remove(ResourceKey.create(Registries.RECIPE, key.toIdentifier())) != null;
        if (removed) dirty = true;
        return removed;
    }

    /** Vanilla-Rezepte plus die eigenen; fuer RecipeManager.finalizeRecipeLoading. */
    public static net.minecraft.world.item.crafting.RecipeMap merge(net.minecraft.world.item.crafting.RecipeMap vanilla) {
        Map<ResourceKey<net.minecraft.world.item.crafting.Recipe<?>>, RecipeHolder<?>> own = current();
        com.google.common.collect.ImmutableMultimap.Builder<net.minecraft.world.item.crafting.RecipeType<?>, RecipeHolder<?>> byType =
                com.google.common.collect.ImmutableMultimap.builder();
        // Wie CraftBukkit (putAndMoveToFirst): Plugin-Rezepte zuerst, sie gewinnen bei gleichem Muster.
        Map<ResourceKey<net.minecraft.world.item.crafting.Recipe<?>>, RecipeHolder<?>> byKey = new LinkedHashMap<>(own);
        boolean hadOwn = false;
        for (RecipeHolder<?> h : vanilla.values()) {
            if (h.value() instanceof Shaped || h.value() instanceof Shapeless) {
                hadOwn = true;
                continue;
            }
            if (own.containsKey(h.id())) continue;
            byKey.put(h.id(), h);
        }
        if (own.isEmpty() && !hadOwn) return vanilla;
        for (RecipeHolder<?> h : byKey.values()) byType.put(h.value().getType(), h);
        return de.bauhilfe.mod.mixin.access.RecipeMapInvoker.bauhilfe$create(byType.build(), com.google.common.collect.ImmutableMap.copyOf(byKey));
    }

    /** Aenderungen in den RecipeManager uebernehmen (einmal je Tick, nicht je Rezept). */
    public void flush() {
        if (!dirty) return;
        dirty = false;
        server.getRecipeManager().finalizeRecipeLoading(server.getWorldData().enabledFeatures());
    }

    // ------------------------------------------------------------------ Umwandlung

    private static ItemStackTemplate result(ItemStack s) { return ItemStackTemplate.fromNonEmptyStack(s.handle()); }

    private static Ingredient ingredient(RecipeChoice c) {
        if (c instanceof RecipeChoice.MaterialChoice m) {
            return Ingredient.of(m.getChoices().stream().map(Material::item));
        }
        if (c instanceof RecipeChoice.ExactChoice e) {
            return Ingredient.of(e.getChoices().stream().map(s -> s.handle().getItem()));
        }
        throw new IllegalArgumentException("Unsupported choice " + c);
    }

    private static List<RecipeChoice.ExactChoice> exacts(java.util.Collection<RecipeChoice> cs) {
        List<RecipeChoice.ExactChoice> out = new ArrayList<>();
        for (RecipeChoice c : cs) if (c instanceof RecipeChoice.ExactChoice e) out.add(e);
        return out;
    }

    /** Exakte Zutaten: Jedes Teil im Raster mit demselben Item-Typ wie eine exakte Zutat muss ihr genau gleichen. */
    static boolean exactOk(CraftingInput in, List<RecipeChoice.ExactChoice> exacts) {
        if (exacts.isEmpty()) return true;
        for (int i = 0; i < in.size(); i++) {
            net.minecraft.world.item.ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            boolean typeIsExact = false;
            boolean matched = false;
            for (RecipeChoice.ExactChoice e : exacts) {
                for (ItemStack c : e.getChoices()) {
                    if (c.handle().getItem() != s.getItem()) continue;
                    typeIsExact = true;
                    if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(c.handle(), s)) matched = true;
                }
            }
            if (typeIsExact && !matched) return false;
        }
        return true;
    }

    private static RecipeHolder<?> convert(Recipe r) {
        if (!(r instanceof CraftingRecipe cr)) return null;
        ResourceKey<net.minecraft.world.item.crafting.Recipe<?>> id = ResourceKey.create(Registries.RECIPE, cr.getKey().toIdentifier());
        var common = new net.minecraft.world.item.crafting.Recipe.CommonInfo(true);
        var book = new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(CraftingBookCategory.BUILDING, cr.getGroup());
        if (r instanceof ShapedRecipe s) {
            Map<Character, Ingredient> map = new HashMap<>();
            for (var e : s.getChoiceMap().entrySet()) if (e.getValue() != null) map.put(e.getKey(), ingredient(e.getValue()));
            ShapedRecipePattern pattern = ShapedRecipePattern.of(map, s.getShape());
            List<RecipeChoice.ExactChoice> ex = exacts(s.getChoiceMap().values());
            return new RecipeHolder<>(id, new Shaped(common, book, pattern, result(s.getResult()), ex, s));
        }
        if (r instanceof ShapelessRecipe s) {
            List<Ingredient> ings = new ArrayList<>();
            for (RecipeChoice c : s.getChoiceList()) ings.add(ingredient(c));
            List<RecipeChoice.ExactChoice> ex = exacts(s.getChoiceList());
            return new RecipeHolder<>(id, new Shapeless(common, book, result(s.getResult()), ings, ex, s));
        }
        return null;
    }

    /** Bukkit-Huelle fuer ein gefundenes Vanilla-Rezept. */
    static Recipe wrap(RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> h, CraftingInput in) {
        if (h.value() instanceof Shaped s) return s.bukkit;
        if (h.value() instanceof Shapeless s) return s.bukkit;
        net.minecraft.world.item.ItemStack res = h.value().assemble(in);
        return new CraftingRecipe(NamespacedKey.of(h.id().identifier()), ItemStack.copyOf(res)) {};
    }

    public static Recipe wrapAny(RecipeHolder<?> h, CraftingInput in) {
        if (h == null) return null;
        if (h.value() instanceof Shaped s) return s.bukkit;
        if (h.value() instanceof Shapeless s) return s.bukkit;
        if (h.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe c && in != null) {
            return new CraftingRecipe(NamespacedKey.of(h.id().identifier()), ItemStack.copyOf(c.assemble(in))) {};
        }
        return new CraftingRecipe(NamespacedKey.of(h.id().identifier()), ItemStack.empty()) {};
    }

    static final class Shaped extends net.minecraft.world.item.crafting.ShapedRecipe {
        final List<RecipeChoice.ExactChoice> exacts;
        final ShapedRecipe bukkit;

        Shaped(CommonInfo c, CraftingBookInfo b, ShapedRecipePattern p, ItemStackTemplate r, List<RecipeChoice.ExactChoice> exacts, ShapedRecipe bukkit) {
            super(c, b, p, r);
            this.exacts = exacts;
            this.bukkit = bukkit;
        }

        @Override public boolean matches(CraftingInput in, Level level) { return super.matches(in, level) && exactOk(in, exacts); }
    }

    static final class Shapeless extends net.minecraft.world.item.crafting.ShapelessRecipe {
        final List<RecipeChoice.ExactChoice> exacts;
        final ShapelessRecipe bukkit;

        Shapeless(CommonInfo c, CraftingBookInfo b, ItemStackTemplate r, List<Ingredient> ings, List<RecipeChoice.ExactChoice> exacts, ShapelessRecipe bukkit) {
            super(c, b, r, ings);
            this.exacts = exacts;
            this.bukkit = bukkit;
        }

        @Override public boolean matches(CraftingInput in, Level level) { return super.matches(in, level) && exactOk(in, exacts); }
    }
}
