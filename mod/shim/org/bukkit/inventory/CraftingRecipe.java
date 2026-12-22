package org.bukkit.inventory;

import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;

public abstract class CraftingRecipe implements Recipe, Keyed {
    protected final NamespacedKey key;
    protected final ItemStack result;
    protected String group = "";

    protected CraftingRecipe(NamespacedKey key, ItemStack result) {
        this.key = key;
        this.result = result;
    }

    @Override public NamespacedKey getKey() { return key; }
    @Override public ItemStack getResult() { return result.clone(); }
    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }
}
