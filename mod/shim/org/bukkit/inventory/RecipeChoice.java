package org.bukkit.inventory;

import java.util.List;
import org.bukkit.Material;

public interface RecipeChoice {
    boolean test(ItemStack item);

    final class MaterialChoice implements RecipeChoice {
        private final List<Material> choices;

        public MaterialChoice(Material... m) { choices = List.of(m); }
        public MaterialChoice(List<Material> m) { choices = List.copyOf(m); }
        public List<Material> getChoices() { return choices; }
        @Override public boolean test(ItemStack i) { return i != null && choices.contains(i.getType()); }
    }

    final class ExactChoice implements RecipeChoice {
        private final List<ItemStack> choices;

        public ExactChoice(ItemStack... s) { choices = List.of(s); }
        public ExactChoice(List<ItemStack> s) { choices = List.copyOf(s); }
        public List<ItemStack> getChoices() { return choices; }

        @Override public boolean test(ItemStack i) {
            for (ItemStack c : choices) if (c.isSimilar(i)) return true;
            return false;
        }
    }
}
