package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;

/** Rounded leaf cluster of any proportion: flat cedar pads, poplar columns, willow domes with hanging curtains. */
public class EllipsoidFoliagePlacer extends FoliagePlacer {
    public static final MapCodec<EllipsoidFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i).and(i.group(
        Codec.intRange(1, 24).fieldOf("height").forGetter(p -> p.height),
        Codec.floatRange(0.0F, 1.0F).optionalFieldOf("roughness", 0.3F).forGetter(p -> p.roughness),
        Codec.floatRange(0.0F, 1.0F).optionalFieldOf("droop_chance", 0.0F).forGetter(p -> p.droopChance),
        Codec.intRange(0, 6).optionalFieldOf("droop_length", 0).forGetter(p -> p.droopLength)
    )).apply(i, EllipsoidFoliagePlacer::new));

    /** Leaves further than this from their attachment would decay. */
    private static final int MAX_REACH = 6;

    private final int height;
    private final float roughness;
    private final float droopChance;
    private final int droopLength;

    public EllipsoidFoliagePlacer(final IntProvider radius, final IntProvider offset, final int height, final float roughness,
        final float droopChance, final int droopLength) {
        super(radius, offset);
        this.height = height;
        this.roughness = roughness;
        this.droopChance = droopChance;
        this.droopLength = droopLength;
    }

    @Override
    protected FoliagePlacerType<?> type() {
        return ModRegistries.ELLIPSOID_FOLIAGE.get();
    }

    /** {@code offset} is how far the cluster reaches above its attachment. */
    @Override
    protected void createFoliage(final LevelSimulatedReader level, final FoliageSetter foliageSetter, final RandomSource random, final TreeConfiguration config,
        final int treeHeight, final FoliageAttachment attachment, final int foliageHeight, final int leafRadius, final int offset) {
        float rx = leafRadius + attachment.radiusOffset() + 0.4F;
        float ry = this.height / 2.0F + 0.01F;
        float shift = attachment.doubleTrunk() ? 0.5F : 0.0F;
        int reach = (int) Math.ceil(rx);
        float middle = offset - (this.height - 1) / 2.0F;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach + 1; dx++) {
            for (int dz = -reach; dz <= reach + 1; dz++) {
                float flat = (sq(dx - shift) + sq(dz - shift)) / sq(rx);
                int lowest = Integer.MAX_VALUE;
                for (int dy = offset; dy > offset - this.height; dy--) {
                    if (flat + sq((dy - middle) / ry) < 1.0F - random.nextFloat() * this.roughness) {
                        pos.setWithOffset(attachment.pos(), dx, dy, dz);
                        if (tryPlaceLeaf(level, foliageSetter, random, config, pos)) {
                            lowest = dy;
                        }
                    }
                }
                if (lowest != Integer.MAX_VALUE && this.droopLength > 0 && flat > 0.35F && random.nextFloat() < this.droopChance) {
                    int length = 1 + random.nextInt(this.droopLength);
                    for (int dy = lowest - 1; dy >= lowest - length && Math.abs(dx) + Math.abs(dz) + Math.abs(dy) <= MAX_REACH; dy--) {
                        pos.setWithOffset(attachment.pos(), dx, dy, dz);
                        if (!tryPlaceLeaf(level, foliageSetter, random, config, pos)) {
                            break;
                        }
                    }
                }
            }
        }
    }

    private static float sq(final float v) {
        return v * v;
    }

    @Override
    public int foliageHeight(final RandomSource random, final int treeHeight, final TreeConfiguration config) {
        return this.height;
    }

    @Override
    protected boolean shouldSkipLocation(final RandomSource random, final int dx, final int y, final int dz, final int currentRadius, final boolean doubleTrunk) {
        return false; // unused: createFoliage does its own shape test
    }
}
