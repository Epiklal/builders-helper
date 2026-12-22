package org.bukkit;

import org.bukkit.block.Block;
import org.bukkit.util.Vector;

public class Location implements Cloneable {
    private World world;
    private double x, y, z;
    private float yaw, pitch;

    public Location(World world, double x, double y, double z) { this(world, x, y, z, 0f, 0f); }

    public Location(World world, double x, double y, double z, float yaw, float pitch) {
        this.world = world; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
    }

    public World getWorld() { return world; }
    public void setWorld(World w) { world = w; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public void setX(double v) { x = v; }
    public void setY(double v) { y = v; }
    public void setZ(double v) { z = v; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public void setYaw(float v) { yaw = v; }
    public void setPitch(float v) { pitch = v; }
    public int getBlockX() { return (int) Math.floor(x); }
    public int getBlockY() { return (int) Math.floor(y); }
    public int getBlockZ() { return (int) Math.floor(z); }
    public Block getBlock() { return world.getBlockAt(getBlockX(), getBlockY(), getBlockZ()); }

    public Location add(double dx, double dy, double dz) { x += dx; y += dy; z += dz; return this; }
    public Location add(Vector v) { return add(v.getX(), v.getY(), v.getZ()); }
    public Location subtract(double dx, double dy, double dz) { x -= dx; y -= dy; z -= dz; return this; }

    public double distanceSquared(Location o) {
        if (o.world != null && world != null && !o.world.equals(world))
            throw new IllegalArgumentException("Cannot measure distance between different worlds");
        double a = x - o.x, b = y - o.y, c = z - o.z;
        return a * a + b * b + c * c;
    }

    public double distance(Location o) { return Math.sqrt(distanceSquared(o)); }

    public Vector getDirection() {
        Vector v = new Vector();
        double rotX = Math.toRadians(yaw), rotY = Math.toRadians(pitch);
        v.setY(-Math.sin(rotY));
        double xz = Math.cos(rotY);
        v.setX(-xz * Math.sin(rotX));
        v.setZ(xz * Math.cos(rotX));
        return v;
    }

    public Vector toVector() { return new Vector(x, y, z); }
    public net.minecraft.world.phys.Vec3 toVec3() { return new net.minecraft.world.phys.Vec3(x, y, z); }

    @Override public Location clone() { return new Location(world, x, y, z, yaw, pitch); }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Location l)) return false;
        return java.util.Objects.equals(world, l.world) && Double.compare(x, l.x) == 0 && Double.compare(y, l.y) == 0
                && Double.compare(z, l.z) == 0 && Float.compare(yaw, l.yaw) == 0 && Float.compare(pitch, l.pitch) == 0;
    }

    @Override public int hashCode() { return java.util.Objects.hash(world, x, y, z, yaw, pitch); }
    @Override public String toString() { return "Location{world=" + (world == null ? null : world.getName()) + ",x=" + x + ",y=" + y + ",z=" + z + "}"; }
}
