package com.thelasttrain.combat.client;

import com.thelasttrain.rendering.fx.client.FxBatch;
import com.thelasttrain.rendering.fx.client.FxFrame;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Bullets in flight, as short streaks. They live in the frame of the shooter's carriage, so they leave the barrel straight on a moving train. */
final class Tracers {
    private static final class Streak {
        int carriage;
        Vec3 from;
        Vec3 to;
        double length;
        boolean turret;
        float strength;
        int age;
    }

    /** Blocks per tick: quicker than the eye follows, slower than a real bullet, which could not be drawn at all. */
    private static final double SPEED = 17;
    private static final int MOST = 60;
    private static final List<Streak> ALL = new ArrayList<>();

    private Tracers() {}

    static void add(int carriage, Vec3 from, Vec3 to, String weapon, boolean mine) {
        double length = from.distanceTo(to);
        if (length < 3 || ALL.size() >= MOST) {
            return;
        }
        Streak s = new Streak();
        s.carriage = carriage;
        s.from = from;
        s.to = to;
        s.length = length;
        s.turret = weapon.equals("mounted_turret");
        s.strength = s.turret ? 1 : weapon.equals("shotgun") ? 0.28F : mine ? 0.5F : 0.6F;
        ALL.add(s);
    }

    static void tick() {
        ALL.removeIf(s -> ++s.age * SPEED > s.length + SPEED);
    }

    static void clear() {
        ALL.clear();
    }

    static void collect(FxBatch out, FxFrame f) {
        for (Streak s : ALL) {
            if (s.carriage >= 0 && f.train == null) {
                continue;
            }
            double head = (s.age + f.partial) * SPEED + 1.5;
            double tail = Math.max(0, head - (s.turret ? 9 : 6));
            if (tail >= s.length) {
                continue;
            }
            Vec3 d = s.to.subtract(s.from).scale(1 / s.length);
            Vec3 a = s.from.add(d.scale(tail));
            Vec3 b = s.from.add(d.scale(Math.min(head, s.length)));
            if (s.carriage >= 0) {
                a = f.pose(s.carriage).toWorld(a);
                b = f.pose(s.carriage).toWorld(b);
            }
            float width = s.turret ? 0.045F : 0.02F;
            // Never thinner than about a pixel, or it would flicker in the distance.
            float wa = (float) Math.max(width, new Vec3(a.x - f.x, a.y - f.y, a.z - f.z).length() * 0.0011);
            float wb = (float) Math.max(width, new Vec3(b.x - f.x, b.y - f.y, b.z - f.z).length() * 0.0011);
            int rgb = s.turret ? 0xFFB45A : 0xFFD9A0;
            int alpha = (int) (s.strength * 235);
            out.strip(a.x - f.x, a.y - f.y, a.z - f.z, b.x - f.x, b.y - f.y, b.z - f.z, wa, wb, rgb, alpha << 24 | rgb,
                FxBatch.extra(1, 1, 0, FxBatch.LINE | FxBatch.INDOORS));
        }
    }
}
