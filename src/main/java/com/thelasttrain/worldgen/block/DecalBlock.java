package com.thelasttrain.worldgen.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.state.BlockState;

/** Stains, moss, veins and litter on any side of a block. {@code north=true} lies on the surface to the north. */
public final class DecalBlock extends MultifaceBlock {
    private final MultifaceSpreader spreader = new MultifaceSpreader(this);

    public DecalBlock(Properties p) {
        super(p);
    }

    @Override
    protected MapCodec<? extends MultifaceBlock> codec() {
        throw new UnsupportedOperationException("Map blocks are defined by blocks.json");
    }

    @Override
    public MultifaceSpreader getSpreader() {
        return spreader;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /** Decals also lie on layers, gratings and slabs, so only empty space removes them. */
    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return hasFace(state, side) && other.isAir() ? super.updateShape(state, side, other, level, pos, otherPos) : state;
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !context.getItemInHand().is(asItem()) || super.canBeReplaced(state, context);
    }
}
