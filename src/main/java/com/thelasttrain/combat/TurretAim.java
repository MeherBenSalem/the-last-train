package com.thelasttrain.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Angles of the mounted gun in the axes of carriage 3: yaw 0 looks to the train's front and grows to the left, pitch grows upwards. */
public record TurretAim(float yaw, float pitch) {
    public static final int CARRIAGE = 3;

    public static TurretAim along(Vec3 localDir) {
        Vec3 d = localDir.normalize();
        return new TurretAim((float) Math.toDegrees(Math.atan2(d.x, d.z)), (float) Math.toDegrees(Math.asin(Mth.clamp(d.y, -1, 1))));
    }

    public Vec3 direction() {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        return new Vec3(Math.sin(y) * Math.cos(p), Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    /** One tick of turning towards {@code wanted}, within the speed and the limits of the mount. */
    public TurretAim towards(TurretAim wanted) {
        Tuning.Turret t = Tuning.turret();
        float dy = Mth.clamp(Mth.wrapDegrees(wanted.yaw - yaw), -t.turnSpeed(), t.turnSpeed());
        float dp = Mth.clamp(Mth.clamp(wanted.pitch, -t.pitchDown(), t.pitchUp()) - pitch, -t.pitchSpeed(), t.pitchSpeed());
        return new TurretAim(Mth.wrapDegrees(yaw + dy), pitch + dp);
    }

    private static Vec3 pivot() {
        var p = Tuning.turret().pivot();
        return new Vec3(p.get(0), p.get(1), p.get(2));
    }

    /** Where the gunner's feet stand: behind the gun, going round with it. */
    public Vec3 seat() {
        Tuning.Turret t = Tuning.turret();
        double y = Math.toRadians(yaw);
        Vec3 p = pivot();
        return new Vec3(p.x - Math.sin(y) * t.seatRadius(), t.seatHeight(), p.z - Math.cos(y) * t.seatRadius());
    }

    public Vec3 eye() {
        return seat().add(0, Tuning.turret().eyeHeight(), 0);
    }

    /** End of a barrel; {@code left} is the one on the gunner's left. */
    public Vec3 muzzle(boolean left) {
        Tuning.Turret t = Tuning.turret();
        double y = Math.toRadians(yaw);
        double side = left ? t.muzzleSide() : -t.muzzleSide();
        return pivot().add(direction().scale(t.muzzleLength())).add(Math.cos(y) * side, 0, -Math.sin(y) * side);
    }
}
