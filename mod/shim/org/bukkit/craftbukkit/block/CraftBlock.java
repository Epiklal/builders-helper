package org.bukkit.craftbukkit.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.util.VoxelShape;

public final class CraftBlock implements Block {
    private final ServerLevel level;
    private final BlockPos pos;

    public CraftBlock(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    public static CraftBlock at(ServerLevel level, BlockPos pos) { return new CraftBlock(level, pos); }

    public ServerLevel level() { return level; }
    public BlockPos pos() { return pos; }
    public net.minecraft.world.level.block.state.BlockState nms() { return level.getBlockState(pos); }

    @Override public int getX() { return pos.getX(); }
    @Override public int getY() { return pos.getY(); }
    @Override public int getZ() { return pos.getZ(); }
    @Override public World getWorld() { return CraftWorld.of(level); }
    @Override public Chunk getChunk() { return getWorld().getChunkAt(pos.getX() >> 4, pos.getZ() >> 4); }
    @Override public Location getLocation() { return new Location(getWorld(), pos.getX(), pos.getY(), pos.getZ()); }
    @Override public Material getType() { return Material.of(nms().getBlock()); }
    @Override public BlockData getBlockData() { return CraftBlockData.of(nms()); }
    @Override public Block getRelative(int dx, int dy, int dz) { return new CraftBlock(level, pos.offset(dx, dy, dz)); }
    @Override public Block getRelative(BlockFace f) { return getRelative(f.getModX(), f.getModY(), f.getModZ()); }
    @Override public long getBlockKey() { return Block.getBlockKey(pos.getX(), pos.getY(), pos.getZ()); }
    @Override public boolean isEmpty() { return nms().isAir(); }

    @Override public void setType(Material type) { setType(type, true); }

    @Override public void setType(Material type, boolean applyPhysics) {
        set(type.block().defaultBlockState(), applyPhysics);
    }

    @Override public void setBlockData(BlockData data) { setBlockData(data, true); }

    @Override public void setBlockData(BlockData data, boolean applyPhysics) {
        set(CraftBlockData.state(data), applyPhysics);
    }

    /** Wie CraftBlock.setTypeAndData: ohne Physik keine Nachbar-Updates, aber Client bekommt den Block. */
    public boolean set(net.minecraft.world.level.block.state.BlockState data, boolean applyPhysics) {
        net.minecraft.world.level.block.state.BlockState old = nms();
        if (old.hasBlockEntity() && data.getBlock() != old.getBlock()) level.removeBlockEntity(pos);
        if (applyPhysics) return level.setBlock(pos, data, 3);
        boolean ok = level.setBlock(pos, data, 2 | 16);
        if (ok) level.sendBlockUpdated(pos, old, data, 3);
        return ok;
    }

    @Override public BlockState getState() {
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity c) return new CraftCrafter(this, nms(), c);
        return new CraftBlockState(this, nms());
    }
    @Override public BlockState getState(boolean useSnapshot) { return getState(); }

    @Override public boolean breakNaturally() {
        net.minecraft.world.level.block.state.BlockState s = nms();
        if (s.isAir()) return false;
        BlockEntity be = level.getBlockEntity(pos);
        net.minecraft.world.level.block.Block.dropResources(s, level, pos, be, null, net.minecraft.world.item.ItemStack.EMPTY);
        set(Blocks.AIR.defaultBlockState(), true);
        return true;
    }

    @Override public float getBreakSpeed(Player player) {
        return nms().getDestroyProgress(((CraftPlayer) player).getHandle(), level, pos);
    }

    @Override public VoxelShape getCollisionShape() { return new VoxelShape(nms().getCollisionShape(level, pos)); }
    @Override public boolean isBlockIndirectlyPowered() { return level.hasNeighborSignal(pos); }
    @Override public boolean isLiquid() { Material m = getType(); return m == Material.WATER || m == Material.LAVA; }
    @Override public boolean isPassable() { return nms().getCollisionShape(level, pos).isEmpty(); }
    @Override public boolean isReplaceable() { return nms().canBeReplaced(); }

    @Override public boolean equals(Object o) { return o instanceof CraftBlock b && b.level == level && b.pos.equals(pos); }
    @Override public int hashCode() { return pos.hashCode() * 31 + System.identityHashCode(level); }
    @Override public String toString() { return "CraftBlock{" + getWorld().getName() + "," + pos.toShortString() + "," + getType() + "}"; }
}
