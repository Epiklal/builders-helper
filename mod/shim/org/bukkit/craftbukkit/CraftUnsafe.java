package org.bukkit.craftbukkit;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;

/** Entity als NBT-Bytes sichern und neu erzeugen (KillGuard). */
final class CraftUnsafe implements UnsafeValues {
    static final CraftUnsafe INSTANCE = new CraftUnsafe();

    @Override public byte[] serializeEntity(Entity entity) {
        net.minecraft.world.entity.Entity e = ((CraftEntity) entity).getHandle();
        try (ProblemReporter.ScopedCollector rep = new ProblemReporter.ScopedCollector(e.problemPath(), de.bauhilfe.mod.BauHilfeMod.LOG)) {
            TagValueOutput out = TagValueOutput.createWithContext(rep, e.registryAccess());
            if (!e.saveAsPassenger(out)) e.saveWithoutId(out);
            CompoundTag tag = out.buildResult();
            if (!tag.contains("id")) tag.putString("id", net.minecraft.world.entity.EntityType.getKey(e.getType()).toString());
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, bos);
            return bos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot serialize entity", ex);
        }
    }

    @Override public Entity deserializeEntity(byte[] data, World world, boolean preserveUUID) {
        try {
            CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap());
            if (!preserveUUID) tag.remove("UUID");
            var level = ((CraftWorld) world).getHandle();
            try (ProblemReporter.ScopedCollector rep = new ProblemReporter.ScopedCollector(de.bauhilfe.mod.BauHilfeMod.LOG)) {
                var in = TagValueInput.create(rep, level.registryAccess(), tag);
                net.minecraft.world.entity.Entity e = net.minecraft.world.entity.EntityType.loadEntityRecursive(in, level, EntitySpawnReason.LOAD, x -> x);
                return e == null ? null : CraftEntity.of(e);
            }
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Cannot deserialize entity", ex);
        }
    }
}
