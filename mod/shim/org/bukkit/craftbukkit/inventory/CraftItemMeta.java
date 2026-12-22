package org.bukkit.craftbukkit.inventory;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataContainer;

/** ItemMeta als Kopie des Stacks; setItemMeta schreibt die bekannten Komponenten zurueck. */
public final class CraftItemMeta implements ItemMeta {
    private static final String PDC = "PublicBukkitValues";
    private final ItemStack copy;
    private CompoundTag pdcTag;

    public CraftItemMeta(ItemStack copy) {
        this.copy = copy;
        CustomData cd = copy.get(DataComponents.CUSTOM_DATA);
        CompoundTag root = cd == null ? new CompoundTag() : cd.copyTag();
        this.pdcTag = root.getCompound(PDC).orElse(new CompoundTag());
    }

    @Override public void itemName(Component name) {
        if (name == null) copy.remove(DataComponents.ITEM_NAME);
        else copy.set(DataComponents.ITEM_NAME, Component.toVanilla(name, null));
    }

    @Override public void displayName(Component name) {
        if (name == null) copy.remove(DataComponents.CUSTOM_NAME);
        else copy.set(DataComponents.CUSTOM_NAME, Component.toVanilla(name, null));
    }

    @Override public void lore(List<? extends Component> lore) {
        if (lore == null) { copy.remove(DataComponents.LORE); return; }
        List<net.minecraft.network.chat.Component> l = new ArrayList<>();
        for (Component c : lore) l.add(Component.toVanilla(c, null));
        copy.set(DataComponents.LORE, new ItemLore(l));
    }

    @Override public CustomModelDataComponent getCustomModelDataComponent() {
        return new CraftCustomModelData(copy.get(DataComponents.CUSTOM_MODEL_DATA));
    }

    @Override public void setCustomModelDataComponent(CustomModelDataComponent c) {
        if (c == null) copy.remove(DataComponents.CUSTOM_MODEL_DATA);
        else copy.set(DataComponents.CUSTOM_MODEL_DATA, ((CraftCustomModelData) c).build());
    }

    static final class CraftCustomModelData implements CustomModelDataComponent {
        private List<Float> floats;
        private List<String> strings;
        private final List<Boolean> flags;
        private final List<Integer> colors;

        CraftCustomModelData(CustomModelData d) {
            floats = new ArrayList<>(d == null ? List.of() : d.floats());
            strings = new ArrayList<>(d == null ? List.of() : d.strings());
            flags = d == null ? List.of() : List.copyOf(d.flags());
            colors = d == null ? List.of() : List.copyOf(d.colors());
        }

        @Override public List<String> getStrings() { return strings; }
        @Override public void setStrings(List<String> v) { strings = new ArrayList<>(v); }
        @Override public List<Float> getFloats() { return floats; }
        @Override public void setFloats(List<Float> v) { floats = new ArrayList<>(v); }

        CustomModelData build() { return new CustomModelData(List.copyOf(floats), flags, List.copyOf(strings), colors); }
    }

    @Override public NamespacedKey getItemModel() {
        var id = copy.get(DataComponents.ITEM_MODEL);
        return id == null ? null : NamespacedKey.of(id);
    }

    @Override public void setItemModel(NamespacedKey key) {
        if (key == null) copy.remove(DataComponents.ITEM_MODEL);
        else copy.set(DataComponents.ITEM_MODEL, key.toIdentifier());
    }

    @Override public void setEnchantmentGlintOverride(Boolean glint) {
        if (glint == null) copy.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        else copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
    }

    @Override public void setMaxStackSize(Integer size) {
        if (size == null) copy.remove(DataComponents.MAX_STACK_SIZE);
        else copy.set(DataComponents.MAX_STACK_SIZE, size);
    }

    @Override public PersistentDataContainer getPersistentDataContainer() {
        return new CraftPersistentDataContainer(() -> pdcTag, null);
    }

    private static final List<DataComponentType<?>> TYPES = List.of(DataComponents.ITEM_NAME, DataComponents.CUSTOM_NAME,
            DataComponents.LORE, DataComponents.CUSTOM_MODEL_DATA, DataComponents.ITEM_MODEL,
            DataComponents.ENCHANTMENT_GLINT_OVERRIDE, DataComponents.MAX_STACK_SIZE);

    public void applyTo(ItemStack target) {
        for (DataComponentType<?> t : TYPES) copyComponent(t, target);
        CustomData cd = copy.get(DataComponents.CUSTOM_DATA);
        CompoundTag root = cd == null ? new CompoundTag() : cd.copyTag();
        if (pdcTag.isEmpty()) root.remove(PDC);
        else root.put(PDC, pdcTag.copy());
        if (root.isEmpty()) target.remove(DataComponents.CUSTOM_DATA);
        else target.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }

    private <T> void copyComponent(DataComponentType<T> type, ItemStack target) {
        if (copy.has(type)) target.set(type, copy.get(type));
        else target.remove(type);
    }
}
