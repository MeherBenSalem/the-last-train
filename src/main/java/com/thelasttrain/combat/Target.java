package com.thelasttrain.combat;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** An entity at a place, for ray tests. The place may be where it stood a moment ago, or where a client saw it. */
public record Target(Entity entity, Vec3 at, float yaw) {
    /** Room for rounding and for limbs that reach out of the box. */
    private static final double MARGIN = 0.08;

    /** @param damage multiplier of the zone; 0 when it stops the shot without harm */
    public record Struck(Target target, String zone, float damage, Vec3 at, double distance) {}

    public static Target now(Entity e) {
        return new Target(e, e.position(), bodyYaw(e));
    }

    static float bodyYaw(Entity e) {
        return e instanceof LivingEntity l ? l.yBodyRot : e.getYRot();
    }

    private Vec3 toBody(Vec3 d) {
        return d.yRot(yaw * Mth.DEG_TO_RAD);
    }

    /** Where a ray meets the body, or null. {@code dir} is a unit vector. */
    @Nullable
    public Struck clip(Vec3 from, Vec3 dir, double range, float headshot) {
        double[] normal = new double[3];
        if (entity instanceof HitZones z) {
            Vec3 o = toBody(from.subtract(at));
            Vec3 d = toBody(dir);
            HitZones.Zone best = null;
            double t = range;
            for (HitZones.Zone zone : z.hitZones()) {
                double hit = reach(zone.box(), o, d, normal);
                if (hit >= 0 && hit < t) {
                    t = hit;
                    best = zone;
                }
            }
            return best == null ? null : new Struck(this, best.name(), best.damage(), from.add(dir.scale(t)), t);
        }
        Vec3 o = from.subtract(at);
        double t = range;
        AABB hitBox = null;
        for (AABB b : boxes()) {
            double hit = reach(b.inflate(MARGIN), o, dir, normal);
            if (hit >= 0 && hit < t) {
                t = hit;
                hitBox = b;
            }
        }
        if (hitBox == null) {
            return null;
        }
        // The shot is in the head when it passes through the top fifth, even if it entered the box lower down.
        AABB head = new AABB(hitBox.minX, hitBox.maxY - hitBox.getYsize() * 0.2, hitBox.minZ, hitBox.maxX, hitBox.maxY, hitBox.maxZ);
        double inHead = reach(head.inflate(0.02), o, dir, normal);
        boolean isHead = entity instanceof LivingEntity && !entity.isMultipartEntity() && inHead >= 0 && inHead < t + 0.35;
        return new Struck(this, isHead ? "head" : "body", isHead ? headshot : 1, from.add(dir.scale(t)), t);
    }

    private static double reach(AABB b, Vec3 o, Vec3 d, double[] normal) {
        return b.contains(o) ? 0 : Rays.enter(b, o, d, normal);
    }

    /** Boxes relative to {@link #at}. */
    public List<AABB> boxes() {
        Vec3 real = entity.position();
        if (entity.isMultipartEntity() && entity.getParts() != null) {
            List<AABB> out = new ArrayList<>();
            for (PartEntity<?> p : entity.getParts()) {
                out.add(p.getBoundingBox().move(-real.x, -real.y, -real.z));
            }
            return out;
        }
        return List.of(entity.getBoundingBox().move(-real.x, -real.y, -real.z));
    }

    /** The point of the body closest to {@code from}, for blows. */
    public Vec3 nearest(Vec3 from) {
        Vec3 best = at;
        double d = Double.MAX_VALUE;
        for (AABB b : boxes()) {
            AABB w = b.move(at);
            Vec3 p = new Vec3(Mth.clamp(from.x, w.minX, w.maxX), Mth.clamp(from.y, w.minY, w.maxY), Mth.clamp(from.z, w.minZ, w.maxZ));
            if (p.distanceToSqr(from) < d) {
                d = p.distanceToSqr(from);
                best = p;
            }
        }
        return best;
    }

    /** Whether weapons can hit this at all. */
    public static boolean hittable(Entity e, Entity by) {
        if (e == by || !e.isAlive() || e.isSpectator() || e instanceof PartEntity<?>) {
            return false;
        }
        if (e instanceof net.minecraft.world.entity.player.Player p) {
            return !p.isCreative() && !Downed.isDown(p) && com.thelasttrain.configuration.ServerSettings.friendlyFireDamage() > 0;
        }
        return e instanceof LivingEntity || e instanceof HitZones || e.isMultipartEntity();
    }
}
