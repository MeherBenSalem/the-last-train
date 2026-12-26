package com.thelasttrain.creatures.train;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a creature can go on the train, in carriage space. Vanilla pathfinding needs blocks, and a carriage has none.
 *
 * <p>The floor and the roof of each carriage are sampled on a half-block grid from the same boxes that physics collides with, so new
 * furniture is walked around without anyone placing waypoints. Doors, windows, ladders, the hull's sides and the gaps between carriages
 * are links between those cells. The graph never changes at run time; closed doors are looked up when a route is worked out.
 */
public final class TrainNav {
    /** Two sizes of body. Low bodies fit under furniture. */
    public enum Body {
        TALL(0.3, 1.85),
        LOW(0.38, 0.75);

        public final double radius;
        public final double height;

        Body(double radius, double height) {
            this.radius = radius;
            this.height = height;
        }
    }

    public enum Area {
        FLOOR, ROOF,
        /** Clinging outside: on a door step, under a window, on the ladder, or anywhere on the hull. */
        STEP, WINDOW, LADDER, HULL;

        public boolean outside() {
            return ordinal() >= STEP.ordinal();
        }
    }

    /** How a link is travelled. Everything except WALK is a scripted movement. */
    public enum Go { WALK, CLIMB, THROUGH_DOOR, THROUGH_WINDOW, LEAP, HULL, OVER_EDGE }

    /** @param part "carriage/name" that must be open to pass, or null */
    public record Link(int from, int to, Go go, float cost, @Nullable String part) {}

    public static final class Node {
        public final int id;
        public final int carriage;
        public final Vec3 local;
        public final Area area;
        final List<Link> in = new ArrayList<>();

        Node(int id, int carriage, Vec3 local, Area area) {
            this.id = id;
            this.carriage = carriage;
            this.local = local;
            this.area = area;
        }

        /** +1 on the left of the train, -1 on the right, 0 when not hanging outside. */
        public int side() {
            return area.outside() ? (local.x > 0 ? 1 : -1) : 0;
        }
    }

    public static final double FLOOR = 1.25;
    public static final double ROOF = 4.6;
    public static final double HULL = 2.5;
    private static final double CELL = 0.5;
    private static final int NX = 9;
    private static final int NZ = 35;
    private static final double X0 = -2.0;
    private static final double Z0 = -8.5;
    private static final double STEP_UP = 0.6;
    private static final double[] HULL_ROWS = {0.75, 1.9, 3.05};
    private static final TrainNav[] CACHE = new TrainNav[Body.values().length];

    public final Body body;
    private final List<Node> nodes = new ArrayList<>();
    /** [carriage][0 floor, 1 roof][x + z * NX], null where nothing fits. */
    private final Node[][][] cells = new Node[TrainView.CONSIST.length][2][NX * NZ];
    private final String[][] cellPart = new String[TrainView.CONSIST.length][NX * NZ];
    private final List<Node> entries = new ArrayList<>();
    private final List<Node> hides = new ArrayList<>();
    private int links;

    public static synchronized TrainNav get(Body body) {
        TrainNav n = CACHE[body.ordinal()];
        if (n == null) {
            CACHE[body.ordinal()] = n = new TrainNav(body);
            n.report();
        }
        return n;
    }

    private TrainNav(Body body) {
        this.body = body;
        for (int c = 0; c < cells.length; c++) {
            CarriageDef def = TrainView.defOf(c);
            sampleFloor(c, def);
            sampleRoof(c, def);
            linkCells(c, 0);
            linkCells(c, 1);
            linkOutside(c, def);
            readHints(c, def);
        }
        for (int c = 0; c + 1 < cells.length; c++) {
            joinCarriages(c);
        }
    }

    // ------------------------------------------------------------------ building

    private Node add(int carriage, Vec3 local, Area area) {
        Node n = new Node(nodes.size(), carriage, local, area);
        nodes.add(n);
        return n;
    }

    private void link(Node a, Node b, Go go, double cost, @Nullable String part) {
        b.in.add(new Link(a.id, b.id, go, (float) cost, part));
        links++;
    }

    private void both(Node a, Node b, Go go, double cost, @Nullable String part) {
        link(a, b, go, cost, part);
        link(b, a, go, cost, part);
    }

    private static double cellX(int j) {
        return X0 + j * CELL;
    }

    private static double cellZ(int k) {
        return Z0 + k * CELL;
    }

    private void sampleFloor(int c, CarriageDef def) {
        for (int k = 0; k < NZ; k++) {
            for (int j = 0; j < NX; j++) {
                double x = cellX(j);
                double z = cellZ(k);
                double floor = support(def.boxes, x, z, 1.0, FLOOR + STEP_UP);
                if (floor < 1.0 || !free(def.boxes, x, z, floor)) {
                    continue;
                }
                cells[c][0][j + k * NX] = add(c, new Vec3(x, floor, z), Area.FLOOR);
                for (Map.Entry<String, AABB[]> e : def.dynamic.entrySet()) {
                    if (!free(e.getValue(), x, z, floor)) {
                        cellPart[c][j + k * NX] = c + "/" + e.getKey();
                    }
                }
            }
        }
    }

    private void sampleRoof(int c, CarriageDef def) {
        AABB[] hatch = def.dynamic.getOrDefault("hatch", new AABB[0]);
        for (int k = 2; k < NZ - 2; k++) {
            for (int j = 0; j < NX; j++) {
                double x = cellX(j);
                double z = cellZ(k);
                double floor = support(def.boxes, x, z, ROOF - 0.05, ROOF + STEP_UP);
                if (floor >= ROOF - 0.05 && free(def.boxes, x, z, floor) && free(hatch, x, z, ROOF - 0.3)) {
                    cells[c][1][j + k * NX] = add(c, new Vec3(x, floor, z), Area.ROOF);
                }
            }
        }
    }

    /** Highest surface under the footprint between {@code lowest} and {@code highest}, or -1. The centre itself must be supported. */
    private double support(AABB[] boxes, double x, double z, double lowest, double highest) {
        double top = -1;
        boolean centre = false;
        double r = body.radius;
        for (AABB b : boxes) {
            if (b.maxY >= lowest && b.maxY <= highest && x + r > b.minX && x - r < b.maxX && z + r > b.minZ && z - r < b.maxZ) {
                top = Math.max(top, b.maxY);
                centre |= x >= b.minX && x <= b.maxX && z >= b.minZ && z <= b.maxZ;
            }
        }
        return centre ? top : -1;
    }

    private boolean free(AABB[] boxes, double x, double z, double floor) {
        double r = body.radius;
        for (AABB b : boxes) {
            if (x + r > b.minX && x - r < b.maxX && z + r > b.minZ && z - r < b.maxZ && floor + body.height > b.minY && floor + 0.02 < b.maxY) {
                return false;
            }
        }
        return true;
    }

    private void linkCells(int c, int level) {
        Node[] grid = cells[c][level];
        for (int k = 0; k < NZ; k++) {
            for (int j = 0; j < NX; j++) {
                Node a = grid[j + k * NX];
                if (a == null) {
                    continue;
                }
                int[][] around = {{1, 0}, {0, 1}, {1, 1}, {-1, 1}};
                for (int[] d : around) {
                    int j2 = j + d[0];
                    int k2 = k + d[1];
                    if (j2 < 0 || j2 >= NX || k2 >= NZ) {
                        continue;
                    }
                    Node b = grid[j2 + k2 * NX];
                    boolean corner = d[0] != 0 && d[1] != 0;
                    if (b == null || Math.abs(b.local.y - a.local.y) > STEP_UP
                        || corner && (grid[j2 + k * NX] == null || grid[j + k2 * NX] == null)) {
                        continue;
                    }
                    String pa = level == 0 ? cellPart[c][j + k * NX] : null;
                    String pb = level == 0 ? cellPart[c][j2 + k2 * NX] : null;
                    double cost = CELL * (corner ? 1.414 : 1);
                    link(a, b, Go.WALK, cost, pb != null && !pb.equals(pa) ? pb : null);
                    link(b, a, Go.WALK, cost, pa != null && !pa.equals(pb) ? pa : null);
                }
            }
        }
    }

    private void linkOutside(int c, CarriageDef def) {
        double out = HULL + body.radius + 0.03;
        for (AABB l : def.ladders) {
            Vec3 m = l.getCenter();
            if (Math.abs(m.x) < 2.3) {
                Node bottom = nearest(c, 0, m.x, m.z, 1.0);
                Node top = nearest(c, 1, m.x + 1.2, m.z, 1.6);
                if (bottom != null && top != null) {
                    both(bottom, top, Go.CLIMB, 4, def.dynamic.containsKey("hatch") ? c + "/hatch" : null);
                }
            } else {
                double x = Math.signum(m.x) * out;
                Node foot = add(c, new Vec3(x, 0.75, m.z), Area.LADDER);
                Node top = nearest(c, 1, Math.signum(m.x) * 2, m.z, 1.5);
                if (top != null) {
                    both(foot, top, Go.CLIMB, 4, null);
                }
                entries.add(foot);
            }
        }
        for (Map.Entry<String, AABB[]> e : def.dynamic.entrySet()) {
            String name = e.getKey();
            AABB b = e.getValue()[0];
            Vec3 m = b.getCenter();
            boolean door = name.equals("door_left") || name.equals("door_right");
            if (!door && !name.startsWith("window_")) {
                continue;
            }
            double side = Math.signum(m.x);
            Node inside = nearest(c, 0, side * 1.5, m.z, 1.3);
            if (inside == null) {
                continue; // machinery behind this window
            }
            Vec3 at = new Vec3(side * out, door ? 0.65 : b.minY - (body == Body.TALL ? 1.55 : 0.55), m.z);
            Node hang = add(c, at, door ? Area.STEP : Area.WINDOW);
            both(hang, inside, door ? Go.THROUGH_DOOR : Go.THROUGH_WINDOW, door ? 2 : 3, c + "/" + name);
            entries.add(hang);
        }
        linkHull(c, def, out);
    }

    /** The bare sides, for creatures that can climb anything. */
    private void linkHull(int c, CarriageDef def, double out) {
        int columns = 16;
        for (int side = -1; side <= 1; side += 2) {
            Node[][] grid = new Node[columns][HULL_ROWS.length];
            for (int i = 0; i < columns; i++) {
                double z = -7.5 + i;
                for (int r = 0; r < HULL_ROWS.length; r++) {
                    if (!acrossOpening(def, side, z, HULL_ROWS[r])) {
                        grid[i][r] = add(c, new Vec3(side * out, HULL_ROWS[r], z), Area.HULL);
                        if (r == 0) {
                            entries.add(grid[i][r]);
                        }
                    }
                }
            }
            for (int i = 0; i < columns; i++) {
                for (int r = 0; r < HULL_ROWS.length; r++) {
                    Node a = grid[i][r];
                    if (a == null) {
                        continue;
                    }
                    if (i + 1 < columns && grid[i + 1][r] != null) {
                        both(a, grid[i + 1][r], Go.HULL, 1.1, null);
                    }
                    if (r + 1 < HULL_ROWS.length && grid[i][r + 1] != null) {
                        both(a, grid[i][r + 1], Go.HULL, 1.2, null);
                    }
                    if (r == HULL_ROWS.length - 1) {
                        Node top = nearest(c, 1, side * 2, a.local.z, 0.8);
                        if (top != null) {
                            both(a, top, Go.OVER_EDGE, 2, null);
                        }
                    }
                }
            }
            for (Node n : entries) {
                if (n.carriage == c && n.side() == side && (n.area == Area.WINDOW || n.area == Area.STEP)) {
                    for (Node[] column : grid) {
                        for (Node h : column) {
                            if (h != null && h.local.distanceTo(n.local) < 1.7) {
                                both(h, n, Go.HULL, h.local.distanceTo(n.local) * 1.2, null);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Side doors open wide, so nothing clings across them. */
    private static boolean acrossOpening(CarriageDef def, int side, double z, double y) {
        AABB[] door = def.dynamic.get(side > 0 ? "door_left" : "door_right");
        return door != null && y < door[0].maxY && z > door[0].minZ - 0.3 && z < door[0].maxZ + 0.3;
    }

    private void joinCarriages(int c) {
        for (int j = 0; j < NX; j++) {
            Node a = cells[c][0][j];
            Node b = cells[c + 1][0][j + (NZ - 1) * NX];
            if (a != null && b != null) {
                both(a, b, Go.WALK, 0.2, null);
            }
            Node ra = nearest(c, 1, cellX(j), -7.5, 0.1);
            Node rb = nearest(c + 1, 1, cellX(j), 7.5, 0.1);
            if (ra != null && rb != null) {
                both(ra, rb, Go.LEAP, 3, null);
            }
        }
        for (Node a : nodes) {
            if (a.area == Area.HULL && a.carriage == c && a.local.z < -7.4) {
                for (Node b : nodes) {
                    if (b.area == Area.HULL && b.carriage == c + 1 && b.local.z > 7.4 && b.local.y == a.local.y && b.side() == a.side()) {
                        both(a, b, Go.LEAP, 3.5, null);
                    }
                }
            }
        }
        if (c + 1 == cells.length - 1) {
            for (int j = 0; j < NX; j++) { // the platform behind the rear gate
                if (cells[c + 1][0][j] != null) {
                    entries.add(cells[c + 1][0][j]);
                }
            }
        }
    }

    /** Optional extras from the carriage file; see docs/reference/creatures-nav.md. */
    private void readHints(int c, CarriageDef def) {
        if (!(def.raw.get("nav") instanceof JsonObject nav) || !(nav.get("hide") instanceof JsonArray list)) {
            return;
        }
        for (JsonElement e : list) {
            JsonArray p = e.getAsJsonArray();
            Node n = nearest(c, 0, p.get(0).getAsDouble(), p.get(2).getAsDouble(), 0.8);
            if (n != null) {
                hides.add(n);
            }
        }
    }

    private void report() {
        LastTrain.LOG.info("Train navigation for {} bodies: {} places, {} links, {} ways aboard", body, nodes.size(), links, entries.size());
        TrainField f = new TrainField(this, new TrainField.Traits(false, 1, 1), p -> true);
        for (int c = 0; c < cells.length; c++) {
            Node front = nearest(c, 0, 0, c == 0 ? 6 : 7.5, 1.6);
            Node rear = nearest(c, 0, 0, -7.5, 0.6);
            if (front == null || rear == null || f.toward(front).cost(rear) > 60) {
                LastTrain.LOG.error("Creatures ({}) cannot walk through carriage {}: keep a clear lane between its doors", body, TrainView.CONSIST[c]);
            }
        }
    }

    // ------------------------------------------------------------------ queries

    public int size() {
        return nodes.size();
    }

    public Node node(int id) {
        return nodes.get(id);
    }

    /** Places a creature on the ground can jump to: steps, windows, ladders, the hull's lower edge and the rear platform. */
    public List<Node> entries() {
        return entries;
    }

    /** Spots under furniture, from the carriage files. */
    public List<Node> hides() {
        return hides;
    }

    @Nullable
    private Node nearest(int c, int level, double x, double z, double within) {
        int j0 = Mth.clamp((int) Math.round((x - X0) / CELL), 0, NX - 1);
        int k0 = Mth.clamp((int) Math.round((z - Z0) / CELL), 0, NZ - 1);
        Node[] grid = cells[c][level];
        int reach = (int) Math.ceil(within / CELL) + 1;
        Node best = null;
        double bestD = within * within + 0.08;
        for (int k = Math.max(0, k0 - reach); k <= Math.min(NZ - 1, k0 + reach); k++) {
            for (int j = Math.max(0, j0 - reach); j <= Math.min(NX - 1, j0 + reach); j++) {
                Node n = grid[j + k * NX];
                if (n != null) {
                    double d = Mth.square(n.local.x - x) + Mth.square(n.local.z - z);
                    if (d < bestD) {
                        bestD = d;
                        best = n;
                    }
                }
            }
        }
        return best;
    }

    /** The place that best stands for a position on the train, for example a player's. */
    @Nullable
    public Node at(int carriage, Vec3 local) {
        if (Math.abs(local.x) > HULL + 0.05 && local.y < ROOF - 0.3) {
            Node best = null;
            double bestD = 9;
            for (Node n : entries) {
                double d = n.carriage == carriage ? n.local.distanceToSqr(local) : 99;
                if (d < bestD) {
                    bestD = d;
                    best = n;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return nearest(carriage, local.y > ROOF - 0.7 ? 1 : 0, local.x, local.z, 2.0);
    }

    /** True when a body can walk straight from one spot to another on the same surface without meeting furniture or a closed door. */
    public boolean straight(TrainView train, int carriage, Vec3 from, Vec3 to) {
        int level = from.y > ROOF - 0.7 ? 1 : 0;
        if (level != (to.y > ROOF - 0.7 ? 1 : 0)) {
            return false;
        }
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        int steps = (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) / 0.25);
        for (int i = 1; i <= steps; i++) {
            double f = (double) i / steps;
            int j = (int) Math.round((from.x + dx * f - X0) / CELL);
            int k = (int) Math.round((from.z + dz * f - Z0) / CELL);
            if (j < 0 || j >= NX || k < 0 || k >= NZ || cells[carriage][level][j + k * NX] == null) {
                return false;
            }
            String part = level == 0 ? cellPart[carriage][j + k * NX] : null;
            if (part != null && !Parts.open(train, part)) {
                return false;
            }
        }
        return true;
    }
}
