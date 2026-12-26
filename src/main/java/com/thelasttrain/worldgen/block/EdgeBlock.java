package com.thelasttrain.worldgen.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A handrail on any of the four edges of a block. It is a little too high to jump over. */
public final class EdgeBlock extends Block {
    private final VoxelShape[] shapes = new VoxelShape[16];
    private final VoxelShape[] solid = new VoxelShape[16];

    public EdgeBlock(Properties p, int height) {
        super(p.dynamicShape());
        for (int i = 0; i < 16; i++) {
            shapes[i] = edges(i, height);
            solid[i] = edges(i, 24);
        }
        registerDefaultState(stateDefinition.any().setValue(PipeBlock.NORTH, false).setValue(PipeBlock.EAST, false)
            .setValue(PipeBlock.SOUTH, false).setValue(PipeBlock.WEST, false));
    }

    private static VoxelShape edges(int bits, int h) {
        VoxelShape s = Shapes.empty();
        s = (bits & 1) == 0 ? s : Shapes.or(s, Block.box(0, 0, 0, 16, h, 1.6));
        s = (bits & 2) == 0 ? s : Shapes.or(s, Block.box(14.4, 0, 0, 16, h, 16));
        s = (bits & 4) == 0 ? s : Shapes.or(s, Block.box(0, 0, 14.4, 16, h, 16));
        return (bits & 8) == 0 ? s : Shapes.or(s, Block.box(0, 0, 0, 1.6, h, 16));
    }

    private static int bits(BlockState s) {
        return (s.getValue(PipeBlock.NORTH) ? 1 : 0) | (s.getValue(PipeBlock.EAST) ? 2 : 0) | (s.getValue(PipeBlock.SOUTH) ? 4 : 0) | (s.getValue(PipeBlock.WEST) ? 8 : 0);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[bits(state)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return solid[bits(state)];
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState here = context.getLevel().getBlockState(context.getClickedPos());
        Direction d = context.getHorizontalDirection();
        return (here.is(this) ? here : defaultBlockState()).setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), true);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return context.getItemInHand().is(asItem()) && !state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(context.getHorizontalDirection()));
    }
}
