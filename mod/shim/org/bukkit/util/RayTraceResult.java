package org.bukkit.util;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;

public class RayTraceResult {
    private final Vector hitPosition;
    private final Block hitBlock;
    private final BlockFace hitBlockFace;
    private final Entity hitEntity;

    public RayTraceResult(Vector hitPosition, Block hitBlock, BlockFace hitBlockFace, Entity hitEntity) {
        this.hitPosition = hitPosition;
        this.hitBlock = hitBlock;
        this.hitBlockFace = hitBlockFace;
        this.hitEntity = hitEntity;
    }

    public Vector getHitPosition() { return hitPosition.clone(); }
    public Block getHitBlock() { return hitBlock; }
    public BlockFace getHitBlockFace() { return hitBlockFace; }
    public Entity getHitEntity() { return hitEntity; }
}
