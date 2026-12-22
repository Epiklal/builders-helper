package org.bukkit.inventory;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;

public class ShapelessRecipe extends CraftingRecipe {
    private final List<RecipeChoice> ingredients = new ArrayList<>();

    public ShapelessRecipe(NamespacedKey key, ItemStack result) { super(key, result); }

    public ShapelessRecipe addIngredient(Material m) { ingredients.add(new RecipeChoice.MaterialChoice(m)); return this; }
    public ShapelessRecipe addIngredient(RecipeChoice c) { ingredients.add(c); return this; }
    public List<RecipeChoice> getChoiceList() { return ingredients; }
}
