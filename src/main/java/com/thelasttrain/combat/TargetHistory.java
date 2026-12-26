package com.thelasttrain.combat;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.net.Claim;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Remembers where entities have been for one second, in the world and in their carriage. A shot names the place where the shooter saw its
 * target; {@link #place} accepts that place only near the target's real path, so a high ping costs no hits and a changed client gains none.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TargetHistory {
    private static final int LENGTH = 24;
    /** Clients smooth movement, which cuts corners; this is how far off the real path a target may be seen. */
    private static final double TOLERANCE = 0.5;
    /** A target seen farther away than this from anywhere it has been is not believed at all. */
    private static final double NONSENSE = 5;
    private static final float YAW_TOLERANCE = 60;
    private static final int MOST_ENTITIES = 200;

    private static final class Track {
        final Vec3[] world = new Vec3[LENGTH];
        final Vec3[] local = new Vec3[LENGTH];
        final int[] carriage = new int[LENGTH];
        final float[] yaw = new float[LENGTH];
        int size;
        int last;
    }

    private static final Int2ObjectMap<Track> TRACKS = new Int2ObjectOpenHashMap<>();
    private static final double[] TRAIN_S = new double[LENGTH];
    private static int trainSamples;
    private static int now;

    private TargetHistory() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        now++;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.players().isEmpty()) {
                continue;
            }
            TrainView train = TrainAccess.get(level);
            if (train != null) {
                if (trainSamples > 0 && Math.abs(TRAIN_S[(now - 1) % LENGTH] - train.s()) > 8) {
                    trainSamples = 0; // the train was moved to another place
                }
                TRAIN_S[now % LENGTH] = train.s();
                trainSamples = Math.min(LENGTH, trainSamples + 1);
            }
            int n = 0;
            for (Entity e : level.getAllEntities()) {
                if ((e instanceof LivingEntity || e instanceof HitZones || e.isMultipartEntity()) && !e.isSpectator() && n++ < MOST_ENTITIES) {
                    record(e, train);
                }
            }
        }
        if (now % 40 == 0) {
            TRACKS.values().removeIf(t -> now - t.last > LENGTH);
        }
    }

    private static void record(Entity e, @Nullable TrainView train) {
        Track t = TRACKS.computeIfAbsent(e.getId(), k -> new Track());
        if (now - t.last > 1) {
            t.size = 0;
        }
        int i = now % LENGTH;
        int c = train == null ? -1 : TrainPhysics.ride(e).carriage;
        t.world[i] = e.position();
        t.carriage[i] = c;
        t.local[i] = c < 0 ? null : train.pose(c).toLocal(e.position());
        t.yaw[i] = c < 0 ? Target.bodyYaw(e) : Target.bodyYaw(e) - train.pose(c).yaw;
        t.last = now;
        t.size = Math.min(LENGTH, t.size + 1);
    }

    /** Where the shooter saw the train, limited to where it has been during the last second. */
    static double trainS(TrainView train, double claimed) {
        double lo = train.s();
        double hi = train.s();
        for (int k = 0; k < trainSamples; k++) {
            double s = TRAIN_S[Math.floorMod(now - k, LENGTH)];
            lo = Math.min(lo, s);
            hi = Math.max(hi, s);
        }
        double ahead = 0.5 + train.speed() * 5; // clients run the train ahead of the last packet
        return Mth.clamp(claimed, lo - 0.5, hi + ahead);
    }

    /** The target where the shooter saw it, as far as that can be believed, or null. {@code poses} are the carriages as the shooter saw them. */
    @Nullable
    static Target place(ServerPlayer shooter, Claim claim, @Nullable TrainView train, CarriagePose[] poses) {
        Entity e = shooter.serverLevel().getEntity(claim.entity());
        if (e == null || !Target.hittable(e, shooter) || claim.carriage() >= poses.length) {
            return null;
        }
        int c = claim.carriage();
        Track t = TRACKS.get(e.getId());
        Vec3 near = null;
        float yaw = 0;
        double best = Double.MAX_VALUE;
        Vec3 previous = null;
        for (int k = 0; t != null && k < t.size; k++) {
            int i = Math.floorMod(t.last - k, LENGTH);
            Vec3 p = inFrame(t, i, c, poses);
            Vec3 q = previous == null ? p : closest(p, previous, claim.at());
            double d = q.distanceToSqr(claim.at());
            if (d < best) {
                best = d;
                near = q;
                yaw = t.yaw[i] + (t.carriage[i] >= 0 && t.carriage[i] < poses.length ? poses[t.carriage[i]].yaw : 0);
            }
            previous = p;
        }
        if (near == null) { // appeared this very tick
            near = c < 0 ? e.position() : poses[c].toLocal(e.position());
            yaw = Target.bodyYaw(e);
            best = near.distanceToSqr(claim.at());
        }
        if (best > NONSENSE * NONSENSE) {
            return null;
        }
        Vec3 at = best <= TOLERANCE * TOLERANCE ? claim.at() : near.add(claim.at().subtract(near).normalize().scale(TOLERANCE));
        float seen = claim.yaw() + (c < 0 ? 0 : poses[c].yaw);
        float turn = Mth.clamp(Mth.wrapDegrees(seen - yaw), -YAW_TOLERANCE, YAW_TOLERANCE);
        return new Target(e, c < 0 ? at : poses[c].toWorld(at), yaw + turn);
    }

    private static Vec3 inFrame(Track t, int i, int carriage, CarriagePose[] poses) {
        if (carriage < 0) {
            return t.world[i];
        }
        return t.carriage[i] == carriage ? t.local[i] : poses[carriage].toLocal(t.world[i]);
    }

    private static Vec3 closest(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double l = ab.lengthSqr();
        return l < 1.0E-9 ? a : a.add(ab.scale(Mth.clamp(p.subtract(a).dot(ab) / l, 0, 1)));
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        TRACKS.clear();
        trainSamples = 0;
    }
}
