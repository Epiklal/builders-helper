package org.bukkit;

public enum DyeColor {
    WHITE, ORANGE, MAGENTA, LIGHT_BLUE, YELLOW, LIME, PINK, GRAY, LIGHT_GRAY, CYAN, PURPLE, BLUE, BROWN, GREEN, RED, BLACK;

    public net.minecraft.world.item.DyeColor vanilla() { return net.minecraft.world.item.DyeColor.byId(ordinal()); }

    public static DyeColor of(net.minecraft.world.item.DyeColor c) { return c == null ? null : values()[c.getId()]; }
}
