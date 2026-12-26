package com.thelasttrain.physics;

import com.thelasttrain.networking.RidePlacePayload;
import com.thelasttrain.networking.RideSyncPayload;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Applies ride packets to entities on the client. */
public final class RemoteRides {
    /** Rider updates come every 2 ticks; spreading them over 3 hides network jitter. */
    private static final int SMOOTHING = 3;
    private static final Vec3 FAR = new Vec3(0, -1000, 0);

    private RemoteRides() {}

    public static int acknowledged(RideState r) {
        return r.acknowledged;
    }

    public static void accept(Entity entity, RideSyncPayload.Entry e) {
        RideState r = TrainPhysics.ride(entity);
        TrainView t = TrainAccess.get(entity.level());
        if (e.carriage() < 0 || t == null) {
            r.remote = false;
            r.carriage = -1;
            return;
        }
        Vec3 target = new Vec3(e.x(), e.y(), e.z());
        if (!r.remote) {
            // Boarding: blend from where it was seen last. Just come into view: nothing to blend from.
            r.local = entity.tickCount < 2 ? FAR : t.pose(e.carriage()).toLocal(entity.position());
        } else if (r.carriage != e.carriage()) {
            r.local = t.pose(e.carriage()).toLocal(t.pose(r.carriage).toWorld(r.local));
        }
        if (r.local.distanceToSqr(target) > 16) {
            r.local = target;
            appear(entity, t.prevPose(e.carriage()).toWorld(target), t.pose(e.carriage()).toWorld(target));
        }
        r.remote = true;
        r.carriage = e.carriage();
        r.target = target;
        r.steps = SMOOTHING;
    }

    /** Shows an entity at a new spot at once, instead of drawing it on its way there. */
    private static void appear(Entity e, Vec3 old, Vec3 now) {
        e.setPos(now);
        e.xo = e.xOld = old.x;
        e.yo = e.yOld = old.y;
        e.zo = e.zOld = old.z;
    }

    public static void place(Player self, RidePlacePayload p) {
        TrainView t = TrainAccess.get(self.level());
        RideState r = TrainPhysics.ride(self);
        r.acknowledged = p.ack();
        if (t == null) {
            return;
        }
        r.carriage = p.carriage();
        Vec3 w = t.pose(p.carriage()).toWorld(p.x(), p.y(), p.z());
        self.moveTo(w.x, w.y, w.z, p.yRot(), p.xRot());
        self.setDeltaMovement(Vec3.ZERO);
        self.resetFallDistance();
    }
}
