package com.thelasttrain.persistence;

import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Places on the floor of a carriage where a player fits, worked out from its collision boxes, so that they stay right when a carriage changes. */
public final class SafeSpots {
    private static final double HALF_WIDTH = 0.35;
    private static final double HEIGHT = 1.9;

    private SafeSpots() {}

    /** Free places on the carriage's floor, those nearest its rear end first. */
    public static List<Vec3> in(TrainView train, int carriage) {
        AABB[] solid = train.solid(carriage);
        List<Vec3> out = new ArrayList<>();
        for (double z = -7.2; z <= 7.2; z += 0.9) {
            for (double x : new double[] {0, -0.9, 0.9}) {
                double floor = floor(solid, x, z);
                if (!Double.isNaN(floor)) {
                    out.add(new Vec3(x, floor + 0.02, z));
                }
            }
        }
        return out;
    }

    /** Height of the floor at a place where somebody can stand under the roof, or NaN. */
    private static double floor(AABB[] solid, double x, double z) {
        double best = Double.NaN;
        for (AABB b : solid) {
            boolean under = b.minX < x && b.maxX > x && b.minZ < z && b.maxZ > z;
            if (under && b.maxY > 0.6 && b.maxY < 1.9 && (Double.isNaN(best) || b.maxY > best)) {
                best = b.maxY;
            }
        }
        if (Double.isNaN(best)) {
            return best;
        }
        AABB body = new AABB(x - HALF_WIDTH, best + 0.02, z - HALF_WIDTH, x + HALF_WIDTH, best + HEIGHT, z + HALF_WIDTH);
        for (AABB b : solid) {
            if (b.intersects(body)) {
                return Double.NaN;
            }
        }
        return best;
    }

    /** Puts a player aboard, in the rearmost carriage that has room, away from the others. */
    public static void board(ServerPlayer player, TrainView train) {
        for (int carriage = train.carriages() - 1; carriage >= 0; carriage--) {
            for (Vec3 spot : in(train, carriage)) {
                Vec3 at = train.pose(carriage).toWorld(spot);
                boolean taken = player.serverLevel().players().stream().anyMatch(p -> p != player && p.position().distanceToSqr(at) < 0.8);
                if (!taken) {
                    TrainPhysics.place(player, carriage, spot, train.pose(carriage).yaw, 0);
                    player.resetFallDistance();
                    return;
                }
            }
        }
        TrainPhysics.place(player, 3, new Vec3(0, 1.3, -6), train.pose(3).yaw, 0);
        player.resetFallDistance();
    }
}
