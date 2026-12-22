package org.bukkit.event.inventory;

import org.bukkit.event.Event;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Recipe;

public class PrepareItemCraftEvent extends Event {
    private CraftingInventory inventory;
    private Recipe recipe;
    private boolean repair;

    public PrepareItemCraftEvent(CraftingInventory inventory, Recipe recipe, boolean repair) {
        this.inventory = inventory;
        this.recipe = recipe;
        this.repair = repair;
    }

    public CraftingInventory getInventory() { return inventory; }
    public Recipe getRecipe() { return recipe; }
    public boolean isRepair() { return repair; }
}
