package com.kragnoth.treemendous.block;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A root sloping from the foot of a trunk into the ground. FACING points at the trunk. It has no item: trees grow it
 * (TreeConverter.addRoots), it goes when the trunk's foot or the ground does, and it drops the wood's log.
 */
public class RootBlock extends HorizontalDirectionalBlock implements SimpleWaterloggedBlock {
    public static final MapCodec<RootBlock> CODEC = simpleCodec(RootBlock::new);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
        Direction.NORTH, Shapes.or(Block.box(5.0, 0.0, 0.0, 11.0, 9.0, 4.0), Block.box(5.0, 0.0, 4.0, 11.0, 5.0, 9.0)),
        Direction.SOUTH, Shapes.or(Block.box(5.0, 0.0, 12.0, 11.0, 9.0, 16.0), Block.box(5.0, 0.0, 7.0, 11.0, 5.0, 12.0)),
        Direction.WEST, Shapes.or(Block.box(0.0, 0.0, 5.0, 4.0, 9.0, 11.0), Block.box(4.0, 0.0, 5.0, 9.0, 5.0, 11.0)),
        Direction.EAST, Shapes.or(Block.box(12.0, 0.0, 5.0, 16.0, 9.0, 11.0), Block.box(7.0, 0.0, 5.0, 12.0, 5.0, 11.0)));

    public RootBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends RootBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        BlockPos below = pos.below();
        return BranchBlock.isFullLog(level.getBlockState(pos.relative(state.getValue(FACING)))) && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(final BlockState state, final Direction directionToNeighbour, final BlockState neighbourState, final LevelAccessor level,
        final BlockPos pos, final BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return (directionToNeighbour == state.getValue(FACING) || directionToNeighbour == Direction.DOWN) && !state.canSurvive(level, pos)
            ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, directionToNeighbour, neighbourState, level, pos, neighbourPos);
    }

    @Override
    protected FluidState getFluidState(final BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }
}
