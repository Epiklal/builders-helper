package org.bukkit.block;

public enum BlockSupport {
    FULL(net.minecraft.world.level.block.SupportType.FULL),
    CENTER(net.minecraft.world.level.block.SupportType.CENTER),
    RIGID(net.minecraft.world.level.block.SupportType.RIGID);

    public final net.minecraft.world.level.block.SupportType vanilla;

    BlockSupport(net.minecraft.world.level.block.SupportType v) { vanilla = v; }
}
