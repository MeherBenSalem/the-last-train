package com.thelasttrain.cinematics.client;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The free camera. It moves in real time, every frame, whatever the game's tick rate, and lives in a frame of reference: the world, or a
 * carriage, whose movement it then shares exactly.
 */
public final class CameraRig {
    /** The camera's place and view in the world. Angles in degrees. */
    public record View(Vec3 pos, float yaw, float pitch, float roll, float fov) {}

    /** What the camera keeps in view: a carriage, or an entity by its network id. */
    record Aim(int carriage, int entity) {
        @Nullable
        Vec3 point(float partial) {
            if (carriage >= 0) {
                ClientTrain t = ClientTrain.get();
                return t == null || carriage >= t.carriages() ? null : t.framePose(carriage, partial).toWorld(0, 2.4, 0);
            }
            Entity e = Minecraft.getInstance().level.getEntity(entity);
            return e == null ? null : e.getPosition(partial).add(0, e.getBbHeight() * 0.62, 0);
        }
    }

    static final int WORLD = -1;
    static final float NORMAL_FOV = 70;

    /** Settings of the operator, kept until the game closes. */
    static float speed = 8;
    static float smoothing = 0.5F;

    private static int frame = WORLD;
    private static Vec3 pos = Vec3.ZERO;
    private static Vec3 velocity = Vec3.ZERO;
    private static final Smooth YAW = new Smooth();
    private static final Smooth PITCH = new Smooth();
    private static final Smooth ROLL = new Smooth();
    private static final Smooth FOV = new Smooth();
    @Nullable
    private static Aim aim;
    private static View last = new View(Vec3.ZERO, 0, 0, 0, NORMAL_FOV);

    /** A value that follows its target like a weight on a damped spring: it starts and stops without a jolt. */
    private static final class Smooth {
        float value;
        float target;
        float rate;

        void set(float v) {
            value = target = v;
            rate = 0;
        }

        void follow(float time, float dt) {
            if (time < 0.005F) {
                value = target;
                rate = 0;
                return;
            }
            float w = 2 / time;
            float x = w * dt;
            float decay = 1 / (1 + x + 0.48F * x * x + 0.235F * x * x * x);
            float gap = value - target;
            float step = (rate + w * gap) * dt;
            rate = (rate - w * step) * decay;
            value = target + (gap + step) * decay;
        }
    }

    private CameraRig() {}

    // ------------------------------------------------------------------ state

    @Nullable
    private static CarriagePose pose(int f, float partial) {
        ClientTrain t = ClientTrain.get();
        return f < 0 || t == null || f >= t.carriages() ? null : t.framePose(f, partial);
    }

    /** Whether a frame of reference exists: the world always does, a carriage only while there is a train. */
    static boolean available(int f) {
        return f < 0 || pose(f, 1) != null;
    }

    /** Turns to a target at once. */
    static void face(Aim target, float partial) {
        Vec3 at = target.point(partial);
        if (at != null) {
            Vec3 d = at.subtract(view(partial).pos);
            YAW.set(yawTo(d, partial));
            PITCH.set((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        }
    }

    /** The yaw of a world direction in the current frame, the short way round from the current one. */
    private static float yawTo(Vec3 d, float partial) {
        CarriagePose p = pose(frame, partial);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)) - (p == null ? 0 : p.yaw);
        return YAW.value + Mth.wrapDegrees(yaw - YAW.value);
    }

    /** What the camera sees now. */
    public static View view(float partial) {
        CarriagePose p = pose(frame, partial);
        if (p == null && frame >= 0) {
            return last; // the train is gone; update() puts the camera into the world
        }
        last = new View(p == null ? pos : p.toWorld(pos), p == null ? YAW.value : YAW.value + p.yaw, PITCH.value, ROLL.value, FOV.value);
        return last;
    }

    static int frame() {
        return frame;
    }

    static float fov() {
        return FOV.target;
    }

    static float roll() {
        return ROLL.target;
    }

    static void setFov(float degrees) {
        FOV.target = Mth.clamp(degrees, 3, 130);
    }

    static void setRoll(float degrees) {
        ROLL.target = Mth.clamp(degrees, -180, 180);
    }

    @Nullable
    static Aim aim() {
        return aim;
    }

    static void setAim(@Nullable Aim next) {
        aim = next;
        float turns = Math.round(YAW.value / 360) * 360F;
        YAW.value -= turns;
        YAW.target = YAW.value;
        PITCH.target = PITCH.value;
    }

    /** The view in the current frame of reference, as keyframes store it. */
    static CameraPath.Key key(float time) {
        return new CameraPath.Key(time, pos, YAW.value, PITCH.value, ROLL.value, FOV.value, CameraPath.Ease.SMOOTH);
    }

    /** Puts the camera somewhere at once, at rest. */
    static void jump(int newFrame, Vec3 at, float yaw, float pitch, float roll, float fov) {
        frame = pose(newFrame, 1) == null ? WORLD : newFrame;
        pos = at;
        velocity = Vec3.ZERO;
        YAW.set(yaw);
        PITCH.set(pitch);
        ROLL.set(roll);
        FOV.set(fov);
    }

    static void jump(int newFrame, CameraPath.Key k) {
        jump(newFrame, k.pos(), k.yaw(), k.pitch(), k.roll(), k.fov());
    }

    /** Changes the frame of reference without moving the picture. */
    static void setFrame(int next, float partial) {
        if (next == frame || next >= 0 && pose(next, partial) == null) {
            return;
        }
        View v = view(partial);
        CarriagePose from = pose(frame, partial);
        CarriagePose to = pose(next, partial);
        Vec3 moving = from == null ? velocity : from.dirToWorld(velocity);
        float turn = (from == null ? 0 : from.yaw) - (to == null ? 0 : to.yaw);
        frame = next;
        pos = to == null ? v.pos : to.toLocal(v.pos);
        velocity = to == null ? moving : to.dirToLocal(moving);
        YAW.value += turn;
        YAW.target += turn;
    }

    // ------------------------------------------------------------------ movement

    /**
     * One frame of free flight.
     *
     * @param move wanted direction: x to the left, y up, z forward, each -1 to 1
     * @param turnYaw degrees the mouse has turned since the last frame, {@code turnPitch} likewise
     */
    static void update(float dt, float partial, Vec3 move, float boost, float turnYaw, float turnPitch) {
        if (frame >= 0 && pose(frame, partial) == null) {
            jump(WORLD, last.pos, last.yaw, last.pitch, last.roll, last.fov);
        }
        // Turning slows down with the zoom, so that a long lens can be aimed.
        float zoom = Mth.clamp(FOV.value / NORMAL_FOV, 0.05F, 1.2F);
        Vec3 target = aim == null ? null : aim.point(partial);
        if (target != null) {
            Vec3 d = target.subtract(view(partial).pos);
            YAW.target = yawTo(d, partial);
            PITCH.target = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        } else {
            YAW.target += turnYaw * zoom;
            PITCH.target = Mth.clamp(PITCH.target + turnPitch * zoom, -90, 90);
        }
        float turnTime = smoothing * 0.55F;
        YAW.follow(turnTime, dt);
        PITCH.follow(turnTime, dt);
        ROLL.follow(0.1F + smoothing * 0.6F, dt);
        FOV.follow(0.1F + smoothing * 0.8F, dt);

        double yaw = Math.toRadians(YAW.value);
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        Vec3 wanted = new Vec3(-sin * move.z + cos * move.x, move.y, cos * move.z + sin * move.x);
        if (wanted.lengthSqr() > 1) {
            wanted = wanted.normalize();
        }
        wanted = wanted.scale(speed * boost);
        double blend = smoothing < 0.01F ? 1 : 1 - Math.exp(-dt / (smoothing * 0.7));
        velocity = velocity.add(wanted.subtract(velocity).scale(blend));
        if (velocity.lengthSqr() < 1.0E-8) {
            velocity = Vec3.ZERO;
        }
        pos = pos.add(velocity.scale(dt));
    }
}
