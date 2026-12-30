package com.kragnoth.treemendous.block;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.Treemendous;
import com.mojang.serialization.MapCodec;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.ticks.SavedTick;

/**
 * Thin six-way branch, used for both the bare and the leafy variant.
 * It is in the block tag #minecraft:logs so tree-felling mods treat it as part of the tree.
 * It decays like leaves once nothing holds it up, but it never random-ticks: support is only checked when a neighbour
 * changes, and a branch that lost it ticks now and then until it goes. Scheduled ticks are saved with the chunk.
 */
public class BranchBlock extends PipeBlock {
    public static final MapCodec<BranchBlock> CODEC = simpleCodec(BranchBlock::new);
    public static final TagKey<Block> BRANCHES = TagKey.create(Registries.BLOCK, Treemendous.id("branches"));
    /**
     * The leafy variant. Kept out of #minecraft:leaves: the branches are logs, and a block that is both has leaf
     * distance 0, which crashes worldgen that copies the distance of leaves it replaces (Thaumaturge's magic forest).
     */
    public static final TagKey<Block> LEAFY_BRANCHES = TagKey.create(Registries.BLOCK, Treemendous.id("leafy_branches"));
    /**
     * How many branch blocks the support search may visit. Long diagonal limbs (mangrove, acacia) are bridged into
     * twice as many blocks, so a depth limit broke real limbs; a cap on blocks visited only guards against huge
     * player builds, and when it is hit the branch stays up.
     */
    private static final int MAX_VISITED = 512;
    /** Average ticks between two chances of a loose branch to go, normally and when leaves decay fast. */
    private static final int DECAY_STEP = 100;
    private static final int FAST_DECAY_STEP = 5;
    private static final float FAST_DECAY_CHANCE = 0.4F;

    public BranchBlock(final BlockBehaviour.Properties properties) {
        super(6.0F, properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false)
            .setValue(WEST, false).setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected MapCodec<? extends BranchBlock> codec() {
        return CODEC;
    }

    /** A full log, as opposed to one of our branches. */
    public static boolean isFullLog(final BlockState state) {
        return state.is(BlockTags.LOGS) && !state.is(BRANCHES);
    }

    /** Leaves, or a branch with leaves on it: what twigs and pendants grow from. */
    public static boolean isFoliage(final BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(LEAFY_BRANCHES);
    }

    /** Something a shrub's stem can stand on: a full top face that is not wood of a tree. */
    public static boolean isGround(final LevelReader level, final BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !connects(state) && state.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean connects(final BlockState neighbour) {
        return neighbour.is(BRANCHES) || neighbour.is(BlockTags.LOGS);
    }

    /**
     * Joins only the block it was placed against. Touching a branch is not enough to join it: limbs side by side
     * would close into rings. Placed against something else, it joins the first wood beside it, which holds it up.
     */
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        Direction against = context.getClickedFace().getOpposite();
        BlockPos pos = context.getClickedPos();
        if (!connects(context.getLevel().getBlockState(pos.relative(against)))) {
            for (Direction direction : Direction.values()) {
                if (connects(context.getLevel().getBlockState(pos.relative(direction)))) {
                    return this.defaultBlockState().setValue(PROPERTY_BY_DIRECTION.get(direction), true);
                }
            }
            return this.defaultBlockState();
        }
        return this.defaultBlockState().setValue(PROPERTY_BY_DIRECTION.get(against), true);
    }

    /**
     * Keeps the joins it has while their wood is still there. The only new joins it takes are from a branch that
     * points at it, so placing a branch against another joins both ends, and to a log put beside it while nothing holds
     * it up, so that saves it. The foot of a shrub's stem also stays joined to the ground it stands on.
     */
    @Override
    protected BlockState updateShape(final BlockState state, final Direction directionToNeighbour, final BlockState neighbourState, final LevelAccessor level,
        final BlockPos pos, final BlockPos neighbourPos) {
        BooleanProperty property = PROPERTY_BY_DIRECTION.get(directionToNeighbour);
        boolean wood = connects(neighbourState);
        boolean joined;
        if (neighbourState.getBlock() instanceof BranchBlock) {
            joined = neighbourState.getValue(PROPERTY_BY_DIRECTION.get(directionToNeighbour.getOpposite()));
        } else if (state.getValue(property)) {
            joined = wood || directionToNeighbour == Direction.DOWN && isGround(level, neighbourPos);
        } else {
            joined = wood && level instanceof ServerLevel && !state.canSurvive(level, pos);
        }
        if (state.getValue(property) && !(joined && wood) || directionToNeighbour == Direction.DOWN && !wood) {
            level.scheduleTick(pos, this, 1);
        }
        return state.setValue(property, joined);
    }

    /**
     * A loose branch goes at random, on average as soon as a random tick would take a decaying leaf, so a limb crumbles
     * piece by piece. Until then it passes the news on along the limb. A log put back in time saves what is left.
     */
    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        if (state.canSurvive(level, pos)) {
            return;
        }
        boolean fast = Config.branchesDecayFast();
        int step = fast ? FAST_DECAY_STEP : DECAY_STEP;
        float chance = fast ? FAST_DECAY_CHANCE : step * level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) / (float) LevelChunkSection.SECTION_SIZE;
        if (random.nextFloat() < chance) {
            level.destroyBlock(pos, true);
            return;
        }
        level.scheduleTick(pos, this, step / 2 + random.nextInt(step) + 1);
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (state.getValue(PROPERTY_BY_DIRECTION.get(direction)) && level.getBlockState(next).getBlock() instanceof BranchBlock branch) {
                level.scheduleTick(next, branch, 1); // does nothing if it is waiting for a tick already
            }
        }
    }

    /** Every block tick a chunk would save now, those from before it was loaded or generated included. */
    public static List<SavedTick<Block>> savedTicks(final ServerLevel level, final LevelChunk chunk) {
        List<SavedTick<Block>> ticks = new ArrayList<>();
        ListTag saved = (ListTag) chunk.getTicksForSerialization().blocks().save(level.getGameTime(), block -> BuiltInRegistries.BLOCK.getKey(block).toString());
        SavedTick.loadTickList(saved, id -> BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(id)), chunk.getPos(), ticks::add);
        return ticks;
    }

    /**
     * For a new chunk just before its first tick. Where trees and other features grew through a limb
     * while chunks generated, the piece they cut off goes here, all at once and without drops, instead of raining logs.
     */
    public static void clearCutOff(final ServerLevel level, final LevelChunk chunk) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (SavedTick<Block> tick : savedTicks(level, chunk)) {
            if (tick.type() instanceof BranchBlock) {
                queue.add(tick.pos());
            }
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.remove();
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BranchBlock && !state.canSurvive(level, pos)) {
                level.removeBlock(pos, false);
                for (Direction direction : Direction.values()) {
                    queue.add(pos.relative(direction));
                }
            }
        }
    }

    /**
     * Held up by the ground, or by a full log it is joined to, directly or through other branches. Only joins count:
     * limbs of two trees often touch, and a felled tree's must not hang on to the one next to it.
     */
    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(pos);
        seen.add(pos);
        while (!queue.isEmpty()) {
            if (seen.size() > MAX_VISITED) {
                return true;
            }
            BlockPos at = queue.remove();
            if (isGround(level, at.below())) {
                return true;
            }
            BlockState atState = at.equals(pos) ? state : level.getBlockState(at);
            for (Direction direction : Direction.values()) {
                if (!atState.getValue(PROPERTY_BY_DIRECTION.get(direction))) {
                    continue;
                }
                BlockPos next = at.relative(direction);
                BlockState nextState = level.getBlockState(next);
                if (isFullLog(nextState)) {
                    return true;
                }
                if (nextState.is(BRANCHES) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return false;
    }

    /**
     * The loot table drops the plain log. There is far less wood in a branch, so it only does so some of the time. The
     * config can switch that to the branch itself, every time.
     */
    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        if (!Config.BRANCHES_DROP_LOGS.get()) {
            return List.of(new ItemStack(this));
        }
        return params.getLevel().getRandom().nextDouble() < Config.BRANCH_LOG_CHANCE.get() ? super.getDrops(state, params) : List.of();
    }

    @Override
    protected boolean propagatesSkylightDown(final BlockState state, final BlockGetter level, final BlockPos pos) {
        return true;
    }

    @Override
    protected boolean isPathfindable(final BlockState state, final PathComputationType type) {
        return false;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }
}
