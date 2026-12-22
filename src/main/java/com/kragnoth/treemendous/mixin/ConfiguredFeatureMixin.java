package com.kragnoth.treemendous.mixin;

import com.kragnoth.treemendous.worldgen.WriteRecorder;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Worldgen and saplings both place features through here, whatever class the feature is. */
@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureMixin {
    @Shadow
    @Final
    private Feature<?> feature;

    @WrapMethod(method = "place")
    private boolean treemendous$record(final WorldGenLevel level, final ChunkGenerator chunkGenerator, final RandomSource random, final BlockPos origin,
        final Operation<Boolean> original) {
        return WriteRecorder.place(this.feature, level, random, () -> original.call(level, chunkGenerator, random, origin));
    }
}
