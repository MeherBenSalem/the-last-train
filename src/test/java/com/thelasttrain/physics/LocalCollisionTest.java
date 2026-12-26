package com.thelasttrain.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.train.TrainView;
import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class LocalCollisionTest {
    private static final AABB FLOOR = new AABB(-10, -1, -10, 10, 0, 10);
    private static final float STEP = 0.6F;

    private static AABB body(double x, double y, double z) {
        return new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    private static AABB move(AABB b, Vec3 m, boolean ground, AABB... solids) {
        return b.move(LocalCollision.slide(b, m, solids, STEP, ground));
    }

    private static double deepest(AABB b, AABB[] solids) {
        double worst = 0;
        for (AABB s : solids) {
            if (s.intersects(b)) {
                AABB i = s.intersect(b);
                worst = Math.max(worst, Math.min(i.getXsize(), Math.min(i.getYsize(), i.getZsize())));
            }
        }
        return worst;
    }

    @Test
    void openSpaceDoesNotChangeTheMotion() {
        Vec3 m = new Vec3(0.3, -0.2, 0.1);
        assertEquals(m, LocalCollision.slide(body(0, 5, 0), m, new AABB[] {FLOOR}, STEP, false));
    }

    @Test
    void landsExactlyOnTheFloor() {
        AABB b = move(body(0, 0.3, 0), new Vec3(0, -3.9, 0), false, FLOOR);
        assertEquals(0, b.minY, 1.0E-9);
        assertEquals(0, move(b, new Vec3(0, -0.08, 0), true, FLOOR).minY, 1.0E-9);
    }

    @Test
    void fastFallsDoNotPassThinFloors() {
        AABB thin = new AABB(-5, 0, -5, 5, 0.05, 5);
        assertEquals(0.05, move(body(0, 60, 0), new Vec3(0, -100, 0), false, thin).minY, 1.0E-9);
    }

    @Test
    void walkingOverSeamsNeverCatches() {
        AABB[] floor = {new AABB(-2, -1, -8, 2, 0, 0), new AABB(-2, -1, 0, 2, 0, 8), new AABB(-2, -0.2, 8, 2, 0, 9)};
        for (double vx : new double[] {0, 0.02, -0.07}) {
            AABB b = body(0, 0, -7);
            for (int i = 0; i < 60; i++) {
                AABB n = move(b, new Vec3(vx * (i % 2 == 0 ? 1 : -1), -0.0784, 0.25), true, floor);
                assertEquals(b.minZ + 0.25, n.minZ, 1.0E-9, "caught at z=" + b.getCenter().z);
                assertEquals(0, n.minY, 1.0E-9);
                b = n;
            }
        }
    }

    @Test
    void slidingAlongAWallMadeOfPiecesNeverCatches() {
        AABB[] wall = {FLOOR, new AABB(2.2, 0, -8, 2.5, 3, -1), new AABB(2.2, 0, -1, 2.5, 3, 1), new AABB(2.2, 0, 1, 2.5, 3, 8)};
        AABB b = body(1.9, 0, -6);
        for (int i = 0; i < 50; i++) {
            AABB n = move(b, new Vec3(0.2, -0.0784, 0.2), true, wall);
            assertEquals(b.minZ + 0.2, n.minZ, 1.0E-9, "caught at z=" + b.getCenter().z);
            assertTrue(n.maxX <= 2.2 + 1.0E-9);
            b = n;
        }
    }

    @Test
    void stepsUpSixTenthsAndNoMore() {
        AABB low = new AABB(1, 0, -5, 5, 0.6, 5);
        AABB high = new AABB(1, 0, -5, 5, 0.65, 5);
        AABB up = move(body(0.6, 0, 0), new Vec3(0.4, -0.0784, 0), true, FLOOR, low);
        assertEquals(0.6, up.minY, 1.0E-6);
        assertEquals(1.0, up.getCenter().x, 1.0E-9);
        AABB stopped = move(body(0.6, 0, 0), new Vec3(0.4, -0.0784, 0), true, FLOOR, high);
        assertEquals(0, stopped.minY, 1.0E-9);
        assertEquals(1, stopped.maxX, 1.0E-9);
    }

    @Test
    void doesNotStepUpIntoALowCeilingOrInTheAir() {
        AABB low = new AABB(1, 0, -5, 5, 0.5, 5);
        AABB ceiling = new AABB(-5, 2.0, -5, 5, 3, 5);
        assertEquals(1, move(body(0.6, 0, 0), new Vec3(0.4, -0.0784, 0), true, FLOOR, low, ceiling).maxX, 1.0E-9);
        assertEquals(1, move(body(0.6, 0.2, 0), new Vec3(0.4, 0.1, 0), false, FLOOR, low).maxX, 1.0E-9);
    }

    @Test
    void cornersStopBothDirections() {
        AABB[] corner = {FLOOR, new AABB(2, 0, -5, 3, 3, 5), new AABB(-5, 0, 2, 5, 3, 3)};
        AABB b = body(1.5, 0, 1.5);
        for (int i = 0; i < 10; i++) {
            b = move(b, new Vec3(0.3, -0.0784, 0.25), true, corner);
        }
        assertEquals(2, b.maxX, 1.0E-9);
        assertEquals(2, b.maxZ, 1.0E-9);
    }

    @Test
    void ceilingsStopJumps() {
        AABB ceiling = new AABB(-5, 3, -5, 5, 4, 5);
        assertEquals(3, move(body(0, 1, 0), new Vec3(0, 0.42, 0), false, ceiling).maxY, 1.0E-9);
    }

    /** On curves a neighbouring carriage's wall shifts into a standing player by a few centimetres. That must not trap anyone. */
    @Test
    void slightOverlapFromACurveLeavesEveryWayOutOpen() {
        AABB wall = new AABB(1, 0, -5, 2, 3, 5);
        AABB b = body(0.74, 0, 0); // 4 cm inside
        assertEquals(b.minX - 0.2, move(b, new Vec3(-0.2, -0.0784, 0), true, FLOOR, wall).minX, 1.0E-9, "away from the wall");
        assertEquals(b.minZ + 0.2, move(b, new Vec3(0, -0.0784, 0.2), true, FLOOR, wall).minZ, 1.0E-9, "along the wall");
        assertTrue(move(b, new Vec3(0.2, -0.0784, 0), true, FLOOR, wall).maxX <= b.maxX + 1.0E-9, "not deeper into it");
        assertEquals(0, move(b, new Vec3(0, -0.5, 0), true, FLOOR, wall).minY, 1.0E-9, "the floor still holds");
    }

    @Test
    void floorRisingUnderneathOnAGradeStillHolds() {
        AABB raised = new AABB(-5, -1, -5, 5, 0.04, 5); // 4 cm above the feet
        assertTrue(move(body(0, 0, 0), new Vec3(0, -0.5, 0), true, raised).minY >= -1.0E-9);
    }

    @Test
    void pushOutFreesABodyAndNeverPushesDown() {
        AABB[] solids = {FLOOR, new AABB(1, 0, -5, 2, 3, 5)};
        AABB b = body(0.9, 0.001, 0);
        Vec3 p = LocalCollision.pushOut(b, solids);
        assertTrue(p.y >= 0);
        assertTrue(deepest(b.move(p), solids) < 2.0E-3, "still " + deepest(b.move(p), solids) + " deep");
        assertEquals(Vec3.ZERO, LocalCollision.pushOut(body(-3, 0.01, 0), solids));
    }

    /**
     * Random walks through the real carriages: nobody ends up inside a wall or below the floor. Corners may be grazed by the documented
     * skin of one centimetre, and that must never add up to more.
     */
    @Test
    void randomWalksInEveryCarriageStayOutOfTheWalls() {
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            AABB[] solids = solid(c);
            for (int seed = 0; seed < 40; seed++) {
                Random rnd = new Random(seed * 31L + c);
                AABB b = body(c == 0 ? 1.2 : 0, 1.25, c == 0 ? 0 : 3);
                assertEquals(0, deepest(b, solids), 1.0E-6, "bad start in carriage " + c);
                double vy = 0;
                Vec3 dir = Vec3.ZERO;
                boolean ground = true;
                for (int i = 0; i < 400; i++) {
                    if (i % 15 == 0) {
                        double a = rnd.nextDouble() * Math.PI * 2;
                        dir = new Vec3(Math.cos(a) * 0.28, 0, Math.sin(a) * 0.28);
                    }
                    if (ground && rnd.nextInt(10) == 0) {
                        vy = 0.42;
                    }
                    Vec3 want = new Vec3(dir.x, vy, dir.z);
                    Vec3 got = LocalCollision.slide(b, want, solids, STEP, ground);
                    b = b.move(got);
                    ground = vy < 0 && got.y != want.y;
                    vy = got.y != want.y ? 0 : vy;
                    vy = (vy - 0.08) * 0.98;
                    double in = deepest(b, solids);
                    assertTrue(in < 0.0101, "carriage " + c + " seed " + seed + " step " + i + ": " + in + " deep at " + b);
                    assertTrue(b.minY > 1.24, "carriage " + c + " seed " + seed + ": fell to " + b.minY);
                }
            }
        }
    }

    private static AABB[] solid(int c) {
        var def = TrainView.defOf(c);
        var all = new java.util.ArrayList<>(java.util.List.of(def.boxes));
        def.dynamic.values().forEach(v -> all.addAll(java.util.List.of(v)));
        return all.toArray(AABB[]::new);
    }
}
