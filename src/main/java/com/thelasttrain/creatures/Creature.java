package com.thelasttrain.creatures;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.creatures.train.Parts;
import com.thelasttrain.creatures.train.PartStrength;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.creatures.train.TrainNav.Node;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainManager;
import com.thelasttrain.train.TrainView;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * What all infected creatures share: senses, orders, timed attacks, and moving on foot, beside, onto, inside and off the train.
 *
 * <p>A creature moves in one of three ways. On its feet it steers with {@link #steer}, on the ground or on a carriage floor alike,
 * because riding is handled by {@link TrainPhysics}. While climbing or leaping it follows a {@link Step} script in carriage space, which
 * cannot miss at any train speed. When it loses its hold it tumbles as a plain body until it comes to rest.
 */
public abstract class Creature extends Monster implements GeoEntity {
    /** How the body is held against the train; decides how it is drawn. */
    public enum Hold { UPRIGHT, LEFT_HULL, RIGHT_HULL, DIVING, TUMBLING }

    /** One stretch of a scripted movement: to {@code local} on {@code carriage} within {@code ticks}, rising by {@code arc} on the way. */
    protected record Step(int carriage, Vec3 local, int ticks, double arc, Hold hold) {}

    private static final EntityDataAccessor<Byte> LOOP = SynchedEntityData.defineId(Creature.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> HOLD = SynchedEntityData.defineId(Creature.class, EntityDataSerializers.BYTE);
    /** Direction of travel across the hull in degrees; 0 is straight up, positive towards the creature's right. */
    private static final EntityDataAccessor<Float> TILT = SynchedEntityData.defineId(Creature.class, EntityDataSerializers.FLOAT);
    /** Low byte: which look. The rest: a seed for small differences between individuals. */
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Creature.class, EntityDataSerializers.INT);

    /** Client: footsteps, dust and other beats of an animation. Set by the client module. */
    public static BiConsumer<Creature, String> clientBeats = (c, beat) -> {};

    private static final Map<String, RawAnimation> LOOPS = new ConcurrentHashMap<>();
    private static final double GRAVITY = 0.08;
    private static final int CORPSE_TICKS = 90;

    private final AnimatableInstanceCache animation = GeckoLibUtil.createInstanceCache(this);
    protected final Pursuit pursuit = new Pursuit(this);
    protected final Passage passage = new Passage(this);

    // Server state.
    private Order order = Order.ROAM;
    private Grade grade = Grade.PLAIN;
    @Nullable
    private ServerPlayer prey;
    private int sinceSensed;
    @Nullable
    private Vec3 heard;
    private int heardFor;
    private boolean asleep;

    private String act = "";
    private Timeline actLine;
    private int actAge;
    private boolean actStill;
    @Nullable
    private Player striking;
    protected int strikeIn;
    private int staggerIn;

    private Vec3 wish = Vec3.ZERO;
    private double pace;
    private int offBalance;
    private int pathIn;
    private int blockedFor;

    private final Deque<Step> script = new ArrayDeque<>();
    private int scriptAge;
    private int fromCarriage;
    private Vec3 from = Vec3.ZERO;
    @Nullable
    private Node landing;
    @Nullable
    private Node held;
    private int holdCarriage = -1;
    private Vec3 holdLocal = Vec3.ZERO;
    private float grip;

    private int tumble = -1;
    private boolean struckGround;

    // Client state.
    private double shownSpeed;
    private float cling;
    private float clingOld;
    private float dive;
    private float diveOld;
    private float spin;
    private float spinOld;
    private float lean;
    private float leanOld;

    protected Creature(EntityType<? extends Creature> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    // ------------------------------------------------------------------ identity

    /** Name of the tuning file, the animation file and the sounds. */
    public abstract String species();

    /** Looping animations by index; the first is the resting pose and the last must be the death. */
    protected abstract List<String> loops();

    /** Which looks exist, for example "hazmat". Empty when there is only one. */
    protected List<String> looks() {
        return List.of();
    }

    protected abstract TrainNav.Body body();

    protected abstract TrainField.Traits traits();

    public Tuning.Values tuning() {
        return Tuning.of(species());
    }

    static AttributeSupplier.Builder attributes() {
        // Placeholders until the entity joins a level; the real values come from its tuning file.
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.05);
    }

    void enlist(String look, Order order, Grade grade) {
        this.order = order;
        this.grade = grade;
        int i = look.isEmpty() ? looks().isEmpty() ? 0 : random.nextInt(looks().size()) : looks().indexOf(look);
        if (i < 0) {
            throw new IllegalArgumentException(species() + " has no look called " + look);
        }
        entityData.set(LOOK, i | random.nextInt(1 << 20) << 8 | (grade.frost() ? 1 << 28 : 0));
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel sl) {
            Tuning.Values t = tuning();
            base(Attributes.MAX_HEALTH, t.get("health") * grade.health() * ServerSettings.difficulty().health);
            base(Attributes.ATTACK_DAMAGE, damage("damage"));
            base(Attributes.KNOCKBACK_RESISTANCE, t.get("knockback_resistance"));
            base(Attributes.MOVEMENT_SPEED, 0.25);
            setHealth(getMaxHealth());
            grip = t.f("grip");
            Population.get(sl).add(this);
        }
    }

    private void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        AttributeInstance i = getAttribute(a);
        if (i != null) {
            i.setBaseValue(v);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (level() instanceof ServerLevel sl) {
            Population.get(sl).remove(this);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOP, (byte) 0);
        b.define(HOLD, (byte) 0);
        b.define(TILT, 0F);
        b.define(LOOK, 0);
    }

    public String look() {
        List<String> all = looks();
        return all.isEmpty() ? "" : all.get((entityData.get(LOOK) & 0xFF) % all.size());
    }

    /** 0..2^20, fixed for life. Clients use it for size, missing pieces and timing. */
    public int seed() {
        return entityData.get(LOOK) >>> 8 & 0xFFFFF;
    }

    /** Covered in frost. */
    public boolean frosted() {
        return (entityData.get(LOOK) & 1 << 28) != 0;
    }

    Grade grade() {
        return grade;
    }

    /** One of its damage numbers, as hard as this creature is. */
    protected float damage(String key) {
        return tuning().f(key) * (float) (grade.damage() * ServerSettings.difficulty().damage);
    }

    public Hold hold() {
        return Hold.values()[entityData.get(HOLD)];
    }

    public float tilt() {
        return entityData.get(TILT);
    }

    public String loop() {
        return loops().get(Mth.clamp(entityData.get(LOOP), 0, loops().size() - 1));
    }

    protected void setLoop(String name) {
        int i = loops().indexOf(name);
        if (i < 0) {
            throw new IllegalArgumentException(species() + " has no loop " + name);
        }
        entityData.set(LOOP, (byte) i);
    }

    protected ServerLevel server() {
        return (ServerLevel) level();
    }

    protected Population population() {
        return Population.get(server());
    }

    @Nullable
    protected Train train() {
        return TrainManager.get(server()).train();
    }

    public Order order() {
        return order;
    }

    public void setOrder(Order order) {
        this.order = order;
    }

    // ------------------------------------------------------------------ senses

    @Nullable
    public ServerPlayer prey() {
        return prey;
    }

    protected void setPrey(@Nullable ServerPlayer p) {
        prey = p;
        sinceSensed = 0;
    }

    /** True for creatures sent after the players, which know where they are. Others must see or hear them. */
    protected boolean informed() {
        return switch (order.kind()) {
            case PLAYER, TRAIN, PART, ROOF -> true;
            default -> false;
        };
    }

    protected void lookForPrey() {
        double sight = tuning().get("sight");
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer p : server().players()) {
            if (!Senses.isPrey(p)) {
                continue;
            }
            double d = distanceTo(p);
            boolean known = informed() ? d < sight * 3 : d < sight && notices(p, d);
            double score = d - (p == prey ? 5 : 0);
            if (known && score < bestScore) {
                bestScore = score;
                best = p;
            }
        }
        if (best != null) {
            boolean fresh = prey == null;
            prey = best;
            sinceSensed = 0;
            if (fresh) {
                onNotice(best);
            }
        } else if (prey != null && (!Senses.isPrey(prey) || (sinceSensed += 10) > tuning().ticks("memory_s"))) {
            prey = null;
        }
    }

    /** Whether an uninformed creature becomes aware of a player it could see. */
    protected boolean notices(ServerPlayer p, double distance) {
        double range = p.isCrouching() ? tuning().get("sight") * 0.45 : tuning().get("sight");
        return distance < 3 || distance < range && Senses.clear(server(), this, getEyePosition(), p.getEyePosition());
    }

    protected void onNotice(ServerPlayer p) {}

    /** Something made a noise within earshot. */
    void hear(Vec3 at, float loudness) {
        if (order.is(Order.Kind.WATCH) || order.is(Order.Kind.GLIMPSE)) {
            return;
        }
        heard = at;
        heardFor = tuning().ticks("memory_s");
        onNoise(at, loudness);
    }

    protected void onNoise(Vec3 at, float loudness) {}

    @Nullable
    protected Vec3 heard() {
        return heard;
    }

    protected void forgetNoise() {
        heard = null;
    }

    // ------------------------------------------------------------------ actions

    /** Starts a one-off animation. Its beats arrive in {@link #onBeat}. While {@code still}, the creature does not walk. */
    protected void perform(String clip, boolean still) {
        act = clip;
        actLine = Timeline.of(species(), clip);
        actAge = 0;
        actStill = still;
        triggerAnim("act", clip);
    }

    protected boolean performing() {
        return !act.isEmpty();
    }

    protected boolean performing(String clip) {
        return act.equals(clip);
    }

    protected void stopAct() {
        if (!act.isEmpty()) {
            stopTriggeredAnim("act", act);
        }
        act = "";
        striking = null;
    }

    private void advanceAct() {
        if (act.isEmpty()) {
            return;
        }
        String clip = act;
        for (Timeline.Beat b : actLine.beats()) {
            if (b.tick() == actAge && act.equals(clip)) {
                onBeat(clip, b.name());
            }
        }
        if (act.equals(clip) && ++actAge > actLine.ticks()) {
            act = "";
            striking = null;
            onActDone(clip);
        }
    }

    protected void onBeat(String clip, String beat) {
        if (beat.equals("hit") && striking != null) {
            land(striking, tuning().get("reach") + 0.5, damage("damage"));
        } else if (beat.equals("bash")) {
            landBash();
        }
    }

    protected void onActDone(String clip) {}

    @Nullable
    Player striking() {
        return striking;
    }

    /** Begins a blow if it is this creature's turn. The blow lands on the animation's "hit" beat, and only if the player is still there. */
    protected boolean strike(String clip, ServerPlayer target) {
        if (performing() || strikeIn > 0 || !population().mayStrike(target, this)) {
            return false;
        }
        perform(clip, true);
        striking = target;
        strikeIn = (int) (tuning().ticks("attack_pause_s") * grade.pause()) + actLine.ticks() + random.nextInt(10);
        say("attack", 1);
        return true;
    }

    protected boolean inReach(LivingEntity target, double reach) {
        double dy = target.getY() - getY();
        double d = position().subtract(target.position()).horizontalDistance() - target.getBbWidth() / 2;
        return d < reach && dy < getBbHeight() + 0.3 && dy > -target.getBbHeight() - 0.2
            && Senses.reachable(server(), middle(), target.position().add(0, target.getBbHeight() * 0.6, 0));
    }

    protected Vec3 middle() {
        return position().add(0, getBbHeight() * 0.7, 0);
    }

    protected boolean land(Player target, double reach, float damage) {
        Vec3 d = target.position().subtract(position());
        boolean facing = d.horizontalDistance() < 0.8 || Math.abs(Mth.wrapDegrees(yawOf(d) - getYRot())) < 75;
        if (target instanceof ServerPlayer p && Senses.isPrey(p) && facing && inReach(target, reach)) {
            return target.hurt(damageSources().mobAttack(this), damage);
        }
        return false;
    }

    // ------------------------------------------------------------------ thinking

    protected abstract void think();

    @Override
    protected void customServerAiStep() {
        wish = Vec3.ZERO;
        pace = 0;
        Train line = train();
        double speedBefore = lastTrainSpeed;
        lastTrainSpeed = line == null ? 0 : line.speed();
        jolt = Math.abs(lastTrainSpeed - speedBefore);
        if (tumble >= 0) {
            tickTumble();
            return;
        }
        int beat = tickCount + getId();
        if (beat % 20 == 0) {
            double range = Population.limits().get("activation_distance");
            asleep = server().getNearestPlayer(getX(), getY(), getZ(), range, false) == null;
        }
        advanceAct();
        if (asleep && script.isEmpty() && held == null) {
            getNavigation().stop();
            setLoop(restingLoop());
            return;
        }
        strikeIn = Math.max(0, strikeIn - 1);
        staggerIn = Math.max(0, staggerIn - 1);
        pathIn = Math.max(0, pathIn - 1);
        if (heardFor > 0 && --heardFor == 0) {
            heard = null;
        }
        if (beat % 10 == 0) {
            lookForPrey();
        }
        if (beat % 4 == 0) {
            meetLocomotive();
        }
        if (pinned() && !tickGrip()) {
            return;
        }
        if (script.isEmpty()) {
            if (performing() && actStill) {
                getNavigation().stop();
                if (striking != null && held == null) {
                    face(striking.position().subtract(position()), 12);
                }
            } else {
                if (line != null && order.is(Order.Kind.ROOF) && carriage() < 0) {
                    dropOnto(line); // keeps to its perch even when it knows where the players are
                } else {
                    think();
                }
            }
        }
        if (tumble < 0) {
            setLoop(chooseLoop());
        }
    }

    protected String restingLoop() {
        return loops().getFirst();
    }

    /** The loop for what the creature is doing now. */
    protected abstract String chooseLoop();

    /** Speed the creature is trying to reach, in blocks per second. */
    protected double effort() {
        return (getNavigation().isDone() ? wish.horizontalDistance() : pace) * 20;
    }

    // ------------------------------------------------------------------ moving on foot

    /** Moves in this world direction this tick; the length is the speed in blocks per tick, relative to the train when aboard. */
    protected void steer(Vec3 velocity) {
        getNavigation().stop();
        wish = velocity.add(elbowRoom().scale(velocity.horizontalDistance() * 0.6));
        if (velocity.horizontalDistanceSqr() > 1.0E-4) {
            face(velocity, 22);
        }
    }

    /** Pushes neighbours apart so that a crowd does not move as one body. */
    private Vec3 elbowRoom() {
        double x = 0;
        double z = 0;
        for (Creature c : population().creatures()) {
            double dx = getX() - c.getX();
            double dz = getZ() - c.getZ();
            double d2 = dx * dx + dz * dz;
            if (c != this && d2 < 2.6 && d2 > 1.0E-4 && Math.abs(c.getY() - getY()) < 2 && c.isAlive()) {
                double k = 1 / d2 * 0.4;
                x += dx * k;
                z += dz * k;
            }
        }
        double l = Math.sqrt(x * x + z * z);
        return l > 1 ? new Vec3(x / l, 0, z / l) : new Vec3(x, 0, z);
    }

    /** Walks over natural ground to a world position: straight when the way is open, by path otherwise. */
    protected void walkTo(Vec3 goal, double speed) {
        Vec3 d = goal.subtract(position());
        double flat = d.horizontalDistance();
        if (flat < 0.15) {
            return;
        }
        if (!getNavigation().isDone()) {
            pace = speed;
            if (pathIn == 0) {
                pathIn = 15 + random.nextInt(10);
                if (openGround(goal)) {
                    getNavigation().stop();
                } else {
                    getNavigation().moveTo(goal.x, goal.y, goal.z, 1);
                }
            }
            return;
        }
        if (pathIn == 0 && !openGround(goal)) {
            pathIn = 15 + random.nextInt(10);
            if (getNavigation().moveTo(goal.x, goal.y, goal.z, 1)) {
                pace = speed;
                return;
            }
        }
        steer(new Vec3(d.x, 0, d.z).scale(Math.min(speed, flat) / flat));
        blockedFor = horizontalCollision ? blockedFor + 1 : 0;
        if (blockedFor > 4 && onGround()) {
            jumpFromGround();
            blockedFor = 0;
        }
    }

    /** True when nothing stands in the way at knee and chest height and there is ground ahead. */
    private boolean openGround(Vec3 goal) {
        Vec3 d = goal.subtract(position());
        double l = d.horizontalDistance();
        if (Math.abs(d.y) > 1.5 + l * 0.5) {
            return false;
        }
        Vec3 to = l > 14 ? position().add(d.scale(14 / l)) : goal;
        Vec3 knee = new Vec3(0, 1.2, 0);
        if (level().clip(new net.minecraft.world.level.ClipContext(position().add(knee), to.add(knee),
            net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType()
            != net.minecraft.world.phys.HitResult.Type.MISS) {
            return false;
        }
        for (double at = 1.5; at < Math.min(l, 6); at += 1.5) {
            Vec3 p = position().add(d.x / l * at, d.y / l * at, d.z / l * at);
            BlockPos b = BlockPos.containing(p.x, p.y + 0.5, p.z);
            boolean ground = false;
            for (int i = 0; i < 4 && !ground; i++) {
                ground = !level().getBlockState(b.below(i)).getCollisionShape(level(), b.below(i)).isEmpty();
            }
            if (!ground) {
                return false;
            }
        }
        return true;
    }

    protected static float yawOf(Vec3 d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    protected void face(Vec3 direction, float most) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            return;
        }
        float yaw = Mth.approachDegrees(getYRot(), yawOf(direction), most);
        setYRot(yaw);
        setYBodyRot(yaw);
    }

    @Override
    public void travel(Vec3 input) {
        if (level().isClientSide) {
            super.travel(input);
            return;
        }
        if (pinned()) {
            followScript();
            return;
        }
        if (isInWater()) {
            super.travel(input);
            return;
        }
        Vec3 v = getDeltaMovement();
        Vec3 want = wish;
        if (!getNavigation().isDone() && zza != 0 && isAlive() && tumble < 0) {
            want = Vec3.directionFromRotation(0, getYRot()).scale(pace);
        }
        double hold = tumble >= 0 || isDeadOrDying() ? onGround() ? 0.09 : 0.01 : offBalance > 0 ? 0.05 : onGround() ? 0.34 : 0.05;
        if (offBalance > 0) {
            offBalance--;
        }
        setDeltaMovement(v.x + (want.x - v.x) * hold, (v.y - GRAVITY) * 0.98, v.z + (want.z - v.z) * hold);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround() && getDeltaMovement().y < 0) {
            setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
        }
    }

    @Override
    public float maxUpStep() {
        return trainSpace() != null ? 0.6F : super.maxUpStep();
    }

    @Override
    public void knockback(double strength, double x, double z) {
        super.knockback(strength, x, z);
        offBalance = 5;
    }

    // ------------------------------------------------------------------ on the train

    /** Carriage this creature stands on or clings to, or -1. */
    public int carriage() {
        return pinned() ? holdCarriage : TrainPhysics.ride(this).carriage;
    }

    /** Position in the carriage's own space, or null when not on the train. */
    @Nullable
    public Vec3 trainSpace() {
        if (pinned()) {
            return holdLocal;
        }
        return TrainPhysics.localPosition(this);
    }

    /** True while a script or a hold decides the position instead of physics. */
    protected boolean pinned() {
        return held != null || !script.isEmpty();
    }

    /** Where it hangs outside the train, or null. */
    @Nullable
    protected Node held() {
        return held;
    }

    protected boolean scripted() {
        return !script.isEmpty();
    }

    /**
     * Follows the steps and ends at {@code end}: holding on when that is outside, standing otherwise.
     *
     * @param fromGround the start stays where it is in the world instead of moving with the train
     */
    protected void runScript(List<Step> steps, Node end, boolean fromGround) {
        TrainView t = train();
        getNavigation().stop();
        if (!pinned()) {
            grip = tuning().f("grip"); // a fresh hold, also after an earlier fall
        }
        if (fromGround) {
            fromCarriage = -1;
            from = position();
        } else {
            fromCarriage = steps.getFirst().carriage();
            from = pinned() && holdCarriage == fromCarriage ? holdLocal : t.pose(fromCarriage).toLocal(position());
        }
        held = null;
        script.clear();
        script.addAll(steps);
        scriptAge = 0;
        landing = end;
        holdCarriage = steps.getFirst().carriage();
        holdLocal = t.pose(holdCarriage).toLocal(position());
        if (!end.area.outside()) {
            population().release(this);
        }
        setOnGround(false);
        resetFallDistance();
    }

    private void followScript() {
        TrainView t = TrainAccess.get(level());
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        if (t == null) {
            letGo();
            return;
        }
        Step s = script.peek();
        if (s == null) {
            setPos(t.pose(holdCarriage).toWorld(holdLocal));
            setHold(held.side() > 0 ? Hold.LEFT_HULL : Hold.RIGHT_HULL);
            faceHull(t, held.side(), 20);
            return;
        }
        scriptAge++;
        double f = (double) scriptAge / s.ticks();
        CarriagePose to = t.pose(s.carriage());
        Vec3 a = fromCarriage < 0 ? from : t.pose(fromCarriage).toWorld(from);
        Vec3 b = to.toWorld(s.local());
        Vec3 before = position();
        Vec3 p = a.lerp(b, f).add(0, s.arc() * 4 * f * (1 - f), 0);
        setPos(p);
        holdCarriage = s.carriage();
        holdLocal = to.toLocal(p);
        setHold(s.hold());
        if (s.hold() == Hold.LEFT_HULL || s.hold() == Hold.RIGHT_HULL) {
            int side = s.hold() == Hold.LEFT_HULL ? 1 : -1;
            faceHull(t, side, 30);
            Vec3 d = to.dirToLocal(b.subtract(a));
            if (Math.abs(d.y) + Math.abs(d.z) > 0.2) {
                entityData.set(TILT, (float) Math.toDegrees(Math.atan2(d.z * side, d.y)));
            }
        } else {
            entityData.set(TILT, 0F);
            Vec3 d = b.subtract(fromCarriage < 0 ? before : a);
            if (d.horizontalDistance() > 0.2) {
                face(d, 40);
            }
        }
        if (scriptAge >= s.ticks()) {
            script.poll();
            scriptAge = 0;
            fromCarriage = s.carriage();
            from = s.local();
            if (script.isEmpty()) {
                arrive();
            }
        }
    }

    private void arrive() {
        Node end = landing;
        landing = null;
        if (end != null && end.area.outside()) {
            held = end;
            entityData.set(TILT, 0F);
            onHold(end);
        } else {
            held = null;
            TrainPhysics.ride(this).carriage = holdCarriage;
            setOnGround(true);
            setHold(Hold.UPRIGHT);
            grip = tuning().f("grip");
            onAboard();
        }
    }

    /** Reached a hold outside the train. */
    protected void onHold(Node at) {}

    /** Stands inside or on top of the train after climbing or leaping. */
    protected void onAboard() {}

    private void faceHull(TrainView t, int side, float most) {
        face(t.pose(holdCarriage).dirToWorld(-side, 0, 0), most);
    }

    private void setHold(Hold h) {
        entityData.set(HOLD, (byte) h.ordinal());
    }

    /** Runs after every entity has ticked: riding only covers places inside the train, so a creature outside renews its own seat. */
    void keepHold() {
        TrainView t = TrainAccess.get(level());
        if (pinned() && t != null) {
            TrainPhysics.ride(this).carriage = holdCarriage;
            setPos(t.pose(holdCarriage).toWorld(holdLocal));
        }
    }

    private boolean tickGrip() {
        Train t = train();
        if (t == null) {
            letGo();
            return false;
        }
        boolean outside = Math.abs(holdLocal.x) > 2.4 || holdLocal.y > TrainNav.ROOF - 0.2;
        if (outside && jolt > 0.006) {
            grip -= (float) (jolt * 40);
        } else {
            grip = Math.min(tuning().f("grip"), grip + 0.02F);
        }
        if (grip <= 0) {
            fallOff(1);
            return false;
        }
        return true;
    }

    /** Followed all the time, not only while holding on: a creature that has just grabbed a fast train has not been jolted. */
    private double lastTrainSpeed;
    private double jolt;

    /** Loosens the creature's hold on the train. It falls when nothing is left. */
    public void shake(float strength) {
        if (pinned()) {
            grip -= strength;
        }
    }

    private void letGo() {
        script.clear();
        held = null;
        landing = null;
        setHold(Hold.UPRIGHT);
        TrainPhysics.ride(this).carriage = -1;
        population().release(this);
    }

    /** Loses its hold: keeps the train's speed, is thrown clear of the hull and tumbles beside the track. */
    protected void fallOff(double force) {
        Train t = train();
        int c = carriage();
        Vec3 l = trainSpace();
        stopAct();
        letGo();
        if (t != null && c >= 0 && l != null) {
            CarriagePose pose = t.pose(c);
            double side = Math.abs(l.x) < 0.3 ? random.nextBoolean() ? 1 : -1 : Math.signum(l.x);
            Vec3 push = pose.dirToWorld(side * (0.16 + random.nextDouble() * 0.08) * force, 0.1 + random.nextDouble() * 0.08, -0.04);
            setDeltaMovement(t.velocity(c).add(push));
        }
        beginTumble();
        say("hurt", 1);
    }

    private void beginTumble() {
        tumble = 0;
        struckGround = false;
        setHold(Hold.TUMBLING);
        setLoop(restingLoop());
        hasImpulse = true;
    }

    private void tickTumble() {
        tumble++;
        double v = getDeltaMovement().horizontalDistance();
        if (onGround() && !struckGround) {
            struckGround = true;
            LTSounds.play(server(), "infected.step", position(), SoundSource.HOSTILE, 1.2F, 0.6F);
            float harm = (float) Math.max(0, (v - 0.12) * tuning().get("fall_harm"));
            if (harm > 0) {
                hurt(damageSources().fall(), harm);
            }
        }
        if (isAlive() && (tumble > 12 && onGround() && v < 0.05 || tumble > 120)) {
            tumble = -1;
            setHold(Hold.UPRIGHT);
            pursuit.reset();
            if (hasClip("stagger")) {
                perform("stagger", true);
            }
        }
    }

    public boolean tumbling() {
        return tumble >= 0;
    }

    /** The locomotive does not stop for anybody on the line. */
    private void meetLocomotive() {
        Train t = train();
        if (t == null || t.speed() < 0.08 || pinned() || carriage() >= 0) {
            return;
        }
        Vec3 l = t.pose(0).toLocal(position());
        if (Math.abs(l.x) < 2.6 && l.z > 7 && l.z < 9.6 + t.speed() * 4 && l.y > -2 && l.y < 3) {
            double side = l.x >= 0 ? 1 : -1;
            setDeltaMovement(t.velocity(0).scale(1.15).add(t.pose(0).dirToWorld(side * 0.32, 0.34, 0)));
            LTSounds.playOnTrain(server(), "train.hull_hit_heavy", 0, new Vec3(l.x, 1, 8), 1, 1);
            hurt(damageSources().flyIntoWall(), (float) (t.speed() * 110));
            beginTumble();
        }
    }

    // ------------------------------------------------------------------ hunting on, beside and off the train

    /** Goes after a player wherever both of them are. Does not attack. */
    protected void hunt(ServerPlayer target) {
        Train t = train();
        int mine = carriage();
        int theirs = t == null ? -1 : TrainPhysics.ride(target).carriage;
        if (theirs < 0) {
            if (mine >= 0) {
                passage.leave(t, target.position());
            } else {
                approach(target);
            }
            return;
        }
        Node goal = TrainNav.get(body()).at(theirs, t.pose(theirs).toLocal(target.position()));
        if (goal != null) {
            seek(t, target, goal, target);
        }
    }

    /** Gets to a place on the train from wherever the creature is. */
    protected void seek(Train t, Object key, Node goal, @Nullable ServerPlayer target) {
        TrainField f = population().field(t, key, goal, body(), traits());
        if (f == null) {
            return;
        }
        if (carriage() >= 0) {
            passage.follow(t, f, target);
        } else {
            pursuit.tick(t, f);
        }
    }

    /** A leap towards or along the train is about to start. */
    protected void onLeapAboard() {}

    /** Lets go on purpose and drops to the ground beside the train. */
    void hopDown() {
        Train t = train();
        int c = carriage();
        double side = Math.signum(holdLocal.x);
        letGo();
        if (t != null) {
            setDeltaMovement(t.velocity(c).add(t.pose(c).dirToWorld(side * 0.2, 0.1, 0)));
        }
        offBalance = 4;
    }

    /** The animation for beating on a door or window. */
    protected abstract String bashClip(String part);

    /** What to do about the train when no player is known: board it, break the ordered part, or drop onto it. */
    protected boolean minding() {
        Train t = train();
        if (t == null) {
            return false;
        }
        if (order.is(Order.Kind.ROOF)) {
            dropOnto(t);
            return true;
        }
        if (carriage() < 0 && !order.is(Order.Kind.TRAIN) && !order.is(Order.Kind.PART)) {
            return false;
        }
        TrainNav nav = TrainNav.get(body());
        Node goal = nav.at(2, new Vec3(0, TrainNav.FLOOR, 0));
        if (order.is(Order.Kind.PART) && !Parts.open(t, order.part())) {
            Vec3 at = Parts.centre(order.part());
            goal = nav.at(Parts.carriage(order.part()), new Vec3(Math.signum(at.x) * 1.5, TrainNav.FLOOR, at.z));
        }
        if (goal != null) {
            seek(t, goal, goal, null);
        }
        return true;
    }

    /** Waits above the line and lets itself fall onto a roof as it comes by. */
    private void dropOnto(Train t) {
        double s = t.route().nearest(position(), t.s(), 200);
        if (s < t.s() - t.carriages() * 17) {
            order = new Order(Order.Kind.TRAIN, ""); // missed it
            return;
        }
        Vec3 rail = t.route().position(s);
        face(rail.subtract(position()), 10);
        double far = position().distanceTo(rail); // the gantries of the map are up to 16 high and 14 to the side
        if (far > 21) {
            return;
        }
        int fall = Mth.clamp((int) Math.round(far), 12, 21);
        TrainNav nav = TrainNav.get(body());
        for (int c = 1; c < t.carriages(); c++) {
            double z = s - (t.s() + t.speed() * fall - TrainView.centreOffset(c));
            if (Math.abs(z) < 6) {
                Node roof = nav.at(c, new Vec3(random.nextInt(5) * 0.5 - 1, TrainNav.ROOF, z));
                if (roof != null && roof.area == TrainNav.Area.ROOF) {
                    order = new Order(Order.Kind.TRAIN, "");
                    onLeapAboard();
                    runScript(List.of(new Step(c, roof.local, fall, 0.9, Hold.UPRIGHT)), roof, true);
                    return;
                }
            }
        }
    }

    /** Top speed beside the train. They find a little more when it is faster than they are, up to {@code chase_top}. */
    double chaseSpeed(Train t) {
        return Math.max(tuning().speed("chase"), Math.min(t.speed() * 1.25, tuning().speed("chase_top")));
    }

    private double closest = Double.MAX_VALUE;
    private int noCloser;

    /** Asked once a second: sent after somebody on foot, but not getting any closer, for example because of a cliff or a wall. */
    boolean stranded() {
        Train t = train();
        if (prey == null || !informed() || order.is(Order.Kind.ROOF) || !isAlive() || pinned() || carriage() >= 0 || tumble >= 0
            || t != null && TrainPhysics.ride(prey).carriage >= 0 && (t.speed() > 0.05 || beside(t))) {
            closest = Double.MAX_VALUE;
            noCloser = 0;
            return false;
        }
        double d = distanceTo(prey);
        if (d < 10 || d < closest - 2.5) {
            closest = d;
            noCloser = 0;
            return false;
        }
        return ++noCloser >= Population.limits().count("stranded_s");
    }

    /** Close enough to the train to be working on a way in. */
    private boolean beside(Train t) {
        for (int c = 0; c < t.carriages(); c++) {
            Vec3 l = t.pose(c).toLocal(position());
            if (Math.abs(l.x) < 8 && Math.abs(l.z) < 12 && Math.abs(l.y) < 4) {
                return true;
            }
        }
        return false;
    }

    /** Whether there is a way on foot from where it stands to the player. */
    boolean canWalkTo(ServerPlayer p) {
        if (openGround(p.position()) && distanceTo(p) < 14) {
            return true;
        }
        getNavigation().stop(); // or it would hand out the old way again
        net.minecraft.world.level.pathfinder.Path way = getNavigation().createPath(p.blockPosition(), 3);
        return way != null && way.canReach();
    }

    /** Starts again from another place. */
    void restart() {
        closest = Double.MAX_VALUE;
        noCloser = 0;
        pathIn = 0;
        getNavigation().stop();
        pursuit.reset();
    }

    /** On open ground: how this species closes in. */
    protected void approach(ServerPlayer target) {
        walkTo(target.position(), tuning().speed("run"));
    }

    /** A blow against a closed door or window, on the "hit" beat of {@code clip}. */
    protected void bash(String part, String clip) {
        if (!performing() && strikeIn == 0) {
            bashing = part;
            perform(clip, true);
            strikeIn = actLine.ticks() + 4 + random.nextInt(12);
        }
    }

    private String bashing = "";

    /** Called on the beat when a blow lands on a door or window. */
    protected void landBash() {
        Train t = train();
        if (t != null && !bashing.isEmpty()) {
            float amount = tuning().f(Parts.window(bashing) ? "window_damage" : "door_damage") * (float) grade.bash();
            PartStrength.strike(server(), t, bashing, amount, species());
        }
    }

    // ------------------------------------------------------------------ being hurt, dying

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && isAlive() && tumble < 0) {
            if (source.getEntity() instanceof ServerPlayer p && Senses.isPrey(p) && !order.is(Order.Kind.WATCH)) {
                setPrey(p);
            }
            if (pinned()) {
                shake(amount);
                if (grip <= 0) {
                    fallOff(1.2);
                }
            } else if (staggerIn == 0 && hasClip("stagger") && amount >= tuning().get("stagger_at")) {
                stopAct();
                perform("stagger", true);
                staggerIn = 40;
            }
        }
        return hit;
    }

    protected boolean hasClip(String clip) {
        return Timeline.all(species()).containsKey(clip);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) {
            return;
        }
        stopAct();
        Vec3 l = trainSpace();
        boolean outside = l != null && (pinned() && Math.abs(l.x) > 2.2 || l.y > TrainNav.ROOF - 0.4);
        if (outside || pinned()) {
            boolean onRoof = l.y > TrainNav.ROOF - 0.4 && Math.abs(l.x) < 2.4;
            if (onRoof) {
                rollOffRoof(l);
            } else {
                fallOff(1.2);
            }
        }
        setLoop(loops().getLast());
        population().release(this);
    }

    /** A body on the roof slides sideways and goes over the edge. */
    private void rollOffRoof(Vec3 l) {
        int c = carriage();
        letGo();
        TrainPhysics.ride(this).carriage = c;
        double side = l.x == 0 ? 1 : Math.signum(l.x);
        setDeltaMovement(TrainAccess.get(level()).pose(c).dirToWorld(side * 0.3, 0.16, -0.12));
        beginTumble();
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (!level().isClientSide && tumble >= 0) {
            tickTumble();
            if (onGround() && getDeltaMovement().horizontalDistance() < 0.05) {
                setHold(Hold.UPRIGHT);
            }
        }
        if (deathTime >= CORPSE_TICKS && !level().isClientSide && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    /** 0 while the body lies there, rising to 1 as it fades. */
    public float decay(float partial) {
        return Mth.clamp((deathTime + partial - (CORPSE_TICKS - 22)) / 20F, 0, 1);
    }

    // ------------------------------------------------------------------ sound

    /** Plays one of the species' sounds, moving with the train when aboard. */
    protected void say(String what, float volume) {
        if (level().isClientSide) {
            return; // the server decides what is heard
        }
        String id = species() + "." + what;
        float pitch = 0.92F + random.nextFloat() * 0.16F;
        Vec3 l = trainSpace();
        if (l != null) {
            LTSounds.playOnTrain(server(), id, carriage(), l.add(0, 1, 0), volume, pitch);
        } else {
            LTSounds.play(server(), id, getEyePosition(), SoundSource.HOSTILE, volume, pitch);
        }
    }

    /** Vanilla calls this on both sides. */
    @Override
    public void playAmbientSound() {
        if (!level().isClientSide && isAlive() && tumble < 0 && !asleep) {
            say("idle", 0.8F);
        }
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        if (LTSounds.exists(species() + ".hurt")) {
            say("hurt", 1);
        }
    }

    @Override
    protected SoundEvent getDeathSound() {
        return LTSounds.get(species() + ".death");
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {} // footfalls come from the animation

    // ------------------------------------------------------------------ housekeeping

    @Override
    public boolean isPushable() {
        return super.isPushable() && !pinned();
    }

    @Override
    public boolean onClimbable() {
        return false; // climbing is scripted
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return tumble < 0 && super.causeFallDamage(distance - 3, multiplier * 0.5F, source);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false; // chapters send their waves again
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = Mth.approachDegrees(yBodyRot, getYRot(), 30);
            }
        };
    }

    // ------------------------------------------------------------------ animation

    @Override
    public void tick() {
        if (!level().isClientSide) {
            try {
                super.tick();
            } catch (RuntimeException e) {
                // One broken creature must not end the journey for everybody.
                LastTrain.LOG.error("Removed {} at {} after an error in its tick", this, position(), e);
                discard();
            }
            return;
        }
        super.tick();
        // Riders are moved to their old place in the carriage first, so this is speed relative to the train.
        double dx = getX() - xo;
        double dy = getY() - yo;
        double dz = getZ() - zo;
        shownSpeed += (Math.sqrt(dx * dx + dy * dy + dz * dz) * 20 - shownSpeed) * 0.35;
        tickPosture();
    }

    private void tickPosture() {
        Hold h = hold();
        clingOld = cling;
        diveOld = dive;
        spinOld = spin;
        leanOld = lean;
        boolean hull = h == Hold.LEFT_HULL || h == Hold.RIGHT_HULL;
        cling = Mth.approach(cling, hull ? 1 : 0, 0.2F);
        dive = Mth.approach(dive, h == Hold.DIVING ? 1 : 0, 0.22F);
        lean += Mth.degreesDifference(lean, hull ? tilt() : 0) * 0.3F;
        if (h == Hold.TUMBLING && !onGround()) {
            spin += 24 + (getId() & 7);
        } else if (spin > 0) {
            float full = Mth.ceil(spin / 360) * 360;
            spin = Math.min(full, spin + 34);
            if (spin == full) {
                spin -= full;
                spinOld -= full;
            }
        }
    }

    /** Client: 0 standing, 1 flat against the side of a carriage. */
    public float cling(float partial) {
        return Mth.lerp(partial, clingOld, cling);
    }

    /** Client: 0 upright, 1 stretched out head first. */
    public float dive(float partial) {
        return Mth.lerp(partial, diveOld, dive);
    }

    /** Client: degrees turned while falling head over heels. */
    public float spin(float partial) {
        return Mth.lerp(partial, spinOld, spin);
    }

    /** Client: direction of travel on the hull, see {@link #tilt}. */
    public float lean(float partial) {
        return Mth.lerp(partial, leanOld, lean);
    }

    /** Client: blocks per second, relative to whatever the creature stands on. */
    public double shownSpeed() {
        return shownSpeed;
    }

    private double loopRate() {
        double stride = Timeline.of(species(), loop()).stride();
        return stride == 0 ? 1 : Mth.clamp(shownSpeed / stride, 0.05, 2.2);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "loop", 4, state -> {
            String name = loop();
            return state.setAndContinue(LOOPS.computeIfAbsent(name, n -> n.equals("death")
                ? RawAnimation.begin().thenPlayAndHold(n) : RawAnimation.begin().thenLoop(n)));
        }).setAnimationSpeedHandler(c -> c.loopRate()).setCustomInstructionKeyframeHandler(e -> clientBeats.accept(this, e.getKeyframeData().getInstructions())));
        AnimationController<Creature> acts = new AnimationController<>(this, "act", 3, state -> PlayState.STOP);
        for (String clip : Timeline.all(species()).keySet()) {
            if (!loops().contains(clip)) {
                acts.triggerableAnim(clip, RawAnimation.begin().then(clip, Animation.LoopType.PLAY_ONCE));
            }
        }
        controllers.add(acts.setCustomInstructionKeyframeHandler(e -> clientBeats.accept(this, e.getKeyframeData().getInstructions())));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animation;
    }

    @Override
    public String toString() {
        return species() + "#" + getId() + (LastTrain.LOG.isDebugEnabled() ? " " + loop() + " at " + position() : "");
    }
}
