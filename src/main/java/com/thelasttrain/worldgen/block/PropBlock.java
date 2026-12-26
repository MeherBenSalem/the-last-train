package com.thelasttrain.worldgen.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import com.thelasttrain.worldgen.MapBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Furniture, consoles, barricades and wrecks. A prop may fill many blocks: each holds one {@code part}. The heading is {@code facing} plus
 * {@code turn} times 22.5 degrees clockwise. Which part goes where comes from "cells" in blocks.json, keyed "turn" or "turn/variant".
 */
public final class PropBlock extends HorizontalDirectionalBlock {
    public static final EnumProperty<PropMode> MODE = EnumProperty.create("mode", PropMode.class);
    /** The state definition is built inside the superclass constructor, before any field of this class exists. */
    private static final ThreadLocal<JsonObject> CREATING = new ThreadLocal<>();

    /** One block of the prop at heading north: its place and shape. */
    private record Cell(int x, int y, int z, VoxelShape shape) {}

    @Nullable
    private final IntegerProperty part;
    @Nullable
    private final IntegerProperty turn;
    @Nullable
    private final IntegerProperty variant;
    private final boolean modes;
    private final boolean hurts;
    /** [turn][variant][part][facing 2d index] */
    private final Cell[][][][] cells;

    public static PropBlock create(Properties p, JsonObject def) {
        CREATING.set(def);
        try {
            return new PropBlock(p, def);
        } finally {
            CREATING.remove();
        }
    }

    private PropBlock(Properties p, JsonObject def) {
        super(p);
        part = property("part");
        turn = property("turn");
        variant = property("variant");
        modes = def.has("modes");
        hurts = def.has("hurts");
        int turns = turn == null ? 1 : 4;
        int variants = variant == null ? 1 : def.get("variants").getAsInt();
        cells = new Cell[turns][variants][][];
        JsonObject all = def.getAsJsonObject("cells");
        for (int t = 0; t < turns; t++) {
            for (int v = 0; v < variants; v++) {
                JsonArray list = all.getAsJsonArray(variant == null ? "" + t : t + "/" + v);
                cells[t][v] = new Cell[list.size()][4];
                for (int i = 0; i < list.size(); i++) {
                    JsonArray at = list.get(i).getAsJsonArray().get(0).getAsJsonArray();
                    VoxelShape shape = MapBlocks.shape(list.get(i).getAsJsonArray().get(1).getAsJsonArray());
                    int x = at.get(0).getAsInt();
                    int z = at.get(2).getAsInt();
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int[] xz = turned(x, z, d);
                        cells[t][v][i][d.get2DDataValue()] = new Cell(xz[0], at.get(1).getAsInt(), xz[1], Boxes.turn(shape, d));
                    }
                }
            }
        }
        BlockState s = stateDefinition.any().setValue(FACING, Direction.NORTH);
        s = part == null ? s : s.setValue(part, 0);
        s = turn == null ? s : s.setValue(turn, 0);
        s = variant == null ? s : s.setValue(variant, 0);
        registerDefaultState(modes ? s.setValue(MODE, PropMode.OFF) : s);
    }

    private static int[] turned(int x, int z, Direction d) {
        return switch (d) {
            case EAST -> new int[] {-z, x};
            case SOUTH -> new int[] {-x, -z};
            case WEST -> new int[] {z, -x};
            default -> new int[] {x, z};
        };
    }

    @Nullable
    private IntegerProperty property(String name) {
        for (Property<?> p : stateDefinition.getProperties()) {
            if (p.getName().equals(name)) {
                return (IntegerProperty) p;
            }
        }
        return null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        JsonObject def = CREATING.get();
        builder.add(FACING);
        if (def.has("parts") && def.get("parts").getAsInt() > 1) {
            builder.add(IntegerProperty.create("part", 0, def.get("parts").getAsInt() - 1));
        }
        if (def.has("turns")) {
            builder.add(IntegerProperty.create("turn", 0, 3));
        }
        if (def.has("variants")) {
            builder.add(IntegerProperty.create("variant", 0, def.get("variants").getAsInt() - 1));
        }
        if (def.has("modes")) {
            builder.add(MODE);
        }
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        throw new UnsupportedOperationException("Map props are defined by blocks.json");
    }

    /** Which block of its prop this is. Also right while the states are still being made, when the light level is asked for. */
    public static int partOf(BlockState s) {
        if (s.getBlock() instanceof PropBlock b && b.part != null) {
            return s.getValue(b.part);
        }
        for (Property<?> p : s.getProperties()) {
            if (p.getName().equals("part")) {
                return (Integer) s.getValue(p);
            }
        }
        return 0;
    }

    @Nullable
    private Cell cell(BlockState s) {
        Cell[][] layout = cells[turn == null ? 0 : s.getValue(turn)][variant == null ? 0 : s.getValue(variant)];
        int i = partOf(s);
        return i < layout.length ? layout[i][s.getValue(FACING).get2DDataValue()] : null;
    }

    /** Calls {@code each} with the place and state of every block of the prop that {@code state} at {@code pos} belongs to. */
    public void parts(BlockPos pos, BlockState state, BiConsumer<BlockPos, BlockState> each) {
        Cell me = cell(state);
        if (me == null) {
            return;
        }
        BlockPos origin = pos.offset(-me.x, -me.y, -me.z);
        Cell[][] layout = cells[turn == null ? 0 : state.getValue(turn)][variant == null ? 0 : state.getValue(variant)];
        int f = state.getValue(FACING).get2DDataValue();
        for (int i = 0; i < layout.length; i++) {
            Cell c = layout[i][f];
            each.accept(origin.offset(c.x, c.y, c.z), part == null ? state : state.setValue(part, i));
        }
    }

    /** True for the block a prop is counted by. */
    public boolean isFirstPart(BlockState state) {
        return partOf(state) == 0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Cell c = cell(state);
        return c == null || c.shape.isEmpty() && !hasCollision ? Shapes.block() : c.shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Cell c = cell(state);
        return c == null || !hasCollision ? Shapes.empty() : c.shape;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return !hasCollision && !hurts;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (hurts && entity instanceof LivingEntity living) {
            entity.makeStuckInBlock(state, new Vec3(0.35, 0.75, 0.35));
            if (!level.isClientSide && entity.position().distanceToSqr(entity.xOld, entity.yOld, entity.zOld) > 1.0E-5 && level.getGameTime() % 10 == 0) {
                DamageSource wire = level.damageSources().cactus();
                living.hurt(wire, 1);
            }
        }
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState s = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        boolean[] room = {true};
        parts(context.getClickedPos(), s, (p, part) -> room[0] &= context.getLevel().getBlockState(p).canBeReplaced());
        return room[0] ? s : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        parts(pos, state, (p, s) -> {
            if (!p.equals(pos)) {
                level.setBlock(p, s, UPDATE_ALL);
            }
        });
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        List<BlockPos> rest = new ArrayList<>();
        parts(pos, state, (p, s) -> {
            if (!p.equals(pos) && level.getBlockState(p) == s) {
                rest.add(p);
            }
        });
        rest.forEach(p -> level.removeBlock(p, false));
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** This state with another mode, or unchanged when the prop has none. A prop without FAULT shows OFF instead. */
    public static BlockState withMode(BlockState state, PropMode mode) {
        if (!state.hasProperty(MODE)) {
            return state;
        }
        return state.setValue(MODE, mode);
    }
}
