package com.kragnoth.treemendous.mixin;

import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.registry.ModRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Finds the one moment after a new chunk and all its neighbours have generated and before its first tick. A chunk from
 * disk comes past the same place every time it loads, so new ones are marked: a limb left to decay must not vanish.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
    /** Only a chunk that has just generated is made from a ProtoChunk. */
    @Inject(
        method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V",
        at = @At("TAIL")
    )
    private void treemendous$markNew(final ServerLevel level, final ProtoChunk protoChunk, final LevelChunk.@Nullable PostLoadProcessor postLoad, final CallbackInfo ci) {
        ((LevelChunk) (Object) this).setData(ModRegistries.NEW_CHUNK, true);
    }

    @Inject(method = "postProcessGeneration", at = @At("TAIL"))
    private void treemendous$clearCutOff(final CallbackInfo ci) {
        LevelChunk chunk = (LevelChunk) (Object) this;
        if (chunk.getLevel() instanceof ServerLevel level && chunk.removeData(ModRegistries.NEW_CHUNK) != null) {
            BranchBlock.clearCutOff(level, chunk);
        }
    }
}
