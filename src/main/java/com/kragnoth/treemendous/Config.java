package com.kragnoth.treemendous;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Every feature has a switch here. Off means it stops generating, dropping, being craftable and being listed in creative.
 * Its blocks stay registered, so what is already placed in a world is never lost.
 * Recipes read this through data/ConfigCondition, loot through data/ConfigLootCondition, both by the switch's name.
 */
public final class Config {
    public enum Decay { AUTO, LEAVES, FAST }

    /**
     * Mods that make leaves decay fast. Each does it for leaf blocks alone (#minecraft:leaves, or LeavesBlock and its
     * distance), so there is nothing of theirs that branches could join in with.
     */
    private static final List<String> FAST_DECAY_MODS = List.of("leavesbegone", "accelerateddecay", "rapid_leaf_decay", "instant_leaf_decay",
        "fastleafdecay", "treeharvester");
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    /** Switches that data files may name. */
    private static final Map<String, ModConfigSpec.BooleanValue> SWITCHES = new HashMap<>();
    private static final List<String> SPECIES = List.of("alder", "ash", "aspen", "banyan", "blackthorn", "cedar", "ebony", "elder", "hazel", "hemlock",
        "ironwood", "olive", "poplar", "rowan", "silverbell", "willow", "yew");

    // ---- these came first and stay outside any section, so existing config files keep their values

    public static final ModConfigSpec.BooleanValue BRANCHES_DROP_LOGS = BUILDER
        .comment("Branches and leafy branches drop their wood's normal log. Set false to make them drop the branch block instead.")
        .define("branchesDropLogs", true);
    public static final ModConfigSpec.DoubleValue BRANCH_LOG_CHANCE = BUILDER
        .comment("How often a branch drops that log, as there is less wood in it. 1 is always. Not used when branchesDropLogs is false.")
        .defineInRange("branchLogChance", 0.25, 0.0, 1.0);
    public static final ModConfigSpec.EnumValue<Decay> BRANCH_DECAY = BUILDER
        .comment("How fast branches go once nothing holds them up. LEAVES: like leaves, about a minute each, and randomTickSpeed counts.",
            "FAST: in a second or two. AUTO: FAST if a mod that makes leaves decay fast is installed, otherwise LEAVES.")
        .defineEnum("branchDecay", Decay.AUTO);
    public static final ModConfigSpec.BooleanValue CONVERT_OWN = BUILDER
        .comment("Give this mod's trees thin branches, offshoots and twigs when they generate or grow.",
            "The parts can be switched off one by one under [branches].")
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
    public static final ModConfigSpec.DoubleValue TWIG_DENSITY = BUILDER
        .comment("Multiplier for twigs on logs and leaves. 0 disables them; lower this first if you need FPS.")
        .defineInRange("twigDensity", 1.0, 0.0, 4.0);

    // ---- [trees]

    public static final ModConfigSpec.BooleanValue TREES;
    public static final ModConfigSpec.BooleanValue FALLEN_TREES;
    public static final ModConfigSpec.BooleanValue FRUIT;
    private static final Map<String, ModConfigSpec.BooleanValue> TREE_SPECIES = new LinkedHashMap<>();

    static {
        BUILDER.comment("Our trees. Only newly generated chunks change. Saplings you already have still grow.").push("trees");
        TREES = BUILDER.comment("Generate our trees at all.").define("generate", true);
        FALLEN_TREES = BUILDER.comment("Some of our trees generate as a stump with a log beside it. Off: they stand.").define("fallenTrees", true);
        FRUIT = named("fruit", BUILDER.comment("Hazel, elder, rowan, blackthorn, banyan and olive leaves drop nuts, berries, figs and olives."));
        BUILDER.comment("Off: that tree does not generate and its wood is not listed in creative.").push("species");
        for (String wood : SPECIES) {
            TREE_SPECIES.put(wood, BUILDER.define(wood, true));
        }
        BUILDER.pop(2);
    }

    // ---- [branches]

    public static final ModConfigSpec.BooleanValue THIN_LIMBS;
    public static final ModConfigSpec.BooleanValue LEAFY_BRANCHES;
    public static final ModConfigSpec.BooleanValue TWIGS;
    public static final ModConfigSpec.BooleanValue HANGING_ROOTS;
    public static final ModConfigSpec.BooleanValue ROOTS;
    public static final ModConfigSpec.BooleanValue CATKINS_AND_CONES;
    public static final ModConfigSpec.BooleanValue BRANCH_RECIPES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NO_BRANCHES;

    static {
        BUILDER.comment("What trees get, whoever made them: ours, vanilla's and other mods'. Only newly grown trees change.").push("branches");
        THIN_LIMBS = BUILDER.comment("Logs outside the trunk become thin branches. Off: they stay full logs.").define("thinLimbs", true);
        LEAFY_BRANCHES = BUILDER.comment("Branches inside the crown carry leaves, and leafy offshoots grow. Off: only bare branches.").define("leafyBranches", true);
        TWIGS = BUILDER.comment("Twigs on logs and leaves. For fewer instead of none, see twigDensity.").define("twigs", true);
        HANGING_ROOTS = BUILDER.comment("Thin roots hanging from banyan limbs.").define("hangingRoots", true);
        ROOTS = BUILDER.comment("Roots sloping into the ground around willow and alder trunks.").define("trunkRoots", true);
        CATKINS_AND_CONES = BUILDER.comment("Catkins under hazel and alder, cones under hemlock, white bells under silverbell.").define("catkinsAndCones", true);
        BRANCH_RECIPES = named("branchRecipes", BUILDER.comment("Branches and leafy branches can be crafted. Applies after /reload."));
        NO_BRANCHES = BUILDER.comment("Woods whose trees are left alone: a wood of ours or vanilla's, a mod, or a log or leaves of a mod, e.g.",
                "[\"birch\", \"willow\", \"somemod\", \"othermod:maple_log\"]")
            .defineListAllowEmpty("excludedWoods", List.of(), () -> "", o -> o instanceof String);
        BUILDER.pop();
    }

    // ---- [doors]

    public static final ModConfigSpec.BooleanValue DOOR_STYLES;
    public static final ModConfigSpec.BooleanValue TRAPDOOR_STYLES;

    static {
        BUILDER.comment("Every vanilla design in every wood. The normal doors of our own woods are not affected.",
            "Recipes change after /reload, creative and JEI after rejoining the world.").push("doors");
        DOOR_STYLES = named("doorStyles", BUILDER.comment("Door designs."));
        TRAPDOOR_STYLES = named("trapdoorStyles", BUILDER.comment("Trapdoor designs."));
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}

    private static ModConfigSpec.BooleanValue named(final String name, final ModConfigSpec.Builder builder) {
        ModConfigSpec.BooleanValue value = builder.define(name, true);
        SWITCHES.put(name, value);
        return value;
    }

    public static boolean branchesDecayFast() {
        Decay decay = BRANCH_DECAY.get();
        return decay == Decay.FAST || decay == Decay.AUTO && FAST_DECAY_MODS.stream().anyMatch(ModList.get()::isLoaded);
    }

    /** Whether data files may name this switch. */
    public static boolean isSwitch(final String name) {
        return SWITCHES.containsKey(name);
    }

    public static boolean isOn(final String name) {
        return SWITCHES.get(name).get();
    }

    /** The switch of one of our species; anything else counts as on. */
    public static boolean speciesOn(final String wood) {
        ModConfigSpec.BooleanValue value = TREE_SPECIES.get(wood);
        return value == null || value.get();
    }
}
