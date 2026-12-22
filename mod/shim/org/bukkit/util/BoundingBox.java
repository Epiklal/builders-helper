package org.bukkit.util;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

public class BoundingBox implements Cloneable {
    private double minX, minY, minZ, maxX, maxY, maxZ;

    public BoundingBox(double x1, double y1, double z1, double x2, double y2, double z2) {
        minX = Math.min(x1, x2); minY = Math.min(y1, y2); minZ = Math.min(z1, z2);
        maxX = Math.max(x1, x2); maxY = Math.max(y1, y2); maxZ = Math.max(z1, z2);
    }

    public static BoundingBox of(Block b) {
        return new BoundingBox(b.getX(), b.getY(), b.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1);
    }

    public static BoundingBox of(Location a, Location b) {
        return new BoundingBox(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    public static BoundingBox of(net.minecraft.world.phys.AABB a) {
        return new BoundingBox(a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ);
    }

    public net.minecraft.world.phys.AABB toAABB() {
        return new net.minecraft.world.phys.AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public double getMinX() { return minX; }
    public double getMinY() { return minY; }
    public double getMinZ() { return minZ; }
    public double getMaxX() { return maxX; }
    public double getMaxY() { return maxY; }
    public double getMaxZ() { return maxZ; }
    public double getWidthX() { return maxX - minX; }
    public double getHeight() { return maxY - minY; }
    public double getWidthZ() { return maxZ - minZ; }
    public double getCenterX() { return minX + getWidthX() * 0.5; }
    public double getCenterY() { return minY + getHeight() * 0.5; }
    public double getCenterZ() { return minZ + getWidthZ() * 0.5; }
    public Vector getCenter() { return new Vector(getCenterX(), getCenterY(), getCenterZ()); }

    public BoundingBox expand(double x, double y, double z) {
        return resize(minX - x, minY - y, minZ - z, maxX + x, maxY + y, maxZ + z);
    }

    public BoundingBox expand(double d) { return expand(d, d, d); }

    private BoundingBox resize(double x1, double y1, double z1, double x2, double y2, double z2) {
        minX = Math.min(x1, x2); minY = Math.min(y1, y2); minZ = Math.min(z1, z2);
        maxX = Math.max(x1, x2); maxY = Math.max(y1, y2); maxZ = Math.max(z1, z2);
        return this;
    }

    public boolean contains(Vector v) { return contains(v.getX(), v.getY(), v.getZ()); }

    public boolean contains(double x, double y, double z) {
        return x >= minX && x < maxX && y >= minY && y < maxY && z >= minZ && z < maxZ;
    }

    public boolean overlaps(BoundingBox o) {
        return minX < o.maxX && maxX > o.minX && minY < o.maxY && maxY > o.minY && minZ < o.maxZ && maxZ > o.minZ;
    }

    /** Wie Bukkit: Strahl ab start in Richtung direction, bis maxDistance. */
    public RayTraceResult rayTrace(Vector start, Vector direction, double maxDistance) {
        Vector dir = direction.clone().normalize();
        net.minecraft.world.phys.Vec3 from = start.toVec3();
        net.minecraft.world.phys.Vec3 to = from.add(dir.getX() * maxDistance, dir.getY() * maxDistance, dir.getZ() * maxDistance);
        net.minecraft.world.phys.AABB box = toAABB();
        if (box.contains(from)) {
            return new RayTraceResult(start.clone(), null, null, null);
        }
        java.util.Optional<net.minecraft.world.phys.Vec3> hit = box.clip(from, to);
        if (hit.isEmpty()) return null;
        net.minecraft.world.phys.Vec3 h = hit.get();
        BlockFace face = faceOf(h);
        return new RayTraceResult(Vector.of(h), null, face, null);
    }

    private BlockFace faceOf(net.minecraft.world.phys.Vec3 h) {
        double e = 1e-7;
        if (Math.abs(h.x - minX) < e) return BlockFace.WEST;
        if (Math.abs(h.x - maxX) < e) return BlockFace.EAST;
        if (Math.abs(h.y - minY) < e) return BlockFace.DOWN;
        if (Math.abs(h.y - maxY) < e) return BlockFace.UP;
        if (Math.abs(h.z - minZ) < e) return BlockFace.NORTH;
        return BlockFace.SOUTH;
    }

    @Override public BoundingBox clone() { return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ); }
    @Override public String toString() { return "BoundingBox[" + minX + "," + minY + "," + minZ + " - " + maxX + "," + maxY + "," + maxZ + "]"; }
}
