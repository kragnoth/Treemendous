package com.kragnoth.treemendous.worldgen;

import com.kragnoth.treemendous.Config;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** A tree, or now and then the same tree fallen, unless fallen trees are switched off. */
public class FallenOrStandingFeature extends Feature<FallenOrStandingFeature.Settings> {
    public record Settings(Holder<ConfiguredFeature<?, ?>> standing, Holder<ConfiguredFeature<?, ?>> fallen, float chance) implements FeatureConfiguration {
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
            ConfiguredFeature.CODEC.fieldOf("standing").forGetter(Settings::standing),
            ConfiguredFeature.CODEC.fieldOf("fallen").forGetter(Settings::fallen),
            Codec.floatRange(0.0F, 1.0F).fieldOf("fallen_chance").forGetter(Settings::chance)
        ).apply(i, Settings::new));

        @Override
        public Stream<ConfiguredFeature<?, ?>> getFeatures() {
            return Stream.of(this.standing, this.fallen).flatMap(tree -> tree.value().getFeatures());
        }
    }

    public FallenOrStandingFeature(final Codec<Settings> codec) {
        super(codec);
    }

    @Override
    public boolean place(final FeaturePlaceContext<Settings> context) {
        Settings settings = context.config();
        // rolled either way, so switching fallen trees off leaves every other tree where it was
        boolean falls = context.random().nextFloat() < settings.chance() && Config.FALLEN_TREES.get();
        return (falls ? settings.fallen() : settings.standing()).value()
            .place(context.level(), context.chunkGenerator(), context.random(), context.origin());
    }
}
