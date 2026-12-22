package de.bauhilfe.mod.mixin.access;

import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantMenu.class)
public interface MerchantMenuAccess {
    @Accessor("tradeContainer") MerchantContainer bauhilfe$tradeContainer();
}
