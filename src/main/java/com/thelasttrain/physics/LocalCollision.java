package com.thelasttrain.physics;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Axis-separated sweep of a box against static boxes, in the style of vanilla block collision. Pure and unit-testable. */
public final class LocalCollision {
    private static final double EPS = 1.0E-7;
    /** Overlap treated as touching. Neighbouring carriages shift slightly against each other on curves. */
    private static final double CONTACT = 0.05;
    /** A box must overlap by this much sideways to block, so grazing a seam or a wall face never catches. */
    private static final double SKIN = 0.01;

    private LocalCollision() {}

    public static Vec3 slide(AABB box, Vec3 motion, AABB[] solids, float step, boolean onGround) {
        AABB reach = box.expandTowards(motion).inflate(EPS).expandTowards(0, step, 0);
        AABB[] near = new AABB[solids.length];
        int n = 0;
        for (AABB b : solids) {
            if (b.intersects(reach)) {
                near[n++] = b;
            }
        }
        if (n == 0) {
            return motion;
        }
        Vec3 r = sweep(box, motion, near, n);
        boolean blocked = r.x != motion.x || r.z != motion.z;
        boolean landed = motion.y < 0 && r.y != motion.y;
        if (step > 0 && blocked && (landed || onGround)) {
            AABB from = landed ? box.move(0, r.y, 0) : box;
            double up = axis(from, step, near, n, 1);
            AABB raised = from.move(0, up, 0);
            Vec3 flat = sweep(raised, new Vec3(motion.x, 0, motion.z), near, n);
            if (flat.horizontalDistanceSqr() > r.horizontalDistanceSqr() + 1.0E-9) {
                AABB over = raised.move(flat.x, 0, flat.z);
                double down = axis(over, -up, near, n, 1);
                return new Vec3(flat.x, (landed ? r.y : 0) + up + down, flat.z);
            }
        }
        return r;
    }

    private static Vec3 sweep(AABB box, Vec3 m, AABB[] near, int n) {
        double y = m.y == 0 ? 0 : axis(box, m.y, near, n, 1);
        AABB b = box.move(0, y, 0);
        double x = m.x;
        double z = m.z;
        if (Math.abs(x) < Math.abs(z)) {
            z = z == 0 ? 0 : axis(b, z, near, n, 2);
            b = b.move(0, 0, z);
            x = x == 0 ? 0 : axis(b, x, near, n, 0);
        } else {
            x = x == 0 ? 0 : axis(b, x, near, n, 0);
            b = b.move(x, 0, 0);
            z = z == 0 ? 0 : axis(b, z, near, n, 2);
        }
        return new Vec3(x, y, z);
    }

    private static double axis(AABB a, double d, AABB[] near, int n, int axis) {
        for (int i = 0; i < n && Math.abs(d) >= EPS; i++) {
            AABB b = near[i];
            boolean across = switch (axis) {
                case 0 -> a.maxY > b.minY + SKIN && a.minY < b.maxY - SKIN && a.maxZ > b.minZ + SKIN && a.minZ < b.maxZ - SKIN;
                case 1 -> a.maxX > b.minX + SKIN && a.minX < b.maxX - SKIN && a.maxZ > b.minZ + SKIN && a.minZ < b.maxZ - SKIN;
                default -> a.maxX > b.minX + SKIN && a.minX < b.maxX - SKIN && a.maxY > b.minY + SKIN && a.minY < b.maxY - SKIN;
            };
            if (!across) {
                continue;
            }
            double lo = axis == 0 ? b.minX - a.maxX : axis == 1 ? b.minY - a.maxY : b.minZ - a.maxZ;
            double hi = axis == 0 ? b.maxX - a.minX : axis == 1 ? b.maxY - a.minY : b.maxZ - a.minZ;
            if (d > 0 && lo >= -CONTACT) {
                d = Math.min(d, Math.max(lo, 0));
            } else if (d < 0 && hi <= CONTACT) {
                d = Math.max(d, Math.min(hi, 0));
            }
        }
        return Math.abs(d) < EPS ? 0 : d;
    }

    public static boolean overlaps(AABB box, AABB[] solids) {
        for (AABB b : solids) {
            if (b.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /** Smallest move that frees {@code box}, never downwards. Zero when it is already free. */
    public static Vec3 pushOut(AABB box, AABB[] solids) {
        double ox = 0;
        double oy = 0;
        double oz = 0;
        for (int pass = 0; pass < 3; pass++) {
            boolean moved = false;
            for (AABB b : solids) {
                AABB a = box.move(ox, oy, oz);
                double px = a.getCenter().x < b.getCenter().x ? b.minX - a.maxX : b.maxX - a.minX;
                double pz = a.getCenter().z < b.getCenter().z ? b.minZ - a.maxZ : b.maxZ - a.minZ;
                double py = b.maxY - a.minY;
                if (!a.intersects(b) || Math.min(Math.min(Math.abs(px), Math.abs(pz)), py) < 1.0E-3) {
                    continue;
                }
                moved = true;
                if (py <= 0.6 && py <= Math.abs(px) && py <= Math.abs(pz)) {
                    oy += py;
                } else if (Math.abs(px) <= Math.abs(pz)) {
                    ox += px;
                } else {
                    oz += pz;
                }
            }
            if (!moved) {
                break;
            }
        }
        return new Vec3(ox, oy, oz);
    }
}
