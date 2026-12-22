package com.kragnoth.treemendous;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Options that decide which blocks exist, so they are read before registration (ModConfig.Type.STARTUP) and need a
 * restart. Client and server must agree on them, like on the mod list itself.
 */
public final class StartupConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue MODDED_BRANCHES = BUILDER
        .comment("Find other mods' trees at startup and make branches, leafy branches and twigs for them.",
            "This file decides which blocks exist: it must be the same on the client and the server.")
        .define("moddedBranches", true);
    public static final ModConfigSpec.IntValue MAX_PAIRS_PER_MOD = BUILDER
        .comment("Skip a mod that has more log and leaf pairs than this, e.g. Productive Trees with its 160 woods.",
            "Each pair adds up to 134 block states.")
        .defineInRange("maxPairsPerMod", 120, 0, 4096);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXCLUDED = BUILDER
        .comment("Mod ids, or single logs or leaves, that get no branches: [\"somemod\", \"othermod:odd_log\"]")
        .defineListAllowEmpty("excluded", List.of(), () -> "", o -> o instanceof String);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXTRA_PAIRS = BUILDER
        .comment("Pairs the search misses, as log=leaves: [\"somemod:odd_trunk=somemod:odd_crown\"]")
        .defineListAllowEmpty("extraPairs", List.of(), () -> "", o -> o instanceof String s && s.indexOf('=') > 0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private StartupConfig() {}
}
