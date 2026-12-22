package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.mixin.access.ShulkerAccess;
import java.util.Optional;
import net.minecraft.world.entity.monster.Shulker;
import org.bukkit.DyeColor;

public final class CraftShulker extends CraftLivingEntity implements org.bukkit.entity.Shulker {
    CraftShulker(Shulker e) { super(e); }

    private Shulker shulker() { return (Shulker) entity; }

    @Override public DyeColor getColor() { return shulker().getVariant().map(DyeColor::of).orElse(null); }
    @Override public void setColor(DyeColor c) { ((ShulkerAccess) shulker()).bauhilfe$setVariant(Optional.ofNullable(c == null ? null : c.vanilla())); }
    @Override public float getPeek() { return ((ShulkerAccess) shulker()).bauhilfe$getRawPeekAmount() / 100f; }
    @Override public void setPeek(float p) { ((ShulkerAccess) shulker()).bauhilfe$setRawPeekAmount((int) (p * 100f)); }
}
