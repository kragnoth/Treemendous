package com.kragnoth.treemendous.client;

import com.kragnoth.treemendous.ClientConfig;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Our leaves keep their own species colour but lean toward the biome's foliage colour: the texture is multiplied by
 * a blend of white and that colour, so they darken and pick up the biome's cast (murky in swamps, yellow in savanna).
 * Flowers and berries sit on an untinted overlay. In hand and in inventories the leaves show their own colour.
 */
final class BiomeLeafTint implements BlockTintSource {
    private static final BiomeLeafTint NORMAL = new BiomeLeafTint(1.0F);
    /** Olive is silver-green because of its leaves, not its climate, and savanna's yellow would turn it brown. */
    private static final BiomeLeafTint FAINT = new BiomeLeafTint(0.3F);

    private final float share;

    private BiomeLeafTint(final float share) {
        this.share = share;
    }

    static BiomeLeafTint of(final String wood) {
        return wood.equals("olive") ? FAINT : NORMAL;
    }

    @Override
    public int color(final BlockState state) {
        return -1;
    }

    @Override
    public int colorInWorld(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
        float strength = this.share * (float) ClientConfig.LEAF_BIOME_TINT.getAsDouble();
        int foliage = BiomeColors.getAverageFoliageColor(level, pos);
        return ARGB.color(255, blend(ARGB.red(foliage), strength), blend(ARGB.green(foliage), strength), blend(ARGB.blue(foliage), strength));
    }

    private static int blend(final int channel, final float strength) {
        return Mth.clamp(Math.round(255.0F + (channel - 255.0F) * strength), 0, 255);
    }
}
