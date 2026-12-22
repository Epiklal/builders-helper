package org.bukkit.inventory.meta;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;

public interface ItemMeta {
    void itemName(Component name);
    void displayName(Component name);
    void lore(List<? extends Component> lore);
    CustomModelDataComponent getCustomModelDataComponent();
    void setCustomModelDataComponent(CustomModelDataComponent component);
    NamespacedKey getItemModel();
    void setItemModel(NamespacedKey key);
    void setEnchantmentGlintOverride(Boolean glint);
    void setMaxStackSize(Integer size);
    PersistentDataContainer getPersistentDataContainer();
}
