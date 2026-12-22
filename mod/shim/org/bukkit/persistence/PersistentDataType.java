package org.bukkit.persistence;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** Nur die einfachen Typen, die BauHilfe nutzt. */
public final class PersistentDataType<P, C> {
    public static final PersistentDataType<Byte, Byte> BYTE = new PersistentDataType<>(Byte.class, Tag.TAG_BYTE);
    public static final PersistentDataType<Integer, Integer> INTEGER = new PersistentDataType<>(Integer.class, Tag.TAG_INT);
    public static final PersistentDataType<Long, Long> LONG = new PersistentDataType<>(Long.class, Tag.TAG_LONG);
    public static final PersistentDataType<Double, Double> DOUBLE = new PersistentDataType<>(Double.class, Tag.TAG_DOUBLE);
    public static final PersistentDataType<String, String> STRING = new PersistentDataType<>(String.class, Tag.TAG_STRING);
    public static final PersistentDataType<int[], int[]> INTEGER_ARRAY = new PersistentDataType<>(int[].class, Tag.TAG_INT_ARRAY);
    public static final PersistentDataType<long[], long[]> LONG_ARRAY = new PersistentDataType<>(long[].class, Tag.TAG_LONG_ARRAY);

    private final Class<C> type;
    final byte tagId;

    private PersistentDataType(Class<C> type, byte tagId) {
        this.type = type;
        this.tagId = tagId;
    }

    public Class<C> getComplexType() { return type; }

    Tag toTag(Object v) {
        return switch (tagId) {
            case Tag.TAG_BYTE -> ByteTag.valueOf((Byte) v);
            case Tag.TAG_INT -> IntTag.valueOf((Integer) v);
            case Tag.TAG_LONG -> LongTag.valueOf((Long) v);
            case Tag.TAG_DOUBLE -> DoubleTag.valueOf((Double) v);
            case Tag.TAG_STRING -> StringTag.valueOf((String) v);
            case Tag.TAG_INT_ARRAY -> new IntArrayTag(((int[]) v).clone());
            case Tag.TAG_LONG_ARRAY -> new LongArrayTag(((long[]) v).clone());
            default -> throw new IllegalStateException();
        };
    }

    @SuppressWarnings("unchecked")
    C fromTag(CompoundTag t, String k) {
        Object o = switch (tagId) {
            case Tag.TAG_BYTE -> t.getByte(k).orElse(null);
            case Tag.TAG_INT -> t.getInt(k).orElse(null);
            case Tag.TAG_LONG -> t.getLong(k).orElse(null);
            case Tag.TAG_DOUBLE -> t.getDouble(k).orElse(null);
            case Tag.TAG_STRING -> t.getString(k).orElse(null);
            case Tag.TAG_INT_ARRAY -> t.getIntArray(k).map(int[]::clone).orElse(null);
            case Tag.TAG_LONG_ARRAY -> t.getLongArray(k).map(long[]::clone).orElse(null);
            default -> null;
        };
        return (C) o;
    }
}
