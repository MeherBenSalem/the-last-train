package com.thelasttrain.creatures.boss.colossus;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.creatures.Population;
import com.thelasttrain.creatures.Spawning;
import com.thelasttrain.creatures.boss.BossModule;
import com.thelasttrain.creatures.boss.Harm;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import com.thelasttrain.train.TrainView;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Decides what the Colossus does. There is one per level. Phases follow the train along the line ({@link Marks}): it runs beside the train and
 * strikes, holds a carriage back, leaps across, and reaches into the tunnel until the blast door takes its arm. It can hold the train up and
 * hurt it, but every hold ends by itself and no hull falls below the floor in {@code bosses/colossus.json}.
 */
public final class Colossus extends SavedData {
    private static final ColossusTuning T = ColossusTuning.GET;
    private static final String CAP = "colossus";
    private static final double TRAIN = 4 * CarriageDef.LENGTH + 3 * CarriageDef.GAP;
    private static final AABB OUTSIDE = new AABB(-3.4, 3.9, -9, 3.4, 9, 9);

    /** Tag of the crawlers it brings, without the prefix. */
    public static final String CRAWLERS = "colossus_crawlers";

    /** What it is working towards between acts. */
    private enum Plan { RUN, SLAM, SWIPE, GRAB, LEAP, RECOVER }

    /** Why it let go. */
    public enum Release { WEAK_POINT, POWER, TIME }

    private final ServerLevel level;
    private ColossusState state = new ColossusState();
    private Marks marks = Marks.NONE;
    private String tag = "colossus";
    private Plan plan = Plan.RUN;
    private int planTicks;
    private int pause;
    private int recover;
    private int roarIn;
    private int hold;
    private double capFrom;
    private int slowed;
    private int archesDone;
    private boolean grabbed;
    private Release lastRelease;
    private int sinceSync;
    private boolean dirtyState;
    @Nullable
    private ColossusEntity entity;
    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.lasttrain.colossus"), BossEvent.BossBarColor.GREEN,
        BossEvent.BossBarOverlay.PROGRESS);

    private Colossus(ServerLevel level) {
        this.level = level;
    }

    public static Colossus get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(() -> new Colossus(over), (t, lookup) -> {
            Colossus c = new Colossus(over);
            c.read(t);
            return c;
        }), "lasttrain_colossus");
    }

    // ------------------------------------------------------------------ for missions, cinematics and tests

    public ColossusState state() {
        return state;
    }

    public boolean present() {
        return state.mode != ColossusState.Mode.GONE;
    }

    @Nullable
    public ColossusEntity entity() {
        return entity;
    }

    /** Why it let go of the train the last time, or null when it never held it. */
    @Nullable
    public Release lastRelease() {
        return lastRelease;
    }

    /** Chapter 6: climbs out of the ground at a place, roars, and stays. It hurts nobody. */
    public void reveal(Vec3 at, float yaw, String tag) {
        reset();
        this.tag = tag;
        state.mode = ColossusState.Mode.REVEAL;
        state.stand = at;
        state.standYaw = yaw;
        state.start(Act.EMERGE);
        roarIn = 20 * 16;
        changed();
    }

    /** Chapter 7: comes after the train. A Colossus that was revealed close enough behind the train runs on from where it stands. */
    public void fight(Marks marks, int lane, String tag) {
        Train train = train();
        if (train == null) {
            LastTrain.LOG.warn("The Colossus has no train to chase");
            return;
        }
        ColossusState was = state;
        double rel = -TRAIN - T.motion().enterBehind();
        double side = lane * T.motion().cruiseSide();
        if (was.mode == ColossusState.Mode.REVEAL) {
            double s = train.route().nearest(was.stand);
            double behind = s - train.s();
            if (behind < -TRAIN && behind > rel - 60) {
                Vec3 off = was.stand.subtract(train.route().position(s));
                Vec3 left = train.route().pointAt(s, 1, 0).subtract(train.route().position(s));
                rel = behind;
                side = off.dot(left);
            }
        }
        reset();
        this.marks = marks;
        this.tag = tag;
        state.mode = ColossusState.Mode.CHASE;
        state.phase = 1;
        LastTrain.LOG.info("Colossus: phase 1, the chase begins, train at s {}", Math.round(train.s()));
        state.rel = rel;
        state.side = side;
        state.goalSide = lane * T.motion().cruiseSide();
        state.goalRel = -TrainView.centreOffset(2);
        pause = 20 * 9;
        roarIn = 20 * 6;
        changed();
    }

    /** Starts a phase at once, as if the train had reached its mark. 1 to 4. */
    public void phase(int phase) {
        if (state.mode == ColossusState.Mode.GONE || state.mode == ColossusState.Mode.REVEAL) {
            fight(marks, -1, tag);
        }
        Train train = train();
        if (train == null) {
            return;
        }
        switch (phase) {
            case 2 -> {
                state.phase = 2;
                plan(Plan.GRAB);
            }
            case 3 -> {
                release(train, null);
                state.phase = 3;
                plan(Plan.LEAP);
            }
            case 4 -> {
                release(train, null);
                tunnel(train);
            }
            default -> {
                release(train, null);
                state.phase = 1;
                plan(Plan.RUN);
            }
        }
        changed();
    }

    /** Moves the marks, for lines other than the map's. */
    public void marks(Marks marks) {
        this.marks = marks;
        setDirty();
    }

    /** Leaves the world without a trace: no entity, no speed limit. */
    public void leave() {
        reset();
        changed();
    }

    private void reset() {
        Train train = train();
        if (state.mode == ColossusState.Mode.TUNNEL) {
            LastTrain.LOG.info("Colossus: gone from the tunnel before the blast door cut its arm, train at s {}", train == null ? "none" : Math.round(train.s()));
        }
        if (train != null) {
            uncap(train);
        }
        if (entity != null) {
            entity.discardByController();
            entity = null;
        }
        bar.removeAllPlayers();
        state = new ColossusState();
        marks = Marks.NONE;
        plan = Plan.RUN;
        planTicks = pause = recover = hold = slowed = archesDone = 0;
        grabbed = false;
        lastRelease = null;
        setDirty();
    }

    @Nullable
    private Train train() {
        return TrainManager.get(level).train();
    }

    private void changed() {
        dirtyState = true;
        setDirty();
    }

    // ------------------------------------------------------------------ one tick

    public void tick() {
        if (state.mode == ColossusState.Mode.GONE) {
            if (dirtyState) {
                sync();
            }
            return;
        }
        Train train = train();
        if (train == null && state.mode != ColossusState.Mode.REVEAL) {
            leave();
            return;
        }
        if (state.act != Act.NONE && state.actTicks >= state.act.ticks()) {
            finished(train);
        }
        switch (state.mode) {
            case REVEAL -> revealed();
            case CHASE -> chase(train);
            case GRAPPLE -> grapple(train);
            case TUNNEL -> tunnelTick(train);
            case SEVERED -> {
                if (++hold > 20 * 16) {
                    leave();
                    return;
                }
            }
            default -> { }
        }
        if (slowed > 0 && --slowed == 0 && !grabbed) {
            train.clearSpeedCap(CAP);
        }
        state.advance(train == null ? 0 : train.speed());
        body(train);
        if (dirtyState || ++sinceSync >= 5) {
            sync();
        }
    }

    private void body(@Nullable Train train) {
        RailRoute route = train == null ? null : train.route();
        double s = train == null ? 0 : train.s();
        Vec3 at = state.mode == ColossusState.Mode.REVEAL || route == null ? state.stand : route.pointAt(state.s(s), state.side, 0);
        if (entity == null || entity.isRemoved()) {
            if (!level.hasChunkAt(BlockPos.containing(at))) {
                return;
            }
            entity = new ColossusEntity(BossModule.COLOSSUS.get(), level);
            entity.addTag("lt." + tag);
            entity.setPos(at);
            entity.drive(state, route, s);
            level.addFreshEntity(entity);
            return;
        }
        entity.drive(state, route, s);
        if (state.mode == ColossusState.Mode.CHASE && train != null && train.speed() > 0.1) {
            crush();
        }
    }

    private void sync() {
        sinceSync = 0;
        dirtyState = false;
        PacketDistributor.sendToPlayersInDimension(level, new ColossusPayload(state));
        if (state.phase == 0 || state.mode == ColossusState.Mode.SEVERED) {
            bar.removeAllPlayers();
            return;
        }
        float left = 0;
        for (float h : state.health) {
            left += h / state.health.length;
        }
        bar.setProgress(Mth.clamp(left, 0, 1));
        level.players().forEach(bar::addPlayer);
    }

    private void plan(Plan next) {
        plan = next;
        planTicks = 0;
    }

    private void act(Act next) {
        state.start(next);
        changed();
    }

    private void finished(@Nullable Train train) {
        Act was = state.act;
        act(Act.NONE);
        if (was == Act.SLAM || was == Act.SWIPE) {
            plan(Plan.RUN);
            rest();
        } else if (was == Act.LEAP) {
            state.goalSide = Math.signum(state.goalSide) * T.motion().cruiseSide();
            plan(Plan.RUN);
            pause = 50;
        }
    }

    private void rest() {
        boolean left = state.lane() < 0;
        double min = left ? T.slam().pauseMin() : T.swipe().pauseMin();
        double max = left ? T.slam().pauseMax() : T.swipe().pauseMax();
        double k = state.burst(left ? WeakPoint.SHOULDER_L : WeakPoint.SHOULDER_R) ? T.slam().woundedPause() : 1;
        pause = (int) (20 * k * Mth.lerp(level.random.nextDouble(), min, max));
    }

    private void revealed() {
        if (state.act == Act.NONE && --roarIn <= 0) {
            act(Act.ROAR);
            roarIn = (int) (20 * T.roarEvery() * 0.6);
        }
    }

    // ------------------------------------------------------------------ running beside the train

    private void chase(Train train) {
        planTicks++;
        double s = train.s();
        if (s >= marks.tunnel() && state.phase < 4) {
            tunnel(train);
            return;
        }
        if (s >= marks.phase3() && state.phase < 3) {
            state.phase = 3;
            LastTrain.LOG.info("Colossus: phase 3, train at s {}", Math.round(s));
            plan(Plan.LEAP);
            changed();
        } else if (s >= marks.phase2() && state.phase < 2) {
            state.phase = 2;
            LastTrain.LOG.info("Colossus: phase 2, train at s {}", Math.round(s));
            plan(Plan.GRAB);
            changed();
        }
        if (archesDone < marks.arches().size() && s >= marks.arches().get(archesDone)) {
            archesDone++;
            if (state.act == Act.NONE && plan == Plan.RUN) {
                state.carriage = -1;
                act(Act.SWIPE);
                return;
            }
        }
        int lane = state.lane();
        ColossusTuning.Motion m = T.motion();
        switch (plan) {
            case RUN -> {
                state.goalSide = lane * m.cruiseSide();
                state.goalRel = -TrainView.centreOffset(focus(train)) + 5 * Math.sin(planTicks * 0.021);
                if (state.act != Act.NONE) {
                    return;
                }
                boolean near = Math.abs(state.rel - state.goalRel) < 20;
                if (near && --roarIn <= 0) {
                    act(Act.ROAR);
                    roarIn = (int) (20 * T.roarEvery());
                } else if (near && --pause <= 0 && !Harm.targets(level).isEmpty()) {
                    aim(train, lane);
                }
            }
            case SLAM, SWIPE -> strikeWhenClose(train, lane);
            case GRAB -> {
                state.carriage = T.grapple().carriage();
                state.grip = new Vec3(lane * 2.15, 5.0, 1.5);
                state.goalRel = -TrainView.centreOffset(state.carriage) + state.grip.z - 2.9;
                state.goalSide = lane * m.grappleSide();
                if (state.act == Act.NONE && Math.abs(state.rel - state.goalRel) < 1.5 && Math.abs(state.side - state.goalSide) < 0.5) {
                    state.mode = ColossusState.Mode.GRAPPLE;
                    hold = 0;
                    act(Act.GRAPPLE);
                }
            }
            case LEAP -> {
                if (state.act == Act.LEAP) {
                    return;
                }
                state.goalSide = lane * 13;
                state.goalRel = -TrainView.centreOffset(1);
                if (state.act == Act.NONE && (Math.abs(state.side - state.goalSide) < 1 || planTicks > 80)) {
                    state.leapFrom = state.side;
                    state.goalSide = -lane * 16;
                    act(Act.LEAP);
                }
            }
            case RECOVER -> {
                state.goalSide = lane * (m.cruiseSide() + 3);
                if (--recover <= 0) {
                    plan(Plan.RUN);
                    rest();
                }
            }
        }
    }

    /** The carriage it keeps level with: where most of the crew is. */
    private int focus(Train train) {
        int[] n = new int[train.carriages()];
        for (ServerPlayer p : Harm.targets(level)) {
            int c = TrainPhysics.ride(p).carriage;
            if (c >= 0) {
                n[c]++;
            }
        }
        int best = 2;
        for (int i = 0; i < n.length; i++) {
            if (n[i] > n[best]) {
                best = i;
            }
        }
        return Mth.clamp(best, 1, 3);
    }

    /** Picks a place on the train for the next blow: near a player who is outside if there is one, never the same spot by rule. */
    private void aim(Train train, int lane) {
        RandomSource r = level.random;
        List<ServerPlayer> on = Harm.targets(level).stream().filter(p -> TrainPhysics.ride(p).carriage >= 0).toList();
        int carriage = r.nextInt(train.carriages());
        double z = (r.nextDouble() - 0.5) * 9;
        if (!on.isEmpty() && r.nextFloat() < 0.7F) {
            ServerPlayer p = on.get(r.nextInt(on.size()));
            carriage = TrainPhysics.ride(p).carriage;
            z = Mth.clamp(train.pose(carriage).toLocal(p.position()).z + (r.nextDouble() - 0.5) * 4, -6, 6);
        }
        state.carriage = carriage;
        state.grip = new Vec3(lane * 1.3, 5.6, z);
        plan(lane < 0 ? Plan.SLAM : Plan.SWIPE);
        changed();
    }

    private void strikeWhenClose(Train train, int lane) {
        boolean slam = plan == Plan.SLAM;
        Act blow = slam ? Act.SLAM : Act.SWIPE;
        state.goalSide = lane * (slam ? T.motion().attackSide() : T.motion().swipeSide());
        state.goalRel = -TrainView.centreOffset(state.carriage) + state.grip.z - (slam ? 3.2 : 3.6);
        boolean close = Math.abs(state.rel - state.goalRel) < 1.4 && Math.abs(state.side - state.goalSide) < 0.6;
        if (state.act == Act.NONE) {
            if (close) {
                act(blow);
            } else if (planTicks > 20 * 8) {
                plan(Plan.RUN);
                rest();
            }
        } else if (state.act == blow && state.actTicks == blow.contactTick()) {
            if (slam) {
                slam(train);
            } else {
                swipe(train);
            }
        }
    }

    private void slam(Train train) {
        ColossusTuning.Slam t = T.slam();
        int c = state.carriage;
        hurtTrain(train, c + "/hull", t.hullDamage());
        String window = nearest(train, c, "window");
        if (window != null) {
            hurtTrain(train, c + "/" + window, t.windowDamage());
        }
        if (c == 0) {
            hurtTrain(train, "0/engine_panel", t.panelDamage());
        }
        for (ServerPlayer p : Harm.targets(level)) {
            Vec3 l = aboard(train, p, c);
            if (l != null && OUTSIDE.contains(l) && Math.hypot(l.x - state.grip.x * 0.4, l.z - state.grip.z) < t.radius()) {
                Vec3 away = new Vec3(0, 0, Math.signum(l.z - state.grip.z + 0.01) * 0.45);
                Harm.hurt(p, entity, t.playerDamage(), train.pose(c).dirToWorld(away).add(0, 0.28, 0));
            }
        }
        if (!grabbed && train.speed() > 0.1) {
            train.setSpeedCap(CAP, train.speedMetresPerSecond() * t.slowTo());
            slowed = (int) (t.slowSeconds() * 20);
        }
    }

    private void swipe(Train train) {
        int c = state.carriage;
        if (c < 0) {
            return;
        }
        ColossusTuning.Swipe t = T.swipe();
        hurtTrain(train, c + "/hull", t.hullDamage());
        for (ServerPlayer p : Harm.targets(level)) {
            Vec3 l = aboard(train, p, c);
            // Crouching or lying low lets the blades pass overhead.
            if (l != null && OUTSIDE.contains(l) && Math.abs(l.z - state.grip.z) < t.length() / 2 && !p.isCrouching()) {
                Harm.hurt(p, entity, t.playerDamage(), train.pose(c).dirToWorld(new Vec3(-state.lane() * 0.25, 0, 0)).add(0, 0.2, 0));
            }
        }
    }

    @Nullable
    private static Vec3 aboard(Train train, ServerPlayer p, int carriage) {
        return TrainPhysics.ride(p).carriage == carriage ? train.pose(carriage).toLocal(p.position()) : null;
    }

    /** The door or window of a carriage closest to the blow, on the side the Colossus is on. */
    @Nullable
    private String nearest(Train train, int carriage, String kind) {
        String best = null;
        double d = 6;
        for (var e : train.def(carriage).dynamic.entrySet()) {
            if (!e.getKey().startsWith(kind) || train.isOpen(carriage, e.getKey()) || e.getValue().length == 0) {
                continue;
            }
            Vec3 at = e.getValue()[0].getCenter();
            if (at.x * state.lane() > 0 && Math.abs(at.z - state.grip.z) < d) {
                d = Math.abs(at.z - state.grip.z);
                best = e.getKey();
            }
        }
        return best;
    }

    private void hurtTrain(Train train, String part, float amount) {
        Harm.train(level, train, part, amount, T.hullFloor(), "colossus");
    }

    // ------------------------------------------------------------------ holding a carriage

    private void grapple(Train train) {
        ColossusTuning.Grapple t = T.grapple();
        state.rel += (state.goalRel - state.rel) * 0.25;
        state.relV = 0;
        if (train.s() >= marks.tunnel() || train.s() >= marks.phase3()) {
            release(train, Release.TIME);
            return;
        }
        if (state.actTicks < Act.GRAPPLE.contactTick()) {
            return;
        }
        if (!grabbed) {
            grabbed = true;
            slowed = 0;
            capFrom = Math.max(t.speedCap(), train.speedMetresPerSecond());
            hurtTrain(train, "0/engine_panel", t.panelDamage());
            hurtTrain(train, state.carriage + "/hull", t.hullDamage());
            for (ServerPlayer p : Harm.targets(level)) {
                if (TrainPhysics.ride(p).carriage >= 0 && p.onGround()) {
                    p.setDeltaMovement(p.getDeltaMovement().add(train.pose(state.carriage).dirToWorld(new Vec3(state.lane() * 0.16, 0.12, 0))));
                    p.hurtMarked = true;
                }
            }
            changed();
        }
        hold++;
        shakeOff();
        train.setSpeedCap(CAP, Mth.clampedLerp(capFrom, t.speedCap(), hold / (t.capSeconds() * 20)));
        if (state.burst(WeakPoint.CHEST)) {
            release(train, Release.WEAK_POINT);
        } else if (hold > 40 && train.value("0/boost") >= t.boostNeeded() && train.value("0/engine_panel/fault") < 0.5F) {
            release(train, Release.POWER);
        } else if (hold >= t.seconds() * 20) {
            hurtTrain(train, state.carriage + "/hull", t.hullDamage());
            release(train, Release.TIME);
        }
    }

    /** Lets go of whatever it holds. A null reason is a silent reset. */
    private void release(Train train, @Nullable Release why) {
        uncap(train);
        boolean held = grabbed || state.mode == ColossusState.Mode.GRAPPLE;
        grabbed = false;
        if (state.mode == ColossusState.Mode.GRAPPLE) {
            state.mode = ColossusState.Mode.CHASE;
        }
        if (!held || why == null) {
            if (held) {
                act(Act.NONE);
            }
            return;
        }
        lastRelease = why;
        LastTrain.LOG.info("The Colossus lets go after {} s: {}", hold / 20F, why);
        if (state.phase >= 4) {
            act(Act.NONE);
            state.goalRel = -TRAIN - T.tunnel().gap();
        } else {
            act(why == Release.TIME ? Act.ROAR : Act.FLINCH);
            fallBack(T.stagger().seconds(), T.motion().dropBack());
        }
        hold = 0;
        changed();
    }

    private void fallBack(double seconds, double blocks) {
        plan(Plan.RECOVER);
        recover = (int) (seconds * 20);
        state.goalRel = Math.min(state.rel, -TrainView.centreOffset(2)) - blocks;
        changed();
    }

    private void uncap(Train train) {
        slowed = 0;
        train.clearSpeedCap(CAP);
    }

    /** Crawlers that rode on its back drop onto the roof of the carriage it holds, one after the other. */
    private void shakeOff() {
        ColossusTuning.Grapple t = T.grapple();
        int every = Math.max(1, (int) (t.crawlerInterval() * 20));
        if (hold % every != 0 || hold / every > t.crawlers()) {
            return;
        }
        long alive = Population.get(level).creatures().stream().filter(c -> c.isAlive() && c.getTags().contains("lt." + CRAWLERS)).count();
        if (alive < t.crawlerCap()) {
            double z = Mth.clamp(state.grip.z + (level.random.nextDouble() - 0.5) * 7, -6, 6);
            Spawning.aboard(level, "crawler", state.carriage, new Vec3(state.lane() * (0.3 + level.random.nextDouble()), 7.2, z), CRAWLERS);
        }
    }

    // ------------------------------------------------------------------ the tunnel

    private void tunnel(Train train) {
        uncap(train);
        grabbed = false;
        state.mode = ColossusState.Mode.TUNNEL;
        state.phase = 4;
        LastTrain.LOG.info("Colossus: phase 4, into the tunnel, train at s {}", Math.round(train.s()));
        state.crawlS = marks.tunnel() - T.tunnel().crawlBefore();
        plan(Plan.RUN);
        hold = 0;
        lastRelease = null;
        if (state.act != Act.LEAP) {
            act(Act.NONE);
        }
        changed();
    }

    private void tunnelTick(Train train) {
        ColossusTuning.Tunnel t = T.tunnel();
        double close = marks.door() + TRAIN;
        if (train.s() >= close) {
            sever(train);
            return;
        }
        double far = -TRAIN - t.gap();
        boolean behind = state.rel < -TRAIN - 6;
        if (state.act != Act.LEAP) {
            state.goalSide = behind ? 0 : state.lane() * T.motion().cruiseSide();
        }
        boolean last = train.s() >= close - t.lastLunge();
        boolean reach = last || lastRelease == null && train.s() >= marks.tunnel() + t.grabAfter();
        state.goalRel = reach ? -TRAIN - t.arm() : far;
        state.carriage = 3;
        state.grip = new Vec3(0.9, 2.3, -8.1);
        if (!reach) {
            return;
        }
        if (state.act != Act.GRIP) {
            if (behind && Math.abs(state.side) < 0.6 && Math.abs(state.rel - state.goalRel) < 1.2) {
                hold = 0;
                act(Act.GRIP);
            }
            return;
        }
        state.rel += (state.goalRel - state.rel) * 0.25;
        state.relV = 0;
        if (state.actTicks == Act.GRIP.contactTick()) {
            hurtTrain(train, "3/hull", t.hullDamage());
            for (ServerPlayer p : Harm.targets(level)) {
                Vec3 l = aboard(train, p, 3);
                if (l != null && l.distanceTo(state.grip) < 2.4) {
                    Harm.hurt(p, entity, t.playerDamage(), train.pose(3).dirToWorld(new Vec3(0, 0, 0.5)).add(0, 0.2, 0));
                }
            }
        }
        if (last || state.actTicks < Act.GRIP.contactTick()) {
            return; // the last grip does not slow the train: the door is about to fall
        }
        grabbed = true;
        hold++;
        train.setSpeedCap(CAP, Mth.clampedLerp(Math.max(t.speedCap(), train.speedMetresPerSecond()), t.speedCap(), hold / 30.0));
        if (state.burst(WeakPoint.FOREARM)) {
            release(train, Release.WEAK_POINT);
        } else if (hold > 40 && train.value("0/boost") >= T.grapple().boostNeeded()) {
            release(train, Release.POWER);
        } else if (hold >= t.seconds() * 20) {
            release(train, Release.TIME);
        }
    }

    private void sever(Train train) {
        LastTrain.LOG.info("Colossus: arm cut by the blast door at s {}, front of the train at s {}, {} the train", Math.round(marks.door()), Math.round(train.s()),
            state.act == Act.GRIP ? "it was holding" : "it was not holding");
        uncap(train);
        grabbed = false;
        state.mode = ColossusState.Mode.SEVERED;
        state.fixedS = marks.door() - T.tunnel().arm();
        state.side = state.goalSide = 0;
        state.carriage = 3;
        state.grip = new Vec3(0.9, 2.3, -8.1);
        hold = 0;
        if (ActionRegistry.ids().contains("despawn")) { // none of its crawlers follow the crew out into the morning
            JsonObject p = new JsonObject();
            p.addProperty("tag", CRAWLERS);
            ActionRegistry.run("despawn", new MissionContext(level, 7, "colossus"), p);
        }
        // The door cuts the arm at once; the clip goes on from its blow.
        act(Act.SEVER);
        state.actTicks = Act.SEVER.contactTick() - 1;
    }

    // ------------------------------------------------------------------ being hurt

    /** Damage to a weak point, already multiplied for its zone. Returns whether it felt it. */
    boolean strike(WeakPoint w, float amount) {
        if (state.burst(w) || amount <= 0 || state.mode == ColossusState.Mode.REVEAL || state.mode == ColossusState.Mode.SEVERED) {
            return false;
        }
        double whole = T.health().of(w) * (1 + T.healthPerPlayer() * (Harm.crew(level) - 1)) * ServerSettings.difficulty().health;
        float was = state.health[w.ordinal()];
        float now = (float) Math.max(0, was - amount / whole);
        state.health[w.ordinal()] = now;
        if (now <= 0) {
            burst(w);
        } else if (Math.floor(was * 8) != Math.floor(now * 8)) {
            changed();
        }
        return true;
    }

    private void burst(WeakPoint w) {
        LastTrain.LOG.info("Colossus: {} bursts in phase {}", w.id, state.phase);
        if (state.mode == ColossusState.Mode.CHASE && state.act != Act.LEAP && plan != Plan.GRAB && plan != Plan.LEAP) {
            act(Act.FLINCH);
            boolean volley = state.phase == 3;
            fallBack(volley ? T.stagger().volleySeconds() : T.stagger().seconds(), volley ? T.stagger().volleyDropBack() : T.motion().dropBack());
        }
        changed();
    }

    // ------------------------------------------------------------------ running through things

    /** Whatever stands in its way inside a destruction zone breaks. A bounded number of blocks is looked at each tick. */
    private void crush() {
        float yaw = entity.getYRot();
        Vec3 at = entity.position();
        Vec3 fwd = Vec3.directionFromRotation(0, yaw);
        Vec3 left = new Vec3(fwd.z, 0, -fwd.x);
        double ahead = 1.5 + (entity.tickCount % 2);
        Vec3 probe = at.add(fwd.scale(ahead));
        if (Anchors.all().stream().noneMatch(a -> a.journalZone() && a.contains(probe.add(0, 5, 0)))) {
            return;
        }
        int budget = T.crush().blocksPerTick();
        for (int h = 3; h <= 13 && budget > 0; h++) {
            double half = h < 7 ? 2.5 : 4.5;
            for (double w = -half; w <= half && budget > 0; w++) {
                Vec3 v = probe.add(left.scale(w)).add(0, h, 0);
                BlockPos p = BlockPos.containing(v);
                BlockState s = level.getBlockState(p);
                if (s.isAir() || !s.getFluidState().isEmpty()) {
                    continue;
                }
                float hard = s.getDestroySpeed(level, p);
                Vec3 c = p.getCenter();
                if (hard < 0 || hard > T.crush().hardest() || Anchors.all().stream().noneMatch(a -> a.journalZone() && a.contains(c))) {
                    continue;
                }
                WorldJournal.destroy(level, p, Blocks.AIR.defaultBlockState());
                budget--;
                if (budget % 7 == 0) {
                    BossModule.debris(level, c, s, fwd.scale(0.5));
                }
            }
        }
    }

    // ------------------------------------------------------------------ keeping

    private void read(CompoundTag t) {
        tag = t.getString("tag");
        if (t.contains("state")) {
            state = ColossusState.load(t.getCompound("state"));
            marks = Marks.load(t.getCompound("marks"));
            archesDone = t.getInt("arches");
            pause = 80;
            roarIn = 200;
            if (state.phase == 2) {
                plan(Plan.GRAB);
            } else if (state.phase == 3 && state.lane() < 0) {
                plan(Plan.LEAP);
            }
        }
        dirtyState = true;
    }

    private CompoundTag write() {
        CompoundTag t = new CompoundTag();
        t.putString("tag", tag);
        if (state.mode != ColossusState.Mode.GONE) {
            t.put("state", state.save());
            t.put("marks", marks.save());
            t.putInt("arches", archesDone);
        }
        return t;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.merge(write());
        tag.putInt("version", 1);
        return tag;
    }

    /** While it is there its place changes every tick. */
    @Override
    public boolean isDirty() {
        return super.isDirty() || present();
    }

    /** A retake finds the Colossus in the phase it was in, on its feet, with its wounds. An empty checkpoint has none. */
    public static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "colossus";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).write();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Colossus c = get(level);
            c.reset();
            if (tag.contains("state")) {
                c.read(tag);
            }
            c.changed();
        }
    }
}
