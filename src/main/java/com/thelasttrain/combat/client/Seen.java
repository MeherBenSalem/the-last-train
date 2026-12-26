package com.thelasttrain.combat.client;

import com.thelasttrain.combat.HitZones;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.combat.Target;
import com.thelasttrain.combat.net.Aimed;
import com.thelasttrain.combat.net.Claim;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The picture in front of the player when the trigger is pulled. At the end of a tick the last frame showed everything where it was when the
 * tick began, so that is what the player aimed at.
 *
 * @param carriage the shooter rides, or -1
 */
record Seen(@Nullable ClientTrain train, CarriagePose[] poses, int carriage, Vec3 from, Vec3 dir, List<Target> targets, Aimed aimed) {
    private record Near(Target target, Claim claim, double off) {}

    /** @param spread room around the line in degrees within which bodies matter */
    static Seen of(LocalPlayer p, Vec3 dir, double range, double spread) {
        ClientTrain t = ClientTrain.get();
        CarriagePose[] poses = t == null ? new CarriagePose[0] : Rays.posesAt(t, t.prevS());
        int c = t == null ? -1 : TrainPhysics.ride(p).carriage;
        Vec3 from = p.getEyePosition(0);
        List<Near> near = new ArrayList<>();
        double wide = Math.tan(Math.toRadians(spread));
        for (Entity e : p.clientLevel.entitiesForRendering()) {
            if (!Target.hittable(e, p)) {
                continue;
            }
            Vec3 at = new Vec3(e.xo, e.yo, e.zo);
            double size = e instanceof HitZones ? 6 : e.isMultipartEntity() ? 4 : Math.max(e.getBbWidth(), e.getBbHeight());
            Vec3 d = at.add(0, e.getBbHeight() / 2, 0).subtract(from);
            double along = d.dot(dir);
            if (along < -size || along > range + size) {
                continue;
            }
            double off = Math.sqrt(Math.max(0, d.lengthSqr() - along * along)) - size - Math.max(0, along) * wide;
            if (off < 0.6) {
                near.add(new Near(new Target(e, at, Target.now(e).yaw()), Claim.seen(e, t, poses), off + along * 0.01));
            }
        }
        near.sort(Comparator.comparingDouble(Near::off));
        List<Near> few = near.subList(0, Math.min(Claim.MOST, near.size()));
        Aimed aimed = new Aimed(c, c < 0 ? from : poses[c].toLocal(from), c < 0 ? dir : poses[c].dirToLocal(dir), t == null ? 0 : t.prevS(),
            few.stream().map(Near::claim).toList());
        return new Seen(t, poses, c, from, dir, few.stream().map(Near::target).toList(), aimed);
    }
}
