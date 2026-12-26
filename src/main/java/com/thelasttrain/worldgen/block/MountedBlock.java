package com.thelasttrain.worldgen.block;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import com.thelasttrain.worldgen.MapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A lamp on a floor, wall or ceiling. {@code facing} is the direction it points away from its surface. */
public final class MountedBlock extends DirectionalBlock {
    private final VoxelShape[] shapes = new VoxelShape[6];

    public static MountedBlock create(Properties p, JsonObject def) {
        return new MountedBlock(p, MapBlocks.shape(def.getAsJsonArray("shape")));
    }

    private MountedBlock(Properties p, VoxelShape up) {
        super(p);
        for (Direction d : Direction.values()) {
            shapes[d.ordinal()] = Boxes.mount(up, d);
        }
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(PropBlock.MODE, PropMode.ON));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        throw new UnsupportedOperationException("Map blocks are defined by blocks.json");
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PropBlock.MODE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(FACING).ordinal()];
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
