package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

public final class CraftCraftingInventory extends CraftContainerInventory implements CraftingInventory {
    private final ResultContainer result;
    private final Recipe recipe;

    public CraftCraftingInventory(CraftingContainer grid, ResultContainer result, Recipe recipe) {
        super(grid);
        this.result = result;
        this.recipe = recipe;
    }

    @Override public ItemStack[] getMatrix() { return getContents(); }
    @Override public ItemStack getResult() { return ItemStack.mirror(result.getItem(0)); }

    @Override public void setResult(ItemStack item) {
        result.setItem(0, item == null ? net.minecraft.world.item.ItemStack.EMPTY : item.handle().copy());
    }

    @Override public Recipe getRecipe() { return recipe; }
}
