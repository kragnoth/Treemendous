package com.kragnoth.treemendous.gametest;

import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.worldgen.TreeConverter;
import com.mojang.serialization.Codec;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Trees other mods grow in ways vanilla never does, rebuilt from vanilla blocks so these run without any other mod. */
final class OddTreeTests {
    static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of(
        "odd_roots_below_trunk", OddTreeTests::rootsBelowTrunk,
        "odd_special_log_in_trunk", OddTreeTests::specialLogInTrunk,
        "odd_feature_class", OddTreeTests::otherFeatureClass,
        "odd_fallen_log", OddTreeTests::fallenLog,
        "odd_tree_inside_feature", OddTreeTests::treeInsideFeature,
        "odd_felled_beside_another", OddTreeTests::felledBesideAnother,
        "odd_felled_by_timber", OddTreeTests::felledByTimber,
        "odd_timber_spares_neighbour", OddTreeTests::timberSparesNeighbour);

    private static final ResourceLocation OWN_TREE = Treemendous.id("test_own_tree");
    private static final ResourceLocation FALLEN = Treemendous.id("test_fallen_log");
    private static final ResourceLocation WRAPPER = Treemendous.id("test_wrapper");
    private static final BlockState LOG = Blocks.OAK_LOG.defaultBlockState();
    private static final BlockState LEAVES = Blocks.OAK_LEAVES.defaultBlockState();

    private OddTreeTests() {}

    // ---------------------------------------------------------------------------------------------- features

    static void registerFeatures(final RegisterEvent event) {
        event.register(Registries.FEATURE, helper -> {
            helper.register(OWN_TREE, new OwnTree(NoneFeatureConfiguration.CODEC));
            helper.register(FALLEN, new FallenLog(NoneFeatureConfiguration.CODEC));
            helper.register(WRAPPER, new Wrapper(NoneFeatureConfiguration.CODEC));
        });
    }

    /** A tree that is not a TreeFeature and places its blocks directly, like those built on Blueprint. */
    private static final class OwnTree extends Feature<NoneFeatureConfiguration> {
        OwnTree(final Codec<NoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        public boolean place(final FeaturePlaceContext<NoneFeatureConfiguration> context) {
            buildCrown(context.level(), context.origin(), 7);
            for (int y = 0; y < 7; y++) {
                context.level().setBlock(context.origin().above(y), LOG, Block.UPDATE_CLIENTS);
            }
            for (int x = 1; x <= 2; x++) {
                context.level().setBlock(context.origin().offset(x, 5, 0), LOG.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), Block.UPDATE_CLIENTS);
            }
            return true;
        }
    }

    /** A log on its side with some leaves on it: must stay a log. */
    private static final class FallenLog extends Feature<NoneFeatureConfiguration> {
        FallenLog(final Codec<NoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        public boolean place(final FeaturePlaceContext<NoneFeatureConfiguration> context) {
            for (int x = 0; x < 6; x++) {
                context.level().setBlock(context.origin().east(x), LOG.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), Block.UPDATE_CLIENTS);
                context.level().setBlock(context.origin().east(x).above(), LEAVES, Block.UPDATE_CLIENTS);
            }
            return true;
        }
    }

    /** Places vanilla's fancy oak through its configured feature, as selectors and patches do. */
    private static final class Wrapper extends Feature<NoneFeatureConfiguration> {
        Wrapper(final Codec<NoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        public boolean place(final FeaturePlaceContext<NoneFeatureConfiguration> context) {
            return fancyOak(context.level()).place(context.level(), context.chunkGenerator(), context.random(), context.origin());
        }
    }

    private static ConfiguredFeature<?, ?> fancyOak(final WorldGenLevel level) {
        return level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
            .getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace("fancy_oak"))).value();
    }

    // ---------------------------------------------------------------------------------------------- tests

    private static Set<BlockPos> buildCrown(final WorldGenLevel level, final BlockPos base, final int top) {
        Set<BlockPos> leaves = new HashSet<>();
        for (BlockPos at : BlockPos.betweenClosed(base.offset(-3, top - 3, -3), base.offset(3, top + 1, 3))) {
            level.setBlock(at, LEAVES, Block.UPDATE_CLIENTS);
            leaves.add(at.immutable());
        }
        return leaves;
    }

    /** Limbs of two trees touch end to end. Felling one lets all of its limb decay and none of the other's. */
    private static void felledBesideAnother(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos left = start(test);
        BlockPos right = left.east(7);
        for (BlockPos base : List.of(left, right)) {
            Set<BlockPos> logs = new HashSet<>();
            for (int y = 0; y < 7; y++) {
                logs.add(base.above(y));
            }
            for (int x = 1; x <= 3; x++) {
                logs.add(base.offset(base == left ? x : -x, 5, 0));
            }
            level.setBlock(base.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            logs.forEach(pos -> level.setBlock(pos, LOG, Block.UPDATE_CLIENTS));
            convert(test, logs, Set.of());
        }
        for (int x = 1; x <= 6; x++) {
            test.assertTrue(level.getBlockState(left.offset(x, 5, 0)).getBlock() instanceof BranchBlock, "no limb at " + x);
        }
        for (int y = 0; y < 7; y++) {
            level.setBlock(left.above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        test.runAfterDelay(40, () -> {
            for (int x = 1; x <= 6; x++) {
                BlockPos pos = left.offset(x, 5, 0);
                BlockState state = level.getBlockState(pos);
                boolean held = state.getBlock() instanceof BranchBlock && !DecayTests.isDecaying(level, pos, state);
                test.assertTrue(held == (x > 3), x > 3 ? "the standing tree lost its limb at " + x : "felled tree's limb still hangs at " + x);
            }
            test.succeed();
        });
    }

    /**
     * Profet's Timber must fell a tree whose crown hangs on our branches alone, for every wood we have branches for.
     * Leaves touching the trunk would hide the problem, so there are none here.
     */
    private static void felledByTimber(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        List<BranchSet> sets = new ArrayList<>(BranchSet.ALL);
        sets.addAll(BranchSet.MODDED);
        List<String> refused = new ArrayList<>();
        try {
            Class<?> scan = Class.forName("io.github.profetgit.vanillatimber.server.TreeScan");
            Method method = scan.getMethod("scan", ServerLevel.class, BlockPos.class, BlockState.class, float.class);
            for (BranchSet set : sets) {
                if (set.style == BranchSet.Style.SHRUB) {
                    continue; // no log to chop
                }
                BlockPos base = start(test);
                Map<BlockPos, BlockState> tree = new HashMap<>();
                tree.put(base.below(), Blocks.DIRT.defaultBlockState());
                BlockState log = set.log.get().defaultBlockState();
                for (int y = 0; y < 5; y++) {
                    tree.put(base.above(y), log);
                }
                tree.put(base.offset(1, 4, 0), set.branch.get().defaultBlockState());
                tree.put(base.offset(2, 4, 0), set.branch.get().defaultBlockState());
                tree.put(base.offset(2, 5, 0), set.branch.get().defaultBlockState());
                tree.put(base.offset(3, 5, 0), set.leafyBranch.get().defaultBlockState());
                for (int x = 2; x <= 5; x++) {
                    for (int z = -1; z <= 1; z++) {
                        tree.put(base.offset(x, 6, z), set.leaves.get().defaultBlockState());
                        tree.putIfAbsent(base.offset(x, 5, z), set.leaves.get().defaultBlockState());
                    }
                }
                // twigs under two limbs: taken for ground, they would turn the crown into a second and third tree
                tree.put(base.offset(3, 4, 0), set.twigs.get().defaultBlockState());
                tree.put(base.offset(5, 5, 1), set.leafyBranch.get().defaultBlockState());
                tree.put(base.offset(4, 5, 0), set.leafyBranch.get().defaultBlockState());
                tree.put(base.offset(5, 4, 1), set.twigs.get().defaultBlockState());
                tree.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
                level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (method.invoke(null, level, base, log, 0F) == null) {
                    refused.add(set.name + " (" + scan.getField("why").get(null) + ")");
                }
                tree.keySet().forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Profet's Timber changed or is missing", e);
        }
        test.assertTrue(refused.isEmpty(), "Timber refuses " + refused);
        test.succeed();
    }

    /** Timber must not take another wood's limbs, and must know a wood by its stripped log, its bark block and its branches. */
    private static void timberSparesNeighbour(final GameTestHelper test) {
        try {
            Method method = Class.forName("io.github.profetgit.vanillatimber.server.Wood").getDeclaredMethod("sameWood", Block.class, BlockState.class);
            method.setAccessible(true);
            List<String> wrong = new ArrayList<>();
            for (BranchSet tree : BranchSet.ALL) {
                ResourceLocation log = BuiltInRegistries.BLOCK.getKey(tree.log.get());
                for (String path : List.of(log.getPath(), "stripped_" + log.getPath(), log.getPath().replace("_log", "_wood"), tree.name + "_branch", tree.name + "_leafy_branch")) {
                    ResourceLocation id = path.endsWith("_branch") ? Treemendous.id(path) : log.withPath(path);
                    test.assertTrue(BuiltInRegistries.BLOCK.containsKey(id), "no block " + id);
                    Block trunk = BuiltInRegistries.BLOCK.get(id);
                    for (BranchSet other : BranchSet.ALL) {
                        for (BranchBlock branch : List.of(other.branch.get(), other.leafyBranch.get())) {
                            if ((boolean) method.invoke(null, trunk, branch.defaultBlockState()) != (tree == other)) {
                                wrong.add(id + " with " + BuiltInRegistries.BLOCK.getKey(branch));
                            }
                        }
                    }
                }
            }
            test.assertTrue(wrong.isEmpty(), wrong.size() + " wrong answers, e.g. " + wrong.stream().limit(5).toList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Profet's Timber changed or is missing", e);
        }
        test.succeed();
    }

    private static BlockPos start(final GameTestHelper test) {
        return test.absolutePos(new BlockPos(24, 4, 24));
    }

    private static void convert(final GameTestHelper test, final Set<BlockPos> logs, final Set<BlockPos> leaves) {
        ServerLevel level = test.getLevel();
        TreeConverter.convert(level, RandomSource.create(7), logs, leaves, (pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
    }

    /** Silverwood on uneven ground: a plus-shaped trunk with four roots a block below it. Only the arms may thin. */
    private static void rootsBelowTrunk(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos base = start(test);
        Set<BlockPos> leaves = buildCrown(level, base, 12);
        Set<BlockPos> trunk = new HashSet<>();
        Set<BlockPos> logs = new HashSet<>();
        for (int y = 0; y < 12; y++) {
            trunk.add(base.above(y));
            for (Direction side : Direction.Plane.HORIZONTAL) {
                trunk.add(base.above(y).relative(side));
            }
        }
        logs.addAll(trunk);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            logs.add(base.relative(side, 2).below());
            logs.add(base.above(10).relative(side, 2));
            logs.add(base.above(10).relative(side, 3));
        }
        logs.forEach(pos -> level.setBlock(pos, LOG, Block.UPDATE_CLIENTS));
        convert(test, logs, leaves);
        expect(test, trunk, "trunk");
        if (count(level, base) == 0) {
            test.fail("the arms were not thinned");
        }
        test.succeed();
    }

    /** A log without a branch set (an aura node, a carved log) in the trunk and in a limb: both stay, and the trunk above too. */
    private static void specialLogInTrunk(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos base = start(test);
        Set<BlockPos> leaves = buildCrown(level, base, 9);
        Set<BlockPos> trunk = new HashSet<>();
        for (int y = 0; y < 9; y++) {
            trunk.add(base.above(y));
        }
        Set<BlockPos> logs = new HashSet<>(trunk);
        for (int x = 1; x <= 4; x++) {
            logs.add(base.offset(x, 7, 0));
        }
        logs.forEach(pos -> level.setBlock(pos, LOG, Block.UPDATE_CLIENTS));
        BlockState special = Blocks.STRIPPED_OAK_LOG.defaultBlockState();
        level.setBlock(base.above(4), special, Block.UPDATE_CLIENTS);
        level.setBlock(base.offset(3, 7, 0), special, Block.UPDATE_CLIENTS);
        convert(test, logs, leaves);
        expect(test, trunk, "trunk");
        for (BlockPos pos : List.of(base.above(4), base.offset(3, 7, 0))) {
            if (level.getBlockState(pos) != special) {
                test.fail("the special log at " + test.relativePos(pos).toShortString() + " was replaced");
            }
        }
        if (!(level.getBlockState(base.offset(1, 7, 0)).getBlock() instanceof BranchBlock) || !(level.getBlockState(base.offset(4, 7, 0)).getBlock() instanceof BranchBlock)) {
            test.fail("the limb around the special log was not thinned");
        }
        test.succeed();
    }

    private static boolean place(final GameTestHelper test, final ResourceLocation feature) {
        ServerLevel level = test.getLevel();
        @SuppressWarnings("unchecked")
        Feature<NoneFeatureConfiguration> type = (Feature<NoneFeatureConfiguration>) net.minecraft.core.registries.BuiltInRegistries.FEATURE.get(feature);
        level.setBlock(start(test).below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        return new ConfiguredFeature<>(type, NoneFeatureConfiguration.INSTANCE)
            .place(level, level.getChunkSource().getGenerator(), RandomSource.create(11), start(test));
    }

    private static void otherFeatureClass(final GameTestHelper test) {
        place(test, OWN_TREE);
        ServerLevel level = test.getLevel();
        if (!(level.getBlockState(start(test).offset(2, 5, 0)).getBlock() instanceof BranchBlock)) {
            test.fail("a tree from another feature class was not converted");
        }
        if (!level.getBlockState(start(test).above(6)).is(Blocks.OAK_LOG)) {
            test.fail("its trunk was thinned");
        }
        test.succeed();
    }

    private static void fallenLog(final GameTestHelper test) {
        place(test, FALLEN);
        if (count(test.getLevel(), start(test)) > 0) {
            test.fail("a fallen log was converted");
        }
        test.succeed();
    }

    /** The oak is converted once, by its own hook: the result is the same as growing it directly. */
    private static void treeInsideFeature(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        place(test, WRAPPER);
        List<BlockState> wrapped = snapshot(level, start(test));
        for (BlockPos pos : area(start(test))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.setBlock(start(test).below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        fancyOak(level).place(level, level.getChunkSource().getGenerator(), RandomSource.create(11), start(test));
        if (count(level, start(test)) == 0) {
            test.fail("the oak was not converted");
        }
        if (!wrapped.equals(snapshot(level, start(test)))) {
            test.fail("the oak inside another feature came out different");
        }
        test.succeed();
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private static Iterable<BlockPos> area(final BlockPos base) {
        return BlockPos.betweenClosed(base.offset(-12, 0, -12), base.offset(12, 24, 12));
    }

    private static List<BlockState> snapshot(final ServerLevel level, final BlockPos base) {
        List<BlockState> states = new ArrayList<>();
        area(base).forEach(pos -> states.add(level.getBlockState(pos)));
        return states;
    }

    private static int count(final ServerLevel level, final BlockPos base) {
        int count = 0;
        for (BlockPos pos : area(base)) {
            count += level.getBlockState(pos).getBlock() instanceof BranchBlock ? 1 : 0;
        }
        return count;
    }

    private static void expect(final GameTestHelper test, final Set<BlockPos> positions, final String what) {
        for (BlockPos pos : positions) {
            if (!BranchBlock.isFullLog(test.getLevel().getBlockState(pos))) {
                test.fail("the " + what + " was thinned at " + test.relativePos(pos).toShortString());
            }
        }
    }
}
