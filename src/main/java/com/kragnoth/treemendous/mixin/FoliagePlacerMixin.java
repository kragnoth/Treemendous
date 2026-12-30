package com.kragnoth.treemendous.mixin;

import com.kragnoth.treemendous.block.BranchBlock;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Leafy branches are in #minecraft:replaceable_by_trees so a trunk can grow through another tree's crown. Leaves do not
 * need to: a leaf in place of a leafy branch cuts the limb, and the rest of it is lost.
 */
@Mixin(FoliagePlacer.class)
public abstract class FoliagePlacerMixin {
    @ModifyExpressionValue(
        method = "tryPlaceLeaf",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/feature/TreeFeature;validTreePos(Lnet/minecraft/world/level/LevelSimulatedReader;Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean treemendous$keepBranches(final boolean valid, @Local(argsOnly = true) final LevelSimulatedReader level, @Local(argsOnly = true) final BlockPos pos) {
        return valid && !level.isStateAtPosition(pos, state -> state.is(BranchBlock.LEAFY_BRANCHES));
    }
}
