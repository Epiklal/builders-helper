package de.bauhilfe.mod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import de.bauhilfe.mod.Hooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import de.bauhilfe.mod.duck.ChunkDuck;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** Chunk-PDC: auf dem Hauptthread kopieren, im Hintergrund schreiben bzw. lesen. */
@Mixin(SerializableChunkData.class)
public abstract class SerializableChunkDataMixin implements ChunkDuck {
    @Unique private static final String BAUHILFE_KEY = "ChunkBukkitValues";
    @Unique private CompoundTag bauhilfe$pdc;

    @Override public CompoundTag bauhilfe$pdc() {
        if (bauhilfe$pdc == null) bauhilfe$pdc = new CompoundTag();
        return bauhilfe$pdc;
    }

    @Override public CompoundTag bauhilfe$pdcRaw() { return bauhilfe$pdc; }
    @Override public void bauhilfe$setPdc(CompoundTag tag) { bauhilfe$pdc = tag; }

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void bauhilfe$copy(ServerLevel level, ChunkAccess chunk, CallbackInfoReturnable<SerializableChunkData> cir) {
        CompoundTag t = ((ChunkDuck) chunk).bauhilfe$pdcRaw();
        if (t != null && !t.isEmpty() && cir.getReturnValue() != null) ((ChunkDuck) (Object) cir.getReturnValue()).bauhilfe$setPdc(t.copy());
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void bauhilfe$write(CallbackInfoReturnable<CompoundTag> cir) {
        if (bauhilfe$pdc != null && !bauhilfe$pdc.isEmpty()) cir.getReturnValue().put(BAUHILFE_KEY, bauhilfe$pdc);
    }

    @Inject(method = "parse", at = @At("RETURN"))
    private static void bauhilfe$parse(LevelHeightAccessor h, PalettedContainerFactory f, CompoundTag tag, CallbackInfoReturnable<SerializableChunkData> cir) {
        if (cir.getReturnValue() == null) return;
        tag.getCompound(BAUHILFE_KEY).ifPresent(t -> ((ChunkDuck) (Object) cir.getReturnValue()).bauhilfe$setPdc(t));
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void bauhilfe$read(ServerLevel level, PoiManager poi, RegionStorageInfo info, ChunkPos pos, CallbackInfoReturnable<ProtoChunk> cir) {
        ProtoChunk ret = cir.getReturnValue();
        if (bauhilfe$pdc == null || ret == null) return;
        ((ChunkDuck) ret).bauhilfe$setPdc(bauhilfe$pdc.copy());
        // Fertige Chunks kommen als ImposterProtoChunk um einen LevelChunk; der wird direkt weiterverwendet.
        if (ret instanceof net.minecraft.world.level.chunk.ImposterProtoChunk imp) ((ChunkDuck) imp.getWrapped()).bauhilfe$setPdc(bauhilfe$pdc.copy());
    }
}
