package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.Config;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.jspecify.annotations.Nullable;

/**
 * Converts trees that do not come from vanilla's TreeFeature. Many mods grow trees with a feature class of their own
 * (Team Abnormals' Blueprint, Twilight Forest, Regions Unexplored, Oh The Trees You'll Grow). Instead of a hook for each,
 * this notes the logs and leaves such a feature places and converts them once it is done, if they add up to a tree.
 */
public final class WriteRecorder {
    /** More than any single tree; a feature that places this much is something else. */
    private static final int MAX_WRITES = 16384;
    /** Fallen logs and stumps have no crown. */
    private static final int MIN_LEAVES = 5;
    private static final ThreadLocal<@Nullable WriteRecorder> CURRENT = new ThreadLocal<>();

    private final Set<BlockPos> logs = new LinkedHashSet<>();
    private final Set<BlockPos> leaves = new LinkedHashSet<>();

    private WriteRecorder() {}

    /** Runs {@code place}, which places {@code feature}, and converts what it grew if nothing else will. */
    public static boolean place(final Feature<?> feature, final WorldGenLevel level, final RandomSource random, final BooleanSupplier place) {
        WriteRecorder outer = CURRENT.get();
        WriteRecorder recorder = isUnknown(feature) ? new WriteRecorder() : null;
        if (outer == null && recorder == null) {
            return place.getAsBoolean();
        }
        CURRENT.set(recorder); // a tree inside another feature (a selector, a patch) is that tree's business alone
        boolean placed;
        try {
            placed = place.getAsBoolean();
        } finally {
            if (outer == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(outer);
            }
        }
        if (placed && recorder != null && recorder.isTree(level)) {
            TreeConverter.convert(level, random, recorder.logs, recorder.leaves,
                (pos, state) -> level.setBlock(pos, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE));
        }
        return placed;
    }

    /** TreeFeature has its own hook, and vanilla's other features are not trees. */
    private static boolean isUnknown(final Feature<?> feature) {
        return !(feature instanceof TreeFeature) && !(feature instanceof ClimateTreesFeature) && !(feature instanceof FallenOrStandingFeature) && !(feature instanceof FallenTreeFeature)
            && !feature.getClass().getName().startsWith("net.minecraft.") && Config.CONVERT_MODDED.get();
    }

    /** Called for every block a level sets, so it has to be quick when nothing is being recorded. */
    public static void wrote(final BlockPos pos, final BlockState state) {
        WriteRecorder recorder = CURRENT.get();
        if (recorder == null) {
            return;
        }
        if (state.is(BlockTags.LOGS)) {
            recorder.logs.add(pos.immutable());
        } else if (state.is(BlockTags.LEAVES)) {
            recorder.leaves.add(pos.immutable());
        }
    }

    private boolean isTree(final WorldGenLevel level) {
        if (this.logs.isEmpty() || this.leaves.size() < MIN_LEAVES || this.logs.size() + this.leaves.size() > MAX_WRITES) {
            return false;
        }
        // a trunk lying down is a fallen tree, or one grown sideways: there the lowest logs are not the trunk
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (BlockPos pos : this.logs) {
            if (level.getBlockState(pos).is(BlockTags.LOGS)) {
                low = Math.min(low, pos.getY());
                high = Math.max(high, pos.getY());
            }
        }
        return high - low >= 2;
    }
}
