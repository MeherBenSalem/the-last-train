package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.creatures.boss.rig.Clip;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Poses the Brute on either side. Steps follow the distance it really covers, so its feet do not slide. */
public final class BruteBody {
    /** Told about things to hear and see. Only the client listens. */
    public interface Listener {
        void event(BruteAct act, String name);

        void ticked();
    }

    private static final Skeleton S = Skeleton.BRUTE;
    private static final Clip IDLE = S.clip("idle");
    private static final Clip WALK = S.clip("walk_heavy");
    private static final Clip RUN = S.clip("charge_run");
    /** Blocks covered by one round of each clip. */
    private static final double WALK_STRIDE = 50 / 16.0;
    private static final double RUN_STRIDE = 98 / 16.0;
    private static final int NECK = S.bone("neck");
    private static final int HEAD = S.bone("head");
    private static final int CHEST = S.bone("chest");

    private final BruteEntity e;
    private final Pose pose = new Pose(S);
    private float poseAt = Float.NaN;
    private BruteAct act = BruteAct.NONE;
    private int actTicks;
    private BruteAct before = BruteAct.NONE;
    private float beforeTime;
    private float beforeWeight;
    private double steps;
    private double stepsOld;
    private float walk;
    private float walkOld;
    private float look;
    private float lookOld;
    private float jolt;
    private float joltOld;
    private Vec3 last;

    BruteBody(BruteEntity e) {
        this.e = e;
    }

    void tick(BruteAct now, int ticks, @Nullable Listener listener) {
        poseAt = Float.NaN;
        beforeWeight = Math.max(0, beforeWeight - 0.17F);
        boolean started = now != act || ticks < actTicks;
        if (started) {
            before = act;
            beforeTime = actTicks / 20F;
            beforeWeight = before.clip == null ? 0 : 1;
        }
        int from = started ? -1 : actTicks;
        act = now;
        actTicks = ticks;
        if (listener != null && started) {
            listener.event(act, "start");
        }
        Vec3 at = e.position();
        double d = last == null ? 0 : at.subtract(last).horizontalDistance();
        last = at;
        if (d > 3) {
            d = 0;
        }
        boolean running = act == BruteAct.CHARGE;
        stepsOld = steps;
        steps += d / (running ? RUN_STRIDE : WALK_STRIDE);
        walkOld = walk;
        walk = Mth.lerp(0.25F, walk, (float) Mth.clamp(d / 0.13, 0, 1));
        lookOld = look;
        look = Mth.lerp(0.2F, look, act == BruteAct.NONE || running ? Mth.clamp(Mth.wrapDegrees(e.getYHeadRot() - e.yBodyRot), -45, 45) : 0);
        joltOld = jolt;
        jolt *= 0.75F;
        if (listener == null) {
            return;
        }
        if (act == BruteAct.NONE || running) {
            Clip c = running ? RUN : WALK;
            for (Clip.Event ev : c.events) {
                double offset = ev.time() / c.length;
                if (Math.floor(steps - offset) > Math.floor(stepsOld - offset) && walk > 0.3F) {
                    listener.event(act, ev.name());
                }
            }
        } else if (act.clip != null && !act.clip.loop) {
            for (Clip.Event ev : act.clip.events) {
                int t = Math.round(ev.time() * 20);
                if (t > from && t <= actTicks) {
                    listener.event(act, ev.name());
                }
            }
        }
        listener.ticked();
    }

    /** Makes the body jerk under a hit. */
    public void jolt(float strength) {
        jolt = Math.min(1, jolt + strength);
    }

    public BruteAct act() {
        return act;
    }

    public float time(float partial) {
        return Math.max(0, (actTicks + partial - 1) / 20F);
    }

    public Pose pose(float partial) {
        if (partial == poseAt) {
            return pose;
        }
        poseAt = partial;
        float time = (e.tickCount + partial) / 20F;
        double s = Mth.lerp(partial, stepsOld, steps);
        float t = time(partial);
        pose.set(IDLE, time);
        pose.over(WALK, (float) Mth.frac(s) * WALK.length, Mth.lerp(partial, walkOld, walk));
        float fade = Math.max(0, beforeWeight - 0.17F * partial);
        if (act.clip != null) {
            if (fade > 0 && before.clip != null) {
                pose.over(before.clip, clock(before, beforeTime, s), fade);
            }
            boolean once = !act.clip.loop && act != BruteAct.DEATH;
            float in = Mth.clamp(t / 0.14F, 0, 1);
            float out = once ? Mth.clamp((act.clip.length - t) / 0.2F, 0, 1) : 1;
            pose.over(act.clip, clock(act, t, s), (float) Mth.smoothstep(Math.min(in, out)));
        } else if (fade > 0 && before.clip != null && before.clip.loop) {
            pose.over(before.clip, clock(before, beforeTime, s), (float) Mth.smoothstep(fade));
        }
        float l = Mth.lerp(partial, lookOld, look);
        // Both the file's Y and Minecraft's yaw grow towards the creature's right.
        pose.turn(NECK, 0, l * 0.4F, 0).turn(HEAD, 0, l * 0.5F, 0);
        float j = Mth.lerp(partial, joltOld, jolt);
        if (j > 0.01F) {
            float k = (float) Math.sin(time * 67) * j;
            pose.turn(CHEST, -5 * j, 4 * k, 2 * k).turn(HEAD, -10 * j, 8 * k, 0);
        }
        return pose.finish();
    }

    private float clock(BruteAct a, float t, double s) {
        return a == BruteAct.CHARGE ? (float) Mth.frac(s) * RUN.length : t;
    }

    public Vec3 toWorld(Vector3f m, float partial) {
        double a = Math.toRadians(180 - Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
        double c = Math.cos(a);
        double n = Math.sin(a);
        return e.getPosition(partial).add((m.x * c + m.z * n) / 16, m.y / 16, (-m.x * n + m.z * c) / 16);
    }

    public Vec3 place(String bone, float partial) {
        return toWorld(pose(partial).place(S.bone(bone)), partial);
    }
}
