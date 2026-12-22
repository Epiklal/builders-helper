package org.bukkit.damage;

public final class DamageSource {
    private final DamageType type;

    private DamageSource(DamageType type) { this.type = type; }

    public static Builder builder(DamageType type) { return new Builder(type); }

    public net.minecraft.world.damagesource.DamageSource toVanilla(net.minecraft.server.level.ServerLevel level) {
        return new net.minecraft.world.damagesource.DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getOrThrow(type.key));
    }

    public static final class Builder {
        private final DamageType type;

        private Builder(DamageType type) { this.type = type; }

        public DamageSource build() { return new DamageSource(type); }
    }
}
