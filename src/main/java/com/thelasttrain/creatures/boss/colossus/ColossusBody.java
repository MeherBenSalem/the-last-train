package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.creatures.boss.Ground;
import com.thelasttrain.creatures.boss.rig.Clip;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriagePose;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns {@link ColossusState} into a body: footprints that stay where they were made, a gait that follows the distance covered, arms that
 * land on the moving train. Runs on both sides; the client draws it between ticks, the server aims blows and weak points with it.
 */
public final class ColossusBody {
    /** Told about things to hear and see. Only the client listens. */
    public interface Listener {
        /** @param weight 1 for a full stride, less for a shuffle */
        void lands(String limb, Vec3 at, float weight);

        void event(Act act, String name);

        /** After everything else of a tick. */
        default void ticked() {}
    }

    /** Carriage poses of this side, exact for the moment asked for. */
    public interface Carriages {
        @Nullable
        CarriagePose get(int carriage, float partial);
    }

    private static final Skeleton S = Skeleton.COLOSSUS;
    private static final Clip IDLE = S.clip("idle_tower");
    private static final Clip RUN = S.clip("stride_chase");
    private static final Clip CRAWL = S.clip("roof_crawl");
    private static final double CRAWL_STRIDE = 7.9;
    private static final double LEAP_HEIGHT = 6.8;
    private static final int[] LEG_L = legs("l");
    private static final int[] LEG_R = legs("r");
    private static final int[] ARM_L = {S.bone("arm_l1"), S.bone("arm_l2"), S.bone("hand_l")};
    private static final int[] ARM_R = {S.bone("arm_r1"), S.bone("arm_r2"), S.bone("arm_r3"), S.bone("hand_r")};
    private static final int NECK = S.bone("neck");
    private static final int HEAD = S.bone("head");
    private static final int CHEST = S.bone("chest");

    private static int[] legs(String side) {
        return new int[] {S.bone("leg_" + side + "1"), S.bone("leg_" + side + "2"), S.bone("leg_" + side + "3"), S.bone("foot_" + side)};
    }

    private static final class Foot {
        final double left;
        final double offset;
        final String name;
        Vec3 pos = Vec3.ZERO;
        Vec3 old = Vec3.ZERO;
        Vec3 from = Vec3.ZERO;
        Vec3 target = Vec3.ZERO;
        boolean down = true;
        /** Share of the swing that had already passed when the foot left the ground. */
        double since;
        double step;
        float heel = 38;
        float heelOld = 38;
        float tilt;
        float tiltOld;

        Foot(String name, double left, double offset) {
            this.name = name;
            this.left = left;
            this.offset = offset;
        }

        double floor() {
            return down ? pos.y : target.y;
        }
    }

    private final Level level;
    private final ColossusTuning tuning = ColossusTuning.GET;
    private final Foot left = new Foot("step_l", tuning.gait().footSide(), 0);
    private final Foot right = new Foot("step_r", -tuning.gait().footSide(), 0.5);
    private final Pose pose = new Pose(S);
    private float poseAt = Float.NaN;

    private ColossusState state = new ColossusState();
    private RailRoute route;
    private boolean fresh = true;
    private int age;
    private double s;
    private double sOld;
    private double side;
    private double sideOld;
    private double y;
    private double yOld;
    private float turn;
    private float turnOld;
    private double gait;
    private double gaitOld;
    private double crawled;
    private double crawledOld;
    private float run;
    private float runOld;
    private float crawl;
    private float crawlOld;
    private Vec3 fist = Vec3.ZERO;
    private boolean moving;
    private Act act = Act.NONE;
    private int actTicks;
    private Act before = Act.NONE;
    private float beforeTime;
    private float beforeWeight;
    private float jolt;
    private float joltOld;

    public ColossusBody(Level level) {
        this.level = level;
    }

    // ------------------------------------------------------------------ one tick

    /** @param train position of the locomotive's front */
    public void tick(ColossusState now, @Nullable RailRoute line, double train, @Nullable Listener listener) {
        age++;
        poseAt = Float.NaN;
        boolean standing = now.mode == ColossusState.Mode.REVEAL;
        if (standing != (state.mode == ColossusState.Mode.REVEAL) || line != route) {
            fresh = true;
        }
        state = now;
        route = line;
        double at = standing ? 0 : now.s(train);
        if (Math.abs(at - s) > 6) {
            fresh = true;
        }
        sOld = fresh ? at : s;
        sideOld = fresh ? now.side : side;
        s = at;
        side = now.side;
        double ds = s - sOld;
        double dside = side - sideOld;
        if (fresh) {
            plant(left);
            plant(right);
            y = (left.pos.y + right.pos.y) / 2;
            turn = 0;
            act = now.act;
            before = Act.NONE;
        }

        acts(listener);
        double distance = standing ? 0 : Math.hypot(ds, dside);
        double metres = distance * 20;
        moving = metres > (moving ? 0.35 : 0.8);
        double stride = tuning.gait().stride(metres);
        gaitOld = gait;
        gait += distance / stride;
        runOld = run;
        run = fresh ? (moving ? 1 : 0) : Mth.approach(run, moving ? 1 : 0, 0.07F);
        crawlOld = crawl;
        boolean low = !Double.isNaN(now.crawlS) && s > now.crawlS;
        crawl = fresh ? (low ? 1 : 0) : Mth.approach(crawl, low ? 1 : 0, 0.06F);
        crawledOld = crawled;
        crawled += distance / CRAWL_STRIDE;
        if (crawl > 0.7F && listener != null && Math.floor(crawled * 2) > Math.floor(crawledOld * 2)) {
            listener.lands(Math.floorMod((long) Math.floor(crawled * 2), 2) == 0 ? "fist" : "claw", spot(6, Math.floorMod((long) Math.floor(crawled * 2), 2) == 0 ? 3 : -3), 0.7F);
        }

        boolean air = act == Act.LEAP && actTicks > 11 && actTicks < Act.LEAP.contactTick();
        walk(left, right, ds, dside, stride, distance, air, listener);
        walk(right, left, ds, dside, stride, distance, air, listener);
        fists(stride, listener);

        double floor = (left.floor() + right.floor()) / 2;
        yOld = fresh ? floor : y;
        y = fresh ? floor : y + (floor - y) * 0.16;
        turnOld = turn;
        float wanted = 0;
        if (!standing) {
            wanted = (float) Mth.clamp(-Math.toDegrees(Math.atan2(dside, Math.max(0.12, ds))) * 0.6, -28, 28) * run;
            if (Double.isNaN(state.fixedS) && crawl < 0.5F) {
                wanted += (1 - run) * 38 * Math.signum((float) side);   // stands turned towards the train
            }
        }
        turn = fresh ? wanted : turn + Mth.clamp((wanted - turn) * 0.12F, -2.5F, 2.5F);
        joltOld = jolt;
        jolt *= 0.80F;
        fresh = false;
        if (listener != null) {
            listener.ticked();
        }
    }

    /** Follows the act, keeps the last one for a moment to fade it out, and reports the moments of its clip. */
    private void acts(@Nullable Listener listener) {
        beforeWeight = Math.max(0, beforeWeight - 0.2F);
        if (state.act != act || state.actTicks < actTicks - 3) {
            before = act;
            beforeTime = actTicks / 20F;
            beforeWeight = before.clip == null ? 0 : weight(before, beforeTime);
            act = state.act;
            actTicks = state.actTicks;
            if (listener != null && act.clip != null) {
                listener.event(act, "start");
                report(listener, -1, actTicks);
            }
            return;
        }
        int was = actTicks;
        actTicks = state.actTicks;
        if (listener != null && act.clip != null) {
            report(listener, was, actTicks);
        }
    }

    private void report(Listener listener, int from, int to) {
        for (Clip.Event e : act.clip.events) {
            int at = Math.round(e.time() * 20);
            if (at > from && at <= to) {
                listener.event(act, e.name());
            }
        }
    }

    private Vec3 spot(double ahead, double toLeft) {
        return spot(s, side, ahead, toLeft);
    }

    /** A place on the ground, given from the middle of the body. */
    private Vec3 spot(double atS, double atSide, double ahead, double toLeft) {
        Vec3 p;
        if (state.mode == ColossusState.Mode.REVEAL || route == null) {
            double a = Math.toRadians(state.standYaw);
            p = state.stand.add(-Math.sin(a) * ahead + Math.cos(a) * toLeft, 0, Math.cos(a) * ahead + Math.sin(a) * toLeft);
        } else {
            p = route.pointAt(atS + ahead, atSide + toLeft, 0);
        }
        double h = Ground.height(level, p.x, p.z, p.y, tuning.motion().stepUp(), tuning.motion().stepDown());
        return new Vec3(p.x, Double.isNaN(h) ? fresh ? p.y : y : h, p.z);
    }

    private void plant(Foot f) {
        f.pos = f.old = f.from = f.target = spot(rest(f), f.left * 1.28);
        f.down = true;
        f.step = 0;
    }

    /** How far in front of the body a foot stands at rest. */
    private static double rest(Foot f) {
        return f.left > 0 ? 0.5 : -1.0;
    }

    private void walk(Foot f, Foot other, double ds, double dside, double stride, double distance, boolean air, @Nullable Listener listener) {
        f.old = f.pos;
        f.heelOld = f.heel;
        f.tiltOld = f.tilt;
        double stance = tuning.gait().stance();
        if (air) {
            // The clip has the legs. Remember where they would come down.
            f.down = false;
            f.since = 0;
            f.step = 0;
            f.pos = f.target = spot(rest(f), f.left * 1.28);
            f.from = f.pos;
            return;
        }
        if (moving && crawl < 0.5F) {
            double p = Mth.frac(gait + f.offset);
            if (p < stance) {
                if (!f.down) {
                    f.down = true;
                    f.pos = f.target;
                    if (listener != null) {
                        listener.lands(f.name, f.pos, 1);
                    }
                }
                double t = p / stance;
                double roll = Mth.smoothstep(Mth.clamp((t - 0.55) / 0.45, 0, 1));
                f.heel = (float) (30 + 10 * t + 34 * roll);
                f.tilt = (float) (24 * roll);
                return;
            }
            double t = (p - stance) / (1 - stance);
            if (f.down) {
                f.down = false;
                f.from = f.pos;
                f.since = t;
            }
            double ticks = (1 - p) * stride / Math.max(distance, 0.02);
            f.target = spot(s + ds * ticks, side + dside * ticks, stride * stance / 2 - 0.25, f.left);
            double u = Mth.clamp((t - f.since) / Math.max(0.05, 1 - f.since), 0, 1);
            double e = Mth.smoothstep(u);
            double lift = tuning.gait().footLift() * (1 - f.since) * Math.min(1, stride / 12);
            f.pos = f.from.lerp(f.target, e).add(0, lift * Math.sin(Math.PI * Math.pow(u, 0.85)), 0);
            f.heel = (float) (74 - 44 * Mth.smoothstep(Math.min(1, u * 1.15)));
            f.tilt = (float) (42 * Math.sin(Math.PI * Math.min(1, u * 1.4)) * (1 - u) + 24 * (1 - Mth.smoothstep(Math.min(1, u * 3))));
            f.step = 0;
            return;
        }
        Vec3 home = spot(rest(f), f.left * 1.28);
        if (f.down && other.down && f.pos.distanceToSqr(home) > (crawl > 0 ? 0.01 : 1.2)) {
            f.down = false;
            f.from = f.pos;
            f.step = 0;
        }
        if (!f.down) {
            if (f.step == 0) {
                f.from = f.pos;
            }
            f.target = home;
            f.step = Math.min(1, f.step + 0.07);
            f.pos = f.from.lerp(home, Mth.smoothstep(f.step)).add(0, 1.3 * Math.sin(Math.PI * f.step), 0);
            if (f.step >= 1) {
                f.down = true;
                f.step = 0;
                if (listener != null && crawl < 0.5F) {
                    listener.lands(f.name, f.pos, 0.45F);
                }
            }
        }
        f.heel += (38 - f.heel) * 0.2F;
        f.tilt *= 0.7F;
    }

    /** The siege arm carries weight like a third leg. */
    private void fists(double stride, @Nullable Listener listener) {
        ColossusTuning.Gait g = tuning.gait();
        double p = Mth.frac(gait);
        double was = Mth.frac(gaitOld);
        if (p < g.handFrom() || p > g.handTo()) {
            double left = p < g.handFrom() ? g.handFrom() - p : 1 - p + g.handFrom();
            fist = spot(s + left * stride, side, g.handAhead() * 0.42 + 2.1 + stride * 0.15, g.handSide());
        } else if (was < g.handFrom() && listener != null && run > 0.8F && crawl < 0.3F && act.clip == null) {
            listener.lands("fist", fist, 0.8F);
        }
    }

    /** Makes the body jerk, as when a weak point is hit. */
    public void jolt(float strength) {
        jolt = Math.min(1, jolt + strength);
    }

    // ------------------------------------------------------------------ place

    /** Middle of the body on the ground. */
    public Vec3 position(float partial) {
        Vec3 p;
        if (state.mode == ColossusState.Mode.REVEAL || route == null) {
            p = state.stand;
        } else {
            p = route.pointAt(Mth.lerp(partial, sOld, s), Mth.lerp(partial, sideOld, side), 0);
        }
        return new Vec3(p.x, Mth.lerp(partial, yOld, y) + leapHeight(partial), p.z);
    }

    private double leapHeight(float partial) {
        if (act != Act.LEAP) {
            return 0;
        }
        float f = ColossusState.leap(actTicks + partial - 1);
        return LEAP_HEIGHT * 4 * f * (1 - f);
    }

    public float yaw(float partial) {
        float t = Mth.lerp(partial, turnOld, turn);
        if (state.mode == ColossusState.Mode.REVEAL || route == null) {
            return state.standYaw + t;
        }
        Vec3 d = route.tangent(Mth.lerp(partial, sOld, s));
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z)) + t;
    }

    public double s() {
        return s;
    }

    /** Blocks covered per tick. */
    public double pace() {
        return Math.hypot(s - sOld, side - sideOld);
    }

    /** Where a foot stands on the ground, or null while it is in the air. 0 left, 1 right. */
    @Nullable
    public Vec3 planted(int foot) {
        Foot f = foot == 0 ? left : right;
        return f.down && f.old == f.pos && crawl == 0 ? f.pos : null;
    }

    /** Model units in the finished pose to a place in the world. */
    public Vec3 toWorld(Vector3f m, float partial) {
        double a = Math.toRadians(180 - yaw(partial));
        double c = Math.cos(a);
        double n = Math.sin(a);
        return position(partial).add((m.x * c + m.z * n) / 16, m.y / 16, (-m.x * n + m.z * c) / 16);
    }

    private Vector3f toModel(Vec3 w, Vec3 origin, float yaw) {
        double a = Math.toRadians(180 - yaw);
        double c = Math.cos(a);
        double n = Math.sin(a);
        double x = w.x - origin.x;
        double z = w.z - origin.z;
        return new Vector3f((float) (x * c - z * n) * 16, (float) (w.y - origin.y) * 16, (float) (x * n + z * c) * 16);
    }

    public Vec3 place(WeakPoint w, float partial, Carriages carriages) {
        return toWorld(pose(partial, carriages).place(w.bone), partial);
    }

    public Vec3 mouth(float partial, Carriages carriages) {
        return toWorld(pose(partial, carriages).place(HEAD), partial);
    }

    // ------------------------------------------------------------------ pose

    /** Strength of an act's clip: quickly in, slowly out. */
    private static float weight(Act a, float t) {
        if (a.clip == null) {
            return 0;
        }
        float in = a == Act.EMERGE || a == Act.SEVER ? 1 : Mth.clamp(t / 0.16F, 0, 1);
        float out = a == Act.GRAPPLE || a == Act.SEVER ? 1 : Mth.clamp((a.clip.length - t) / 0.3F, 0, 1);
        return (float) Mth.smoothstep(Math.min(in, out));
    }

    private static float actTime(Act a, float t) {
        // The second half of the grapple repeats while it holds on.
        return a == Act.GRAPPLE && t > 1.2F ? 1.2F + (t - 1.2F) % 2.8F : t;
    }

    /** The whole body between the last tick (0) and this one (1), ready to draw or to measure. */
    public Pose pose(float partial, Carriages carriages) {
        if (partial == poseAt) {
            return pose;
        }
        poseAt = partial;
        Vec3 origin = position(partial);
        float yaw = yaw(partial);
        float time = (age + partial) / 20F;
        float r = (float) Mth.smoothstep(Mth.lerp(partial, runOld, run));
        float c = (float) Mth.smoothstep(Mth.lerp(partial, crawlOld, crawl));
        double g = Mth.lerp(partial, gaitOld, gait);
        float t = Math.max(0, (actTicks + partial - 1) / 20F);
        float actWeight = weight(act, t);

        pose.set(IDLE, time);
        pose.over(RUN, (float) Mth.frac(g) * RUN.length, r);
        pose.over(CRAWL, (float) Mth.frac(Mth.lerp(partial, crawledOld, crawled)) * CRAWL.length, c);
        if (before.clip != null) {
            pose.over(before.clip, actTime(before, beforeTime), Math.max(0, beforeWeight - 0.2F * partial));
        }
        if (act.clip != null) {
            pose.over(act.clip, actTime(act, t), actWeight);
        }
        float free = 1 - actWeight;
        if (state.mode != ColossusState.Mode.REVEAL && Double.isNaN(state.fixedS) && c < 0.5F) {
            float look = (side > 0 ? 1 : -1) * free * Mth.clamp((float) Math.abs(side) / 10, 0, 1);
            pose.turn(NECK, 0, 16 * look, 0).turn(HEAD, 0, 20 * look, 0);
        }
        float j = Mth.lerp(partial, joltOld, jolt);
        if (j > 0.01F) {
            float k = (float) Math.sin(time * 61) * j;
            pose.turn(HEAD, -9 * j, 7 * k, 5 * k).turn(CHEST, -3 * j, 2.5F * k, 0);
        }

        float legs = (1 - c) * grounded(t);
        if (legs > 0) {
            foot(LEG_L, left, partial, origin, yaw, legs, -1);
            foot(LEG_R, right, partial, origin, yaw, legs, 1);
        }
        arms(partial, carriages, origin, yaw, t, g, r * free * (1 - c));
        return pose.finish();
    }

    /** How far the feet belong to the ground rather than to the clip. */
    private float grounded(float t) {
        return switch (act) {
            case EMERGE -> Mth.clamp((t - 6.4F) / 0.5F, 0, 1);
            case LEAP -> t < 0.5F ? 1 : t < 0.65F ? 1 - (t - 0.5F) / 0.15F : Mth.clamp((t - 1.6F) / 0.12F, 0, 1);
            case SEVER -> 0;
            default -> 1;
        };
    }

    private void foot(int[] bones, Foot f, float partial, Vec3 origin, float yaw, float weight, float out) {
        Vector3f toe = toModel(f.old.lerp(f.pos, partial), origin, yaw).add(0, 5, 0);
        float tilt = Mth.lerp(partial, f.tiltOld, f.tilt);
        toe.y += tilt * 0.12F;
        Quaternionf[] kept = pose.keep(bones);
        pose.leg(bones, toe, Mth.lerp(partial, f.heelOld, f.heel), tilt, out < 0 ? 8 : -8, out);
        pose.mix(bones, kept, weight);
    }

    private static float ramp(float t, float in0, float in1, float out0, float out1) {
        return (float) Mth.smoothstep(Mth.clamp((t - in0) / (in1 - in0), 0, 1) * Mth.clamp((out1 - t) / (out1 - out0), 0, 1));
    }

    private void arms(float partial, Carriages carriages, Vec3 origin, float yaw, float t, double g, float walking) {
        float reach = switch (act) {
            case SLAM -> ramp(t, 1.42F, 1.68F, 2.2F, 2.6F);
            case GRAPPLE -> ramp(t, 0.72F, 1.0F, 1.0E6F, 2.0E6F);
            case GRIP -> ramp(t, 0.1F, 0.7F, 1.0E6F, 2.0E6F);
            case SEVER -> t < Act.SEVER.contact ? 1 : 0;
            default -> 0;
        };
        CarriagePose car = state.carriage < 0 ? null : carriages.get(state.carriage, partial);
        if (reach > 0 && car != null) {
            Vector3f to = toModel(car.toWorld(state.grip), origin, yaw);
            Vector3f pole = act == Act.GRIP || act == Act.SEVER ? new Vector3f(-0.8F, 1, 0.2F) : new Vector3f(-0.3F, 1, 0.45F);
            reachLeft(to, pole, reach);
            if (act == Act.GRAPPLE) {
                reachRight(toModel(car.toWorld(state.grip.add(0.1, -0.2, 3.4)), origin, yaw), new Vector3f(0, 1, 0.1F), 24, reach);
            }
            return;
        }
        if (act == Act.SWIPE && car != null) {
            float w = ramp(t, 0.98F, 1.16F, 1.44F, 1.75F);
            if (w > 0) {
                float f = Mth.clamp((t - 1.12F) / 0.34F, 0, 1);
                double across = car.toLocal(origin).x > 0 ? 1 : -1;
                Vec3 sweep = new Vec3(across * (2.4 - 3.6 * f), 7.0 + 0.4 * f, state.grip.z + 3.2 - 6.4 * f);
                reachRight(toModel(car.toWorld(sweep), origin, yaw), new Vector3f(0.4F, 1, 0.5F), 16, w);
            }
        }
        // The fist on the ground, in step with the feet.
        ColossusTuning.Gait h = tuning.gait();
        float p = (float) Mth.frac(g);
        float w = walking * ramp(p, (float) h.handFrom() - 0.08F, (float) h.handFrom(), (float) h.handTo(), (float) h.handTo() + 0.08F);
        if (w > 0) {
            reachLeft(toModel(fist.add(0, h.handHeight(), 0), origin, yaw), new Vector3f(-0.9F, 0.1F, 0.8F), w);
        }
    }

    private void reachLeft(Vector3f to, Vector3f pole, float weight) {
        int[] bones = {ARM_L[0], ARM_L[1]};
        Quaternionf[] kept = pose.keep(bones);
        pose.limb(ARM_L[0], ARM_L[1], ARM_L[2], to, pole, true);
        pose.mix(bones, kept, weight);
    }

    private void reachRight(Vector3f to, Vector3f pole, float bend, float weight) {
        int[] bones = {ARM_R[0], ARM_R[1], ARM_R[2]};
        Quaternionf[] kept = pose.keep(bones);
        pose.reach(ARM_R[0], ARM_R[1], ARM_R[2], ARM_R[3], to, pole, bend);
        pose.mix(bones, kept, weight);
    }
}
