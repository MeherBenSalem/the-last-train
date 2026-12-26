package com.thelasttrain.worldgen.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Pipes, ducts and cables. Placed by hand they join any other pipe; the map builder writes the connections itself. */
public final class ConnectingBlock extends PipeBlock {
    public ConnectingBlock(Properties p, float radius) {
        super(radius, p);
        BlockState s = stateDefinition.any();
        for (Direction d : Direction.values()) {
            s = s.setValue(PROPERTY_BY_DIRECTION.get(d), false);
        }
        registerDefaultState(s);
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        throw new UnsupportedOperationException("Map blocks are defined by blocks.json");
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) {
            boolean joins = context.getLevel().getBlockState(context.getClickedPos().relative(d)).getBlock() instanceof ConnectingBlock;
            s = s.setValue(PROPERTY_BY_DIRECTION.get(d), joins || d == context.getClickedFace() || d == context.getClickedFace().getOpposite());
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return other.getBlock() instanceof ConnectingBlock ? state.setValue(PROPERTY_BY_DIRECTION.get(side), true) : state;
    }
}
