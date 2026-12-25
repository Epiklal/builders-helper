package org.bukkit;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Block-Tags als Material-Tags, wie bei Bukkit. */
public interface Tag<T extends Keyed> extends Keyed {
    Tag<Material> FENCES = BlockTag.of(BlockTags.FENCES);
    Tag<Material> CANDLES = BlockTag.of(BlockTags.CANDLES);
    Tag<Material> WOODEN_FENCES = BlockTag.of(BlockTags.WOODEN_FENCES);
    Tag<Material> PLANKS = BlockTag.of(BlockTags.PLANKS);
    Tag<Material> SLABS = BlockTag.of(BlockTags.SLABS);
    Tag<Material> STAIRS = BlockTag.of(BlockTags.STAIRS);
    Tag<Material> WALLS = BlockTag.of(BlockTags.WALLS);
    Tag<Material> WALL_POST_OVERRIDE = BlockTag.of(BlockTags.WALL_POST_OVERRIDE);

    boolean isTagged(T item);

    Set<T> getValues();

    final class BlockTag implements Tag<Material> {
        private final TagKey<Block> key;

        private BlockTag(TagKey<Block> key) { this.key = key; }

        static BlockTag of(TagKey<Block> key) { return new BlockTag(key); }

        @Override public boolean isTagged(Material m) {
            Block b = m == null ? null : m.block();
            return b != null && b.defaultBlockState().is(key);
        }

        @Override public Set<Material> getValues() {
            Set<Material> out = new LinkedHashSet<>();
            for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(key)) {
                Material m = Material.of(h.value());
                if (m != null && m != Material.UNKNOWN_MODDED) out.add(m);
            }
            return out;
        }

        @Override public NamespacedKey getKey() { return NamespacedKey.of(key.location()); }
    }
}
