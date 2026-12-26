package com.thelasttrain.train;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.railway.RailRoute;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CarriagePoseTest {
    private static final RailRoute MAIN = RailRoute.get("main");

    private static void same(Vec3 a, Vec3 b, double eps, String what) {
        assertTrue(a.distanceTo(b) < eps, what + ": " + a + " and " + b);
    }

    @Test
    void worldAndLocalAreInverse() {
        Random rnd = new Random(1);
        for (int i = 0; i < 2000; i++) {
            CarriagePose p = CarriagePose.onRoute(MAIN, 100 + rnd.nextDouble() * 6300);
            Vec3 l = new Vec3(rnd.nextDouble() * 10 - 5, rnd.nextDouble() * 8, rnd.nextDouble() * 20 - 10);
            same(l, p.toLocal(p.toWorld(l)), 1.0E-9, "round trip");
            assertEquals(l.length(), p.dirToWorld(l).length(), 1.0E-9);
        }
    }

    @Test
    void axesAreRightHandedAndPointWhereTheContractSays() {
        for (double s = 100; s < 6400; s += 37) {
            CarriagePose p = CarriagePose.onRoute(MAIN, s);
            Vec3 forward = p.dirToWorld(0, 0, 1);
            Vec3 up = p.dirToWorld(0, 1, 0);
            Vec3 left = p.dirToWorld(1, 0, 0);
            assertTrue(forward.dot(MAIN.tangent(s)) > 0.9995, "+Z is the direction of travel at s=" + s);
            assertTrue(up.y > 0.99, "+Y is up");
            same(left, up.cross(forward), 1.0E-9, "+X is left");
            assertEquals(0, left.y, 1.0E-12, "carriages do not lean sideways");
            // Minecraft yaw: looking along +Z of the carriage. Its sine table is exact to about 1e-4.
            same(Vec3.directionFromRotation(0, p.yaw).normalize(), new Vec3(forward.x, 0, forward.z).normalize(), 2.0E-4, "yaw");
        }
    }

    @Test
    void couplingsNeverOpenOrOverlapMuch() {
        double widest = 0;
        double narrowest = Double.MAX_VALUE;
        double sideways = 0;
        for (double s = 90; s < 6470; s += 0.5) {
            for (int i = 0; i < 3; i++) {
                CarriagePose a = CarriagePose.onRoute(MAIN, s - TrainView.centreOffset(i));
                CarriagePose b = CarriagePose.onRoute(MAIN, s - TrainView.centreOffset(i + 1));
                Vec3 gap = b.toLocal(a.toWorld(0, 1.25, -8)).subtract(0, 1.25, 8);
                widest = Math.max(widest, gap.z);
                narrowest = Math.min(narrowest, gap.z);
                sideways = Math.max(sideways, Math.max(Math.abs(gap.x), Math.abs(gap.y)));
            }
        }
        assertTrue(widest < 1.06 && narrowest > 0.94, "gap between carriages ranges from " + narrowest + " to " + widest);
        assertTrue(sideways < 0.15, "ends shift sideways or up by " + sideways);
    }

    @Test
    void motionPerTickIsSmoothAtTopSpeed() {
        double v = 13.0 / 20;
        for (int c = 0; c < 4; c++) {
            Vec3 last = null;
            float lastTurn = Float.NaN;
            for (double s = 100; s < 6450; s += v) {
                CarriagePose a = CarriagePose.onRoute(MAIN, s - TrainView.centreOffset(c));
                CarriagePose b = CarriagePose.onRoute(MAIN, s + v - TrainView.centreOffset(c));
                Vec3 step = b.origin().subtract(a.origin());
                float turn = CarriagePose.yawDelta(a, b);
                if (last != null) {
                    assertTrue(step.subtract(last).length() < 0.012, "jolt of " + step.subtract(last).length() + " at s=" + s);
                    assertTrue(Math.abs(turn - lastTurn) < 0.12, "sudden turn at s=" + s + ": " + lastTurn + " then " + turn);
                }
                last = step;
                lastTurn = turn;
            }
        }
    }

    @Test
    void yawDeltaTakesTheShortWay() {
        CarriagePose a = new CarriagePose(0, 0, 0, Math.toRadians(179), 0);
        CarriagePose b = new CarriagePose(0, 0, 0, Math.toRadians(-179), 0);
        assertEquals(2, CarriagePose.yawDelta(a, b), 1.0E-3);
        assertEquals(-2, CarriagePose.yawDelta(b, a), 1.0E-3);
    }
}
