package org.bukkit.craftbukkit.entity;

import de.bauhilfe.mod.mixin.access.ArmorStandAccess;
import net.minecraft.world.entity.decoration.ArmorStand;

public final class CraftArmorStand extends CraftLivingEntity implements org.bukkit.entity.ArmorStand {
    CraftArmorStand(ArmorStand e) { super(e); }

    private ArmorStand stand() { return (ArmorStand) entity; }

    @Override public void setBasePlate(boolean basePlate) { stand().setNoBasePlate(!basePlate); }
    @Override public void setMarker(boolean marker) { ((ArmorStandAccess) stand()).bauhilfe$setMarker(marker); }
    @Override public void setSmall(boolean small) { ((ArmorStandAccess) stand()).bauhilfe$setSmall(small); }
}
