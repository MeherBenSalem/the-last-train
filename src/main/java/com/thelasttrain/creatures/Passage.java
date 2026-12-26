package com.thelasttrain.creatures;

import com.thelasttrain.creatures.Creature.Hold;
import com.thelasttrain.creatures.Creature.Step;
import com.thelasttrain.creatures.train.Parts;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.creatures.train.TrainNav.Area;
import com.thelasttrain.creatures.train.TrainNav.Go;
import com.thelasttrain.creatures.train.TrainNav.Link;
import com.thelasttrain.creatures.train.TrainNav.Node;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Getting about inside, on top of and along the outside of the moving train by following a {@link TrainField}. */
final class Passage {
    private static final double SILL = 2.35;

    private final Creature c;
    private int queued;

    Passage(Creature c) {
        this.c = c;
    }

    /**
     * Takes the next piece of the way. Close to a player on the same floor it simply walks up to them.
     *
     * @param target walk right up to this player at the end of the way, or null to stop at the field's goal
     */
    void follow(Train t, TrainField f, @Nullable ServerPlayer target) {
        int carriage = c.carriage();
        Vec3 l = c.trainSpace();
        if (carriage < 0 || l == null) {
            return;
        }
        double speed = c.tuning().speed("aboard");
        Node here = c.held() != null ? c.held() : f.nav().at(carriage, l);
        if (here == null) {
            steer(t, carriage, l, new Vec3(0, l.y, l.z * 0.8), speed);
            return;
        }
        if (target != null && c.held() == null && walkUp(t, f.nav(), carriage, l, target, speed)) {
            return;
        }
        Link n = f.next(here);
        if (n == null) {
            if (c.held() == null && l.subtract(here.local).horizontalDistance() > 0.3) {
                steer(t, carriage, l, here.local, speed * 0.6);
            }
            return;
        }
        if (n.part() != null && !Parts.open(t, n.part())) {
            meetClosedPart(t, carriage, l, here, n.part(), speed);
            return;
        }
        if (n.go() == Go.WALK) {
            walk(t, f, carriage, l, here, speed);
            return;
        }
        if (c.held() == null && l.subtract(here.local).horizontalDistance() > 0.45) {
            steer(t, carriage, l, here.local, speed);
            return;
        }
        Node to = f.nav().node(n.to());
        if (to.area.outside() && !c.population().claim(to, c) && ++queued < 30) {
            return; // somebody hangs there; wait a moment
        }
        queued = 0;
        List<Step> steps = script(t, n, here, to);
        if (n.go() == Go.LEAP) {
            c.onLeapAboard();
        }
        c.runScript(steps, to, false);
    }

    private boolean walkUp(Train t, TrainNav nav, int carriage, Vec3 l, ServerPlayer target, double speed) {
        if (TrainPhysics.ride(target).carriage < 0) {
            return false;
        }
        Vec3 there = t.pose(carriage).toLocal(target.position());
        if (Math.abs(there.y - l.y) > 1.2 || there.distanceToSqr(l) > 36 || Math.abs(there.z) > 8.4 || !nav.straight(t, carriage, l, there)) {
            return false;
        }
        Vec3 d = there.subtract(l);
        double flat = d.horizontalDistance();
        double stop = c.tuning().get("reach") * 0.75;
        if (flat > stop) {
            steer(t, carriage, l, there, Math.min(speed, (flat - stop) * 0.5 + 0.02));
        } else {
            c.face(target.position().subtract(c.position()), 20);
        }
        return true;
    }

    /** Looks a few cells ahead and heads for the farthest one in a straight line, so that nobody walks in a staircase. */
    private void walk(Train t, TrainField f, int carriage, Vec3 l, Node here, double speed) {
        Node aim = null;
        Node at = here;
        for (int i = 0; i < 8; i++) {
            Link n = f.next(at);
            if (n == null || n.go() != Go.WALK || n.part() != null && !Parts.open(t, n.part())) {
                break;
            }
            at = f.nav().node(n.to());
            if (at.carriage != carriage) {
                if (aim == null) {
                    // Over the coupling: aim into the next carriage along the train.
                    Vec3 w = t.pose(at.carriage).toWorld(at.local);
                    double way = Math.signum(l.z);
                    aim = at;
                    steer(t, carriage, l, t.pose(carriage).toLocal(w).add(0, 0, way * 0.8), speed);
                    return;
                }
                break;
            }
            if (aim != null && !f.nav().straight(t, carriage, l, at.local)) {
                break;
            }
            aim = at;
        }
        if (aim != null) {
            steer(t, carriage, l, aim.local, speed);
        }
    }

    private void steer(Train t, int carriage, Vec3 from, Vec3 to, double speed) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        double l = d.horizontalDistance();
        if (l > 0.02) {
            c.steer(t.pose(carriage).dirToWorld(d.scale(Math.min(speed, l) / l)));
        }
    }

    private void meetClosedPart(Train t, int carriage, Vec3 l, Node here, String part, double speed) {
        if (c.held() == null) {
            Vec3 at = Parts.centre(part);
            if (Parts.carriage(part) != carriage) {
                at = t.pose(carriage).toLocal(t.pose(Parts.carriage(part)).toWorld(at));
            }
            double gap = new Vec3(at.x - l.x, 0, at.z - l.z).horizontalDistance();
            if (gap > 0.75 && l.subtract(here.local).horizontalDistance() > 0.3) {
                steer(t, carriage, l, here.local, speed);
                return;
            }
            c.face(t.pose(carriage).dirToWorld(at.x - l.x, 0, at.z - l.z), 20);
        }
        c.bash(part, c.bashClip(part));
    }

    /** Works out the scripted movement for one link. */
    private List<Step> script(Train t, Link n, Node a, Node b) {
        double v = c.tuning().speed("climb");
        List<Step> out = new ArrayList<>();
        switch (n.go()) {
            case CLIMB -> {
                Vec3 on = ladder(a, b);
                Hold hold = a.area == Area.LADDER || b.area == Area.LADDER ? hull(on.x) : Hold.UPRIGHT;
                out.add(new Step(a.carriage, new Vec3(on.x, a.local.y, on.z), 5, 0, hold));
                double top = Math.max(b.local.y, 0);
                out.add(new Step(a.carriage, new Vec3(on.x, top, on.z), ticks(Math.abs(top - a.local.y), v), 0, hold));
                out.add(new Step(b.carriage, b.local, 7, b.area == Area.ROOF ? 0.25 : 0, b.area.outside() ? hold : Hold.UPRIGHT));
            }
            case THROUGH_DOOR -> {
                double side = Math.signum(a.area.outside() ? a.local.x : b.local.x);
                out.add(new Step(a.carriage, new Vec3(side * 2.35, TrainNav.FLOOR, a.local.z), 7, 0.15, Hold.UPRIGHT));
                out.add(new Step(b.carriage, b.local, 6, 0, b.area.outside() ? hull(b.local.x) : Hold.UPRIGHT));
            }
            case THROUGH_WINDOW -> {
                Vec3 outer = a.area.outside() ? a.local : b.local;
                double side = Math.signum(outer.x);
                boolean tall = c.body() == TrainNav.Body.TALL;
                double y = tall ? 1.95 : SILL + 0.08;
                Hold hold = tall ? Hold.DIVING : Hold.UPRIGHT;
                out.add(new Step(a.carriage, new Vec3(side * (a.area.outside() ? 2.6 : 2.0), y, outer.z), 9, 0, hold));
                out.add(new Step(a.carriage, new Vec3(side * (a.area.outside() ? 1.9 : 2.7), y, outer.z), 7, 0, hold));
                out.add(new Step(b.carriage, b.local, 7, 0, b.area.outside() ? hull(b.local.x) : Hold.UPRIGHT));
            }
            case LEAP -> {
                double gap = t.pose(a.carriage).toWorld(a.local).distanceTo(t.pose(b.carriage).toWorld(b.local));
                out.add(new Step(b.carriage, b.local, (int) Math.max(8, gap * 4), 0.7, b.area.outside() ? hull(b.local.x) : Hold.UPRIGHT));
            }
            case OVER_EDGE -> {
                Vec3 outer = a.area.outside() ? a.local : b.local;
                Vec3 lip = new Vec3(outer.x, TrainNav.ROOF - 0.35, outer.z);
                int climb = ticks(lip.y - outer.y, v);
                out.add(new Step(a.carriage, lip, a.area.outside() ? climb : 8, 0, hull(outer.x)));
                out.add(new Step(b.carriage, b.local, a.area.outside() ? 8 : climb, a.area.outside() ? 0.3 : 0, b.area.outside() ? hull(outer.x) : Hold.UPRIGHT));
            }
            default -> out.add(new Step(b.carriage, b.local, ticks(a.local.distanceTo(b.local), v), 0, hull(b.local.x)));
        }
        return out;
    }

    private static int ticks(double distance, double speed) {
        return Math.max(4, (int) Math.ceil(distance / speed));
    }

    private static Hold hull(double x) {
        return x > 0 ? Hold.LEFT_HULL : Hold.RIGHT_HULL;
    }

    private static Vec3 ladder(Node a, Node b) {
        if (a.area == Area.LADDER || b.area == Area.LADDER) {
            return (a.area == Area.LADDER ? a : b).local;
        }
        for (AABB l : TrainView.defOf(a.carriage).ladders) {
            if (Math.abs(l.getCenter().x) < 2.3) {
                return l.getCenter();
            }
        }
        return a.local;
    }

    /** The prey is on the ground: get off by the nearest open side when that is not suicidal. */
    void leave(Train t, Vec3 toward) {
        int carriage = c.carriage();
        Vec3 l = c.trainSpace();
        if (carriage < 0 || l == null || t.speed() * 20 > c.tuning().get("leave_below")) {
            return;
        }
        CarriagePose pose = t.pose(carriage);
        double side = Math.signum(pose.toLocal(toward).x);
        if (c.held() != null) {
            c.hopDown();
            return;
        }
        if (l.y > TrainNav.ROOF - 0.5) {
            c.steer(pose.dirToWorld(side * c.tuning().speed("run"), 0, 0));
            return;
        }
        // Inside: the closest side door that stands open, on either side.
        TrainNav nav = TrainNav.get(c.body());
        Node best = null;
        double bestCost = Double.MAX_VALUE;
        for (Node n : nav.entries()) {
            if (n.area == Area.STEP) {
                String part = n.carriage + (n.side() > 0 ? "/door_left" : "/door_right");
                double cost = Math.abs(n.carriage - carriage) * 17 + Math.abs(n.local.z - l.z) + (n.side() == side ? 0 : 4) + (Parts.open(t, part) ? 0 : 20);
                if (cost < bestCost) {
                    bestCost = cost;
                    best = n;
                }
            }
        }
        if (best != null) {
            TrainField f = c.population().field(t, "exit" + best.id, best, c.body(), c.traits());
            if (f != null) {
                follow(t, f, null);
            }
        }
    }
}
