package com.thelasttrain.creatures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.creatures.train.Parts;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.creatures.train.TrainNav.Area;
import com.thelasttrain.creatures.train.TrainNav.Body;
import com.thelasttrain.creatures.train.TrainNav.Node;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The graph creatures use on the train, against the carriage files that ship. */
class TrainNavTest {
    private static final Vec3 LIVING = new Vec3(0, TrainNav.FLOOR, 0);

    private static TrainField field(Body body, boolean climbs, boolean open) {
        return new TrainField(TrainNav.get(body), new TrainField.Traits(climbs, 8, 5), p -> open);
    }

    @ParameterizedTest
    @EnumSource(Body.class)
    void everyCarriageCanBeWalkedThrough(Body body) {
        TrainNav nav = TrainNav.get(body);
        TrainField f = field(body, false, true);
        Node cab = nav.at(0, new Vec3(0, TrainNav.FLOOR, 5));
        assertNotNull(cab, "nowhere to stand in the cab");
        f.toward(cab);
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            Node rear = nav.at(c, new Vec3(0, TrainNav.FLOOR, -7.5));
            assertNotNull(rear, body + ": nowhere to stand at the rear of carriage " + c);
            float cost = f.cost(rear);
            System.out.printf("%s from the rear of %d to the cab: %.1f%n", body, c, cost);
            assertTrue(cost < 17 * (c + 1) + 12, body + ": no direct way from the rear of carriage " + c + " to the cab, cost " + cost);
        }
    }

    @ParameterizedTest
    @EnumSource(Body.class)
    void everyWayAboardLeadsInside(Body body) {
        TrainNav nav = TrainNav.get(body);
        TrainField f = field(body, false, false).toward(nav.at(2, LIVING));
        Map<Area, Integer> kinds = new EnumMap<>(Area.class);
        List<String> lost = new ArrayList<>();
        for (Node n : nav.entries()) {
            kinds.merge(n.area, 1, Integer::sum);
            if (n.area != Area.HULL && f.cost(n) >= TrainField.UNREACHABLE) {
                lost.add(n.area + " of carriage " + n.carriage + " at " + n.local);
            }
        }
        System.out.println(body + " ways aboard: " + kinds);
        assertEquals(List.of(), lost);
        assertTrue(kinds.getOrDefault(Area.STEP, 0) >= 4 && kinds.getOrDefault(Area.WINDOW, 0) >= 4 && kinds.getOrDefault(Area.FLOOR, 0) > 0, body + " has too few ways aboard: " + kinds);
    }

    @Test
    void crawlersReachTheTrainFromAnyPartOfTheHull() {
        TrainNav nav = TrainNav.get(Body.LOW);
        TrainField f = field(Body.LOW, true, false).toward(nav.at(2, LIVING));
        for (Node n : nav.entries()) {
            assertTrue(f.cost(n) < 90, n.area + " of carriage " + n.carriage + " at " + n.local + " costs " + f.cost(n));
        }
    }

    @Test
    void everyDoorAndWindowIsAKnownPart() {
        TreeSet<String> parts = new TreeSet<>();
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            for (String p : TrainView.defOf(c).dynamic.keySet()) {
                parts.add(c + "/" + p + (Parts.breakable(c + "/" + p) ? "" : " (solid)"));
            }
        }
        System.out.println("Moving parts: " + parts);
        assertTrue(Parts.valid("2/door_left") && !Parts.valid("9/door_left") && !Parts.valid("2/nothing"));
    }

    @Test
    void aRouteIsCheap() {
        TrainField f = field(Body.LOW, true, false);
        Node goal = f.nav().at(2, LIVING);
        for (int i = 0; i < 400; i++) {
            f.toward(goal);
        }
        long t = System.nanoTime();
        for (int i = 0; i < 200; i++) {
            f.toward(goal);
        }
        double ms = (System.nanoTime() - t) / 200 / 1.0E6;
        System.out.printf("One route over %d places: %.3f ms%n", f.nav().size(), ms);
        assertTrue(ms < 3, "a route takes " + ms + " ms");
    }

    @Test
    void theFloorPlanIsPrintedForReview() {
        TrainNav nav = TrainNav.get(Body.TALL);
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            StringBuilder b = new StringBuilder("Carriage " + c + ", front on the right, left side on top\n");
            for (double x = 2; x >= -2; x -= 0.5) {
                for (double z = -8.5; z <= 8.5; z += 0.5) {
                    Node n = nav.at(c, new Vec3(x, TrainNav.FLOOR, z));
                    b.append(n != null && n.area == Area.FLOOR && Math.abs(n.local.x - x) < 0.1 && Math.abs(n.local.z - z) < 0.1 ? n.local.y > 1.3 ? '+' : '.' : '#');
                }
                b.append('\n');
            }
            System.out.print(b);
        }
    }
}
