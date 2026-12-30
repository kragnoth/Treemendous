package com.kragnoth.treemendous.mixin.timber;

import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Profet's Timber only takes a branch for part of a tree when branch and log are from the same mod, even with the branch
 * in #timber:branches. Our branches on vanilla's and other mods' logs are not, so it saw a bare pole and refused to fell
 * it unless leaves happened to touch the trunk itself. The other way round it took any of our branches for part of any
 * of our trees, so a felled ash stripped the limbs off the oak next to it. The answer here is exact both ways.
 */
@Pseudo
@Mixin(targets = "io.github.profetgit.vanillatimber.server.Wood", remap = false)
abstract class WoodMixin {
    /** Timber's own list of blocks that are never part of a tree. */
    @Unique
    private static final TagKey<Block> NEVER = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("timber", "never"));

    @Inject(method = "sameWood", at = @At("HEAD"), cancellable = true)
    private static void treemendous$ourBranches(final Block trunk, final BlockState state, final CallbackInfoReturnable<Boolean> cir) {
        if (state.getBlock() instanceof BranchBlock) {
            cir.setReturnValue(!state.is(NEVER) && BranchSet.isBranchOf(trunk, state.getBlock()));
        }
    }
}
