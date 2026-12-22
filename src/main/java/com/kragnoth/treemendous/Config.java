package com.kragnoth.treemendous;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue BRANCHES_DROP_LOGS = BUILDER
        .comment("Branches and leafy branches drop their wood's normal log. Set false to make them drop the branch block instead.")
        .define("branchesDropLogs", true);
    public static final ModConfigSpec.BooleanValue CONVERT_OWN = BUILDER
        .comment("Give this mod's trees thin branches, offshoots and twigs when they generate or grow.")
        .define("convertOwnTrees", true);
    public static final ModConfigSpec.BooleanValue CONVERT_VANILLA = BUILDER
        .comment("Do the same to vanilla trees.")
        .define("convertVanillaTrees", true);
    public static final ModConfigSpec.BooleanValue CONVERT_MODDED = BUILDER
        .comment("Do the same to other mods' trees. To leave their blocks out altogether, see treemendous-startup.toml.")
        .define("convertModdedTrees", true);
    public static final ModConfigSpec.DoubleValue OFFSHOOTS = BUILDER
        .comment("Leafy offshoots per canopy block. 0 disables them.")
        .defineInRange("offshootDensity", 0.077, 0.0, 0.5);
    public static final ModConfigSpec.DoubleValue TWIGS = BUILDER
        .comment("Multiplier for twigs on logs and leaves. 0 disables them; lower this first if you need FPS.")
        .defineInRange("twigDensity", 1.0, 0.0, 4.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}
}
