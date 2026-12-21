package com.kragnoth.treemendous;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue LEAF_BIOME_TINT = BUILDER
        .comment("How far this mod's leaves lean toward the biome's foliage colour. 0 keeps each species' own colour everywhere,",
            "1 multiplies it by the full biome colour, as vanilla does with its grey leaves. Reload chunks (F3+A) to see a change.")
        .defineInRange("leafBiomeTint", 0.65, 0.0, 1.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}
}
