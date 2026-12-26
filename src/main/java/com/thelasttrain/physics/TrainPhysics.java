package com.thelasttrain.physics;

import com.thelasttrain.LastTrain;
import com.thelasttrain.networking.RideMovePayload;
import com.thelasttrain.networking.RidePlacePayload;
import com.thelasttrain.networking.RideSyncPayload;
import com.thelasttrain.train.CarriageEntity;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Lets entities live in a carriage's frame of reference.
 *
 * <p>Riders are carried by the carriage's rigid motion before they tick, then move and collide in carriage space. While an entity
 * ticks, its old position is presented as if the train stood still, so vanilla walk animation, body turning and bobbing see only the
 * rider's own movement. The real old position is restored afterwards for render interpolation.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TrainPhysics {
    private static final double LEAVE_MARGIN = 0.35;
    private static final String SAVED_RIDE = "lasttrain_ride";

    private TrainPhysics() {}

    public static RideState ride(Entity e) {
        return ((TrainRider) e).lasttrain$ride();
    }

    /** Position relative to the carriage the entity rides, or null when it is not aboard. */
    public static Vec3 localPosition(Entity e) {
        TrainView t = TrainAccess.get(e.level());
        int c = ride(e).carriage;
        return t == null || c < 0 ? null : t.pose(c).toLocal(e.position());
    }

    private static boolean canRide(Entity e) {
        return (e instanceof LivingEntity || e instanceof ItemEntity) && !e.noPhysics && !e.isSpectator() && !e.isPassenger();
    }

    /** True when this side decides how the entity moves. */
    private static boolean simulated(Entity e) {
        return e.level().isClientSide ? e instanceof Player p && p.isLocalPlayer() : !(e instanceof ServerPlayer);
    }

    // ------------------------------------------------------------------ tick

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (e instanceof CarriageEntity) {
            return;
        }
        RideState r = ride(e);
        TrainView t = TrainAccess.get(e.level());
        // For a remote rider the server has decided. Vanilla also marks a player that just came into view as noPhysics.
        if (t == null || !r.remote && !canRide(e)) {
            r.carriage = -1;
            r.remote = false;
            return;
        }
        if (r.remote) {
            placeRemote(e, r, t);
            return;
        }
        if (r.carriage >= 0) {
            carry(e, r, t);
        }
        if (simulated(e)) {
            unstick(e, r, t);
        }
    }

    private static void carry(Entity e, RideState r, TrainView t) {
        CarriagePose from = t.prevPose(r.carriage);
        CarriagePose to = t.pose(r.carriage);
        Vec3 local = from.toLocal(e.position());
        if (!t.def(r.carriage).rides(local, 1.0)) {
            r.carriage = -1; // moved elsewhere by a teleport
            return;
        }
        if (from == to) {
            return;
        }
        r.trueOld = e.position();
        e.setPos(to.toWorld(local));
        e.xo = e.xOld = e.getX();
        e.yo = e.yOld = e.getY();
        e.zo = e.zOld = e.getZ();
        float turn = CarriagePose.yawDelta(from, to);
        if (turn != 0) {
            e.setDeltaMovement(e.getDeltaMovement().yRot((float) -Math.toRadians(turn)));
            if (!(e instanceof Player)) {
                e.setYRot(e.getYRot() + turn);
                e.setYHeadRot(e.getYHeadRot() + turn);
                e.setYBodyRot(e instanceof LivingEntity l ? l.yBodyRot + turn : e.getYRot());
            }
        }
    }

    private static void placeRemote(Entity e, RideState r, TrainView t) {
        Vec3 before = r.local;
        if (r.steps > 0) {
            r.local = r.local.add(r.target.subtract(r.local).scale(1.0 / r.steps));
            r.steps--;
        }
        r.trueOld = e.position();
        CarriagePose p = t.pose(r.carriage);
        Vec3 w = p.toWorld(r.local);
        Vec3 o = p.toWorld(before);
        e.setPos(w);
        e.xo = e.xOld = o.x;
        e.yo = e.yOld = o.y;
        e.zo = e.zOld = o.z;
        if (e instanceof LivingEntity l) {
            l.lerpX = w.x;
            l.lerpY = w.y;
            l.lerpZ = w.z;
        }
    }

    /** Frees an entity that a moving hull, a closing door or a curve has pushed into. */
    private static void unstick(Entity e, RideState r, TrainView t) {
        for (int i = 0; i < t.carriages(); i++) {
            CarriagePose p = t.pose(i);
            if (!near(e, p)) {
                continue;
            }
            Vec3 push = LocalCollision.pushOut(localBox(e, p).deflate(1.0E-3), t.solid(i));
            if (push != Vec3.ZERO && push.lengthSqr() > 0) {
                e.setPos(e.position().add(p.dirToWorld(push)));
                if (r.carriage < 0 && t.speed() > 0.02) {
                    e.setDeltaMovement(t.velocity(i).scale(1.1).add(p.dirToWorld(Math.signum(p.toLocal(e.position()).x) * 0.25, 0.2, 0)));
                    e.hasImpulse = true;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void after(EntityTickEvent.Post event) {
        Entity e = event.getEntity();
        if (e instanceof CarriageEntity) {
            return;
        }
        RideState r = ride(e);
        TrainView t = TrainAccess.get(e.level());
        if (t != null && r.remote) {
            e.setPos(t.pose(r.carriage).toWorld(r.local));
        }
        if (r.trueOld != null) {
            e.xo = e.xOld = r.trueOld.x;
            e.yo = e.yOld = r.trueOld.y;
            e.zo = e.zOld = r.trueOld.z;
            r.trueOld = null;
        }
        if (t != null && !r.remote && simulated(e) && canRide(e)) {
            updateAttachment(e, r, t);
        }
    }

    private static void updateAttachment(Entity e, RideState r, TrainView t) {
        int c = t.carriageAt(e.position(), r.carriage, LEAVE_MARGIN);
        if (c >= 0 && r.carriage < 0) {
            e.setDeltaMovement(e.getDeltaMovement().subtract(t.velocity(c)));
        } else if (c < 0 && r.carriage >= 0) {
            e.setDeltaMovement(e.getDeltaMovement().add(t.velocity(r.carriage)));
            e.hasImpulse = true;
        }
        r.carriage = c;
    }

    // ------------------------------------------------------------------ collision

    private static boolean near(Entity e, CarriagePose p) {
        return Math.abs(e.getX() - p.x) < 13 && Math.abs(e.getZ() - p.z) < 13 && Math.abs(e.getY() - p.y) < 11;
    }

    /** The entity's box in carriage space. Its footprint is treated as aligned with the carriage. */
    private static AABB localBox(Entity e, CarriagePose p) {
        Vec3 l = p.toLocal(e.position());
        double w = e.getBbWidth() / 2;
        return new AABB(l.x - w, l.y, l.z - w, l.x + w, l.y + e.getBbHeight(), l.z + w);
    }

    /** Called from {@code Entity.collide} with the movement that world blocks allow. */
    public static Vec3 collide(Entity e, Vec3 allowed) {
        if (e instanceof CarriageEntity || !canRide(e)) {
            return allowed;
        }
        TrainView t = TrainAccess.get(e.level());
        RideState r = ride(e);
        if (t == null || r.remote || !simulated(e) && r.carriage < 0) {
            return allowed;
        }
        Vec3 m = allowed;
        for (int i = 0; i < t.carriages(); i++) {
            CarriagePose p = t.pose(i);
            if (!near(e, p)) {
                continue;
            }
            Vec3 want = p.dirToLocal(m);
            Vec3 got = LocalCollision.slide(localBox(e, p), want, t.solid(i), e.maxUpStep(), e.onGround());
            if (got == want || got.equals(want)) {
                continue;
            }
            boolean side = got.x != want.x || got.z != want.z;
            if (side) {
                Vec3 v = p.dirToLocal(e.getDeltaMovement());
                r.slide = p.dirToWorld(got.x != want.x ? 0 : v.x, v.y, got.z != want.z ? 0 : v.z);
            }
            double x = m.x;
            double z = m.z;
            if (side) {
                Vec3 w = p.dirToWorld(got);
                x = w.x;
                z = w.z;
            }
            // Solve for the height that gives exactly the allowed local rise at this x and z.
            double y = got.y == want.y && !side ? m.y : heightFor(p, x, z, got.y);
            if (side && got.y == want.y) {
                y = m.y; // Entity.move compares heights exactly to detect landing
            }
            m = new Vec3(x, y, z);
        }
        return m;
    }

    private static double heightFor(CarriagePose p, double x, double z, double localY) {
        double base = p.dirToLocal(x, 0, z).y;
        double perUnit = p.dirToLocal(0, 1, 0).y;
        return (localY - base) / perUnit;
    }

    /** Called at the end of {@code Entity.move}: keeps speed along a carriage wall that is not aligned with the world axes. */
    public static void afterMove(Entity e) {
        RideState r = ride(e);
        if (r.slide != null) {
            e.setDeltaMovement(r.slide.x, e.getDeltaMovement().y, r.slide.z);
            r.slide = null;
        }
    }

    /** True when a carriage floor is within {@code distance} below the entity after moving by (x, z). Used for sneaking at edges. */
    public static boolean floorBelow(Entity e, double x, double z, float distance) {
        TrainView t = TrainAccess.get(e.level());
        if (t == null) {
            return false;
        }
        for (int i = 0; i < t.carriages(); i++) {
            CarriagePose p = t.pose(i);
            if (near(e, p)) {
                AABB b = localBox(e, p).move(p.dirToLocal(x, 0, z));
                if (LocalCollision.overlaps(new AABB(b.minX, b.minY - distance - 1.0E-5, b.minZ, b.maxX, b.minY, b.maxZ), t.solid(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean onLadder(LivingEntity e) {
        TrainView t = TrainAccess.get(e.level());
        if (t == null || !canRide(e)) {
            return false;
        }
        for (int i = 0; i < t.carriages(); i++) {
            CarriagePose p = t.pose(i);
            if (near(e, p)) {
                Vec3 l = p.toLocal(e.position());
                for (AABB b : t.def(i).ladders) {
                    if (b.contains(l)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ server: player movement

    public static void handleMove(ServerPlayer player, RideMovePayload m) {
        TrainView t = TrainAccess.get(player.level());
        RideState r = ride(player);
        if (r.awaiting != 0) {
            if (m.ack() != r.awaiting) {
                return;
            }
            r.awaiting = 0;
        }
        if (m.carriage() < 0) {
            r.carriage = -1;
            return;
        }
        Vec3 local = new Vec3(m.x(), m.y(), m.z());
        if (t == null || m.carriage() >= t.carriages() || !canRide(player) || player.isDeadOrDying() || player.isChangingDimension()
            || player.connection.awaitingPositionFromClient != null || !Double.isFinite(local.lengthSqr())
            || !Float.isFinite(m.yRot()) || !Float.isFinite(m.xRot())) {
            return;
        }
        CarriagePose pose = t.pose(m.carriage());
        Vec3 was = pose.toLocal(player.position());
        int now = player.getServer().getTickCount();
        int ticks = Mth.clamp(now - r.lastMoveTick, 1, 20);
        double limit = r.carriage >= 0 ? 1.5 + ticks : 7 + t.speed() * 30;
        double half = player.getBbWidth() / 2 - 0.1;
        AABB body = new AABB(local.x - half, local.y + 0.1, local.z - half, local.x + half, local.y + player.getBbHeight() - 0.1, local.z + half);
        AABB oldBody = body.move(was.subtract(local));
        boolean legal = local.distanceToSqr(was) <= limit * limit && t.def(m.carriage()).rides(local, 0.6)
            && (!LocalCollision.overlaps(body, t.solid(m.carriage())) || LocalCollision.overlaps(oldBody, t.solid(m.carriage())));
        if (!legal) {
            LastTrain.LOG.warn("Refused train movement of {}: carriage {} {} -> {}", player.getScoreboardName(), m.carriage(), was, local);
            if (r.carriage >= 0) {
                place(player, r.carriage, t.pose(r.carriage).toLocal(player.position()), player.getYRot(), player.getXRot());
            } else {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            }
            return;
        }
        Vec3 w = pose.toWorld(local);
        Vec3 moved = r.carriage >= 0 ? pose.dirToWorld(local.subtract(was)) : Vec3.ZERO;
        r.carriage = m.carriage();
        r.lastMoveTick = now;
        if (player.onGround() && !m.onGround() && moved.y > 0) {
            player.jumpFromGround();
        }
        player.absMoveTo(w.x, w.y, w.z, Mth.wrapDegrees(m.yRot()), Mth.wrapDegrees(m.xRot()));
        player.serverLevel().getChunkSource().move(player);
        player.setOnGroundWithMovement(m.onGround(), moved);
        player.doCheckFallDamage(moved.x, moved.y, moved.z, m.onGround());
        player.setKnownMovement(moved);
        if (moved.y > 0 || player.onClimbable()) {
            player.resetFallDistance();
        }
        player.connection.resetPosition();
        player.connection.clientIsFloating = false;
    }

    /** Puts a player at a spot inside the train, on the server and on their client. */
    public static void place(ServerPlayer player, int carriage, Vec3 local, float yRot, float xRot) {
        TrainView t = TrainAccess.get(player.level());
        if (t == null) {
            return;
        }
        RideState r = ride(player);
        r.awaiting = Math.max(1, (player.getServer().getTickCount() & 0x3FFFFFFF) + player.getRandom().nextInt(64));
        r.carriage = carriage;
        r.placeCarriage = carriage;
        r.placeLocal = local;
        Vec3 w = t.pose(carriage).toWorld(local);
        player.absMoveTo(w.x, w.y, w.z, yRot, xRot);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.serverLevel().getChunkSource().move(player);
        player.connection.resetPosition();
        PacketDistributor.sendToPlayer(player,
            new RidePlacePayload(r.awaiting, carriage, (float) local.x, (float) local.y, (float) local.z, yRot, xRot));
        PacketDistributor.sendToPlayersTrackingEntity(player, new RideSyncPayload(List.of(
            new RideSyncPayload.Entry(player.getId(), carriage, (float) local.x, (float) local.y, (float) local.z))));
    }

    /** Vanilla movement packets sent before the client saw its placement must not undo it. */
    public static boolean ignoreWorldMove(ServerPlayer player) {
        return ride(player).awaiting != 0;
    }

    /** A newer world teleport replaces a placement the client has not confirmed yet. */
    public static void worldTeleport(ServerPlayer player) {
        ride(player).awaiting = 0;
    }

    /**
     * The client confirmed a world teleport sent before its placement, as at every login. Vanilla then moves the player to that older
     * spot, which the train has already left behind, so the placement is applied again.
     */
    public static void worldTeleportConfirmed(ServerPlayer player) {
        RideState r = ride(player);
        TrainView t = TrainAccess.get(player.level());
        if (r.awaiting != 0 && t != null) {
            Vec3 w = t.pose(r.placeCarriage).toWorld(r.placeLocal);
            player.absMoveTo(w.x, w.y, w.z, player.getYRot(), player.getXRot());
            player.connection.resetPosition();
            r.carriage = r.placeCarriage;
        }
    }

    /** Repeats the newest placement after vanilla repeated an older teleport to a slow client. */
    public static void placeAgain(ServerPlayer player) {
        RideState r = ride(player);
        place(player, r.placeCarriage, r.placeLocal, player.getYRot(), player.getXRot());
    }

    public static void rememberForLogin(ServerPlayer player) {
        RideState r = ride(player);
        TrainView t = TrainAccess.get(player.level());
        int carriage = r.awaiting != 0 ? r.placeCarriage : r.carriage;
        Vec3 l = r.awaiting != 0 ? r.placeLocal : localPosition(player);
        CompoundTag data = player.getPersistentData();
        data.remove(SAVED_RIDE);
        if (l != null && t != null) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("carriage", carriage);
            tag.putFloat("yaw", Mth.wrapDegrees(player.getYRot() - t.pose(carriage).yaw));
            tag.putDouble("x", l.x);
            tag.putDouble("y", l.y);
            tag.putDouble("z", l.z);
            data.put(SAVED_RIDE, tag);
        }
    }

    public static void restoreAfterLogin(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (data.contains(SAVED_RIDE)) {
            CompoundTag tag = data.getCompound(SAVED_RIDE);
            TrainView t = TrainAccess.get(player.level());
            int carriage = tag.getInt("carriage");
            if (t != null && carriage < t.carriages()) {
                place(player, carriage, new Vec3(tag.getDouble("x"), tag.getDouble("y") + 0.05, tag.getDouble("z")),
                    Mth.wrapDegrees(t.pose(carriage).yaw + tag.getFloat("yaw")), player.getXRot());
            }
            data.remove(SAVED_RIDE);
        }
    }
}
