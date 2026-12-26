package com.thelasttrain.testing.client;

import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.testing.nav.PathFinder;
import com.thelasttrain.testing.nav.TrainSpace;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Somewhere a bot wants to be.
 *
 * @param carriage whose axes the box uses, or -1 for the world
 * @param reach blocks from the eyes to the box, or, when {@code stand}, from the feet to its centre
 */
record Target(String name, int carriage, AABB box, double reach, boolean stand) {
    static Target use(InteractableInfo i, double reach) {
        return new Target(i.id(), i.carriage(), i.box(), reach, false);
    }

    static Target spot(String name, int carriage, Vec3 feet, double radius) {
        return new Target(name, carriage, new AABB(feet, feet), radius, true);
    }

    /** Things inside a carriage are used from inside, although the game's reach would sometimes allow it through the wall. */
    private boolean indoors() {
        Vec3 c = box.getCenter();
        return carriage >= 0 && Math.abs(c.x) < 2.4 && c.y > 1.25 && c.y < 4.25 && Math.abs(c.z) < 7.9;
    }

    private boolean goodSide(Vec3 feet) {
        return !indoors() || Math.abs(feet.x) < 2.2 && feet.y > 0.9 && feet.y < 3;
    }

    PathFinder.Goal inTrain(TrainSpace space) {
        AABB b = TrainSpace.shift(box, carriage);
        PathFinder.Goal plain = stand ? PathFinder.Goal.near(b.getBottomCenter(), reach) : PathFinder.Goal.using(b, reach);
        return new PathFinder.Goal() {
            @Override
            public boolean reached(Vec3 f) {
                return plain.reached(f) && (stand || goodSide(f) && space.sees(f.add(0, PathFinder.EYE, 0), b));
            }

            @Override
            public double estimate(Vec3 f) {
                return plain.estimate(f);
            }
        };
    }

    PathFinder.Goal inWorld(LocalPlayer p, TrainView train, TrainSpace space) {
        if (carriage < 0) {
            PathFinder.Goal plain = stand ? PathFinder.Goal.near(box.getBottomCenter(), reach) : PathFinder.Goal.using(box, reach);
            return new PathFinder.Goal() {
                @Override
                public boolean reached(Vec3 f) {
                    if (!plain.reached(f) || stand) {
                        return plain.reached(f);
                    }
                    HitResult hit = p.level().clip(new ClipContext(f.add(0, PathFinder.EYE, 0), box.getCenter(), ClipContext.Block.OUTLINE,
                        ClipContext.Fluid.NONE, p));
                    return hit.getType() == HitResult.Type.MISS || box.distanceToSqr(hit.getLocation()) < 0.7;
                }

                @Override
                public double estimate(Vec3 f) {
                    return plain.estimate(f);
                }
            };
        }
        // The train is standing: judge in its axes, so that a carriage at any angle works.
        CarriagePose pose = train.pose(carriage);
        PathFinder.Goal local = inTrain(space);
        return new PathFinder.Goal() {
            @Override
            public boolean reached(Vec3 f) {
                return local.reached(TrainSpace.toTrain(carriage, pose.toLocal(f)));
            }

            @Override
            public double estimate(Vec3 f) {
                return local.estimate(TrainSpace.toTrain(carriage, pose.toLocal(f)));
            }
        };
    }
}
