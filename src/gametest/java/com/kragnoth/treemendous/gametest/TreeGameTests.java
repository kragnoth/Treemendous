package com.kragnoth.treemendous.gametest;

import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.block.TwigsBlock;
import com.kragnoth.treemendous.registry.WoodSet;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.CreakingHeartBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

/**
 * Grows every tree the converter touches, several seeds each, and checks what came out:
 * <ul>
 * <li>no closed loops of joined branches, and every join is matched by the block it points at;</li>
 * <li>nothing in the tree would pop off on the next block update (branches, twigs, propagules, vines...);</li>
 * <li>a branch standing on the ground at the foot of a tree reaches down to it;</li>
 * <li>after the full logs are removed, every branch that lost its support is decaying.</li>
 * </ul>
 * Counts per tree (twigs per 100 leaves, full logs resting on branches, touching branches that are not joined, i.e.
 * limbs lying side by side) are logged for review rather than asserted.
 * Run with {@code ./gradlew runGameTestServer}, or {@code /test runall} in a dev client.
 */
@Mod(Treemendous.MOD_ID)
public final class TreeGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier PLOT = Treemendous.id("tree_plot");
    private static final int SIZE = 48;
    /** Mods grow trees far taller than the plot; there is only air above it. */
    private static final int HEIGHT = 90;
    private static final int SEEDS = 6;
    /** How many tests share the trees of other mods. */
    private static final int MODDED_LANES = 12;
    /** Ticks for the news to reach the ends of the felled limbs. */
    private static final int FELL_TICKS = 60;
    /** Name suffix of the variants grown in two blocks of water. */
    private static final String WADING = "_in_water";
    private static final int WATER_DEPTH = 2;
    /** Their stems are thin branches all the way down. */
    private static final List<String> SHRUBS = List.of("hazel", "blackthorn");

    private static final List<String> VANILLA = List.of(
        "oak", "fancy_oak", "birch", "birch_tall", "spruce", "pine", "mega_spruce", "mega_pine", "jungle_tree", "mega_jungle_tree",
        "acacia", "dark_oak", "mangrove", "tall_mangrove", "cherry", "pale_oak", "pale_oak_creaking", "swamp_oak");

    public TreeGameTests(final IEventBus bus) {
        bus.addListener(TreeGameTests::registerFunctions);
        bus.addListener(OddTreeTests::registerFeatures);
        bus.addListener(TreeGameTests::registerTests);
    }

    private static Map<String, ResourceKey<ConfiguredFeature<?, ?>>> trees() {
        Map<String, ResourceKey<ConfiguredFeature<?, ?>>> trees = new java.util.LinkedHashMap<>();
        for (String name : VANILLA) {
            trees.put(name, ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.withDefaultNamespace(name)));
        }
        for (WoodSet wood : WoodSet.ALL) {
            trees.put(wood.name, wood.treeKey());
        }
        // the trees that may stand in shallow swamp water (and vanilla's own, for comparison), planted on the bed
        for (String name : List.of("swamp_oak", "willow", "alder")) {
            trees.put(name + WADING, trees.get(name));
        }
        return trees;
    }

    private static void registerFunctions(final RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, helper -> trees().forEach((name, key) ->
            helper.register(Treemendous.id("grow_" + name), (Consumer<GameTestHelper>) test -> grow(test, name, key))));
        event.register(Registries.TEST_FUNCTION, helper -> {
            for (int i = 0; i < MODDED_LANES; i++) {
                int lane = i;
                helper.register(Treemendous.id("modded_" + lane), (Consumer<GameTestHelper>) test -> growModded(test, lane));
            }
            helper.register(Treemendous.id("modded_blocks"), (Consumer<GameTestHelper>) ModdedBlockTests::check);
            OddTreeTests.TESTS.forEach((name, test) -> helper.register(Treemendous.id(name), test));
            DecayTests.TESTS.forEach((name, test) -> helper.register(Treemendous.id(name), test));
            SwitchTests.TESTS.forEach((name, test) -> helper.register(Treemendous.id(name), test));
        });
    }

    private static void registerTests(final RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(Treemendous.id("trees"), new TestEnvironmentDefinition.AllOf());
        for (String name : trees().keySet()) {
            Identifier id = Treemendous.id("grow_" + name);
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                environment, PLOT, SEEDS * (FELL_TICKS + 10) + 100, 0, true, Rotation.NONE, false, 1, 1, true, 2);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
        List<String> others = new ArrayList<>(OddTreeTests.TESTS.keySet());
        others.addAll(DecayTests.TESTS.keySet());
        others.addAll(SwitchTests.TESTS.keySet());
        others.add("modded_blocks");
        for (int i = 0; i < MODDED_LANES; i++) {
            others.add("modded_" + i);
        }
        for (String name : others) {
            Identifier id = Treemendous.id(name);
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                environment, PLOT, 200_000, 0, true, Rotation.NONE, false, 1, 1, true, 2);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }

    // ---------------------------------------------------------------------------------------------- the test

    /**
     * Grows every feature of the other installed mods that turns out to be a tree. Features are shared out over a few
     * tests, so they run side by side. Without such mods there is nothing to do and the tests pass.
     */
    private static void growModded(final GameTestHelper test, final int lane) {
        List<ConfiguredFeature<?, ?>> features = new ArrayList<>();
        List<String> names = new ArrayList<>();
        int[] at = {0};
        test.getLevel().registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).listElements()
            .filter(holder -> !List.of("minecraft", "treemendous").contains(holder.key().identifier().getNamespace()))
            .filter(holder -> holder.value().getSubFeatures().count() <= 1 && ModdedBlockTests.namesTree(test.getLevel(), holder.value()))
            .sorted(java.util.Comparator.comparing(holder -> holder.key().identifier()))
            .forEach(holder -> {
                if (at[0]++ % MODDED_LANES == lane) {
                    features.add(holder.value());
                    names.add(holder.key().identifier().toString());
                }
            });
        prepareFloor(test);
        nextModded(test, features, names, 0, new ArrayList<>());
    }

    private static void nextModded(final GameTestHelper test, final List<ConfiguredFeature<?, ?>> features, final List<String> names, final int index,
        final List<String> problems) {
        if (index == features.size()) {
            if (!problems.isEmpty()) {
                test.fail(problems.size() + " problem(s): " + String.join(" | ", problems.subList(0, Math.min(8, problems.size()))));
            }
            test.succeed();
            return;
        }
        BlockPos origin = test.absolutePos(new BlockPos(SIZE / 2, 1, SIZE / 2));
        List<String> found = new ArrayList<>();
        Stats stats = new Stats();
        runSeed(test, test.getLevel(), features.get(index), names.get(index), origin, 0, stats, found, () -> {
            if (stats.trees > 0 && stats.logs + stats.branches > 0 && stats.leaves > 0) {
                LOGGER.info("[treemendous] {} | kinds {}", stats.summary(names.get(index)), stats.kinds);
                if (stats.logs >= 5 * stats.trees && stats.leaves >= 20 * stats.trees && stats.leafyBranches == 0) {
                    found.add(names.get(index) + " was not converted");
                }
            } else {
                LOGGER.info("[treemendous] {} skipped: grew {} of {}, logs {}, leaves {}", names.get(index), stats.trees, SEEDS, stats.logs, stats.leaves);
            }
            found.forEach(problem -> LOGGER.warn("[treemendous] problem: {}", problem));
            problems.addAll(found);
            nextModded(test, features, names, index + 1, problems);
        });
    }

    private static void prepareFloor(final GameTestHelper test) {
        BlockPos floor = test.absolutePos(new BlockPos(0, 0, 0));
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                test.getLevel().setBlock(floor.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void grow(final GameTestHelper test, final String name, final ResourceKey<ConfiguredFeature<?, ?>> key) {
        ServerLevel level = test.getLevel();
        ConfiguredFeature<?, ?> feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(key).value();
        Stats stats = new Stats();
        List<String> problems = new ArrayList<>();
        prepareFloor(test);
        BlockPos origin = test.absolutePos(new BlockPos(SIZE / 2, 1, SIZE / 2));
        runSeed(test, level, feature, name, origin, 0, stats, problems, () -> {
            LOGGER.info("[treemendous] {}", stats.summary(name));
            if (!problems.isEmpty()) {
                test.fail(name + ": " + problems.size() + " problem(s), first: " + String.join(" | ", problems.subList(0, Math.min(5, problems.size()))));
            }
            test.succeed();
        });
    }

    private static void runSeed(final GameTestHelper test, final ServerLevel level, final ConfiguredFeature<?, ?> feature, final String name,
        final BlockPos origin, final int seed, final Stats stats, final List<String> problems, final Runnable done) {
        if (seed == SEEDS) {
            done.run();
            return;
        }
        clear(test, level, name.endsWith(WADING));
        if (!feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed * 31L + name.hashCode()), origin)) {
            stats.failedToPlace++;
            test.runAfterDelay(1, () -> runSeed(test, level, feature, name, origin, seed + 1, stats, problems, done));
            return;
        }
        String where = name + " seed " + seed;
        inspect(test, level, where, stats, problems);
        fell(test, level);
        test.runAfterDelay(FELL_TICKS, () -> {
            checkFelled(test, level, where, problems);
            test.killAllEntitiesOfClass(ItemEntity.class);
            runSeed(test, level, feature, name, origin, seed + 1, stats, problems, done);
        });
    }

    private static Iterable<BlockPos> volume(final GameTestHelper test) {
        return BlockPos.betweenClosed(test.absolutePos(new BlockPos(0, 1, 0)), test.absolutePos(new BlockPos(SIZE - 1, HEIGHT, SIZE - 1)));
    }

    private static void clear(final GameTestHelper test, final ServerLevel level, final boolean water) {
        for (BlockPos pos : volume(test)) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        // branches of the last tree may still be waiting to decay; the next tree would hear of its felling late
        level.getBlockTicks().clearArea(BoundingBox.fromCorners(test.absolutePos(BlockPos.ZERO), test.absolutePos(new BlockPos(SIZE - 1, HEIGHT, SIZE - 1))));
        // the trunk placer turns the grass under the trunk into dirt; put the floor back
        BlockPos floor = test.absolutePos(new BlockPos(0, 0, 0));
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                BlockPos pos = floor.offset(x, 0, z);
                if (!level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) {
                    level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        if (water) {
            // a swamp pool: dirt bed, still water, a stone rim so nothing runs into the neighbouring tests
            for (int x = 0; x < SIZE; x++) {
                for (int z = 0; z < SIZE; z++) {
                    boolean rim = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                    level.setBlock(floor.offset(x, 0, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                    for (int y = 1; y <= WATER_DEPTH; y++) {
                        level.setBlock(floor.offset(x, y, z), (rim ? Blocks.STONE : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private static void inspect(final GameTestHelper test, final ServerLevel level, final String where, final Stats stats, final List<String> problems) {
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        stats.trees++;
        Map<String, Integer> kinds = stats.kinds;
        for (BlockPos p : volume(test)) {
            BlockState state = level.getBlockState(p);
            if (state.isAir()) {
                continue;
            }
            BlockPos pos = p.immutable();
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.getBlock() instanceof TwigsBlock) {
                kinds.merge(state.getBlock().builtInRegistryHolder().key().identifier().toString(), 1, Integer::sum);
            }
            String at = where + " at " + test.relativePos(pos).toShortString() + " " + name(state);
            if (state.getBlock() instanceof CreakingHeartBlock) {
                // the heart needs whole logs either side along its axis, and reads their axis without checking for it
                try {
                    if (!CreakingHeartBlock.hasRequiredLogs(state, level, pos)) {
                        problems.add("creaking heart without its logs: " + at);
                    }
                } catch (IllegalArgumentException e) {
                    problems.add("creaking heart would crash: " + at + " (" + e.getMessage() + ")");
                }
            }
            if (!state.canSurvive(level, pos)) {
                problems.add("would pop off: " + at + " (above " + name(level.getBlockState(pos.above())) + ", below "
                    + name(level.getBlockState(pos.below())) + ")");
            }
            if (state.getBlock() instanceof TwigsBlock) {
                stats.twigs++;
            } else if (state.getBlock() instanceof BranchBlock) {
                if (state.is(BlockTags.LEAVES)) {
                    problems.add("branch tagged as both leaves and logs: " + at);
                }
                if (state.is(BranchBlock.LEAFY_BRANCHES)) {
                    stats.leafyBranches++;
                } else {
                    stats.branches++;
                }
                if (SHRUBS.contains(where.split(" ")[0]) && BranchBlock.isGround(level, pos.below()) && !state.getValue(PipeBlock.DOWN)) {
                    problems.add("stem floats above the ground: " + at);
                }
                for (Direction direction : Direction.values()) {
                    if (!state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction))) {
                        if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE
                            && level.getBlockState(pos.relative(direction)).getBlock() instanceof BranchBlock) {
                            stats.sideBySide++;
                        }
                        continue;
                    }
                    BlockPos other = pos.relative(direction);
                    BlockState otherState = level.getBlockState(other);
                    if (otherState.getBlock() instanceof BranchBlock) {
                        if (!otherState.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction.getOpposite()))) {
                            problems.add("one-sided join " + direction.getSerializedName() + ": " + at);
                        } else if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE && !union(parents, pos, other)) {
                            problems.add("loop through: " + at);
                        }
                    } else if (!BranchBlock.isFullLog(otherState) && !(direction == Direction.DOWN && BranchBlock.isGround(level, other))) {
                        problems.add("joined to " + name(otherState) + " " + direction.getSerializedName() + ": " + at);
                    }
                }
            } else if (BranchBlock.isFullLog(state)) {
                stats.logs++;
                if (level.getBlockState(pos.below()).getBlock() instanceof BranchBlock) {
                    stats.logsOnBranches++;
                }
            } else if (state.is(BlockTags.LEAVES)) {
                stats.leaves++;
            }
        }
    }

    /** Removes every full log, as a tree feller would. */
    private static void fell(final GameTestHelper test, final ServerLevel level) {
        List<BlockPos> logs = new ArrayList<>();
        for (BlockPos pos : volume(test)) {
            if (BranchBlock.isFullLog(level.getBlockState(pos))) {
                logs.add(pos.immutable());
            }
        }
        for (BlockPos pos : logs) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static void checkFelled(final GameTestHelper test, final ServerLevel level, final String where, final List<String> problems) {
        for (BlockPos pos : volume(test)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BranchBlock && !state.canSurvive(level, pos) && !DecayTests.isDecaying(level, pos, state)) {
                problems.add("left standing after felling: " + where + " at " + test.relativePos(pos).toShortString());
            }
        }
    }

    private static boolean union(final Map<BlockPos, BlockPos> parents, final BlockPos a, final BlockPos b) {
        BlockPos ra = root(parents, a);
        BlockPos rb = root(parents, b);
        if (ra.equals(rb)) {
            return false;
        }
        parents.put(ra, rb);
        return true;
    }

    private static BlockPos root(final Map<BlockPos, BlockPos> parents, final BlockPos pos) {
        BlockPos at = pos;
        while (parents.containsKey(at)) {
            at = parents.get(at);
        }
        return at;
    }

    private static String name(final BlockState state) {
        return state.getBlock().builtInRegistryHolder().key().identifier().getPath();
    }

    private static final class Stats {
        final Map<String, Integer> kinds = new java.util.TreeMap<>();
        int trees;
        int failedToPlace;
        int logs;
        int branches;
        int leafyBranches;
        int leaves;
        int twigs;
        int logsOnBranches;
        int sideBySide;

        String summary(final String name) {
            int n = Math.max(1, this.trees);
            return String.format("%-16s trees %d (failed %d) | per tree: logs %.1f, branches %.1f, leafy %.1f, leaves %.1f, twigs %.1f"
                    + " | twigs per 100 leaves %.1f | full logs on branches %d | unjoined touching branches %.1f",
                name, this.trees, this.failedToPlace, this.logs / (float) n, this.branches / (float) n, this.leafyBranches / (float) n,
                this.leaves / (float) n, this.twigs / (float) n, 100.0F * this.twigs / Math.max(1, this.leaves), this.logsOnBranches,
                this.sideBySide / (float) n);
        }
    }
}
