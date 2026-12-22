package org.bukkit.block;

import net.minecraft.core.Direction;
import org.bukkit.util.Vector;

public enum BlockFace {
    NORTH(0, 0, -1), EAST(1, 0, 0), SOUTH(0, 0, 1), WEST(-1, 0, 0), UP(0, 1, 0), DOWN(0, -1, 0),
    NORTH_EAST(NORTH, EAST), NORTH_WEST(NORTH, WEST), SOUTH_EAST(SOUTH, EAST), SOUTH_WEST(SOUTH, WEST),
    WEST_NORTH_WEST(WEST, NORTH_WEST), NORTH_NORTH_WEST(NORTH, NORTH_WEST), NORTH_NORTH_EAST(NORTH, NORTH_EAST),
    EAST_NORTH_EAST(EAST, NORTH_EAST), EAST_SOUTH_EAST(EAST, SOUTH_EAST), SOUTH_SOUTH_EAST(SOUTH, SOUTH_EAST),
    SOUTH_SOUTH_WEST(SOUTH, SOUTH_WEST), WEST_SOUTH_WEST(WEST, SOUTH_WEST), SELF(0, 0, 0);

    private final int modX, modY, modZ;

    BlockFace(int x, int y, int z) { modX = x; modY = y; modZ = z; }

    BlockFace(BlockFace a, BlockFace b) { this(a.modX + b.modX, a.modY + b.modY, a.modZ + b.modZ); }

    public int getModX() { return modX; }
    public int getModY() { return modY; }
    public int getModZ() { return modZ; }

    public Vector getDirection() {
        Vector v = new Vector(modX, modY, modZ);
        if (modX != 0 || modY != 0 || modZ != 0) v.normalize();
        return v;
    }

    public boolean isCartesian() {
        return switch (this) { case NORTH, SOUTH, EAST, WEST, UP, DOWN -> true; default -> false; };
    }

    public BlockFace getOppositeFace() {
        return switch (this) {
            case NORTH -> SOUTH; case SOUTH -> NORTH; case EAST -> WEST; case WEST -> EAST; case UP -> DOWN; case DOWN -> UP;
            case NORTH_EAST -> SOUTH_WEST; case NORTH_WEST -> SOUTH_EAST; case SOUTH_EAST -> NORTH_WEST; case SOUTH_WEST -> NORTH_EAST;
            case WEST_NORTH_WEST -> EAST_SOUTH_EAST; case NORTH_NORTH_WEST -> SOUTH_SOUTH_EAST; case NORTH_NORTH_EAST -> SOUTH_SOUTH_WEST;
            case EAST_NORTH_EAST -> WEST_SOUTH_WEST; case EAST_SOUTH_EAST -> WEST_NORTH_WEST; case SOUTH_SOUTH_EAST -> NORTH_NORTH_WEST;
            case SOUTH_SOUTH_WEST -> NORTH_NORTH_EAST; case WEST_SOUTH_WEST -> EAST_NORTH_EAST; case SELF -> SELF;
        };
    }

    public Direction toDirection() {
        return switch (this) {
            case NORTH -> Direction.NORTH; case SOUTH -> Direction.SOUTH; case EAST -> Direction.EAST; case WEST -> Direction.WEST;
            case UP -> Direction.UP; case DOWN -> Direction.DOWN;
            default -> throw new IllegalArgumentException("Not a cartesian face: " + this);
        };
    }

    public static BlockFace of(Direction d) {
        return switch (d) {
            case NORTH -> NORTH; case SOUTH -> SOUTH; case EAST -> EAST; case WEST -> WEST; case UP -> UP; case DOWN -> DOWN;
        };
    }
}
