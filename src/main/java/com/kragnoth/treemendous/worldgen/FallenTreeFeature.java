package com.kragnoth.treemendous.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;

/**
 * A stump with its log lying a step or two away. Vanilla has a feature like it from 1.21.5 on; this takes the same
 * settings. The log only appears where all of it fits and lies on the ground, bar gaps of up to two blocks.
 */
public class FallenTreeFeature extends Feature<FallenTreeFeature.Settings> {
    public record Settings(BlockStateProvider trunk, IntProvider length, List<TreeDecorator> stumpDecorators, List<TreeDecorator> logDecorators)
        implements FeatureConfiguration {
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("trunk_provider").forGetter(Settings::trunk),
            IntProvider.codec(0, 16).fieldOf("log_length").forGetter(Settings::length),
            TreeDecorator.CODEC.listOf().fieldOf("stump_decorators").forGetter(Settings::stumpDecorators),
            TreeDecorator.CODEC.listOf().fieldOf("log_decorators").forGetter(Settings::logDecorators)
        ).apply(i, Settings::new));
    }

    private static final int MAX_GAP = 2;
    /** How far below the stump the log may lie. */
    private static final int MAX_DROP = 4;

    public FallenTreeFeature(final Codec<Settings> codec) {
        super(codec);
    }

    @Override
    public boolean place(final FeaturePlaceContext<Settings> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        Settings settings = context.config();
        BlockPos stump = context.origin();
        this.put(level, stump, settings.trunk().getState(random, stump));
        decorate(level, random, Set.of(stump), settings.stumpDecorators());

        Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int length = settings.length().sample(random) - 2; // what the stump and the gap take off the tree
        BlockPos start = ground(level, stump.relative(direction, 2 + random.nextInt(2)));
        if (start == null || !fits(level, start, direction, length)) {
            return true;
        }
        Set<BlockPos> log = new LinkedHashSet<>();
        for (int i = 0; i < length; i++) {
            BlockPos pos = start.relative(direction, i);
            this.put(level, pos, settings.trunk().getState(random, pos).trySetValue(RotatedPillarBlock.AXIS, direction.getAxis()));
            log.add(pos);
        }
        decorate(level, random, log, settings.logDecorators());
        return true;
    }

    private void put(final WorldGenLevel level, final BlockPos pos, final BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        this.markAboveForPostProcessing(level, pos);
    }

    /** The spot to lie on in this column, from one block above to a few below. */
    private static @org.jspecify.annotations.Nullable BlockPos ground(final WorldGenLevel level, final BlockPos column) {
        for (int y = 1; y >= -MAX_DROP; y--) {
            BlockPos pos = column.above(y);
            if (TreeFeature.validTreePos(level, pos) && liesOnGround(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean fits(final WorldGenLevel level, final BlockPos start, final Direction direction, final int length) {
        int gap = 0;
        for (int i = 0; i < length; i++) {
            BlockPos pos = start.relative(direction, i);
            gap = liesOnGround(level, pos) ? 0 : gap + 1;
            if (gap > MAX_GAP || !TreeFeature.validTreePos(level, pos)) {
                return false;
            }
        }
        return true;
    }

    private static boolean liesOnGround(final WorldGenLevel level, final BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static void decorate(final WorldGenLevel level, final RandomSource random, final Set<BlockPos> logs, final List<TreeDecorator> decorators) {
        if (!decorators.isEmpty()) {
            TreeDecorator.Context context = new TreeDecorator.Context(level,
                (pos, state) -> level.setBlock(pos, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE), random, logs, Set.of(), Set.of());
            decorators.forEach(decorator -> decorator.place(context));
        }
    }
}
