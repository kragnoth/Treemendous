package com.kragnoth.treemendous.mixin;

import com.kragnoth.treemendous.worldgen.TreeConverter;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Runs once a tree is complete, after its decorators and before vanilla works out leaf distances. Using the tree's own
 * decoration setter means vanilla then fixes up block shapes around whatever we placed.
 */
@Mixin(TreeFeature.class)
public abstract class TreeFeatureMixin {
    @Inject(
        method = "place(Lnet/minecraft/world/level/levelgen/feature/FeaturePlaceContext;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/BoundingBox;encapsulatingPositions(Ljava/lang/Iterable;)Ljava/util/Optional;")
    )
    private void treemendous$convert(final FeaturePlaceContext<TreeConfiguration> context, final CallbackInfoReturnable<Boolean> cir,
        @Local(ordinal = 1) final Set<BlockPos> trunks, @Local(ordinal = 2) final Set<BlockPos> foliage,
        @Local(ordinal = 2) final BiConsumer<BlockPos, BlockState> decorationSetter) {
        TreeConverter.convert(context.level(), context.random(), trunks, foliage, decorationSetter);
    }
}
