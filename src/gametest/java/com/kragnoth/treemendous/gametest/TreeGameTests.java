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
 * <li>after the full logs are removed, no unsupported branch is left standing.</li>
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
    private static final int SEEDS = 6;
    /** Ticks to let felled limbs cascade down before checking. */
    private static final int FELL_TICKS = 60;
    /** Name suffix of the variants grown in two blocks of water. */
    private static final String WADING = "_in_water";
    private static final int WATER_DEPTH = 2;

    private static final List<String> VANILLA = List.of(
        "oak", "fancy_oak", "birch", "birch_tall", "spruce", "pine", "mega_spruce", "mega_pine", "jungle_tree", "mega_jungle_tree",
        "acacia", "dark_oak", "mangrove", "tall_mangrove", "cherry", "pale_oak", "pale_oak_creaking", "swamp_oak");

    public TreeGameTests(final IEventBus bus) {
        bus.addListener(TreeGameTests::registerFunctions);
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
    }

    private static void registerTests(final RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(Treemendous.id("trees"), new TestEnvironmentDefinition.AllOf());
        for (String name : trees().keySet()) {
            Identifier id = Treemendous.id("grow_" + name);
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                environment, PLOT, SEEDS * (FELL_TICKS + 10) + 100, 0, true, Rotation.NONE, false, 1, 1, true, 2);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }

    // ---------------------------------------------------------------------------------------------- the test

    private static void grow(final GameTestHelper test, final String name, final ResourceKey<ConfiguredFeature<?, ?>> key) {
        ServerLevel level = test.getLevel();
        ConfiguredFeature<?, ?> feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(key).value();
        Stats stats = new Stats();
        List<String> problems = new ArrayList<>();
        BlockPos floor = test.absolutePos(new BlockPos(0, 0, 0));
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                level.setBlock(floor.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        BlockPos origin = test.absolutePos(new BlockPos(SIZE / 2, 1, SIZE / 2));
        runSeed(test, level, feature, name, origin, 0, stats, problems);
    }

    private static void runSeed(final GameTestHelper test, final ServerLevel level, final ConfiguredFeature<?, ?> feature, final String name,
        final BlockPos origin, final int seed, final Stats stats, final List<String> problems) {
        if (seed == SEEDS) {
            LOGGER.info("[treemendous] {}", stats.summary(name));
            if (!problems.isEmpty()) {
                test.fail(name + ": " + problems.size() + " problem(s), first: " + String.join(" | ", problems.subList(0, Math.min(5, problems.size()))));
            }
            test.succeed();
            return;
        }
        clear(test, level, name.endsWith(WADING));
        if (!feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed * 31L + name.hashCode()), origin)) {
            stats.failedToPlace++;
            test.runAfterDelay(1, () -> runSeed(test, level, feature, name, origin, seed + 1, stats, problems));
            return;
        }
        String where = name + " seed " + seed;
        inspect(test, level, where, stats, problems);
        fell(test, level);
        test.runAfterDelay(FELL_TICKS, () -> {
            checkFelled(test, level, where, problems);
            test.killAllEntitiesOfClass(ItemEntity.class);
            runSeed(test, level, feature, name, origin, seed + 1, stats, problems);
        });
    }

    private static Iterable<BlockPos> volume(final GameTestHelper test) {
        return BlockPos.betweenClosed(test.absolutePos(new BlockPos(0, 1, 0)), test.absolutePos(new BlockPos(SIZE - 1, SIZE - 1, SIZE - 1)));
    }

    private static void clear(final GameTestHelper test, final ServerLevel level, final boolean water) {
        for (BlockPos pos : volume(test)) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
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
        for (BlockPos p : volume(test)) {
            BlockState state = level.getBlockState(p);
            if (state.isAir()) {
                continue;
            }
            BlockPos pos = p.immutable();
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
                    } else if (!BranchBlock.isFullLog(otherState)) {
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
            if (state.getBlock() instanceof BranchBlock && !state.canSurvive(level, pos)) {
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
