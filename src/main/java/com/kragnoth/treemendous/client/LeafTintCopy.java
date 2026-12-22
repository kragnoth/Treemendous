package com.kragnoth.treemendous.client;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Tints a block like another mod's leaves. Looked up on use, so it does not matter which mod registers its tints first. */
record LeafTintCopy(BlockColors colors, BlockState leaves, int layer) implements BlockTintSource {
    private @Nullable BlockTintSource source() {
        return this.colors.getTintSource(this.leaves, this.layer);
    }

    @Override
    public int color(final BlockState state) {
        BlockTintSource source = this.source();
        return source == null ? -1 : source.color(this.leaves);
    }

    @Override
    public int colorInWorld(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
        BlockTintSource source = this.source();
        return source == null ? -1 : source.colorInWorld(this.leaves, level, pos);
    }

    @Override
    public int colorAsTerrainParticle(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
        BlockTintSource source = this.source();
        return source == null ? -1 : source.colorAsTerrainParticle(this.leaves, level, pos);
    }
}
