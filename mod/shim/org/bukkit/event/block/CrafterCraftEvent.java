package org.bukkit.event.block;

import org.bukkit.block.Block;
import org.bukkit.event.CancellableEvent;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.ItemStack;

public class CrafterCraftEvent extends CancellableEvent {
    private Block block;
    private CraftingRecipe recipe;
    private ItemStack result;

    public CrafterCraftEvent(Block block, CraftingRecipe recipe, ItemStack result) {
        this.block = block;
        this.recipe = recipe;
        this.result = result;
    }

    public Block getBlock() { return block; }
    public CraftingRecipe getRecipe() { return recipe; }
    public ItemStack getResult() { return result; }
}
