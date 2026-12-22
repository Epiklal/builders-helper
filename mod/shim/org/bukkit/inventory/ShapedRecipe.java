package org.bukkit.inventory;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;

public class ShapedRecipe extends CraftingRecipe {
    private String[] rows;
    private final Map<Character, RecipeChoice> ingredients = new LinkedHashMap<>();

    public ShapedRecipe(NamespacedKey key, ItemStack result) { super(key, result); }

    public ShapedRecipe shape(String... shape) {
        this.rows = shape.clone();
        return this;
    }

    public ShapedRecipe setIngredient(char key, Material m) { ingredients.put(key, new RecipeChoice.MaterialChoice(m)); return this; }
    public ShapedRecipe setIngredient(char key, RecipeChoice c) { ingredients.put(key, c); return this; }
    public String[] getShape() { return rows.clone(); }
    public Map<Character, RecipeChoice> getChoiceMap() { return ingredients; }
}
