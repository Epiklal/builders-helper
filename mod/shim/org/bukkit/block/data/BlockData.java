package org.bukkit.block.data;

import org.bukkit.Material;
import org.bukkit.SoundGroup;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.inventory.ItemStack;

public interface BlockData extends Cloneable {
    Material getMaterial();
    BlockData clone();
    String getAsString();
    float getDestroySpeed(ItemStack item, boolean considerEnchants);
    int getLightEmission();
    SoundGroup getSoundGroup();
    boolean isFaceSturdy(BlockFace face, BlockSupport support);
    boolean isPreferredTool(ItemStack tool);
    boolean requiresCorrectToolForDrops();
    boolean matches(BlockData other);
}
