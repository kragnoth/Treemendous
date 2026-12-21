package com.kragnoth.treemendous.block;

import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.Treemendous;
import com.mojang.serialization.MapCodec;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * Thin six-way branch, used for both the bare and the leafy variant.
 * It is in the block tag #minecraft:logs so tree-felling mods treat it as part of the tree.
 * It never random-ticks: support is only re-checked when a neighbour changes, so felling a trunk drops its limbs.
 */
public class BranchBlock extends PipeBlock {
    public static final MapCodec<BranchBlock> CODEC = simpleCodec(BranchBlock::new);
    public static final TagKey<Block> BRANCHES = TagKey.create(Registries.BLOCK, Treemendous.id("branches"));
    /** How many branch blocks may separate a branch from a log or the ground. */
    private static final int MAX_REACH = 12;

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

    private static boolean connects(final BlockState neighbour) {
        return neighbour.is(BRANCHES) || neighbour.is(BlockTags.LOGS);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        BlockState state = this.defaultBlockState();
        for (Map.Entry<Direction, BooleanProperty> e : PROPERTY_BY_DIRECTION.entrySet()) {
            BlockPos neighbour = context.getClickedPos().relative(e.getKey());
            state = state.setValue(e.getValue(), connects(context.getLevel().getBlockState(neighbour)));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(final BlockState state, final LevelReader level, final ScheduledTickAccess ticks, final BlockPos pos,
        final Direction directionToNeighbour, final BlockPos neighbourPos, final BlockState neighbourState, final RandomSource random) {
        BooleanProperty property = PROPERTY_BY_DIRECTION.get(directionToNeighbour);
        boolean connected = connects(neighbourState);
        if (state.getValue(property) && !connected || directionToNeighbour == Direction.DOWN && !connected) {
            ticks.scheduleTick(pos, this, 1);
        }
        return state.setValue(property, connected);
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        if (!state.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
        }
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(pos);
        seen.add(pos);
        for (int depth = 0; depth <= MAX_REACH && !queue.isEmpty(); depth++) {
            for (int n = queue.size(); n > 0; n--) {
                BlockPos at = queue.remove();
                BlockPos below = at.below();
                if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                    return true;
                }
                for (Direction direction : Direction.values()) {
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
        }
        return false;
    }

    /** The loot table drops the plain log; the config can switch that to the branch itself. */
    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        return Config.BRANCHES_DROP_LOGS.get() ? super.getDrops(state, params) : List.of(new ItemStack(this));
    }

    @Override
    protected boolean propagatesSkylightDown(final BlockState state) {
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
