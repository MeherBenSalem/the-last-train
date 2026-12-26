package com.thelasttrain.testing.nav;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import javax.annotation.Nullable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A* for a player-sized body on a half-block grid, using only what a player can do: walk, step up 0.6, jump 1.2, leap a gap, drop three
 * blocks and climb ladders. Work can be spread over ticks with {@link #advance}.
 */
public final class PathFinder {
    public enum Move { WALK, JUMP, LEAP, DROP, CLIMB }

    public record Step(Vec3 pos, Move move) {}

    /** Where to go. */
    public interface Goal {
        boolean reached(Vec3 feet);

        /** Never more than the true distance left. */
        double estimate(Vec3 feet);

        static Goal near(Vec3 p, double radius) {
            return new Goal() {
                @Override
                public boolean reached(Vec3 f) {
                    return Math.abs(f.y - p.y) < 1.3 && f.subtract(p).horizontalDistance() <= radius;
                }

                @Override
                public double estimate(Vec3 f) {
                    return Math.max(0, f.distanceTo(p) - radius);
                }
            };
        }

        /** Any spot from which the player's eyes are within {@code reach} of the box. */
        static Goal using(AABB box, double reach) {
            return new Goal() {
                @Override
                public boolean reached(Vec3 f) {
                    return box.distanceToSqr(f.add(0, EYE, 0)) <= reach * reach;
                }

                @Override
                public double estimate(Vec3 f) {
                    return Math.max(0, Math.sqrt(box.distanceToSqr(f.add(0, EYE, 0))) - reach);
                }
            };
        }
    }

    public static final double GRID = 0.5;
    public static final double EYE = 1.62;
    private static final double HALF = 0.3;
    private static final double HEIGHT = 1.8;
    private static final double MAX_DROP = 3.0;
    private static final double[] RISES = {0, 0.6, 1.2};
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    /** Slightly greedy: paths may be a little longer than the shortest, but are found much sooner. */
    private static final double GREED = 1.15;

    private static final class Node {
        final double x;
        final double y;
        final double z;
        final boolean hanging;
        double cost = Double.MAX_VALUE;
        double total;
        Node from;
        Move move = Move.WALK;
        boolean closed;

        Node(double x, double y, double z, boolean hanging) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.hanging = hanging;
        }

        Vec3 pos() {
            return new Vec3(x, y, z);
        }
    }

    private record Entry(Node node, double total) {}

    private final Space space;
    private final Goal goal;
    private final int limit;
    private final Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
    private final PriorityQueue<Entry> open = new PriorityQueue<>((a, b) -> Double.compare(a.total, b.total));
    private Node best;
    private Node end;
    private int expanded;
    private boolean done;

    public PathFinder(Space space, Vec3 start, Goal goal, int limit) {
        this.space = space;
        this.goal = goal;
        this.limit = limit;
        double fall = space.drop(body(start.x, start.y, start.z), 1.5);
        Node first = new Node(start.x, fall > 0 && !space.ladder(start) ? start.y - fall : start.y, start.z, false);
        first.cost = 0;
        best = first;
        if (goal.reached(first.pos())) {
            end = first;
            done = true;
            return;
        }
        // The body stands anywhere; join it to the grid points around it.
        double gx = Math.floor(first.x / GRID) * GRID;
        double gz = Math.floor(first.z / GRID) * GRID;
        for (int i = 0; i <= 1; i++) {
            for (int j = 0; j <= 1; j++) {
                tryStep(first, gx + i * GRID, gz + j * GRID);
            }
        }
        if (open.isEmpty()) {
            for (int i = -1; i <= 2; i++) {
                for (int j = -1; j <= 2; j++) {
                    tryStep(first, gx + i * GRID, gz + j * GRID);
                }
            }
        }
    }

    /** Runs the whole search at once. */
    @Nullable
    public static List<Step> find(Space space, Vec3 start, Goal goal, int limit) {
        PathFinder f = new PathFinder(space, start, goal, limit);
        while (!f.advance(1000)) {}
        return f.path();
    }

    private static AABB body(double x, double y, double z) {
        return new AABB(x - HALF, y, z - HALF, x + HALF, y + HEIGHT, z + HALF);
    }

    private boolean free(double x, double y, double z) {
        return space.free(body(x, y, z));
    }

    /** Continues the search. Returns true when it is finished, with or without a result. */
    public boolean advance(int expansions) {
        for (int i = 0; i < expansions && !done; i++) {
            Entry e = open.poll();
            if (e == null || expanded >= limit) {
                done = true;
                return true;
            }
            Node n = e.node;
            if (n.closed) {
                continue;
            }
            n.closed = true;
            expanded++;
            if (goal.estimate(n.pos()) < goal.estimate(best.pos())) {
                best = n;
            }
            if (goal.reached(n.pos())) {
                end = n;
                done = true;
                return true;
            }
            expand(n);
        }
        return done;
    }

    @Nullable
    public List<Step> path() {
        return end == null ? null : trace(end);
    }

    /** The way to the closest place that was reached, for reports about places that cannot be reached. */
    public List<Step> closest() {
        return trace(best);
    }

    public int expanded() {
        return expanded;
    }

    private static List<Step> trace(Node to) {
        List<Step> out = new ArrayList<>();
        for (Node n = to; n != null; n = n.from) {
            out.add(new Step(n.pos(), n.move));
        }
        Collections.reverse(out);
        return out;
    }

    private void expand(Node n) {
        for (int[] d : DIRS) {
            tryStep(n, n.x + d[0] * GRID, n.z + d[1] * GRID);
        }
        if (!n.hanging) {
            for (int i = 0; i < 4; i++) {
                tryLeap(n, DIRS[i][0], DIRS[i][1]);
            }
        }
        if (space.ladder(n.pos())) {
            for (double dy : new double[] {0.5, -0.5}) {
                double y = Math.round((n.y + dy) * 4) / 4.0;
                if (free(n.x, y, n.z)) {
                    boolean still = space.ladder(new Vec3(n.x, y, n.z));
                    double floor = space.drop(body(n.x, y, n.z), 0.3);
                    if (still || floor >= 0) {
                        reach(n, n.x, floor >= 0 && !still ? y - floor : y, n.z, still, Move.CLIMB, 1.5);
                    }
                } else if (dy < 0) {
                    double floor = space.drop(body(n.x, n.y, n.z), 0.6);
                    if (floor >= 0) {
                        reach(n, n.x, n.y - floor, n.z, false, Move.CLIMB, 0.5);
                    }
                }
            }
        }
    }

    private void tryStep(Node n, double x, double z) {
        boolean diagonal = x != n.x && z != n.z;
        for (double rise : RISES) {
            if (rise > 0.6 && n.hanging) {
                return;
            }
            double y = n.y + rise;
            if (rise > 0 && !free(n.x, y, n.z)) {
                return; // no headroom to go up
            }
            if (!free(x, y, z) || diagonal && !(free(n.x, y, z) && free(x, y, n.z))) {
                continue;
            }
            double length = Math.hypot(x - n.x, z - n.z);
            if (space.ladder(new Vec3(x, y, z)) && space.drop(body(x, y, z), rise + 0.6) < 0) {
                reach(n, x, y, z, true, Move.CLIMB, length + 0.5);
                return;
            }
            double fall = space.drop(body(x, y, z), rise + MAX_DROP);
            if (fall < 0) {
                return; // an edge: rising higher does not help
            }
            double land = y - fall;
            Move move = rise > 0.6 && land > n.y + 0.6 ? Move.JUMP : land < n.y - 0.6 ? Move.DROP : Move.WALK;
            reach(n, x, land, z, false, move, length + (move == Move.JUMP ? 0.6 : move == Move.DROP ? 0.4 : 0));
            return;
        }
    }

    private void tryLeap(Node n, int dx, int dz) {
        if (!free(n.x + dx * GRID, n.y, n.z + dz * GRID) || space.drop(body(n.x + dx * GRID, n.y, n.z + dz * GRID), 1.0) >= 0 || !free(n.x, n.y + 0.6, n.z)) {
            return;
        }
        for (int k = 2; k <= 5; k++) {
            double x = n.x + dx * GRID * k;
            double z = n.z + dz * GRID * k;
            if (!free(x, n.y + 0.6, z) || !free(x, n.y + 0.1, z)) {
                return;
            }
            double fall = space.drop(body(x, n.y + 0.1, z), 0.7);
            if (fall >= 0) {
                reach(n, x, n.y + 0.1 - fall, z, false, Move.LEAP, k * GRID + 1.5);
                return;
            }
        }
    }

    private void reach(Node from, double x, double y, double z, boolean hanging, Move move, double cost) {
        long key = (Math.round(x / GRID) & 0x3FFFFF) << 42 | (Math.round(z / GRID) & 0x3FFFFF) << 20 | Math.round(y * 8 + 65536) & 0xFFFFF;
        Node n = nodes.get(key);
        if (n == null) {
            n = new Node(x, y, z, hanging);
            nodes.put(key, n);
        }
        double c = from.cost + cost;
        if (!n.closed && c < n.cost - 1.0E-6) {
            n.cost = c;
            n.from = from;
            n.move = move;
            n.total = c + GREED * goal.estimate(n.pos());
            open.add(new Entry(n, n.total));
        }
    }
}
