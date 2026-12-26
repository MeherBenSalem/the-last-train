package com.thelasttrain.worldgen.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Ground in fine steps: {@code layers} of {@code max} fill the block from below. Feet follow the drawn surface exactly. */
public final class LayerBlock extends Block {
    private static final ThreadLocal<IntegerProperty> CREATING = new ThreadLocal<>();
    private final IntegerProperty layers;
    private final VoxelShape[] shapes;

    public static LayerBlock create(Properties p, int max) {
        CREATING.set(IntegerProperty.create("layers", 1, max));
        try {
            return new LayerBlock(p, max);
        } finally {
            CREATING.remove();
        }
    }

    private LayerBlock(Properties p, int max) {
        super(p.forceSolidOn());
        layers = CREATING.get();
        shapes = new VoxelShape[max + 1];
        for (int i = 1; i <= max; i++) {
            shapes[i] = Block.box(0, 0, 0, 16, 16.0 * i / max, 16);
        }
        registerDefaultState(stateDefinition.any().setValue(layers, max));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CREATING.get());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(layers)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;        // asked while the states are still being made, before this class has its fields
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(layers) == shapes.length - 1 ? 0.2F : 1;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(layers) * 2 < shapes.length;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState here = context.getLevel().getBlockState(context.getClickedPos());
        return here.is(this) ? here.setValue(layers, Math.min(shapes.length - 1, here.getValue(layers) + 1))
            : defaultBlockState().setValue(layers, Math.max(1, (shapes.length - 1) / 4));
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return context.getItemInHand().is(asItem()) && state.getValue(layers) < shapes.length - 1 && context.getClickedFace() == Direction.UP;
    }
}
