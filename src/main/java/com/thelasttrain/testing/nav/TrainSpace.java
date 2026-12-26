package com.thelasttrain.testing.nav;

import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.DoubleUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The whole train laid out straight, whatever the curve it is on: carriage axes with carriage {@code i} centred at z = -17 i. Paths planned
 * here stay valid while the train moves.
 */
public final class TrainSpace implements Space {
    public static final double PITCH = CarriageDef.LENGTH + CarriageDef.GAP;

    private final List<List<AABB>> solids = new ArrayList<>();
    private final List<AABB> ladders = new ArrayList<>();
    @Nullable
    private final DoubleUnaryOperator ground;

    /** The train alone, as it is while moving. {@code open} says which dynamic parts ("carriage", "name") do not block. */
    public TrainSpace(BiPredicate<Integer, String> open) {
        this(open, null);
    }

    /** @param ground height above the rail top of the ground at a distance from the track centre; never rising outwards */
    public TrainSpace(BiPredicate<Integer, String> open, @Nullable DoubleUnaryOperator ground) {
        this.ground = ground;
        for (int i = 0; i < TrainView.CONSIST.length; i++) {
            CarriageDef def = TrainView.defOf(i);
            List<AABB> list = new ArrayList<>();
            for (AABB b : def.boxes) {
                list.add(shift(b, i));
            }
            for (var e : def.dynamic.entrySet()) {
                if (!open.test(i, e.getKey())) {
                    for (AABB b : e.getValue()) {
                        list.add(shift(b, i));
                    }
                }
            }
            solids.add(list);
            for (AABB b : def.ladders) {
                ladders.add(shift(b, i));
            }
        }
    }

    public static AABB shift(AABB box, int carriage) {
        return box.move(0, 0, -PITCH * carriage);
    }

    public static Vec3 toTrain(int carriage, Vec3 local) {
        return local.add(0, 0, -PITCH * carriage);
    }

    public static int carriageAt(double z) {
        return Mth.clamp((int) Math.round(-z / PITCH), 0, TrainView.CONSIST.length - 1);
    }

    public static Vec3 toLocal(Vec3 train) {
        return train.add(0, 0, PITCH * carriageAt(train.z));
    }

    /** Highest ground under the body. */
    private double groundUnder(AABB body) {
        double nearest = body.minX <= 0 && body.maxX >= 0 ? 0 : Math.min(Math.abs(body.minX), Math.abs(body.maxX));
        return ground == null ? Double.NEGATIVE_INFINITY : ground.applyAsDouble(nearest);
    }

    @Override
    public boolean free(AABB body) {
        if (body.minY < groundUnder(body) - Boxes.TOUCH) {
            return false;
        }
        for (int i = carriageAt(body.maxZ + 1); i <= carriageAt(body.minZ - 1); i++) {
            for (AABB b : solids.get(i)) {
                if (Boxes.overlap(body, b)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public double drop(AABB body, double max) {
        double best = Math.min(body.minY - groundUnder(body), Double.MAX_VALUE);
        for (int i = carriageAt(body.maxZ + 1); i <= carriageAt(body.minZ - 1); i++) {
            for (AABB b : solids.get(i)) {
                best = Boxes.fall(body, b, best);
            }
        }
        return best <= max ? best : -1;
    }

    @Override
    public boolean ladder(Vec3 feet) {
        for (AABB b : ladders) {
            if (b.contains(feet)) {
                return true;
            }
        }
        return false;
    }

    /** True unless something solid stands between the eye and the box. What holds the box itself (a console, a wall fitting) does not count. */
    public boolean sees(Vec3 eye, AABB box) {
        Vec3 to = box.getCenter();
        for (int i = carriageAt(Math.max(eye.z, to.z) + 1); i <= carriageAt(Math.min(eye.z, to.z) - 1); i++) {
            for (AABB b : solids.get(i)) {
                if (!b.contains(eye) && b.clip(eye, to).map(hit -> box.distanceToSqr(hit) > 0.36).orElse(false)) {
                    return false;
                }
            }
        }
        return true;
    }
}
