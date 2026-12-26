package com.thelasttrain.combat;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;

/** Straight lines through the world and the train. The same code runs on both sides, so predicted impacts match the server's. */
public final class Rays {
    public enum Kind {
        /** Stopped by anything solid. Leaves and glass panes in the world let it through; a closed train window does not. */
        BULLET,
        /** Stopped by anything opaque. Train windows let it through. */
        LIGHT
    }

    /**
     * What a line met first.
     *
     * @param pos world position
     * @param normal world direction the surface faces
     * @param carriage the carriage that was hit, or -1 for the world
     * @param part name of the door or window that was hit ("window_l0"), or null for fixed walls and the world
     * @param block the block that was hit, or null for the train
     */
    public record Hit(Vec3 pos, Vec3 normal, double distance, int carriage, @Nullable String part, @Nullable BlockState block) {}

    /** Upgrades made of bars, which people cannot pass but bullets and light can. */
    private static final Set<String> BARS = Set.of("mount_roofcage", "mount_windows");

    private Rays() {}

    public static CarriagePose[] poses(@Nullable TrainView train) {
        if (train == null) {
            return new CarriagePose[0];
        }
        CarriagePose[] out = new CarriagePose[train.carriages()];
        for (int i = 0; i < out.length; i++) {
            out[i] = train.pose(i);
        }
        return out;
    }

    /** Poses of all carriages with the locomotive's front at {@code s}. */
    public static CarriagePose[] posesAt(TrainView train, double s) {
        CarriagePose[] out = new CarriagePose[train.carriages()];
        for (int i = 0; i < out.length; i++) {
            out[i] = CarriagePose.onRoute(train.route(), s - TrainView.centreOffset(i));
        }
        return out;
    }

    /** The first solid thing between two world positions, or null. {@code poses} says where the carriages stand. */
    @Nullable
    public static Hit clip(Level level, @Nullable TrainView train, CarriagePose[] poses, Vec3 from, Vec3 to, Kind kind) {
        Hit world = clipBlocks(level, from, to, kind);
        Hit aboard = train == null ? null : clipTrain(train, poses, from, world == null ? to : world.pos, kind);
        return aboard != null ? aboard : world;
    }

    public static boolean clear(Level level, @Nullable TrainView train, Vec3 from, Vec3 to, Kind kind) {
        return clip(level, train, poses(train), from, to, kind) == null;
    }

    @Nullable
    private static Hit clipBlocks(Level level, Vec3 from, Vec3 to, Kind kind) {
        BlockPos.MutableBlockPos chunkProbe = new BlockPos.MutableBlockPos();
        return BlockGetter.traverseBlocks(from, to, kind, (k, pos) -> {
            if (!level.hasChunkAt(chunkProbe.set(pos))) {
                return new Hit(Vec3.atCenterOf(pos), from.subtract(to).normalize(), from.distanceTo(Vec3.atCenterOf(pos)), -1, null, null);
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || passes(state, k)) {
                return null;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return null;
            }
            BlockHitResult hit = shape.clip(from, to, pos);
            if (hit == null || hit.isInside()) {
                return null;
            }
            return new Hit(hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), hit.getLocation().distanceTo(from), -1, null, state);
        }, k -> null);
    }

    private static boolean passes(BlockState state, Kind kind) {
        if (kind == Kind.LIGHT) {
            return !state.canOcclude();
        }
        return state.is(BlockTags.LEAVES) || state.is(Tags.Blocks.GLASS_PANES);
    }

    @Nullable
    static Hit clipTrain(TrainView train, CarriagePose[] poses, Vec3 from, Vec3 to, Kind kind) {
        double length = from.distanceTo(to);
        if (length < 1.0E-6) {
            return null;
        }
        Vec3 dir = to.subtract(from).scale(1 / length);
        double best = length;
        double[] normal = new double[3];
        double[] bestNormal = new double[3];
        int carriage = -1;
        String part = null;
        for (int i = 0; i < poses.length; i++) {
            Vec3 o = poses[i].toLocal(from);
            Vec3 d = poses[i].dirToLocal(dir);
            if (nearestApproach(o, d, best) > 11) {
                continue;
            }
            for (AABB b : train.def(i).boxes) {
                double t = enter(b, o, d, normal);
                if (t >= 0 && t < best) {
                    best = t;
                    carriage = i;
                    part = null;
                    System.arraycopy(normal, 0, bestNormal, 0, 3);
                }
            }
            for (Map.Entry<String, AABB[]> e : train.def(i).mounts.entrySet()) {
                if (BARS.contains(e.getKey()) || train.value(i + "/" + e.getKey()) < 1) {
                    continue;
                }
                for (AABB b : e.getValue()) {
                    double t = enter(b, o, d, normal);
                    if (t >= 0 && t < best) {
                        best = t;
                        carriage = i;
                        part = null;
                        System.arraycopy(normal, 0, bestNormal, 0, 3);
                    }
                }
            }
            for (Map.Entry<String, AABB[]> e : train.def(i).dynamic.entrySet()) {
                if (train.isOpen(i, e.getKey()) || kind == Kind.LIGHT && isGlass(e.getKey())) {
                    continue;
                }
                for (AABB b : e.getValue()) {
                    double t = enter(b, o, d, normal);
                    if (t >= 0 && t < best) {
                        best = t;
                        carriage = i;
                        part = e.getKey();
                        System.arraycopy(normal, 0, bestNormal, 0, 3);
                    }
                }
            }
        }
        return carriage < 0 ? null : new Hit(from.add(dir.scale(best)), poses[carriage].dirToWorld(bestNormal[0], bestNormal[1], bestNormal[2]), best,
            carriage, part, null);
    }

    public static boolean isGlass(String part) {
        return part.startsWith("window") || part.startsWith("windscreen");
    }

    private static double nearestApproach(Vec3 o, Vec3 d, double length) {
        double t = Math.clamp(-o.dot(d), 0, length);
        return o.add(d.scale(t)).length();
    }

    /** Distance at which a ray enters a box, or -1. A ray that starts inside does not hit. {@code normal} receives the face it enters by. */
    public static double enter(AABB b, Vec3 o, Vec3 d, double[] normal) {
        double near = -Double.MAX_VALUE;
        double far = Double.MAX_VALUE;
        int axis = 0;
        for (int a = 0; a < 3; a++) {
            double oa = a == 0 ? o.x : a == 1 ? o.y : o.z;
            double da = a == 0 ? d.x : a == 1 ? d.y : d.z;
            double lo = a == 0 ? b.minX : a == 1 ? b.minY : b.minZ;
            double hi = a == 0 ? b.maxX : a == 1 ? b.maxY : b.maxZ;
            if (Math.abs(da) < 1.0E-9) {
                if (oa < lo || oa > hi) {
                    return -1;
                }
                continue;
            }
            double t0 = (lo - oa) / da;
            double t1 = (hi - oa) / da;
            if (t0 > t1) {
                double s = t0;
                t0 = t1;
                t1 = s;
            }
            if (t0 > near) {
                near = t0;
                axis = a;
            }
            far = Math.min(far, t1);
            if (near > far) {
                return -1;
            }
        }
        if (near < 0) {
            return -1;
        }
        normal[0] = axis == 0 ? -Math.signum(d.x) : 0;
        normal[1] = axis == 1 ? -Math.signum(d.y) : 0;
        normal[2] = axis == 2 ? -Math.signum(d.z) : 0;
        return near;
    }
}
