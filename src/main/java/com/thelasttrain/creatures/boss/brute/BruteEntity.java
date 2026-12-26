package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.HitZones;
import com.thelasttrain.combat.WeaponDamage;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.creatures.boss.BossModule;
import com.thelasttrain.creatures.boss.Harm;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The Brute. It keeps to its arena and only goes for people inside it, so running out through the gate is as good a plan as fighting. Every
 * attack is announced by a pose; a charge no longer aims once the head goes down, the ring of a slam can be jumped, and a charge into a wall
 * leaves it stunned.
 */
public final class BruteEntity extends PathfinderMob implements Enemy, HitZones {
    private static final BruteTuning T = BruteTuning.GET;
    private static final Skeleton S = Skeleton.BRUTE;
    /** Act in the low byte, a counter above it, so that the same act twice in a row is seen as two. */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(BruteEntity.class, EntityDataSerializers.INT);
    /** One bit for each plate still on. */
    private static final EntityDataAccessor<Byte> PLATES = SynchedEntityData.defineId(BruteEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(BruteEntity.class, EntityDataSerializers.BYTE);

    /** Metres per second on normal ground for a movement speed of 1; speed grows with the square of the attribute. */
    private static final double METRES = 43.1;

    private record Part(String zone, int bone, float[] at, float half, @Nullable Plate plate, boolean whileOn) {}

    private static final List<Part> PARTS = List.of(
        plate(Plate.LEFT, 0.62F, 30, 33, 0), plate(Plate.LEFT, 0.62F, 30, 18, 0), plate(Plate.RIGHT, 0.78F, -30, 57, 0),
        plate(Plate.CHEST, 0.62F, 7, 46, -12), plate(Plate.CHEST, 0.62F, -7, 46, -12),
        wound("wound_left", "arm_l2", Plate.LEFT, 0.55F, 23, 28, 2), wound("wound_right", "arm_r1", Plate.RIGHT, 0.65F, -21, 48, 1),
        wound("core", "chest", Plate.CHEST, 0.58F, 0, 46, -9),
        part("head", "head", 0.48F, 2, 55, -13), part("body", "chest", 0.95F, 0, 52, 5), part("body", "chest", 0.6F, 10, 62, 8), part("body", "chest", 0.6F, -10, 62, 8),
        part("body", "abdomen", 0.68F, 0, 35, 2), part("body", "hips", 0.62F, 0, 24, 2), part("body", "arm_l1", 0.45F, 20, 45, 1),
        part("body", "hand_l", 0.4F, 22, 10, 0), part("body", "arm_r2", 0.55F, -23, 27, 1), part("body", "hand_r", 0.7F, -24, 8, 0),
        part("body", "leg_l1", 0.42F, 9, 19, 2), part("body", "leg_l3", 0.42F, 9, 6, 1), part("body", "leg_r1", 0.42F, -9, 19, 2), part("body", "leg_r3", 0.42F, -9, 6, 1));

    private static Part part(String zone, String bone, float half, float... file) {
        return new Part(zone, S.bone(bone), new float[] {-file[0], file[1], file[2]}, half, null, false);
    }

    private static Part plate(Plate p, float half, float... file) {
        return new Part(p.id, p.bone, new float[] {-file[0], file[1], file[2]}, half, p, true);
    }

    private static Part wound(String zone, String bone, Plate p, float half, float... file) {
        return new Part(zone, S.bone(bone), new float[] {-file[0], file[1], file[2]}, half, p, false);
    }

    public final BruteBody body = new BruteBody(this);
    @Nullable
    private BruteBody.Listener listener;
    private int actTicks;
    private int seenAct;

    // server
    private final float[] armour = {1, 1, 1};
    private double whole = 1;
    @Nullable
    private Anchors.Anchor arena;
    private Vec3 home = Vec3.ZERO;
    @Nullable
    private ServerPlayer target;
    private int chargePause = 50;
    private int slamPause = 60;
    private int swipePause;
    /** Ticks left in which it closes in for a swipe instead of slamming from where it stands. */
    private int closing;
    /** Its last blow at close quarters was a slam, so the next one is a swipe. */
    private boolean slammed;
    private int roarPause = 160;
    private Vec3 way = Vec3.ZERO;
    private double run;
    private double pace;
    private int chain;
    private int stun;
    private final Set<UUID> struck = new HashSet<>();
    private final List<Ring> rings = new ArrayList<>();
    private int corpse;
    /** Ticks until it may look for a way again. */
    private int wayPause;
    private boolean wounded;

    private static final class Ring {
        final Vec3 at;
        final double radius;
        final Set<UUID> hit = new HashSet<>();
        int age;

        Ring(Vec3 at, double radius, int age) {
            this.at = at;
            this.radius = radius;
            this.age = age;
        }
    }

    public BruteEntity(EntityType<? extends BruteEntity> type, Level level) {
        super(type, level);
        moveControl = new HeavyMove(this);
        noCulling = true;
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1024).add(Attributes.MOVEMENT_SPEED, Math.sqrt(T.walk().speed() / METRES)).add(Attributes.FOLLOW_RANGE, 128)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.2).add(Attributes.SAFE_FALL_DISTANCE, 40);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, 0).define(PLATES, (byte) 7).define(PHASE, (byte) 1);
    }

    public BruteAct act() {
        return BruteAct.values()[entityData.get(ACT) & 255];
    }

    public int actTicks() {
        return actTicks;
    }

    public boolean has(Plate p) {
        return (entityData.get(PLATES) >> p.ordinal() & 1) != 0;
    }

    /** 1 armoured, 2 angry, 3 desperate. */
    public int phase() {
        return entityData.get(PHASE);
    }

    private void act(BruteAct next) {
        entityData.set(ACT, next.ordinal() | (entityData.get(ACT) >> 8) + 1 << 8);
        actTicks = 0;
        if (next != BruteAct.NONE) {
            getNavigation().stop();
        }
        struck.clear();
    }

    public void listen(BruteBody.Listener l) {
        listener = l;
    }

    /** Called once, before it enters the level. Without an arena it stays within 40 blocks and breaks nothing. */
    void settle(@Nullable Anchors.Anchor arena, Vec3 home, int crew) {
        this.arena = arena;
        this.home = home;
        whole = (1 + T.healthPerPlayer() * (crew - 1)) * ServerSettings.difficulty().health;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.min(1024, T.health() * whole));
        setHealth(getMaxHealth());
    }

    void start() {
        act(BruteAct.ROAR);
    }

    /** One that has lost its armour in an earlier fight. */
    void bare() {
        for (Plate p : Plate.values()) {
            armour[p.ordinal()] = 0;
        }
        entityData.set(PLATES, (byte) 0);
        entityData.set(PHASE, (byte) 2);
    }

    CompoundTag state() {
        CompoundTag t = new CompoundTag();
        t.putFloat("health", getHealth() / getMaxHealth());
        for (Plate p : Plate.values()) {
            t.putFloat(p.id, armour[p.ordinal()]);
        }
        t.putInt("phase", phase());
        t.putDouble("x", getX());
        t.putDouble("y", getY());
        t.putDouble("z", getZ());
        t.putFloat("yaw", getYRot());
        return t;
    }

    void restore(CompoundTag t) {
        setHealth(Math.max(1, t.getFloat("health") * getMaxHealth()));
        byte on = 0;
        for (Plate p : Plate.values()) {
            armour[p.ordinal()] = t.getFloat(p.id);
            on |= (byte) (armour[p.ordinal()] > 0 ? 1 << p.ordinal() : 0);
        }
        entityData.set(PLATES, on);
        entityData.set(PHASE, (byte) t.getInt("phase"));
    }

    /** Jumps to a phase by breaking what the phase before it would have broken. */
    void forcePhase(int phase) {
        if (phase >= 2 && has(Plate.LEFT)) {
            shatter(Plate.LEFT);
        }
        if (phase >= 3) {
            if (has(Plate.RIGHT)) {
                shatter(Plate.RIGHT);
            }
            if (has(Plate.CHEST)) {
                shatter(Plate.CHEST);
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        if (level().isClientSide) {
            step();
            return;
        }
        try {
            step();
        } catch (RuntimeException e) { // the crew must be able to go on, whatever happens to it
            LastTrain.LOG.error("The Brute has failed and leaves", e);
            discard();
        }
    }

    private void step() {
        super.tick();
        int now = entityData.get(ACT);
        if (level().isClientSide) {
            actTicks++;
            if (now != seenAct) {
                seenAct = now;
                actTicks = 0;
            }
        }
        body.tick(act(), actTicks, listener);
    }

    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        yBodyRot = getYRot();
        return animStep;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    /** Turns like something that weighs tons. */
    private static final class HeavyMove extends MoveControl {
        HeavyMove(Mob mob) {
            super(mob);
        }

        @Override
        protected float rotlerp(float from, float to, float most) {
            return super.rotlerp(from, to, T.walk().turn());
        }
    }

    private boolean inside(Vec3 p) {
        return arena == null ? p.distanceToSqr(home) < 1600 : arena.contains(p);
    }

    /** Somebody on the ground inside the arena. People aboard the train and people who are down are left alone. */
    boolean prey(ServerPlayer p) {
        return inside(p.position()) && TrainPhysics.ride(p).carriage < 0;
    }

    @Override
    protected void customServerAiStep() {
        ServerLevel level = (ServerLevel) level();
        actTicks++;
        chargePause--;
        slamPause--;
        swipePause--;
        roarPause--;
        ringTick(level);
        if (target == null || tickCount % 10 == 0 || !target.isAlive() || !prey(target)) {
            choose(level);
        }
        BruteAct act = act();
        if (actTicks >= act.ticks()) {
            act(act == BruteAct.IMPACT ? BruteAct.STUNNED : BruteAct.NONE);
            act = act();
        }
        switch (act) {
            case NONE -> hunt(level);
            case TELEGRAPH -> aim();
            case CHARGE -> charge(level);
            case STUNNED -> {
                hold();
                if (actTicks >= stun) {
                    act(BruteAct.NONE);
                }
            }
            case SLAM -> {
                hold();
                if (actTicks < 10) {
                    face(target, 6);
                } else if (actTicks == act.contactTick()) {
                    slam(level);
                }
            }
            case SWIPE -> {
                hold();
                if (actTicks < 8) {
                    face(target, 9);
                } else if (actTicks == act.contactTick()) {
                    swipe(level);
                }
            }
            default -> hold();
        }
    }

    private void hold() {
        setZza(0);
        setXxa(0);
        setDeltaMovement(0, getDeltaMovement().y, 0);
    }

    private void choose(ServerLevel level) {
        ServerPlayer best = null;
        double least = Double.MAX_VALUE;
        for (ServerPlayer p : Harm.targets(level)) {
            if (prey(p)) {
                // does not dither between two people, and those on its own floor come before those on another
                double d = distanceTo(p) * (p == target ? 0.7 : 1) + 4 * Math.max(0, Math.abs(p.getY() - getY()) - 3);
                if (d < least) {
                    least = d;
                    best = p;
                }
            }
        }
        target = best;
    }

    private void face(@Nullable ServerPlayer p, float most) {
        if (p == null) {
            return;
        }
        Vec3 d = p.position().subtract(position());
        setYRot(Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), most));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
    }

    String where() {
        return Brutes.text(position());
    }

    private float bearing(Vec3 p) {
        Vec3 d = p.subtract(position());
        return Math.abs(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - getYRot()));
    }

    // ------------------------------------------------------------------ deciding

    private void hunt(ServerLevel level) {
        if (arena != null && !inside(position())) { // came in from outside; a charge would end at once here
            walkTo(target == null ? arena.pos() : target.position());
            return;
        }
        if (target == null) {
            prowl(level);
            return;
        }
        getLookControl().setLookAt(target, 12, 20);
        double d = position().subtract(target.position()).horizontalDistance() - 0.8;
        double high = Math.abs(target.getY() - getY());
        if (d < T.swipe().range() && reaches(target) && swipePause <= 0) {
            if (bearing(target.position()) >= T.swipe().arc()) { // turns on the spot: between machines it may have no room to walk round
                getNavigation().stop();
                hold();
                face(target, T.walk().turn());
                return;
            }
            swipePause = (int) (20 * (has(Plate.LEFT) ? T.swipe().pause() : T.swipe().barePause())) + BruteAct.SWIPE.ticks();
            closing = 0;
            slammed = false;
            act(BruteAct.SWIPE);
            return;
        }
        if (closing > 0) {
            closing--;
            walkTo(target.position());
            return;
        }
        if (d < T.slam().range() && slammed && high < 3) {
            closing = (int) (20 * T.swipe().closeIn());
            slammed = false; // if they keep away from it, it slams after all
            return;
        }
        if (d < T.slam().range() && high < 4 && slamPause <= 0) {
            slammed = true;
            slamPause = (int) (20 * T.slam().pause() * (phase() == 3 ? 0.7 : 1)) + BruteAct.SLAM.ticks();
            swipePause = Math.max(swipePause, BruteAct.SLAM.ticks() + (int) (20 * T.swipe().afterSlam()));
            act(BruteAct.SLAM);
            return;
        }
        if (d > T.charge().minRange() && d < T.charge().maxRange() && high < 3 && chargePause <= 0 && runUp(target)) {
            chain = has(Plate.CHEST) ? 1 : T.charge().chain();
            act(BruteAct.TELEGRAPH);
            return;
        }
        walkTo(target.position());
    }

    /** Room for the first steps of a charge. Out of a doorway or its cell it walks first, instead of running into the frame. */
    private boolean runUp(ServerPlayer p) {
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        AABB body = getBoundingBox().inflate(-0.1, -0.7, -0.1).move(0, 0.7, 0);
        for (double f = 1; f <= 4; f++) {
            if (!level().noCollision(this, body.move(to.scale(f)))) {
                return false;
            }
        }
        return true;
    }

    /** Within reach of its arms: from a pit up to a ledge at the height of its head. */
    private boolean reaches(ServerPlayer p) {
        double up = p.getY() - getY();
        return up > -3 && up < 4;
    }

    private void walkTo(Vec3 p) {
        double speed = phase() == 1 ? 1 : Math.sqrt(T.walk().angrySpeed() / T.walk().speed());
        if (--wayPause <= 0) {
            if (!getNavigation().moveTo(p.x, p.y, p.z, speed)) {
                getMoveControl().setWantedPosition(p.x, p.y, p.z, speed);
            }
            // a long way, or none at all, costs a long search, so it is not looked for as often
            Path way = getNavigation().getPath();
            wayPause = way == null || !way.canReach() ? 30 : way.getNodeCount() > 24 ? 20 : 8;
        }
    }

    /** Nobody to fight: it goes as near as it may to whoever is close by, and lets them know. */
    private void prowl(ServerLevel level) {
        ServerPlayer near = null;
        for (ServerPlayer p : Harm.targets(level)) {
            if (distanceTo(p) < 60 && (near == null || distanceTo(p) < distanceTo(near))) {
                near = p;
            }
        }
        if (near == null) {
            if (distanceToSqr(home) > 25) {
                walkTo(home);
            }
            return;
        }
        getLookControl().setLookAt(near, 12, 20);
        Vec3 way = near.position().subtract(position()).multiply(1, 0, 1).normalize();
        if (inside(position().add(way.scale(5))) && distanceTo(near) > 6) {
            walkTo(position().add(way.scale(4)));
        } else {
            getNavigation().stop();
            face(near, 4);
            if (roarPause <= 0) {
                roarPause = 20 * 11;
                act(level.random.nextBoolean() ? BruteAct.ROAR : BruteAct.SLAM);
            }
        }
    }

    // ------------------------------------------------------------------ charging

    private void aim() {
        hold();
        int start = (int) (T.charge().telegraph() * 20);
        if (actTicks < start - T.charge().lock() * 20) {
            face(target, 7);
        }
        if (actTicks >= start - 1) {
            way = Vec3.directionFromRotation(0, getYRot());
            run = 0;
            pace = 0.12;
            act(BruteAct.CHARGE);
        }
    }

    private void charge(ServerLevel level) {
        double full = T.charge().speed() / 20;
        pace = Math.min(full, pace + full / 7);
        if (target != null && run < 14) {
            Vec3 d = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            double angle = Math.toDegrees(Math.atan2(way.x * d.z - way.z * d.x, way.x * d.x + way.z * d.z));
            if (Math.abs(angle) < 40) {
                way = way.yRot((float) -Math.toRadians(Mth.clamp(angle, -T.charge().turn(), T.charge().turn())));
            }
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        setYRot(yaw);
        yBodyRot = yaw;
        setYHeadRot(yaw);
        if (obstacle(level)) {
            return;
        }
        setDeltaMovement(way.x * pace, Math.min(getDeltaMovement().y, 0), way.z * pace);
        run += pace;
        AABB reach = getBoundingBox().inflate(0.35, 0, 0.35).move(way.scale(0.9));
        for (ServerPlayer p : Harm.targets(level)) {
            if (reach.intersects(p.getBoundingBox()) && struck.add(p.getUUID())) {
                Vec3 off = p.position().subtract(position());
                double aside = Math.signum(way.x * off.z - way.z * off.x);
                Vec3 push = way.scale(T.charge().push()).add(new Vec3(-way.z, 0, way.x).scale(aside * 0.35)).add(0, 0.42, 0);
                Harm.hurt(p, this, T.charge().damage(), push);
            }
        }
        Vec3 next = position().add(way.scale(2.5));
        boolean leaves = !inside(next) || drop(level, next);
        if (run > T.charge().length() || leaves || onGround() && horizontalCollision && run > 2 && !blocked(level)) {
            if (horizontalCollision && !leaves) {
                crash(level);
            } else {
                setDeltaMovement(getDeltaMovement().multiply(0.2, 1, 0.2));
                chargeOver(level);
            }
        }
    }

    /** No ground within three blocks below: a quay, a pit, the edge of a roof. */
    private boolean drop(ServerLevel level, Vec3 at) {
        for (double y = getY() + 0.5; y > getY() - 3.6; y--) {
            if (solid(level, BlockPos.containing(at.x, y, at.z))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int getMaxFallDistance() {
        return 3;
    }

    /** Runs out without hitting anything; an angry Brute turns round and comes again. */
    private void chargeOver(ServerLevel level) {
        if (--chain > 0 && target != null) {
            act(BruteAct.TELEGRAPH);
        } else {
            rest(level);
            act(BruteAct.NONE);
        }
    }

    private void rest(ServerLevel level) {
        chargePause = (int) (20 * Mth.lerp(level.random.nextDouble(), T.charge().pauseMin(), T.charge().pauseMax()));
    }

    private boolean blocked(ServerLevel level) {
        return !level.noCollision(this, getBoundingBox().inflate(-0.1, -0.7, -0.1).move(way.scale(0.7)).move(0, 0.7, 0));
    }

    /** A wall, or the train. */
    private void crash(ServerLevel level) {
        rest(level);
        stun = (int) (20 * (has(Plate.RIGHT) ? T.charge().stunned() : T.charge().stunnedBare()));
        setDeltaMovement(way.scale(-0.25).add(0, 0.12, 0));
        Train train = TrainManager.get(level).train();
        if (train != null) {
            for (int c = 0; c < train.carriages(); c++) {
                Vec3 l = train.pose(c).toLocal(position().add(way.scale(1.6)));
                if (Math.abs(l.x) < 2.6 && Math.abs(l.z) < 8.5 && l.y < 4.5) {
                    Harm.train(level, train, c + "/hull", T.charge().trainDamage(), 0.3F, "brute");
                }
            }
        }
        act(BruteAct.IMPACT);
    }

    /** Looks at the blocks right ahead. Runs through anything slender; anything thicker stops it. Returns whether the charge has ended. */
    private boolean obstacle(ServerLevel level) {
        Set<BlockPos> ahead = new LinkedHashSet<>();
        Vec3 side = new Vec3(-way.z, 0, way.x);
        for (double f = 1.1; f <= 1.9 + pace; f += 0.4) {
            for (double w = -1.1; w <= 1.1; w += 0.55) {
                for (double h = 1.4; h <= 3.2; h += 0.9) {
                    BlockPos p = BlockPos.containing(position().add(way.scale(f)).add(side.scale(w)).add(0, h, 0));
                    if (solid(level, p)) {
                        ahead.add(p.immutable());
                    }
                }
            }
        }
        if (ahead.isEmpty()) {
            return false;
        }
        Set<BlockPos> falling = new LinkedHashSet<>();
        for (BlockPos p : ahead) {
            if (!falling.contains(p) && !pillar(level, p, falling)) {
                crash(level);
                return true;
            }
        }
        Vec3 middle = Vec3.ZERO;
        int n = 0;
        for (BlockPos p : falling) {
            BlockState was = level.getBlockState(p);
            if (n++ % 9 == 0) {
                BossModule.debris(level, p.getCenter(), was, way.scale(0.6));
            }
            middle = middle.add(p.getCenter());
            WorldJournal.destroy(level, p, Blocks.AIR.defaultBlockState());
        }
        Brutes.smashed(level, middle.scale(1.0 / n));
        pace *= T.smash().slow();
        return false;
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.isAir() && !s.getCollisionShape(level, p).isEmpty();
    }

    private boolean breakable(ServerLevel level, BlockPos p) {
        float hard = level.getBlockState(p).getDestroySpeed(level, p);
        return hard >= 0 && hard <= T.smash().hardest() && arena != null && arena.journalZone() && arena.contains(p.getCenter());
    }

    /** The connected blocks at one height, or null when there are too many for a pillar or one of them must not break. */
    @Nullable
    private Set<BlockPos> cut(ServerLevel level, BlockPos from) {
        Set<BlockPos> out = new LinkedHashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        out.add(from);
        open.add(from);
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            if (!breakable(level, p)) {
                return null;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = p.relative(d);
                if (!out.contains(q) && solid(level, q)) {
                    if (out.size() >= T.smash().pillar()) {
                        return null;
                    }
                    out.add(q);
                    open.add(q);
                }
            }
        }
        return out;
    }

    private boolean pillar(ServerLevel level, BlockPos at, Set<BlockPos> falling) {
        Set<BlockPos> slice = cut(level, at);
        if (slice == null) {
            return false;
        }
        falling.addAll(slice);
        int feet = Mth.floor(getY() + 0.1);
        for (int step : new int[] {-1, 1}) {
            Set<BlockPos> last = slice;
            for (int y = at.getY() + step; y >= feet && y < feet + T.smash().height(); y += step) {
                BlockPos next = null;
                for (BlockPos p : last) {
                    if (solid(level, p.atY(y))) {
                        next = p.atY(y);
                        break;
                    }
                }
                last = next == null ? null : cut(level, next);
                if (last == null) {
                    break; // the floor above, or the end of it
                }
                falling.addAll(last);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ blows

    private void slam(ServerLevel level) {
        Vec3 at = position().add(Vec3.directionFromRotation(0, getYRot()).scale(2));
        double radius = has(Plate.CHEST) ? T.slam().ringRadius() : T.slam().bareRadius();
        for (ServerPlayer p : Harm.targets(level)) {
            Vec3 d = p.position().subtract(at);
            if (d.horizontalDistance() < T.slam().direct() && Math.abs(d.y) < 2.5) {
                struck.add(p.getUUID());
                Harm.hurt(p, this, T.slam().damage(), d.multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.45, 0));
            }
        }
        rings.add(new Ring(at, radius, 0));
        if (phase() == 3) {
            rings.add(new Ring(at, radius * 0.8, -11));
        }
    }

    /** The ring runs outward along the ground. Whoever is in the air when it passes is not touched. */
    private void ringTick(ServerLevel level) {
        rings.removeIf(r -> {
            r.age++;
            if (r.age < 0) {
                return false;
            }
            if (r.age == 0) {
                Brutes.ring(level, r.at, r.radius);
            }
            double ticks = T.slam().ringSeconds() * 20;
            double outer = r.radius * Math.min(1, (r.age + 1) / ticks);
            double inner = r.radius * Math.max(0, (r.age - 1) / ticks);
            for (ServerPlayer p : Harm.targets(level)) {
                Vec3 d = p.position().subtract(r.at);
                double far = d.horizontalDistance();
                if (far >= inner && far < outer && p.onGround() && Math.abs(d.y) < 1.6 && TrainPhysics.ride(p).carriage < 0 && !struck.contains(p.getUUID())
                    && r.hit.add(p.getUUID())) {
                    Harm.hurt(p, this, T.slam().ringDamage(), d.multiply(1, 0, 1).normalize().scale(0.35).add(0, T.slam().ringLift(), 0));
                }
            }
            return r.age >= ticks;
        });
    }

    private void swipe(ServerLevel level) {
        for (ServerPlayer p : Harm.targets(level)) {
            Vec3 d = p.position().subtract(position());
            if (d.horizontalDistance() < T.swipe().range() + 0.8 && reaches(p) && bearing(p.position()) < T.swipe().arc()) {
                Vec3 right = Vec3.directionFromRotation(0, getYRot() + 90);
                Harm.hurt(p, this, T.swipe().damage(), d.multiply(1, 0, 1).normalize().scale(T.swipe().push()).add(right.scale(0.25)).add(0, 0.3, 0));
            }
        }
    }

    // ------------------------------------------------------------------ being hurt

    @Override
    public List<Zone> hitZones() {
        Pose p = body.pose(1);
        List<Zone> out = new ArrayList<>(PARTS.size());
        for (Part part : PARTS) {
            if (part.plate != null && has(part.plate) != part.whileOn) {
                continue;
            }
            Vector3f m = p.place(part.bone, new Vector3f(part.at));
            float share = part.plate != null && part.whileOn ? 1 : switch (part.zone) {
                case "head" -> T.share().head();
                case "core" -> T.share().core();
                case "wound_left", "wound_right" -> T.share().wound();
                default -> T.share().body();
            };
            out.add(new Zone(part.zone, AABB.ofSize(new Vec3(-m.x / 16, m.y / 16, -m.z / 16), part.half * 2, part.half * 2, part.half * 2), share));
        }
        return out;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isDeadOrDying() || isRemoved()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) {
            return false;
        }
        return source instanceof WeaponDamage w ? struck(source, w.zone, amount) : struck(source, "body", amount * T.share().other());
    }

    /** Damage to a zone, already multiplied by the zone's share. */
    public boolean struck(DamageSource source, String zone, float amount) {
        ServerLevel level = (ServerLevel) level();
        float dealt = act() == BruteAct.STUNNED ? amount * T.share().stunned() : amount;
        Plate plate = Plate.of(zone);
        if (!wounded) {
            wounded = true;
            LastTrain.LOG.info("Brute: first hit, {} for {}, by {} at {}", zone, amount, source.getEntity() == null ? source.getMsgId() : source.getEntity().getScoreboardName(), where());
        }
        if (plate != null && has(plate)) {
            strike(plate, dealt);
            return true;
        }
        setHealth(getHealth() - dealt);
        hurtTime = hurtDuration = 6;
        level.broadcastDamageEvent(this, source);
        if (getHealth() <= 0) {
            die(source);
            return true;
        }
        double left = getHealth() / getMaxHealth();
        raise(left < T.phase3Health() ? 3 : left < T.phase2Health() ? 2 : 1);
        return true;
    }

    private void strike(Plate p, float amount) {
        int i = p.ordinal();
        armour[i] -= (float) (amount / (T.plates().of(p) * whole));
        Brutes.plateHit((ServerLevel) level(), this, p);
        if (armour[i] <= 0) {
            shatter(p);
        }
    }

    private void shatter(Plate p) {
        armour[p.ordinal()] = 0;
        entityData.set(PLATES, (byte) (entityData.get(PLATES) & ~(1 << p.ordinal())));
        LastTrain.LOG.info("Brute: {} breaks at {}", p.id, where());
        if (isDeadOrDying()) {
            return;
        }
        rings.clear();
        act(BruteAct.STAGGER);
        chargePause = Math.max(chargePause, 60);
        raise(p == Plate.CHEST ? 3 : 2);
    }

    /** A new phase starts with a roar, once it is back on its feet. */
    private void raise(int phase) {
        if (phase > phase()) {
            entityData.set(PHASE, (byte) phase);
            LastTrain.LOG.info("Brute: phase {} at {}, health {} of {}", phase, where(), Math.round(getHealth()), Math.round(getMaxHealth()));
            BruteAct now = act();
            if (now == BruteAct.NONE || now == BruteAct.SWIPE || now == BruteAct.TELEGRAPH) {
                act(BruteAct.ROAR);
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide) {
            LastTrain.LOG.info("Brute: dead at {} after {} s", where(), tickCount / 20);
            rings.clear();
            act(BruteAct.DEATH);
            Brutes.get((ServerLevel) level()).died(this);
        }
    }

    @Override
    protected void tickDeath() {
        actTicks += level().isClientSide ? 0 : 1;
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (!level().isClientSide && ++corpse >= T.corpseSeconds() * 20) {
            remove(RemovalReason.KILLED);
        }
    }

    /** Seconds since it fell dead, for the body to sink away at the end. */
    public float sinking(float partial) {
        return act() != BruteAct.DEATH ? 0 : (float) Mth.clamp((actTicks + partial) / 20 - (T.corpseSeconds() - 2.5), 0, 2.5) / 2.5F;
    }

    /** Its voice comes from the acts, not from each hit. */
    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    // ------------------------------------------------------------------ what it is not

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (reason.shouldDestroy() && level() instanceof ServerLevel sl) {
            Brutes.get(sl).removed(this);
        }
    }

    @Override
    public void checkDespawn() {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3, 2, 3);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }
}
