package com.thelasttrain.train;

import com.thelasttrain.railway.RailRoute;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Rigid transform of one carriage. Local axes: +Z forward, +Y up, +X left; the origin is the carriage centre on the rail top. */
public final class CarriagePose {
    public static final double BOGIE = 5.0;

    public final double x;
    public final double y;
    public final double z;
    /** Minecraft yaw, degrees. */
    public final float yaw;
    /** Climb angle, degrees, positive uphill. */
    public final float climb;
    private final double sinYaw;
    private final double cosYaw;
    private final double sinClimb;
    private final double cosClimb;

    public CarriagePose(double x, double y, double z, double yawRad, double climbRad) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = (float) Math.toDegrees(yawRad);
        this.climb = (float) Math.toDegrees(climbRad);
        this.sinYaw = Math.sin(yawRad);
        this.cosYaw = Math.cos(yawRad);
        this.sinClimb = Math.sin(climbRad);
        this.cosClimb = Math.cos(climbRad);
    }

    /** Pose of a carriage whose centre is at arc length {@code s}, resting on two bogies. */
    public static CarriagePose onRoute(RailRoute route, double s) {
        Vec3 front = route.position(s + BOGIE);
        Vec3 rear = route.position(s - BOGIE);
        Vec3 d = front.subtract(rear);
        return new CarriagePose(
            (front.x + rear.x) / 2, (front.y + rear.y) / 2, (front.z + rear.z) / 2,
            Math.atan2(-d.x, d.z), Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
    }

    public Vec3 origin() {
        return new Vec3(x, y, z);
    }

    public Vec3 toWorld(Vec3 l) {
        return toWorld(l.x, l.y, l.z);
    }

    public Vec3 toWorld(double lx, double ly, double lz) {
        return dirToWorld(lx, ly, lz).add(x, y, z);
    }

    public Vec3 toLocal(Vec3 w) {
        return dirToLocal(w.x - x, w.y - y, w.z - z);
    }

    public Vec3 dirToWorld(Vec3 l) {
        return dirToWorld(l.x, l.y, l.z);
    }

    public Vec3 dirToWorld(double lx, double ly, double lz) {
        return new Vec3(
            lx * cosYaw + ly * sinYaw * sinClimb - lz * sinYaw * cosClimb,
            ly * cosClimb + lz * sinClimb,
            lx * sinYaw - ly * cosYaw * sinClimb + lz * cosYaw * cosClimb);
    }

    public Vec3 dirToLocal(Vec3 w) {
        return dirToLocal(w.x, w.y, w.z);
    }

    public Vec3 dirToLocal(double wx, double wy, double wz) {
        return new Vec3(
            wx * cosYaw + wz * sinYaw,
            wx * sinYaw * sinClimb + wy * cosClimb - wz * cosYaw * sinClimb,
            -wx * sinYaw * cosClimb + wy * sinClimb + wz * cosYaw * cosClimb);
    }

    public static float yawDelta(CarriagePose from, CarriagePose to) {
        return Mth.wrapDegrees(to.yaw - from.yaw);
    }
}
