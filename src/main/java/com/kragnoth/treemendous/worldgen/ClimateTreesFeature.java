package com.kragnoth.treemendous.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Picks a tree species from the climate at the spot instead of from a biome list, so it works in any biome mod.
 * Temperature is the biome's own, cooled with altitude; wetness blends the biome's downfall with the world's
 * humidity noise, which gives groves and gradients inside a biome.
 * <p>
 * Our trees mix into woodland that is already there rather than making their own: how often one grows follows the
 * leaf cover around the spot, which this step reads after the biome's own trees. Open plains and deserts stay open.
 * Place it on the MOTION_BLOCKING_NO_LEAVES heightmap, so spots under a canopy reach the ground.
 */
public class ClimateTreesFeature extends Feature<ClimateTreesFeature.Config> {
    public record Range(float min, float max) {
        public static final Codec<Range> CODEC = Codec.FLOAT.listOf(2, 2).xmap(l -> new Range(l.get(0), l.get(1)), r -> List.of(r.min, r.max));

        /** 1 inside the range, fading linearly to 0 over {@code soft} outside it. */
        float fit(final float value, final float soft) {
            float outside = Math.max(this.min - value, value - this.max);
            return Mth.clamp(1.0F - outside / soft, 0.0F, 1.0F);
        }
    }

    /**
     * @param name the wood, for its config switch; empty for species a data pack adds
     * @param nearWater 0 = does not care, 1 = only grows close to water
     */
    public record Species(String name, Holder<PlacedFeature> feature, Range temperature, Range wetness, Range altitude, float nearWater, float weight) {
        private static final Range ANY_ALTITUDE = new Range(-4096.0F, 4096.0F);
        public static final Codec<Species> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(Species::name),
            PlacedFeature.CODEC.fieldOf("feature").forGetter(Species::feature),
            Range.CODEC.fieldOf("temperature").forGetter(Species::temperature),
            Range.CODEC.fieldOf("wetness").forGetter(Species::wetness),
            Range.CODEC.optionalFieldOf("altitude", ANY_ALTITUDE).forGetter(Species::altitude),
            Codec.floatRange(0.0F, 1.0F).optionalFieldOf("near_water", 0.0F).forGetter(Species::nearWater),
            Codec.floatRange(0.0F, 16.0F).optionalFieldOf("weight", 1.0F).forGetter(Species::weight)
        ).apply(i, Species::new));
    }

    /**
     * @param density chance per attempt under full canopy; it scales with the leaf cover around the spot
     * @param excludedBiomes opt-out for biomes that must stay bare
     */
    public record Config(float density, HolderSet<Biome> excludedBiomes, List<Species> species) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.floatRange(0.0F, 8.0F).fieldOf("density").forGetter(Config::density),
            RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("excluded_biomes").forGetter(Config::excludedBiomes),
            Species.CODEC.listOf().fieldOf("species").forGetter(Config::species)
        ).apply(i, Config::new));

        @Override
        public Stream<Holder<ConfiguredFeature<?, ?>>> getSubFeatures() {
            return this.species.stream().flatMap(s -> s.feature().value().getFeatures());
        }
    }

    private static final float COOLING_PER_BLOCK = 0.00125F; // vanilla's own lapse rate
    private static final int[][] WATER_PROBES = {{4, 0}, {-4, 0}, {0, 4}, {0, -4}, {5, 5}, {-5, 5}, {5, -5}, {-5, -5}};
    /** Two rings, within the chunks a feature may read. */
    private static final int[][] CANOPY_PROBES = {
        {3, 0}, {-3, 0}, {0, 3}, {0, -3}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2},
        {6, 0}, {-6, 0}, {0, 6}, {0, -6}, {4, 4}, {-4, 4}, {4, -4}, {-4, -4}};

    public ClimateTreesFeature(final Codec<Config> codec) {
        super(codec);
    }

    @Override
    public boolean place(final FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        Config config = context.config();
        Holder<Biome> biome = level.getBiome(origin);
        if (!com.kragnoth.treemendous.Config.TREES.get()) { // our own Config record hides the import
            return false;
        }
        if (config.excludedBiomes().contains(biome)) {
            return false;
        }

        Climate.Sampler sampler = level.getLevel().getChunkSource().randomState().sampler();
        double humidity = sampler.humidity().compute(new DensityFunction.SinglePointContext(origin.getX(), origin.getY(), origin.getZ()));
        float downfall = Mth.clamp(biome.value().getModifiedClimateSettings().downfall(), 0.0F, 1.0F);
        float wetness = 0.6F * downfall + 0.4F * (float) Mth.clamp((humidity + 1.0) / 2.0, 0.0, 1.0);
        float cooling = Math.max(0, origin.getY() - (level.getSeaLevel() + 17)) * COOLING_PER_BLOCK;
        float temperature = biome.value().getBaseTemperature() - cooling;

        float canopy = canopy(level, origin);
        if (canopy <= 0.0F || random.nextFloat() >= canopy * config.density()) {
            return false;
        }

        Boolean water = null;
        float[] scores = new float[config.species().size()];
        float total = 0.0F;
        float best = 0.0F;
        for (int i = 0; i < scores.length; i++) {
            Species s = config.species().get(i);
            if (!com.kragnoth.treemendous.Config.speciesOn(s.name())) {
                continue;
            }
            float fit = s.temperature().fit(temperature, 0.12F) * s.wetness().fit(wetness, 0.10F) * s.altitude().fit(origin.getY(), 12.0F);
            if (fit > 0.0F && s.nearWater() > 0.0F) {
                if (water == null) {
                    water = nearWater(level, origin);
                }
                fit *= water ? 1.0F : 1.0F - s.nearWater();
            }
            best = Math.max(best, fit);
            scores[i] = fit * s.weight();
            total += scores[i];
        }
        // a poor match for every species means open ground, not a forced pick
        if (total <= 0.0F || random.nextFloat() >= best) {
            return false;
        }
        float pick = random.nextFloat() * total;
        for (int i = 0; i < scores.length; i++) {
            pick -= scores[i];
            if (pick < 0.0F && scores[i] > 0.0F) {
                return config.species().get(i).feature().value().place(level, context.chunkGenerator(), random, origin);
            }
        }
        return false;
    }

    /** Share of the spots around that are under leaves. */
    private static float canopy(final WorldGenLevel level, final BlockPos origin) {
        int covered = 0;
        for (int[] probe : CANOPY_PROBES) {
            int x = origin.getX() + probe[0];
            int z = origin.getZ() + probe[1];
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)) {
                covered++;
            }
        }
        return covered / (float) CANOPY_PROBES.length;
    }

    private static boolean nearWater(final WorldGenLevel level, final BlockPos origin) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int[] probe : WATER_PROBES) {
            int x = origin.getX() + probe[0];
            int z = origin.getZ() + probe[1];
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            if (Math.abs(top - origin.getY()) <= 4 && level.getFluidState(pos.set(x, top, z)).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }
}
