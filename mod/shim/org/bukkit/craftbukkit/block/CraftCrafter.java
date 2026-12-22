package org.bukkit.craftbukkit.block;

import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import org.bukkit.block.Crafter;
import org.bukkit.craftbukkit.inventory.CraftContainerInventory;
import org.bukkit.inventory.Inventory;

public final class CraftCrafter extends CraftBlockState implements Crafter {
    private final CrafterBlockEntity be;

    CraftCrafter(CraftBlock block, net.minecraft.world.level.block.state.BlockState data, CrafterBlockEntity be) {
        super(block, data);
        this.be = be;
    }

    @Override public Inventory getInventory() { return new CraftContainerInventory(be); }
}
