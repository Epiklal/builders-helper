package org.bukkit.inventory.meta.components;

import java.util.List;

public interface CustomModelDataComponent {
    List<String> getStrings();
    void setStrings(List<String> strings);
    List<Float> getFloats();
    void setFloats(List<Float> floats);
}
