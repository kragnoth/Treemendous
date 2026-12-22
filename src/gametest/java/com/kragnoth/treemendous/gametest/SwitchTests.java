package com.kragnoth.treemendous.gametest;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.PendantBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.ModBlocks;
import com.kragnoth.treemendous.registry.ModFoods;
import com.kragnoth.treemendous.registry.ModRegistries;
import com.kragnoth.treemendous.worldgen.FallenOrStandingFeature;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Every switch in the config does what it says. Switches are put back before a test returns, so others never see them. */
final class SwitchTests {
    static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of("switches_branches", SwitchTests::branches, "switches_data", SwitchTests::data,
        "switches_fallen_trees", SwitchTests::fallenTrees);

    private SwitchTests() {}

    private record Counts(int bare, int leafy, int twigs, int hanging, int roots) {}

    private static Counts grow(final GameTestHelper test, final String tree) {
        ServerLevel level = test.getLevel();
        BlockPos origin = test.absolutePos(new BlockPos(24, 1, 24));
        int[] n = new int[5];
        for (int seed = 0; seed < 8; seed++) {
            for (BlockPos pos : area(origin)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-14, -1, -14), origin.offset(14, -1, 14))) {
                level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.parse(tree)))
                .value().place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed), origin);
            for (BlockPos pos : area(origin)) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof BranchBlock) {
                    n[state.is(BranchBlock.LEAFY_BRANCHES) ? 1 : 0]++;
                    boolean hangs = !level.getBlockState(pos.below()).is(BlockTags.LOGS) && !state.is(BranchBlock.LEAFY_BRANCHES)
                        && level.getBlockState(pos.above()).getBlock() instanceof BranchBlock && level.getBlockState(pos.above(2)).getBlock() instanceof BranchBlock;
                    n[4] += hangs ? 1 : 0;
                } else if (state.getBlock() instanceof TwigsBlock) {
                    n[2]++;
                } else if (state.getBlock() instanceof PendantBlock) {
                    n[3]++;
                }
            }
        }
        return new Counts(n[0], n[1], n[2], n[3], n[4]);
    }

    private static Iterable<BlockPos> area(final BlockPos origin) {
        return BlockPos.betweenClosed(origin.offset(-14, 0, -14), origin.offset(14, 30, 14));
    }

    private static Counts without(final GameTestHelper test, final ModConfigSpec.BooleanValue option, final String tree) {
        boolean before = option.get();
        option.set(false);
        try {
            return grow(test, tree);
        } finally {
            option.set(before);
        }
    }

    private static void check(final GameTestHelper test, final boolean ok, final String what) {
        if (!ok) {
            test.fail(what);
        }
    }

    private static void branches(final GameTestHelper test) {
        if (!Config.THIN_LIMBS.get() || !Config.CONVERT_OWN.get()) {
            test.succeed(); // run with features switched off on purpose
            return;
        }
        Counts all = grow(test, "treemendous:banyan");
        check(test, all.bare > 0 && all.leafy > 0 && all.twigs > 0 && all.roots > 0, "banyan is missing something with everything on: " + all);
        Counts full = without(test, Config.THIN_LIMBS, "minecraft:fancy_oak");
        check(test, full.bare == 0 && full.twigs > 0 && full.leafy > 0, "thinLimbs off: " + full);
        Counts bare = without(test, Config.LEAFY_BRANCHES, "minecraft:fancy_oak");
        check(test, bare.leafy == 0 && bare.bare > 0 && bare.twigs > 0, "leafyBranches off: " + bare);
        Counts shrub = without(test, Config.THIN_LIMBS, "treemendous:hazel");
        check(test, shrub.bare == 0, "thinLimbs off on a shrub: " + shrub);
        Counts twigless = without(test, Config.TWIGS, "minecraft:oak");
        check(test, twigless.twigs == 0 && twigless.leafy > 0, "twigs off: " + twigless);
        Counts rootless = without(test, Config.HANGING_ROOTS, "treemendous:banyan");
        check(test, rootless.roots < all.roots && rootless.bare > 0, "hangingRoots off: " + rootless + " instead of " + all);
        check(test, grow(test, "treemendous:hazel").hanging > 0, "hazel has no catkins");
        check(test, without(test, Config.CATKINS_AND_CONES, "treemendous:hazel").hanging == 0, "catkinsAndCones off, but there are some");
        check(test, grow(test, "treemendous:silverbell").hanging > 0, "silverbell has no bells");
        check(test, roots(test) > 0, "willow has no roots");
        BlockPos foot = test.absolutePos(new BlockPos(24, 1, 24));
        test.getLevel().setBlock(foot, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(test, countRoots(test) == 0, "roots stay after the trunk's foot is cut");
        Config.ROOTS.set(false);
        try {
            check(test, roots(test) == 0, "trunkRoots off, but there are some");
        } finally {
            Config.ROOTS.set(true);
        }
        List<? extends String> before = Config.NO_BRANCHES.get();
        Config.NO_BRANCHES.set(List.of("birch", "treemendous:ash_log"));
        try {
            for (String tree : List.of("minecraft:birch", "treemendous:ash")) {
                Counts none = grow(test, tree);
                check(test, none.equals(new Counts(0, 0, 0, 0, 0)), tree + " is excluded but got " + none);
            }
            check(test, grow(test, "minecraft:oak").leafy > 0, "oak was excluded along with birch");
        } finally {
            Config.NO_BRANCHES.set(before);
        }
        test.succeed();
    }

    private static int roots(final GameTestHelper test) {
        grow(test, "treemendous:willow");
        return countRoots(test);
    }

    /** Roots next to the trunk's foot. */
    private static int countRoots(final GameTestHelper test) {
        BlockPos foot = test.absolutePos(new BlockPos(24, 1, 24));
        return (int) net.minecraft.core.Direction.Plane.HORIZONTAL.stream()
            .filter(side -> test.getLevel().getBlockState(foot.relative(side)).getBlock() instanceof com.kragnoth.treemendous.block.RootBlock).count();
    }

    private static void fallenTrees(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        var features = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE);
        var always = new ConfiguredFeature<>(ModRegistries.FALLEN_OR_STANDING.get(), new FallenOrStandingFeature.Settings(
            features.getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, Treemendous.id("poplar"))),
            features.getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, Treemendous.id("fallen_poplar"))), 1.0F));
        BlockPos origin = test.absolutePos(new BlockPos(24, 1, 24));
        boolean before = Config.FALLEN_TREES.get();
        try {
            for (boolean on : new boolean[] {true, false}) {
                Config.FALLEN_TREES.set(on);
                for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-20, -1, -20), origin.offset(20, 30, 20))) {
                    level.setBlock(pos, (pos.getY() < origin.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                always.place(level, level.getChunkSource().getGenerator(), RandomSource.create(3), origin);
                boolean stands = level.getBlockState(origin.above(4)).is(BlockTags.LOGS);
                check(test, stands != on, "fallenTrees " + on + ", but the tree " + (stands ? "stands" : "does not stand"));
            }
        } finally {
            Config.FALLEN_TREES.set(before);
        }
        test.succeed();
    }

    /** Compares loaded data with the config as it is, so this also works in a run with switches off. */
    private static void data(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        for (String recipe : List.of("oak_branch", "willow_leafy_branch")) {
            check(test, hasRecipe(level, recipe) == Config.BRANCH_RECIPES.get(), recipe + " recipe does not follow the config");
        }
        check(test, hasRecipe(level, "restyle/oak_door_to_spruce") == Config.DOOR_STYLES.get(), "door recipes do not follow the config");
        check(test, hasRecipe(level, "restyle/oak_trapdoor_to_spruce") == Config.TRAPDOOR_STYLES.get(), "trapdoor recipes do not follow the config");
        check(test, hasRecipe(level, "alder_door") && hasRecipe(level, "olive_door"), "the normal alder door lost its recipe");
        TagKey<net.minecraft.world.item.Item> hidden = TagKey.create(Registries.ITEM, Identifier.parse("c:hidden_from_recipe_viewers"));
        check(test, new ItemStack(ModBlocks.ALDER.door.get()).is(hidden) == Config.DOOR_STYLES.get(), "alder door hidden from JEI does not follow the config");
        check(test, new ItemStack(ModBlocks.ALDER.trapdoor.get()).is(hidden) == Config.TRAPDOOR_STYLES.get(), "alder trapdoor hidden from JEI does not follow the config");

        boolean before = Config.FRUIT.get();
        try {
            for (boolean on : new boolean[] {true, false}) {
                Config.FRUIT.set(on);
                boolean found = false;
                for (int i = 0; i < 2000; i++) {
                    found |= Block.getDrops(ModBlocks.HAZEL.leaves.get().defaultBlockState(), level, test.absolutePos(BlockPos.ZERO), null).stream()
                        .anyMatch(stack -> stack.is(ModFoods.HAZELNUT.get()));
                }
                check(test, found == on, "fruit " + on + ", but hazelnuts dropped: " + found);
                check(test, ModRegistries.isListed(ModFoods.HAZELNUT.get()) == on, "creative does not follow the fruit switch");
            }
        } finally {
            Config.FRUIT.set(before);
        }
        check(test, ModRegistries.isListed(ModBlocks.ELDER.log.get().asItem()) == Config.speciesOn("elder"), "elder wood in creative does not follow the config");
        test.succeed();
    }

    private static boolean hasRecipe(final ServerLevel level, final String name) {
        return level.getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Treemendous.id(name))).isPresent();
    }
}
