package com.thelasttrain.railway;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.train.CarriagePose;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RailRouteTest {
    @ParameterizedTest
    @ValueSource(strings = {"main", "proto"})
    void arcLengthIsTrueDistance(String id) {
        RailRoute r = RailRoute.get(id);
        double worst = 0;
        for (double s = 0; s < r.length() - 10; s += 1) {
            double walked = 0;
            for (int k = 0; k < 40; k++) {
                walked += r.position(s + k * 0.25).distanceTo(r.position(s + (k + 1) * 0.25));
            }
            worst = Math.max(worst, Math.abs(walked - 10));
        }
        assertTrue(worst < 0.02, "ten blocks of s measured up to " + worst + " blocks off");
    }

    @ParameterizedTest
    @ValueSource(strings = {"main", "proto"})
    void curvesAndGradesAreWithinTheContract(String id) {
        RailRoute r = RailRoute.get(id);
        double tightest = Double.MAX_VALUE;
        double tightestAt = 0;
        double steepest = 0;
        double steepestAt = 0;
        for (double s = 5; s < r.length() - 5; s += 1) {
            Vec3 a = r.tangent(s - 4);
            Vec3 b = r.tangent(s + 4);
            double turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(a.z, a.x) - Math.atan2(b.z, b.x))));
            double radius = turn < 1.0E-6 ? Double.MAX_VALUE : 8 / Math.toRadians(turn);
            if (radius < tightest) {
                tightest = radius;
                tightestAt = s;
            }
            Vec3 t = r.tangent(s);
            double grade = Math.abs(t.y) / Math.hypot(t.x, t.z);
            if (grade > steepest) {
                steepest = grade;
                steepestAt = s;
            }
        }
        double radius = tightest;
        double radiusAt = tightestAt;
        double grade = steepest;
        double gradeAt = steepestAt;
        assertAll(
            () -> assertTrue(radius >= 119, id + ": radius " + radius + " at s=" + radiusAt),
            () -> assertTrue(grade <= 0.0405, id + ": grade " + grade + " at s=" + gradeAt));
    }

    @ParameterizedTest
    @ValueSource(strings = {"main", "proto"})
    void positionAndDirectionAreContinuous(String id) {
        RailRoute r = RailRoute.get(id);
        for (int i = 1; i < r.length(); i++) {
            assertTrue(r.position(i - 1.0E-6).distanceTo(r.position(i + 1.0E-6)) < 1.0E-4, "jump at s=" + i);
            assertTrue(r.tangent(i - 0.05).dot(r.tangent(i + 0.05)) > 0.99999, "kink at s=" + i);
        }
    }

    @Test
    void continuesStraightBeyondBothEnds() {
        RailRoute r = RailRoute.get("main");
        assertEquals(20, r.position(-20).distanceTo(r.position(0)), 0.01);
        assertEquals(20, r.position(r.length() + 20).distanceTo(r.position(r.length())), 0.01);
        assertTrue(r.tangent(-10).dot(r.tangent(1)) > 0.999);
        assertTrue(r.tangent(r.length() + 10).dot(r.tangent(r.length() - 1)) > 0.999);
    }

    @Test
    void nearestIsTheInverseOfPosition() {
        RailRoute r = RailRoute.get("main");
        for (double s = 3; s < r.length() - 3; s += 7.3) {
            assertEquals(s, r.nearest(r.position(s), s + 11, 30), 0.02, "with a hint, s=" + s);
            assertEquals(s, r.nearest(r.pointAt(s, 20, 3), s - 9, 30), 0.6, "from 20 blocks beside the line, s=" + s);
        }
        for (double s = 100; s < r.length() - 3; s += 490.7) {
            assertEquals(s, r.nearest(r.position(s)), 0.02, "without a hint, s=" + s);
        }
    }

    @Test
    void sideIsPositiveToTheLeftLikeCarriageX() {
        RailRoute r = RailRoute.get("main");
        for (double s = 20; s < r.length() - 20; s += 13.7) {
            Vec3 beside = r.pointAt(s, 10, 2);
            Vec3 local = CarriagePose.onRoute(r, s).toLocal(beside);
            assertEquals(10, local.x, 0.25, "s=" + s);
            assertEquals(2, local.y, 0.3, "s=" + s);
        }
    }

    @Test
    void mainLineHasThePlannedLengthAndMeetsTheSunriseDueEast() {
        RailRoute r = RailRoute.get("main");
        assertEquals(7700, r.length(), 1);
        assertTrue(r.tangent(6470).x > 0.9999, "the last stop must face the sunrise: " + r.tangent(6470));
    }
}
