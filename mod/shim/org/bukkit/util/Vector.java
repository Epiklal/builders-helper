package org.bukkit.util;

import org.bukkit.Location;
import org.bukkit.World;

public class Vector implements Cloneable {
    protected double x, y, z;

    public Vector() {}
    public Vector(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    public Vector(int x, int y, int z) { this((double) x, (double) y, (double) z); }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public int getBlockX() { return (int) Math.floor(x); }
    public int getBlockY() { return (int) Math.floor(y); }
    public int getBlockZ() { return (int) Math.floor(z); }
    public Vector setX(double v) { x = v; return this; }
    public Vector setY(double v) { y = v; return this; }
    public Vector setZ(double v) { z = v; return this; }
    public Vector setY(int v) { y = v; return this; }
    public Vector add(Vector o) { x += o.x; y += o.y; z += o.z; return this; }
    public Vector subtract(Vector o) { x -= o.x; y -= o.y; z -= o.z; return this; }
    public Vector multiply(double m) { x *= m; y *= m; z *= m; return this; }
    public Vector multiply(int m) { x *= m; y *= m; z *= m; return this; }
    public double dot(Vector o) { return x * o.x + y * o.y + z * o.z; }
    public double lengthSquared() { return x * x + y * y + z * z; }
    public double length() { return Math.sqrt(lengthSquared()); }
    public double distanceSquared(Vector o) { double a = x - o.x, b = y - o.y, c = z - o.z; return a * a + b * b + c * c; }
    public double distance(Vector o) { return Math.sqrt(distanceSquared(o)); }
    public Vector normalize() { double l = length(); x /= l; y /= l; z /= l; return this; }
    public Location toLocation(World world) { return new Location(world, x, y, z); }
    public net.minecraft.world.phys.Vec3 toVec3() { return new net.minecraft.world.phys.Vec3(x, y, z); }
    public static Vector of(net.minecraft.world.phys.Vec3 v) { return new Vector(v.x, v.y, v.z); }

    @Override public Vector clone() { return new Vector(x, y, z); }
    @Override public boolean equals(Object o) {
        if (!(o instanceof Vector v)) return false;
        return Math.abs(x - v.x) < 1e-6 && Math.abs(y - v.y) < 1e-6 && Math.abs(z - v.z) < 1e-6;
    }
    @Override public int hashCode() { return java.util.Objects.hash(x, y, z); }
    @Override public String toString() { return x + "," + y + "," + z; }
}
