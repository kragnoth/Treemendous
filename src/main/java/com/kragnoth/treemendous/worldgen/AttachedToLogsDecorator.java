package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

/** Mushrooms on fallen logs. Takes the same settings as the decorator of that name that vanilla has from 1.21.5 on. */
public class AttachedToLogsDecorator extends TreeDecorator {
    public static final MapCodec<AttachedToLogsDecorator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.floatRange(0.0F, 1.0F).fieldOf("probability").forGetter(d -> d.probability),
        BlockStateProvider.CODEC.fieldOf("block_provider").forGetter(d -> d.block),
        ExtraCodecs.nonEmptyList(Direction.CODEC.listOf()).fieldOf("directions").forGetter(d -> d.directions)
    ).apply(i, AttachedToLogsDecorator::new));

    private final float probability;
    private final BlockStateProvider block;
    private final List<Direction> directions;

    public AttachedToLogsDecorator(final float probability, final BlockStateProvider block, final List<Direction> directions) {
        this.probability = probability;
        this.block = block;
        this.directions = directions;
    }

    @Override
    protected TreeDecoratorType<?> type() {
        return ModRegistries.ATTACHED_TO_LOGS.get();
    }

    @Override
    public void place(final Context context) {
        RandomSource random = context.random();
        for (BlockPos log : context.logs()) {
            BlockPos pos = log.relative(Util.getRandom(this.directions, random));
            if (random.nextFloat() < this.probability && context.isAir(pos)) {
                context.setBlock(pos, this.block.getState(random, pos));
            }
        }
    }
}
