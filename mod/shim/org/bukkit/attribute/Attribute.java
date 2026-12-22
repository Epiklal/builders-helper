package org.bukkit.attribute;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class Attribute {
    public static final Attribute BLOCK_BREAK_SPEED = new Attribute(Attributes.BLOCK_BREAK_SPEED);
    public static final Attribute BLOCK_INTERACTION_RANGE = new Attribute(Attributes.BLOCK_INTERACTION_RANGE);
    public static final Attribute ENTITY_INTERACTION_RANGE = new Attribute(Attributes.ENTITY_INTERACTION_RANGE);
    public static final Attribute JUMP_STRENGTH = new Attribute(Attributes.JUMP_STRENGTH);
    public static final Attribute MAX_HEALTH = new Attribute(Attributes.MAX_HEALTH);
    public static final Attribute MINING_EFFICIENCY = new Attribute(Attributes.MINING_EFFICIENCY);
    public static final Attribute MOVEMENT_SPEED = new Attribute(Attributes.MOVEMENT_SPEED);
    public static final Attribute SCALE = new Attribute(Attributes.SCALE);
    public static final Attribute SUBMERGED_MINING_SPEED = new Attribute(Attributes.SUBMERGED_MINING_SPEED);

    private final Holder<net.minecraft.world.entity.ai.attributes.Attribute> holder;

    private Attribute(Holder<net.minecraft.world.entity.ai.attributes.Attribute> holder) { this.holder = holder; }

    public Holder<net.minecraft.world.entity.ai.attributes.Attribute> holder() { return holder; }
}
