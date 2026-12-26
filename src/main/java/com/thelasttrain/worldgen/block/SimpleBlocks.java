package com.thelasttrain.worldgen.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Small block classes of the map that differ from vanilla in one or two methods. */
public final class SimpleBlocks {
    private SimpleBlocks() {}

    /** A column, beam or timber along {@code axis}. The shape is given for an upright one. */
    public static final class Beam extends RotatedPillarBlock {
        private final VoxelShape y;
        private final VoxelShape x;
        private final VoxelShape z;

        public Beam(Properties p, VoxelShape upright) {
            super(p);
            y = upright;
            VoxelShape[] out = {Shapes.empty(), Shapes.empty()};
            // The model turns by x=90 for z, and by x=90, y=90 for x.
            upright.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                out[0] = Shapes.or(out[0], Shapes.box(x0, z0, 1 - y1, x1, z1, 1 - y0));
                out[1] = Shapes.or(out[1], Shapes.box(y0, z0, x0, y1, z1, x1));
            });
            z = out[0];
            x = out[1];
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return switch (state.getValue(AXIS)) {
                case X -> x;
                case Y -> y;
                case Z -> z;
            };
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return !state.canOcclude();
        }
    }

    /** A painted road block; the line follows {@code axis}. */
    public static final class FlatAxis extends Block {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

        public FlatAxis(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AXIS);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
        }
    }

    public static final class Pane extends IronBarsBlock {
        public Pane(Properties p) {
            super(p);
        }
    }

    public static final class Ladder extends LadderBlock {
        public Ladder(Properties p) {
            super(p);
        }

        /** Ladders also hang on trusses, gratings and free posts. */
        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return true;
        }
    }

    public static final class Door extends DoorBlock {
        private static final BlockSetType STEEL = new BlockSetType("lasttrain_steel", true, false, false, BlockSetType.PressurePlateSensitivity.MOBS, SoundType.METAL,
            SoundEvents.IRON_DOOR_CLOSE, SoundEvents.IRON_DOOR_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundEvents.IRON_TRAPDOOR_OPEN,
            SoundEvents.METAL_PRESSURE_PLATE_CLICK_OFF, SoundEvents.METAL_PRESSURE_PLATE_CLICK_ON, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundEvents.STONE_BUTTON_CLICK_ON);

        public Door(Properties p) {
            super(STEEL, p);
        }
    }

    /** Weeds, fronds and bare rebar. */
    public static final class Plant extends Block {
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 13, 14);

        public Plant(Properties p) {
            super(p.replaceable());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }
    }

    /** A thin see-through floor at the top or bottom of its block. */
    public static final class Plate extends Block {
        public static final EnumProperty<Half> HALF = BlockStateProperties.HALF;
        private final VoxelShape top;
        private final VoxelShape bottom;

        public Plate(Properties p, int thickness) {
            super(p);
            top = Block.box(0, 16 - thickness, 0, 16, 16, 16);
            bottom = Block.box(0, 0, 0, 16, thickness, 16);
            registerDefaultState(stateDefinition.any().setValue(HALF, Half.TOP));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HALF);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(HALF) == Half.TOP ? top : bottom;
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            boolean low = context.getClickedFace() == Direction.UP || context.getClickLocation().y - context.getClickedPos().getY() < 0.5;
            return defaultBlockState().setValue(HALF, low ? Half.BOTTOM : Half.TOP);
        }
    }
}
