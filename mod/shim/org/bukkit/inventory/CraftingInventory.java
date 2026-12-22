package org.bukkit.inventory;

public interface CraftingInventory extends Inventory {
    ItemStack[] getMatrix();
    ItemStack getResult();
    void setResult(ItemStack result);
    Recipe getRecipe();
}
