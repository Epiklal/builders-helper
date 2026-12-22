package org.bukkit.craftbukkit.block;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.bukkit.Material;
import org.bukkit.SoundGroup;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;
import org.bukkit.inventory.ItemStack;

/**
 * BlockData als dynamische Huelle um einen Vanilla-BlockState. Die Huelle implementiert genau die
 * Bukkit-Schnittstellen, die zu den Eigenschaften des Blocks passen (Slab, Stairs, Waterlogged, ...).
 */
public final class CraftBlockData implements InvocationHandler {
    private static final Map<net.minecraft.world.level.block.Block, Class<?>[]> IFACES = new ConcurrentHashMap<>();
    private static final BlockFace[] FACES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN};

    private BlockState state;

    private CraftBlockData(BlockState state) { this.state = state; }

    public static BlockData of(BlockState state) {
        Class<?>[] ifaces = IFACES.computeIfAbsent(state.getBlock(), CraftBlockData::interfacesFor);
        return (BlockData) Proxy.newProxyInstance(CraftBlockData.class.getClassLoader(), ifaces, new CraftBlockData(state));
    }

    public static BlockState state(BlockData data) {
        return ((CraftBlockData) Proxy.getInvocationHandler(data)).state;
    }

    private static Class<?>[] interfacesFor(net.minecraft.world.level.block.Block b) {
        BlockState s = b.defaultBlockState();
        List<Class<?>> l = new ArrayList<>();
        l.add(BlockData.class);
        if (b instanceof SlabBlock) l.add(Slab.class);
        if (b instanceof StairBlock) l.add(Stairs.class);
        if (b instanceof LanternBlock) l.add(Lantern.class);
        if (b instanceof WallBlock) l.add(Wall.class);
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) l.add(Waterlogged.class);
        if (s.hasProperty(BlockStateProperties.HALF) || s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) l.add(Bisected.class);
        if (s.hasProperty(BlockStateProperties.FACING) || s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) l.add(Directional.class);
        if (levelProperty(s) != null) l.add(Levelled.class);
        if (s.hasProperty(BlockStateProperties.LIT)) l.add(Lightable.class);
        if (s.hasProperty(BlockStateProperties.POWERED)) l.add(Powerable.class);
        if (!(b instanceof WallBlock) && !faceProperties(s).isEmpty()) l.add(MultipleFacing.class);
        return l.toArray(new Class<?>[0]);
    }

    private static IntegerProperty levelProperty(BlockState s) {
        for (Property<?> p : s.getProperties()) {
            if (p instanceof IntegerProperty ip && p.getName().equals("level")) return ip;
        }
        return null;
    }

    private static Map<BlockFace, BooleanProperty> faceProperties(BlockState s) {
        Map<BlockFace, BooleanProperty> m = new java.util.EnumMap<>(BlockFace.class);
        for (Property<?> p : s.getProperties()) {
            if (!(p instanceof BooleanProperty bp)) continue;
            for (BlockFace f : FACES) if (p.getName().equals(f.name().toLowerCase(java.util.Locale.ROOT))) m.put(f, bp);
        }
        return m;
    }

    private static EnumProperty<WallSide> wallSide(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockStateProperties.NORTH_WALL;
            case EAST -> BlockStateProperties.EAST_WALL;
            case SOUTH -> BlockStateProperties.SOUTH_WALL;
            case WEST -> BlockStateProperties.WEST_WALL;
            default -> throw new IllegalArgumentException("Wall face: " + f);
        };
    }

    @SuppressWarnings("unchecked")
    private EnumProperty<Direction> facingProperty() {
        return state.hasProperty(BlockStateProperties.FACING) ? BlockStateProperties.FACING : BlockStateProperties.HORIZONTAL_FACING;
    }

    private static net.minecraft.world.item.ItemStack nms(ItemStack i) {
        return i == null ? net.minecraft.world.item.ItemStack.EMPTY : i.handle();
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) {
        String n = method.getName();
        switch (n) {
            case "equals": {
                Object o = args[0];
                return o instanceof BlockData d && Proxy.isProxyClass(o.getClass()) && state(d) == state;
            }
            case "hashCode": return state.hashCode();
            case "toString": return "CraftBlockData{" + getAsString() + "}";
            case "getMaterial": return Material.of(state.getBlock());
            case "clone": return of(state);
            case "getAsString": return getAsString();
            case "matches": return args[0] instanceof BlockData d && state(d) == state;
            case "getLightEmission": return state.getLightEmission();
            case "getSoundGroup": return de.bauhilfe.mod.compat.BlockSounds.of(state);
            case "requiresCorrectToolForDrops": return state.requiresCorrectToolForDrops();
            case "isPreferredTool": return !state.requiresCorrectToolForDrops() || nms((ItemStack) args[0]).isCorrectToolForDrops(state);
            case "isFaceSturdy":
                return state.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, ((BlockFace) args[0]).toDirection(), ((BlockSupport) args[1]).vanilla);
            case "getDestroySpeed": return destroySpeed((ItemStack) args[0], (Boolean) args[1]);
            // Waterlogged
            case "isWaterlogged": return state.getValue(BlockStateProperties.WATERLOGGED);
            case "setWaterlogged": state = state.setValue(BlockStateProperties.WATERLOGGED, (Boolean) args[0]); return null;
            // Lightable / Powerable / Lantern
            case "isLit": return state.getValue(BlockStateProperties.LIT);
            case "setLit": state = state.setValue(BlockStateProperties.LIT, (Boolean) args[0]); return null;
            case "isPowered": return state.getValue(BlockStateProperties.POWERED);
            case "setPowered": state = state.setValue(BlockStateProperties.POWERED, (Boolean) args[0]); return null;
            case "isHanging": return state.getValue(BlockStateProperties.HANGING);
            case "setHanging": state = state.setValue(BlockStateProperties.HANGING, (Boolean) args[0]); return null;
            // Slab
            case "getType": return switch (state.getValue(BlockStateProperties.SLAB_TYPE)) {
                case TOP -> Slab.Type.TOP; case BOTTOM -> Slab.Type.BOTTOM; case DOUBLE -> Slab.Type.DOUBLE; };
            case "setType": state = state.setValue(BlockStateProperties.SLAB_TYPE, switch ((Slab.Type) args[0]) {
                case TOP -> SlabType.TOP; case BOTTOM -> SlabType.BOTTOM; case DOUBLE -> SlabType.DOUBLE; }); return null;
            // Bisected
            case "getHalf":
                if (state.hasProperty(BlockStateProperties.HALF))
                    return state.getValue(BlockStateProperties.HALF) == Half.TOP ? Bisected.Half.TOP : Bisected.Half.BOTTOM;
                return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? Bisected.Half.TOP : Bisected.Half.BOTTOM;
            case "setHalf": {
                boolean top = args[0] == Bisected.Half.TOP;
                if (state.hasProperty(BlockStateProperties.HALF)) state = state.setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
                else state = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, top ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                return null;
            }
            // Directional
            case "getFacing": return BlockFace.of(state.getValue(facingProperty()));
            case "setFacing": state = state.setValue(facingProperty(), ((BlockFace) args[0]).toDirection()); return null;
            // Stairs
            case "getShape": return switch (state.getValue(BlockStateProperties.STAIRS_SHAPE)) {
                case STRAIGHT -> Stairs.Shape.STRAIGHT; case INNER_LEFT -> Stairs.Shape.INNER_LEFT; case INNER_RIGHT -> Stairs.Shape.INNER_RIGHT;
                case OUTER_LEFT -> Stairs.Shape.OUTER_LEFT; case OUTER_RIGHT -> Stairs.Shape.OUTER_RIGHT; };
            case "setShape": state = state.setValue(BlockStateProperties.STAIRS_SHAPE, switch ((Stairs.Shape) args[0]) {
                case STRAIGHT -> StairsShape.STRAIGHT; case INNER_LEFT -> StairsShape.INNER_LEFT; case INNER_RIGHT -> StairsShape.INNER_RIGHT;
                case OUTER_LEFT -> StairsShape.OUTER_LEFT; case OUTER_RIGHT -> StairsShape.OUTER_RIGHT; }); return null;
            // Levelled
            case "getLevel": return state.getValue(levelProperty(state));
            case "setLevel": state = state.setValue(levelProperty(state), (Integer) args[0]); return null;
            case "getMaximumLevel": return java.util.Collections.max(levelProperty(state).getPossibleValues());
            case "getMinimumLevel": return java.util.Collections.min(levelProperty(state).getPossibleValues());
            // Wall
            case "isUp": return state.getValue(BlockStateProperties.UP);
            case "setUp": state = state.setValue(BlockStateProperties.UP, (Boolean) args[0]); return null;
            case "getHeight": return switch (state.getValue(wallSide((BlockFace) args[0]))) {
                case NONE -> Wall.Height.NONE; case LOW -> Wall.Height.LOW; case TALL -> Wall.Height.TALL; };
            case "setHeight": state = state.setValue(wallSide((BlockFace) args[0]), switch ((Wall.Height) args[1]) {
                case NONE -> WallSide.NONE; case LOW -> WallSide.LOW; case TALL -> WallSide.TALL; }); return null;
            // MultipleFacing / Directional faces
            case "hasFace": { BooleanProperty p = faceProperties(state).get((BlockFace) args[0]); return p != null && state.getValue(p); }
            case "setFace": {
                BooleanProperty p = faceProperties(state).get((BlockFace) args[0]);
                if (p == null) throw new IllegalArgumentException("Face not allowed: " + args[0]);
                state = state.setValue(p, (Boolean) args[1]);
                return null;
            }
            case "getAllowedFaces": return EnumSet.copyOf(faceProperties(state).keySet());
            case "getFaces": {
                if (proxy instanceof MultipleFacing) {
                    Set<BlockFace> s = EnumSet.noneOf(BlockFace.class);
                    faceProperties(state).forEach((f, p) -> { if (state.getValue(p)) s.add(f); });
                    return s;
                }
                Set<BlockFace> s = EnumSet.noneOf(BlockFace.class);
                for (Direction d : facingProperty().getPossibleValues()) s.add(BlockFace.of(d));
                return s;
            }
            default: throw new UnsupportedOperationException("BlockData." + n + " (BauHilfe shim)");
        }
    }

    private String getAsString() {
        return net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state);
    }

    private float destroySpeed(ItemStack item, boolean considerEnchants) {
        net.minecraft.world.item.ItemStack s = nms(item);
        float speed = s.getDestroySpeed(state);
        if (speed > 1.0F && considerEnchants) {
            var srv = org.bukkit.craftbukkit.CraftServer.get();
            var holder = srv.enchantment(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY);
            int lvl = holder == null ? 0 : net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(holder, s);
            if (lvl > 0) speed += lvl * lvl + 1;
        }
        return speed;
    }
}
