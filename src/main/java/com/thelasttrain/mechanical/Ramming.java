package com.thelasttrain.mechanical;

import com.thelasttrain.mechanical.sim.Tuning;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.Train;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Whatever stands on the track in front of a moving locomotive is struck. The plow hits harder and spares the locomotive. */
final class Ramming {
    private static final AABB NOSE = new AABB(-1.95, -0.3, 7.6, 1.95, 2.6, 9.6);

    private static long lastCrash;

    private Ramming() {}

    static void tick(TrainSystems systems, Train t) {
        Tuning.Ramming r = systems.sim().tuning().ramming;
        double v = t.speedMetresPerSecond();
        if (v < r.fromSpeed) {
            return;
        }
        CarriagePose pose = t.pose(0);
        Vec3 nose = pose.toWorld(NOSE.getCenter());
        boolean plow = systems.sim().hasUpgrade(Upgrades.PLOW);
        int hit = 0;
        for (LivingEntity e : systems.level().getEntitiesOfClass(LivingEntity.class, new AABB(nose, nose).inflate(3.5, 2.5, 3.5),
            e -> !(e instanceof Player) && e.isAlive() && TrainPhysics.ride(e).carriage < 0)) {
            Vec3 l = pose.toLocal(e.position().add(0, e.getBbHeight() * 0.4, 0));
            if (!NOSE.inflate(e.getBbWidth() / 2, 0, 0).contains(l) || e.invulnerableTime > 10) {
                continue;
            }
            if (e.hurt(systems.level().damageSources().cramming(), (float) (v * r.damagePerSpeed * (plow ? r.plowFactor : 1)))) {
                double side = l.x >= 0 ? 1 : -1;
                e.setDeltaMovement(pose.dirToWorld(side * v * r.toss, 0.25 + v * r.toss * 0.4, v * r.toss * 0.7));
                e.hasImpulse = true;
                hit++;
                // Heavy bodies dent the bare nose.
                systems.sim().damage("0/hull", r.hullCost * Math.min(6, e.getBbWidth() * e.getBbHeight()), "creature");
            }
        }
        // A crowd is one crash, not a dozen in the same moment.
        long now = systems.level().getGameTime();
        if (hit > 0 && (now >= lastCrash + 4 || now < lastCrash)) {
            lastCrash = now;
            Feedback.sound(systems.level(), plow ? "upgrade.plow_hit" : "train.hull_hit_light", "0/mount_plow", 1.1F + 0.15F * Math.min(4, hit),
                0.94F + systems.level().random.nextFloat() * 0.12F);
        }
    }
}
