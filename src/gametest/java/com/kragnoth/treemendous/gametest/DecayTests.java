package com.kragnoth.treemendous.gametest;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.block.BranchBlock;
import com.kragnoth.treemendous.registry.ModRegistries;
import com.kragnoth.treemendous.registry.BranchSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

/** What becomes of branches that nothing holds up: they decay like leaves in play, and go without a trace in new chunks. */
final class DecayTests {
    static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of("decay_pace", DecayTests::pace, "decay_drops", DecayTests::drops,
        "decay_new_chunk", DecayTests::newChunk, "decay_leaves_spare_branches", DecayTests::leavesSpareBranches);
    private static final int TRUNKS = 40;
    private static final int LIMB = 4;

    private DecayTests() {}

    /** A loose branch that is waiting for its turn, rather than forgotten. */
    static boolean isDecaying(final ServerLevel level, final BlockPos pos, final BlockState state) {
        return !state.canSurvive(level, pos) && level.getBlockTicks().hasScheduledTick(pos, state.getBlock());
    }

    /** Rows of single logs in the air, each with a limb of four branches. Returns the logs. */
    private static List<BlockPos> plant(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BranchBlock branch = oak().branch.get();
        List<BlockPos> logs = new ArrayList<>();
        for (int i = 0; i < TRUNKS; i++) {
            BlockPos log = test.absolutePos(new BlockPos(4 + i % 4 * 10, 10, 4 + i / 4 * 4));
            for (int x = 1; x <= LIMB; x++) {
                level.setBlock(log.east(x), branch.defaultBlockState().setValue(PipeBlock.WEST, true).setValue(PipeBlock.EAST, x < LIMB),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            logs.add(log);
        }
        return logs;
    }

    private static BranchSet oak() {
        return BranchSet.forLog(Blocks.OAK_LOG);
    }

    private static List<BlockPos> standing(final GameTestHelper test, final List<BlockPos> logs) {
        List<BlockPos> branches = new ArrayList<>();
        for (BlockPos log : logs) {
            for (int x = 1; x <= LIMB; x++) {
                if (test.getLevel().getBlockState(log.east(x)).getBlock() instanceof BranchBlock) {
                    branches.add(log.east(x));
                }
            }
        }
        return branches;
    }

    private static void set(final GameTestHelper test, final List<BlockPos> logs, final Block block) {
        logs.forEach(pos -> test.getLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL));
    }

    /** At a leaf's pace, saved by a log put back in time, written to disk with the chunk, and in moments when leaves decay fast. */
    private static void pace(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, level.getServer()); // the test server turns it off
        Config.Decay before = Config.BRANCH_DECAY.get();
        Config.BRANCH_DECAY.set(Config.Decay.AUTO);
        boolean mod = List.of("leavesbegone", "accelerateddecay", "rapid_leaf_decay").stream().anyMatch(ModList.get()::isLoaded);
        test.assertTrue(Config.branchesDecayFast() == mod, "AUTO does not follow the installed mods");
        Config.BRANCH_DECAY.set(Config.Decay.LEAVES);
        int all = TRUNKS * LIMB;
        List<BlockPos> logs = plant(test);
        set(test, logs, Blocks.AIR);
        test.runAfterDelay(20, () -> {
            List<BlockPos> left = standing(test, logs);
            test.assertTrue(left.size() > all * 3 / 4, "only " + left.size() + " of " + all + " left after a second");
            for (BlockPos pos : left) {
                test.assertTrue(isDecaying(level, pos, level.getBlockState(pos)), "forgotten: " + pos);
                test.assertTrue(BranchBlock.savedTicks(level, level.getChunkAt(pos)).stream().anyMatch(tick -> tick.pos().equals(pos)),
                    "its tick would not be saved: " + pos);
            }
            set(test, logs, Blocks.OAK_LOG);
            List<BlockPos> saved = left.stream().filter(pos -> level.getBlockState(pos).canSurvive(level, pos)).toList();
            test.assertTrue(saved.size() > all / 2, "the logs hold up only " + saved.size());
            test.runAfterDelay(4000, () -> {
                test.assertTrue(standing(test, logs).containsAll(saved), "branches went although the logs were put back");
                plant(test);
                set(test, logs, Blocks.AIR);
                test.runAfterDelay(1365, () -> {
                    int half = standing(test, logs).size(); // a leaf lasts 1365 ticks on average, so 37% should be left
                    test.assertTrue(half > all * 0.2 && half < all * 0.55, half + " of " + all + " left after 1365 ticks");
                    Config.BRANCH_DECAY.set(Config.Decay.FAST);
                    test.runAfterDelay(300, () -> {
                        Config.BRANCH_DECAY.set(before);
                        test.assertTrue(standing(test, logs).isEmpty(), standing(test, logs).size() + " left with fast decay");
                        test.succeed();
                    });
                });
            });
        });
    }

    /** How many of 4000 drops have this item in them; anything else dropped is a failure. */
    private static int count(final GameTestHelper test, final Block block, final ItemLike item) {
        int found = 0;
        for (int i = 0; i < 4000; i++) {
            List<ItemStack> drops = Block.getDrops(block.defaultBlockState(), test.getLevel(), test.absolutePos(BlockPos.ZERO), null);
            test.assertTrue(drops.isEmpty() || drops.size() == 1 && drops.getFirst().is(item.asItem()) && drops.getFirst().getCount() == 1, block + " drops " + drops);
            found += drops.size();
        }
        return found;
    }

    private static void drops(final GameTestHelper test) {
        double chance = Config.BRANCH_LOG_CHANCE.get();
        try {
            for (Block block : List.of(oak().branch.get(), oak().leafyBranch.get())) {
                Config.BRANCH_LOG_CHANCE.set(Config.BRANCH_LOG_CHANCE.getDefault());
                int logs = count(test, block, Blocks.OAK_LOG);
                test.assertTrue(logs > 850 && logs < 1150, logs + " logs from 4000 of " + block + " instead of about 1000");
                Config.BRANCH_LOG_CHANCE.set(1.0);
                test.assertTrue(count(test, block, Blocks.OAK_LOG) == 4000, "a chance of 1 is not always");
                Config.BRANCH_LOG_CHANCE.set(0.0);
                test.assertTrue(count(test, block, Blocks.OAK_LOG) == 0, "a chance of 0 is not never");
                Config.BRANCHES_DROP_LOGS.set(false);
                test.assertTrue(count(test, block, block) == 4000, "branchesDropLogs off does not always drop the branch");
                Config.BRANCHES_DROP_LOGS.set(true);
            }
        } finally {
            Config.BRANCHES_DROP_LOGS.set(true);
            Config.BRANCH_LOG_CHANCE.set(chance);
        }
        test.succeed();
    }

    /** Limbs cut while a chunk generated go at once and leave nothing; in a chunk loaded again they decay as usual. */
    private static void newChunk(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        List<BlockPos> logs = plant(test);
        set(test, logs.subList(1, logs.size()), Blocks.AIR);
        List<BlockPos> all = standing(test, logs);
        // what a chunk goes through before its first tick, each time it loads
        all.forEach(pos -> level.getChunkAt(pos).postProcessGeneration());
        test.assertTrue(standing(test, logs).equals(all), "limbs vanished from a chunk that is not new");
        all.forEach(pos -> level.getChunkAt(pos).setData(ModRegistries.NEW_CHUNK, true));
        all.forEach(pos -> level.getChunkAt(pos).postProcessGeneration());
        test.assertTrue(all.stream().noneMatch(pos -> level.getChunkAt(pos).hasData(ModRegistries.NEW_CHUNK)), "chunk still counts as new");
        test.assertTrue(standing(test, logs).equals(standing(test, logs.subList(0, 1))) && standing(test, logs).size() == LIMB, "wrong limbs left: " + standing(test, logs));
        test.runAfterDelay(20, () -> {
            test.assertEntityNotPresent(EntityType.ITEM);
            test.succeed();
        });
    }

    /** An oak growing beside another tree's limb leaves it whole. */
    private static void leavesSpareBranches(final GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos oak = test.absolutePos(new BlockPos(24, 1, 24));
        level.setBlock(oak.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        var feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
            .getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace("oak"))).value();
        List<BlockPos> limbs = new ArrayList<>();
        for (int y = 2; y <= 7; y++) {
            level.setBlock(oak.offset(4, y, 1), Blocks.BIRCH_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int x = 1; x <= 3; x++) {
                limbs.add(oak.offset(x, y, 1));
                level.setBlock(oak.offset(x, y, 1), BranchSet.forLog(Blocks.BIRCH_LOG).leafyBranch.get().defaultBlockState()
                    .setValue(PipeBlock.EAST, true).setValue(PipeBlock.WEST, x > 1), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        test.assertTrue(feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(5), oak), "the oak did not grow");
        test.assertTrue(level.getBlockState(oak.offset(-1, 4, 0)).is(Blocks.OAK_LEAVES) || level.getBlockState(oak.offset(-1, 5, 0)).is(Blocks.OAK_LEAVES), "the oak has no crown");
        for (BlockPos pos : limbs) {
            test.assertTrue(level.getBlockState(pos).is(BranchSet.forLog(Blocks.BIRCH_LOG).leafyBranch.get()), "the oak grew over the limb at " + test.relativePos(pos));
        }
        test.succeed();
    }
}
