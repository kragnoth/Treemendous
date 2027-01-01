package com.kragnoth.treemendous.mixin;

import com.kragnoth.treemendous.worldgen.TreeConverter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Runs once a tree is complete, after its decorators and before vanilla works out leaf distances. What we place goes into the tree's
 * own set of decorations, so vanilla then fixes up block shapes around it.
 * <p>
 * The sets are taken from the call that joins them, not from local variables: the released 1.21.1 game has no names for its locals, and
 * vanilla's decoration setter is already gone by here. A dev game has the names, so capturing it works there and crashes for players.
 */
@Mixin(TreeFeature.class)
public abstract class TreeFeatureMixin {
    @WrapOperation(
        method = "place(Lnet/minecraft/world/level/levelgen/feature/FeaturePlaceContext;)Z",
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Iterables;concat(Ljava/lang/Iterable;Ljava/lang/Iterable;Ljava/lang/Iterable;Ljava/lang/Iterable;)Ljava/lang/Iterable;", remap = false)
    )
    @SuppressWarnings("unchecked")
    private Iterable<BlockPos> treemendous$convert(final Iterable<BlockPos> roots, final Iterable<BlockPos> trunks, final Iterable<BlockPos> foliage,
        final Iterable<BlockPos> decorations, final Operation<Iterable<BlockPos>> join, @Local(argsOnly = true) final FeaturePlaceContext<TreeConfiguration> context) {
        WorldGenLevel level = context.level();
        Set<BlockPos> placed = (Set<BlockPos>) decorations;
        TreeConverter.convert(level, context.random(), (Set<BlockPos>) trunks, (Set<BlockPos>) foliage, (pos, state) -> {
            placed.add(pos.immutable());
            level.setBlock(pos, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
        });
        return join.call(roots, trunks, foliage, decorations);
    }
}
