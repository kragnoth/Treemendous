package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;

/**
 * One trunk placer for all our species: a straight 1x1 or 2x2 trunk (or several thin stems) with limbs that
 * spiral around it. Limbs are always face-connected, so they stay valid when TreeConverter thins them.
 */
public class LimbedTrunkPlacer extends TrunkPlacer {
    /** @param start fraction of the trunk height where the lowest limb leaves; @param rise blocks up per block out */
    public record Limbs(IntProvider count, IntProvider length, float start, float rise) {
        public static final Codec<Limbs> CODEC = RecordCodecBuilder.create(i -> i.group(
            IntProvider.codec(0, 16).fieldOf("count").forGetter(Limbs::count),
            IntProvider.codec(1, 6).fieldOf("length").forGetter(Limbs::length),
            Codec.floatRange(0.0F, 1.0F).fieldOf("start").forGetter(Limbs::start),
            Codec.floatRange(0.0F, 2.0F).fieldOf("rise").forGetter(Limbs::rise)
        ).apply(i, Limbs::new));
    }

    public static final MapCodec<LimbedTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i).and(i.group(
        Codec.intRange(1, 2).optionalFieldOf("width", 1).forGetter(t -> t.width),
        Codec.intRange(1, 3).optionalFieldOf("stems", 1).forGetter(t -> t.stems),
        Limbs.CODEC.fieldOf("limbs").forGetter(t -> t.limbs)
    )).apply(i, LimbedTrunkPlacer::new));

    /** Stem positions that never touch each other, so they read as separate stems. */
    private static final int[][] STEMS = {{0, 0}, {2, 1}, {-1, 2}};
    private static final float GOLDEN_ANGLE = 2.3999632F;

    private final int width;
    private final int stems;
    private final Limbs limbs;

    public LimbedTrunkPlacer(final int baseHeight, final int heightRandA, final int heightRandB, final int width, final int stems, final Limbs limbs) {
        super(baseHeight, heightRandA, heightRandB);
        this.width = width;
        this.stems = stems;
        this.limbs = limbs;
    }

    @Override
    protected TrunkPlacerType<?> type() {
        return ModRegistries.LIMBED_TRUNK.get();
    }

    @Override
    public List<FoliagePlacer.FoliageAttachment> placeTrunk(final LevelSimulatedReader level, final BiConsumer<BlockPos, BlockState> trunkSetter,
        final RandomSource random, final int treeHeight, final BlockPos origin, final TreeConfiguration config) {
        List<FoliagePlacer.FoliageAttachment> attachments = new ArrayList<>();
        Set<BlockPos> limbWood = new HashSet<>();
        int turn = random.nextInt(4);
        for (int stem = 0; stem < this.stems; stem++) {
            int sx = STEMS[stem][0];
            int sz = STEMS[stem][1];
            for (int r = 0; r < turn; r++) {
                int t = sx;
                sx = -sz;
                sz = t;
            }
            BlockPos base = origin.offset(sx, 0, sz);
            if (stem > 0 && !level.isStateAtPosition(base.below(), state -> state.isFaceSturdy(EmptyBlockGetter.INSTANCE, base.below(), Direction.UP))) {
                continue; // never leave an extra stem hanging over a ledge
            }
            int height = Math.max(2, stem == 0 ? treeHeight : treeHeight - random.nextInt(2));
            this.column(level, trunkSetter, random, height, base, config);
            attachments.add(new FoliagePlacer.FoliageAttachment(base.above(height), 0, this.width == 2));
        }

        int count = this.limbs.count().sample(random);
        float angle = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float along = count == 1 ? 1.0F : (float) i / (count - 1);
            int from = Math.min(treeHeight - 1, Math.round(treeHeight * Mth.lerp(along, this.limbs.start(), 0.95F)));
            attachments.add(this.limb(level, trunkSetter, random, origin.above(from), angle, config, limbWood));
            angle += GOLDEN_ANGLE + (random.nextFloat() - 0.5F) * 0.6F;
        }
        return attachments;
    }

    private void column(final LevelSimulatedReader level, final BiConsumer<BlockPos, BlockState> trunkSetter, final RandomSource random,
        final int height, final BlockPos base, final TreeConfiguration config) {
        for (int x = 0; x < this.width; x++) {
            for (int z = 0; z < this.width; z++) {
                BlockPos foot = base.offset(x, 0, z);
                setDirtAt(level, trunkSetter, random, foot.below(), config);
                for (int y = 0; y < height; y++) {
                    this.placeLog(level, trunkSetter, random, foot.above(y), config);
                }
            }
        }
    }

    /**
     * Walks out one axis at a time, stopping early if something is in the way or the next block would touch an earlier
     * limb: limbs running alongside each other read as combs once thinned.
     */
    private FoliagePlacer.FoliageAttachment limb(final LevelSimulatedReader level, final BiConsumer<BlockPos, BlockState> trunkSetter, final RandomSource random,
        final BlockPos from, final float angle, final TreeConfiguration config, final Set<BlockPos> limbWood) {
        int length = this.limbs.length().sample(random);
        float dx = Mth.cos(angle);
        float dz = Mth.sin(angle);
        // leave a 2x2 trunk from the side the limb is heading to
        BlockPos start = this.width == 2 ? from.offset(dx > 0 ? 1 : 0, 0, dz > 0 ? 1 : 0) : from;
        int tx = Math.round(dx * length);
        int tz = Math.round(dz * length);
        int ty = Math.round(this.limbs.rise() * length);
        int total = Math.abs(tx) + Math.abs(ty) + Math.abs(tz);
        BlockPos.MutableBlockPos at = start.mutable();
        List<BlockPos> placed = new ArrayList<>();
        int x = 0;
        int y = 0;
        int z = 0;
        for (int step = 1; step <= total; step++) {
            float progress = (float) step / total;
            float lagX = Math.abs(tx * progress - x);
            float lagY = Math.abs(ty * progress - y);
            float lagZ = Math.abs(tz * progress - z);
            Direction direction;
            if (step == 1 && (tx != 0 || tz != 0)) {
                lagY = -1.0F; // always leave the trunk sideways first
            }
            if (lagX >= lagY && lagX >= lagZ && x != tx) {
                direction = tx > 0 ? Direction.EAST : Direction.WEST;
            } else if (lagZ >= lagY && z != tz) {
                direction = tz > 0 ? Direction.SOUTH : Direction.NORTH;
            } else if (y != ty) {
                direction = Direction.UP;
            } else if (x != tx) {
                direction = tx > 0 ? Direction.EAST : Direction.WEST;
            } else {
                direction = tz > 0 ? Direction.SOUTH : Direction.NORTH;
            }
            at.move(direction);
            if (!this.isFree(level, at) || touchesLimb(limbWood, at)) {
                at.move(direction.getOpposite());
                break;
            }
            placed.add(at.immutable());
            x += direction.getStepX();
            y += direction.getStepY();
            z += direction.getStepZ();
            if (this.validTreePos(level, at)) {
                this.placeLog(level, trunkSetter, random, at, config, state -> state.trySetValue(RotatedPillarBlock.AXIS, direction.getAxis()));
            }
        }
        limbWood.addAll(placed);
        return new FoliagePlacer.FoliageAttachment(at.immutable(), 0, false);
    }

    private static boolean touchesLimb(final Set<BlockPos> limbWood, final BlockPos pos) {
        if (limbWood.contains(pos)) {
            return true;
        }
        for (Direction direction : Direction.values()) {
            if (limbWood.contains(pos.relative(direction))) {
                return true;
            }
        }
        return false;
    }
}
