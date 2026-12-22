package org.bukkit.entity;

import org.bukkit.DyeColor;

public interface Shulker extends LivingEntity {
    DyeColor getColor();
    void setColor(DyeColor color);
    float getPeek();
    void setPeek(float peek);
}
