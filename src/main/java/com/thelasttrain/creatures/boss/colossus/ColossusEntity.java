package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.combat.HitZones;
import com.thelasttrain.combat.WeaponDamage;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Colossus in the entity world: something to track, draw and shoot at. It decides nothing. On the server {@link Colossus} moves it; on
 * the client it follows the last {@link ColossusPayload} and the client's own train, so it keeps pace without stutter at any speed.
 */
public final class ColossusEntity extends Entity implements HitZones {
    public final ColossusBody body;
    private ColossusState state = new ColossusState();
    @Nullable
    private ColossusBody.Listener listener;
    private boolean removedByController;
    private int zonesAt = -1;
    private List<Zone> zones = List.of();

    public ColossusEntity(EntityType<? extends ColossusEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
        body = new ColossusBody(level);
    }

    public ColossusState state() {
        return state;
    }

    /** Client: who is told about footfalls and blows. */
    public void listen(ColossusBody.Listener l) {
        listener = l;
    }

    @Nullable
    public CarriagePose carriage(int i, float partial) {
        TrainView t = TrainAccess.get(level());
        if (t == null || i < 0 || i >= t.carriages()) {
            return null;
        }
        return partial >= 1 || t.prevS() == t.s() ? t.pose(i)
            : CarriagePose.onRoute(t.route(), t.prevS() + (t.s() - t.prevS()) * partial - TrainView.centreOffset(i));
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        if (!level().isClientSide) {
            return;
        }
        ColossusState server = ClientState.latest;
        if (server == null || server.mode == ColossusState.Mode.GONE) {
            return;
        }
        TrainView t = TrainAccess.get(level());
        double speed = t == null ? 0 : t.speed();
        if (ClientState.advancedAt != level().getGameTime()) {
            ClientState.advancedAt = level().getGameTime();
            server.advance(speed);
        }
        state.advance(speed);
        state.follow(server);
        step(t == null ? null : t.route(), t == null ? 0 : t.s());
    }

    /** Server: the controller has advanced the state. */
    void drive(ColossusState now, @Nullable RailRoute route, double trainS) {
        state = now;
        step(route, trainS);
    }

    private void step(@Nullable RailRoute route, double trainS) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        yRotO = getYRot();
        body.tick(state, route, trainS, listener);
        setPos(body.position(1));
        setYRot(body.yaw(1));
        zonesAt = -1;
    }

    // ------------------------------------------------------------------ being hit

    @Override
    public List<Zone> hitZones() {
        if (zonesAt == tickCount && !zones.isEmpty() && !level().isClientSide) {
            return zones;
        }
        zonesAt = tickCount;
        zones = ColossusZones.of(body.pose(1, this::carriage), state);
        return zones;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(level() instanceof ServerLevel sl) || !(source instanceof WeaponDamage w)) {
            return false;
        }
        return struck(sl, w.zone, amount);
    }

    /** Damage to a zone, already multiplied by the zone's share. Returns whether it felt it. */
    public boolean struck(ServerLevel level, String zone, float amount) {
        WeakPoint point = WeakPoint.of(zone);
        return point != null && Colossus.get(level).strike(point, amount);
    }

    // ------------------------------------------------------------------ what it is not

    @Override
    protected AABB makeBoundingBox() {
        Vec3 p = position();
        return new AABB(p.x - 9, p.y - 1, p.z - 9, p.x + 9, p.y + 17, p.z + 9);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(9, 4, 9);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 384 * 384;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override
    public void lerpMotion(double x, double y, double z) {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    void discardByController() {
        removedByController = true;
        discard();
    }

    /** A mission removes the boss like any other tagged entity; the fight then ends with it. */
    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (reason.shouldDestroy() && !removedByController && level() instanceof ServerLevel sl) {
            Colossus.get(sl).leave();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** The last state the server sent. Kept here because it can arrive before the entity does. */
    public static final class ClientState {
        @Nullable
        public static volatile ColossusState latest;
        private static long advancedAt;

        private ClientState() {}

        public static void accept(ColossusPayload p) {
            latest = p.state();
        }
    }
}
