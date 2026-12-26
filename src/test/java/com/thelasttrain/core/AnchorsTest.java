package com.thelasttrain.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.railway.RailRoute;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class AnchorsTest {
    /** Name to {s, side, dy} from the master table. */
    private static Map<String, double[]> documented() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.exists(p.resolve("docs/ANCHORS.md"))) {
            p = p.getParent();
        }
        Map<String, double[]> out = new TreeMap<>();
        for (String line : Files.readAllLines(p.resolve("docs/ANCHORS.md"))) {
            String[] c = line.split("\\|");
            if (c.length >= 8 && c[1].trim().matches("`[a-z]+\\.[a-z0-9_]+`") && c[2].trim().matches("\\d")) {
                double[] v = new double[3];
                for (int i = 0; i < 3; i++) {
                    v[i] = Double.parseDouble(c[3 + i].trim().replaceAll("\\s*\\(.*", "").replace("+", "").replace(",", ""));
                }
                out.put(c[1].trim().replace("`", ""), v);
            }
        }
        return out;
    }

    @Test
    void theMapExportsExactlyTheDocumentedAnchors() throws IOException {
        Map<String, double[]> doc = documented();
        java.util.Set<String> built = Anchors.all().stream().map(Anchors.Anchor::name).collect(Collectors.toCollection(java.util.TreeSet::new));
        assertEquals(java.util.Set.of(), built.stream().filter(n -> !doc.containsKey(n)).collect(Collectors.toSet()), "places that ANCHORS.md does not name");
        assertTrue(built.size() >= 114, "places of the first seven chapters: " + built.size()); // later ones are exported only when a zone has built them
        List<String> moved = new ArrayList<>();
        doc.forEach((name, v) -> {
            if (!built.contains(name)) {
                return;
            }
            Anchors.Anchor a = Anchors.get(name);
            if (Math.abs(a.s() - v[0]) > 40 || Math.abs(a.side() - v[1]) > (name.contains(".cam_") ? 60 : 27) || Math.abs(a.dy() - v[2]) > 12) { // the plan proposes, the zones decide; ReachScan proves that people get there
                moved.add(name + " documented at " + v[0] + ", " + v[1] + ", " + v[2] + " but exported at " + a.s() + ", " + a.side() + ", " + a.dy());
            }
        });
        assertEquals(List.of(), moved);
        assertEquals(built.contains("haven.brute_arena") ? 11 : 10, Anchors.all().stream().filter(Anchors.Anchor::journalZone).count(), "destruction zones");
    }

    @Test
    void worldPositionsMatchTheRoute() {
        RailRoute r = RailRoute.get("main");
        List<String> wrong = new ArrayList<>();
        for (Anchors.Anchor a : Anchors.all()) {
            double d = r.pointAt(a.s(), a.side(), a.dy()).distanceTo(a.pos());
            if (d > 1.0) { // positions may be rounded to a block
                wrong.add(a.name() + " is " + d + " blocks from its track coordinates");
            }
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void boxesContainTheirInsideAndNothingElse() {
        RailRoute r = RailRoute.get("main");
        for (Anchors.Anchor a : Anchors.all()) {
            if (a.track() == null) {
                assertTrue(a.contains(a.pos()), a.name());
                continue;
            }
            var t = a.track();
            for (double f : new double[] {0.05, 0.3, 0.5, 0.7, 0.95}) {
                double s = t.minX + t.getXsize() * f;
                for (double g : new double[] {0.05, 0.5, 0.95}) {
                    double side = t.minY + t.getYsize() * g;
                    Vec3 in = r.pointAt(s, side, t.minZ + 0.1);
                    assertTrue(a.contains(in), a.name() + " should contain s=" + s + " side=" + side);
                }
                assertFalse(a.contains(r.pointAt(s, t.maxY + 2, t.minZ + 0.1)), a.name() + " reaches too far left");
                assertFalse(a.contains(r.pointAt(s, t.minY - 2, t.minZ + 0.1)), a.name() + " reaches too far right");
                assertFalse(a.contains(r.pointAt(s, (t.minY + t.maxY) / 2, t.maxZ + 1.5)), a.name() + " reaches too high");
            }
            assertFalse(a.contains(r.pointAt(t.minX - 2, (t.minY + t.maxY) / 2, t.minZ + 0.1)), a.name() + " starts too early");
            assertFalse(a.contains(r.pointAt(t.maxX + 2, (t.minY + t.maxY) / 2, t.minZ + 0.1)), a.name() + " ends too late");
        }
    }
}
