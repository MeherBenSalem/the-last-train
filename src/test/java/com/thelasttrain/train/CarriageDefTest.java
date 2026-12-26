package com.thelasttrain.train;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.testing.nav.PathFinder;
import com.thelasttrain.testing.nav.TrainSpace;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CarriageDefTest {
    /** MISSIONS.md section 2. */
    private static final Set<String> PARTS = Set.of("0/throttle", "0/brake", "0/ebrake", "0/ignition", "0/boost", "0/horn", "0/headlights",
        "0/battery_slot", "0/fuel_port", "0/coolant_port", "0/engine_panel", "1/fuse_box", "1/fuel_line", "1/cooling_manifold", "1/door_left",
        "1/door_right", "2/supply_locker", "2/door_left", "2/door_right", "3/turret_mount", "3/rear_gate", "0/mount_plow", "0/mount_engine",
        "0/mount_floodlights", "1/mount_cooling", "1/mount_booster", "1/mount_fueltank", "2/mount_armor", "2/mount_windows", "2/mount_storage",
        "3/mount_roofcage", "3/mount_turret");
    private static final Vec3 CAB = new Vec3(1.2, 1.25, 5);
    /** How close bots and players stand before using something. The server's limit is 3.6. */
    private static final double REACH = 3.4;

    static AABB part(String id) {
        int c = id.charAt(0) - '0';
        return TrainSpace.shift(CarriageDef.readBox(TrainView.defOf(c).raw.getAsJsonObject("parts").getAsJsonArray(id.substring(2))), c);
    }

    private static boolean inner(String dynamic) {
        return dynamic.startsWith("door_") || dynamic.equals("hatch") || dynamic.equals("rear_gate");
    }

    @Test
    void everyPartOfTheMissionDesignExists() {
        Set<String> missing = new TreeSet<>();
        for (String id : PARTS) {
            if (!TrainView.defOf(id.charAt(0) - '0').raw.getAsJsonObject("parts").has(id.substring(2))) {
                missing.add(id);
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void boxesAreValidAndInsideTheTrackClearance() {
        for (int i = 0; i < TrainView.CONSIST.length; i++) {
            CarriageDef d = TrainView.defOf(i);
            List<AABB> all = new ArrayList<>(List.of(d.boxes));
            d.dynamic.values().forEach(v -> all.addAll(List.of(v)));
            for (AABB b : all) {
                assertTrue(b.getXsize() > 0 && b.getYsize() > 0 && b.getZsize() > 0, d.id + " has a flat box " + b);
                assertTrue(b.minX > -4.5 && b.maxX < 4.5 && b.minY >= 0 && b.maxY < 8, d.id + " leaves the clearance: " + b);
            }
        }
    }

    @Test
    void floorAndRoofAreAtTheContractHeights() {
        for (int i = 0; i < TrainView.CONSIST.length; i++) {
            TrainSpace t = new TrainSpace((c, p) -> true);
            double z = -TrainSpace.PITCH * i + (i == 0 ? 0 : 3);
            double x = i == 0 ? 1.2 : 0;
            assertEquals(1.25, 2.0 - t.drop(box(x, 2.0, z), 3), 1.0E-6, "floor of carriage " + i);
            assertEquals(4.6, 5.0 - t.drop(box(0, 5.0, z + 3), 3), 1.0E-6, "roof of carriage " + i);
        }
    }

    private static AABB box(double x, double y, double z) {
        return new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    /** Standing anywhere on the floor, the roof, a ladder or a step must count as riding. */
    @Test
    void everywhereOneCanStandCountsAsAboard() {
        TrainSpace t = new TrainSpace((c, p) -> true);
        List<String> outside = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            for (double z = -8.4; z <= 8.4; z += 0.2) {
                for (double x = -3; x <= 3; x += 0.2) {
                    for (double y : new double[] {0.65, 1.25, 4.6}) {
                        AABB b = box(x, y, z - TrainSpace.PITCH * i);
                        boolean end = i == 0 && z > 7.7; // buffer beam in front of the locomotive
                        if (!end && t.free(b) && Math.abs(t.drop(b, 0.05)) < 1.0E-6 && !TrainView.defOf(i).rides(new Vec3(x, y, z), 0.35)) {
                            outside.add(String.format(java.util.Locale.ROOT, "%d (%.1f, %.2f, %.1f)", i, x, y, z));
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), outside);
    }

    @Test
    void playersCanWalkFromTheCabToTheRearWithoutGoingOutside() {
        TrainSpace open = new TrainSpace((c, p) -> inner(p));
        var path = PathFinder.find(open, CAB, PathFinder.Goal.near(new Vec3(0, 1.25, -58), 0.6), 60000);
        assertTrue(path != null, "no way through the train");
        for (var s : path) {
            assertTrue(Math.abs(s.pos().x) < 2.2 && Math.abs(s.pos().y - 1.25) < 0.3, "the way leaves the interior at " + s);
        }
    }

    @Test
    void theRoofCanBeReachedThroughEveryHatchAndWalkedEndToEnd() {
        TrainSpace open = new TrainSpace((c, p) -> inner(p));
        for (int c = 1; c < 4; c++) {
            Vec3 from = new Vec3(0, 1.25, 3 - 17 * c);
            var path = PathFinder.find(open, from, PathFinder.Goal.near(new Vec3(0, 4.6, 3 - 17 * c), 0.6), 60000);
            assertTrue(path != null, "no way to the roof of carriage " + c);
        }
        assertTrue(PathFinder.find(open, new Vec3(0, 4.6, 5), PathFinder.Goal.near(new Vec3(0, 4.6, -57), 0.6), 60000) != null, "roof is not continuous");
    }

    /** Every control, repair point and mount can be used by somebody standing somewhere on the train or on the ground beside it. */
    @Test
    void everyPartIsWithinReachOfAPlayer() {
        TrainSpace aboard = new TrainSpace((c, p) -> inner(p));
        TrainSpace stopped = new TrainSpace((c, p) -> inner(p), x -> 0);
        Set<String> unreachable = new TreeSet<>();
        Set<String> onlyWhenStopped = new TreeSet<>();
        for (String id : PARTS) {
            var goal = PathFinder.Goal.using(part(id), REACH);
            if (PathFinder.find(aboard, CAB, goal, 60000) == null) {
                (PathFinder.find(stopped, CAB, goal, 60000) == null ? unreachable : onlyWhenStopped).add(id);
            }
        }
        System.out.println("parts that need the train to be standing: " + onlyWhenStopped);
        assertEquals(Set.of(), unreachable);
    }

    private static int waysAboard(TrainSpace t, java.util.function.DoubleUnaryOperator ground) {
        int ways = 0;
        for (int c = 0; c < 4; c++) {
            double z = -17 * c + (c == 0 ? 4 : 0);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 from = new Vec3(side * 6, ground.applyAsDouble(5.7), z);
                if (PathFinder.find(t, from, PathFinder.Goal.near(new Vec3(c == 0 ? 1.2 : 0, 1.25, z), 0.5), 40000) != null) {
                    ways++;
                }
            }
        }
        return ways;
    }

    /** The track bed as the map builds it (docs/reference/map-track-bed.md), in blocks of sixteen layers, on ground one block down. */
    @Test
    void everyCarriageCanBeBoardedFromTheTrackBed() {
        java.util.function.DoubleUnaryOperator bed = x -> {
            double d = Math.floor(x); // height is constant over a block
            return d <= 2 ? -0.35 : d >= 4 ? -1.0 : Math.floor((-0.38 - (d + 0.5 - 2.6) / 1.6 * 0.62) * 16) / 16;
        };
        assertEquals(8, waysAboard(new TrainSpace((c, p) -> inner(p), bed), bed));
    }

    /** Finds how far below the rail top level ground may lie. Stations and platforms depend on it. */
    @Test
    void trainCanBeBoardedFromLevelGround() {
        double lowest = 1;
        for (double g = 0; g > -1.6; g -= 0.05) {
            double ground = g;
            if (waysAboard(new TrainSpace((c, p) -> inner(p), x -> ground), x -> ground) < 8) {
                break;
            }
            lowest = g;
        }
        System.out.printf(java.util.Locale.ROOT, "all eight side doors can be boarded from level ground down to %.2f below the rail top%n", -lowest);
        assertTrue(lowest <= -0.5, "only down to " + lowest);
    }
}
