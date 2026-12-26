package com.thelasttrain.worldgen.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Turns collision shapes the way block models turn. */
final class Boxes {
    private Boxes() {}

    /** From facing north to {@code to}, a horizontal direction. */
    static VoxelShape turn(VoxelShape north, Direction to) {
        int steps = switch (to) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        VoxelShape s = north;
        for (int i = 0; i < steps; i++) {
            VoxelShape[] next = {Shapes.empty()};
            s.forAllBoxes((x0, y0, z0, x1, y1, z1) -> next[0] = Shapes.or(next[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
            s = next[0];
        }
        return s;
    }

    /** From standing on the floor to standing on the face opposite {@code to}. */
    static VoxelShape mount(VoxelShape up, Direction to) {
        VoxelShape[] out = {Shapes.empty()};
        up.forAllBoxes((x0, y0, z0, x1, y1, z1) -> out[0] = Shapes.or(out[0], switch (to) {
            case UP -> Shapes.box(x0, y0, z0, x1, y1, z1);
            case DOWN -> Shapes.box(x0, 1 - y1, 1 - z1, x1, 1 - y0, 1 - z0);
            case NORTH -> Shapes.box(x0, z0, 1 - y1, x1, z1, 1 - y0);
            case SOUTH -> Shapes.box(x0, z0, y0, x1, z1, y1);
            case WEST -> Shapes.box(1 - y1, z0, x0, 1 - y0, z1, x1);
            case EAST -> Shapes.box(y0, z0, x0, y1, z1, x1);
        }));
        return out[0];
    }
}
