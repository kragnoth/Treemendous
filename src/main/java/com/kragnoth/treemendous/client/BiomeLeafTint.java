package com.kragnoth.treemendous.client;

import com.kragnoth.treemendous.ClientConfig;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Our leaves keep their own species colour but lean toward the biome's foliage colour: the texture is multiplied by
 * a blend of white and that colour, so they darken and pick up the biome's cast (murky in swamps, yellow in savanna).
 * Flowers and berries sit on an untinted overlay. In hand and in inventories the leaves show their own colour.
 */
final class BiomeLeafTint implements BlockColor {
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
    public int getColor(final BlockState state, final @Nullable BlockAndTintGetter level, final @Nullable BlockPos pos, final int layer) {
        if (level == null || pos == null || layer != 0) {
            return -1;
        }
        float strength = this.share * (float) ClientConfig.LEAF_BIOME_TINT.getAsDouble();
        int foliage = BiomeColors.getAverageFoliageColor(level, pos);
        return FastColor.ARGB32.color(255, blend(FastColor.ARGB32.red(foliage), strength), blend(FastColor.ARGB32.green(foliage), strength), blend(FastColor.ARGB32.blue(foliage), strength));
    }

    private static int blend(final int channel, final float strength) {
        return Mth.clamp(Math.round(255.0F + (channel - 255.0F) * strength), 0, 255);
    }
}
