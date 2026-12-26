package com.thelasttrain.creatures.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Finds the floor under a giant's foot. */
public final class Ground {
    private Ground() {}

    /**
     * Height of the highest floor between {@code down} below and {@code up} above {@code y} that has open space over it, or NaN when there is
     * none or the place is not loaded.
     */
    public static double height(Level level, double x, double z, double y, double up, double down) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Math.floor(x), Math.floor(y + up), Math.floor(z));
        if (!level.hasChunkAt(p)) {
            return Double.NaN;
        }
        int lowest = (int) Math.floor(y - down);
        boolean air = false;
        for (int h = p.getY(); h >= lowest; h--) {
            BlockState s = level.getBlockState(p.setY(h));
            VoxelShape shape = s.isAir() ? null : s.getCollisionShape(level, p);
            if (shape == null || shape.isEmpty()) {
                air = true;
            } else if (air) {
                return h + shape.max(Direction.Axis.Y);
            }
        }
        return Double.NaN;
    }
}
