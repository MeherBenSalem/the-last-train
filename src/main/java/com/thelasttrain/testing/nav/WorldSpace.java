package com.thelasttrain.testing.nav;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The world as it is now, with the standing train in it. The train's boxes are tested in carriage axes exactly as the game's own collision
 * does. Hand-operated doors count as passable. Made for one search: blocks are read once.
 */
public final class WorldSpace implements Space {
    private static final AABB[] NOTHING = {};
    private static final AABB[] FULL = {new AABB(0, 0, 0, 1, 1, 1)};

    private final Level level;
    @Nullable
    private final TrainView train;
    private final List<AABB[]> carriages = new ArrayList<>();
    private final Long2ObjectOpenHashMap<AABB[]> blocks = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    public WorldSpace(Level level, @Nullable TrainView train, BiPredicate<Integer, String> open) {
        this.level = level;
        this.train = train;
        for (int i = 0; train != null && i < train.carriages(); i++) {
            List<AABB> list = new ArrayList<>(List.of(train.def(i).boxes));
            for (var e : train.def(i).dynamic.entrySet()) {
                if (!open.test(i, e.getKey())) {
                    list.addAll(List.of(e.getValue()));
                }
            }
            carriages.add(list.toArray(AABB[]::new));
        }
    }

    /** Solid boxes of one block, relative to the block. */
    private AABB[] at(int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        AABB[] b = blocks.get(key);
        if (b == null) {
            b = read(x, y, z);
            blocks.put(key, b);
        }
        return b;
    }

    private AABB[] read(int x, int y, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return FULL;
        }
        cursor.set(x, y, z);
        BlockState s = level.getBlockState(cursor);
        if (s.isAir() || handDoor(s)) {
            return NOTHING;
        }
        if (s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE)) {
            return FULL;
        }
        return s.getCollisionShape(level, cursor).toAabbs().toArray(AABB[]::new);
    }

    public static boolean handDoor(BlockState s) {
        return s.getBlock() instanceof DoorBlock d && d.type() != BlockSetType.IRON;
    }

    private static boolean near(AABB b, CarriagePose p) {
        Vec3 c = b.getCenter();
        return Math.abs(c.x - p.x) < 13 && Math.abs(c.z - p.z) < 13 && Math.abs(b.minY - p.y) < 11;
    }

    /** The body in carriage space, upright and aligned with the carriage, as TrainPhysics treats it. */
    private static AABB local(AABB b, CarriagePose p) {
        Vec3 l = p.toLocal(b.getBottomCenter());
        double w = b.getXsize() / 2;
        return new AABB(l.x - w, l.y, l.z - w, l.x + w, l.y + b.getYsize(), l.z + w);
    }

    @Override
    public boolean free(AABB body) {
        for (int x = Mth.floor(body.minX); x <= Mth.floor(body.maxX); x++) {
            for (int z = Mth.floor(body.minZ); z <= Mth.floor(body.maxZ); z++) {
                for (int y = Mth.floor(body.minY) - 1; y <= Mth.floor(body.maxY); y++) { // fences reach into the block above
                    for (AABB b : at(x, y, z)) {
                        if (Boxes.overlap(body, b.move(x, y, z))) {
                            return false;
                        }
                    }
                }
            }
        }
        for (int i = 0; i < carriages.size(); i++) {
            CarriagePose p = train.pose(i);
            if (near(body, p)) {
                AABB l = local(body, p);
                for (AABB b : carriages.get(i)) {
                    if (Boxes.overlap(l, b)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Override
    public double drop(AABB body, double max) {
        double best = Double.MAX_VALUE;
        for (int y = Mth.floor(body.minY); y >= Mth.floor(body.minY - max) - 1; y--) {
            for (int x = Mth.floor(body.minX); x <= Mth.floor(body.maxX); x++) {
                for (int z = Mth.floor(body.minZ); z <= Mth.floor(body.maxZ); z++) {
                    for (AABB b : at(x, y, z)) {
                        best = Boxes.fall(body, b.move(x, y, z), best);
                    }
                }
            }
        }
        for (int i = 0; i < carriages.size(); i++) {
            CarriagePose p = train.pose(i);
            if (near(body, p)) {
                AABB l = local(body, p);
                for (AABB b : carriages.get(i)) {
                    best = Boxes.fall(l, b, best);
                }
            }
        }
        return best <= max ? best : -1;
    }

    @Override
    public boolean ladder(Vec3 feet) {
        cursor.set(Mth.floor(feet.x), Mth.floor(feet.y), Mth.floor(feet.z));
        if (level.hasChunk(cursor.getX() >> 4, cursor.getZ() >> 4) && level.getBlockState(cursor).is(BlockTags.CLIMBABLE)) {
            return true;
        }
        for (int i = 0; train != null && i < train.carriages(); i++) {
            CarriagePose p = train.pose(i);
            if (Math.abs(feet.x - p.x) < 13 && Math.abs(feet.z - p.z) < 13) {
                Vec3 l = p.toLocal(feet);
                for (AABB b : train.def(i).ladders) {
                    if (b.contains(l)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
