package com.thelasttrain.creatures;

import com.thelasttrain.creatures.train.Parts;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav.Area;
import com.thelasttrain.creatures.train.TrainNav.Node;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainView;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Running down the train on foot. The creature thinks in track coordinates: how far along the line it is and how far to the side. It picks a
 * way aboard, runs in the clear strip beside the rails at the train's own speed, and leaps when it has drawn level.
 */
final class Pursuit {
    /** The strip beside the hull that the map keeps clear is 4.5 wide from the centre line. */
    private static final double LANE = 3.6;

    private final Creature c;
    private final double lane;
    @Nullable
    private Node entry;
    private int replan;
    private double s;
    private boolean known;
    private int waited;

    Pursuit(Creature c) {
        this.c = c;
        this.lane = LANE + c.getRandom().nextDouble() * 0.6;
    }

    void reset() {
        known = false;
        entry = null;
        waited = 0;
    }

    /** The way aboard it is making for, or null. */
    @Nullable
    Node entry() {
        return entry;
    }

    void tick(Train train, TrainField field) {
        RailRoute route = train.route();
        s = route.nearest(c.position(), known ? s : train.s() - 34, known ? 12 : 170);
        known = true;
        Vec3 rail = route.position(s);
        Vec3 left = route.pointAt(s, 1, 0).subtract(rail);
        Vec3 d = c.position().subtract(rail);
        double side = d.x * left.x + d.z * left.z;
        double limit = c.chaseSpeed(train);
        double v = train.speed();
        if (--replan <= 0 || entry == null || c.population().claimed(entry, c)) {
            entry = choose(train, field, side, limit);
            replan = 14 + c.getRandom().nextInt(10);
        }
        if (entry == null) {
            // Every way in is taken or out of reach: keep up and wait for one.
            run(route, left, side, v, Math.signum(side) * (lane + 0.6), limit, 0);
            return;
        }
        boolean platform = !entry.area.outside();
        double at = train.s() - TrainView.centreOffset(entry.carriage) + entry.local.z - (platform ? 1.9 : 0);
        double ahead = at - s;
        double wanted = platform ? 0 : entry.side() * lane;
        if (Math.abs(side) > 6.5) {
            // Still out in the open: run to where the entry will be.
            double t = (Math.abs(side) - lane) / limit;
            double aim = s + Mth.clamp(ahead + v * t, -40, 60);
            double beside = Math.signum(side) * lane;
            Vec3 to = route.pointAt(aim, platform && aim < train.s() - 68 ? 0 : beside, 0);
            c.walkTo(new Vec3(to.x, c.getY(), to.z), limit);
            return;
        }
        run(route, left, side, v, wanted, limit, ahead);
        double miss = Math.abs(wanted - side);
        if (Math.abs(ahead) < 0.9 && miss < 0.8 && c.onGround() && Math.abs(d.y) < 2.5) {
            if (c.population().claim(entry, c)) {
                leap(entry);
            } else {
                replan = 0;
            }
        } else if (Math.abs(ahead) > 14 && v > limit) {
            waited++;
        }
    }

    private void run(RailRoute route, Vec3 left, double side, double v, double wantedSide, double limit, double ahead) {
        Vec3 along = route.tangent(s);
        double forward = Mth.clamp(v + Mth.clamp(ahead * 0.14, -limit, limit), -limit * 0.7, limit);
        double across = Mth.clamp((wantedSide - side) * 0.2, -limit * 0.6, limit * 0.6);
        Vec3 w = new Vec3(along.x * forward + left.x * across, 0, along.z * forward + left.z * across);
        double l = w.horizontalDistance();
        c.steer(l > limit ? w.scale(limit / l) : w);
        if (l < 0.03) {
            c.face(left.scale(-Math.signum(side)), 15); // waiting for the train: look at it
        }
        if (c.horizontalCollision && c.onGround() && c.tickCount % 6 == 0) {
            c.jumpFromGround();
        }
    }

    /** Weighs how soon each way aboard can be reached against how good it is once there. */
    @Nullable
    private Node choose(Train train, TrainField field, double side, double limit) {
        double v = train.speed();
        double rear = train.s() - train.carriages() * 17;
        boolean behind = s < rear + 1;
        boolean ahead = s > train.s() + 1;
        Node best = null;
        double bestScore = Double.MAX_VALUE;
        String wanted = c.order().part();
        for (Node n : field.nav().entries()) {
            float inside = field.cost(n);
            if (inside >= TrainField.UNREACHABLE || n.area == Area.HULL && !c.traits().climbsHull()) {
                continue;
            }
            boolean platform = !n.area.outside();
            if (platform && !behind && Math.abs(side) < 12 && v > 0.02) {
                continue; // only from behind
            }
            if (!platform && !behind && !ahead && n.side() != Math.signum(side)) {
                continue; // the train is in the way
            }
            double gap = train.s() - TrainView.centreOffset(n.carriage) + n.local.z - s;
            double closing = gap > 0 ? limit - v : limit * 0.5 + v;
            double time = closing > 0.01 ? Math.abs(gap) / closing / 20 : 40 + Math.abs(gap);
            double score = time * 3 + inside + (c.getId() * 31 + n.id * 17 & 15) * 0.25;
            if (!wanted.isEmpty() && Parts.carriage(wanted) == n.carriage && Parts.centre(wanted).distanceToSqr(n.local) < 4) {
                score -= 60;
            }
            if (n == entry) {
                score -= 3; // do not dither
            }
            if (score < bestScore && !c.population().claimed(n, c)) {
                bestScore = score;
                best = n;
            }
        }
        return best;
    }

    private void leap(Node to) {
        double rise = Math.max(0.35, to.local.y - 0.2);
        Creature.Hold hold = !to.area.outside() ? Creature.Hold.UPRIGHT : to.side() > 0 ? Creature.Hold.LEFT_HULL : Creature.Hold.RIGHT_HULL;
        c.onLeapAboard();
        c.runScript(List.of(new Creature.Step(to.carriage, to.local, 9, Math.min(0.8, rise * 0.4), hold)), to, false);
        entry = null;
        known = false;
        waited = 0;
    }

    /** Ticks spent hopelessly behind a train that is faster than this creature. */
    int outrun() {
        return waited;
    }
}
