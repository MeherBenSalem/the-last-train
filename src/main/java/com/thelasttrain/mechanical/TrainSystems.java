package com.thelasttrain.mechanical;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Tuning;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Connects the {@link TrainSim} to the real train: drives its engine, applies levers and limits, and publishes the synced values. Everything
 * other teams need from the machine is here. {@code Train.setThrottle} and friends keep working: a change made elsewhere moves the lever.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TrainSystems extends SavedData {
    private static final String KEY = "lasttrain_mechanical";
    private static final int VERSION = 1;
    private static final double DT = 1.0 / 20;

    private final ServerLevel level;
    private final TrainSim sim;
    private final Feedback feedback;
    private final Train.Engine engine = new Train.Engine() {
        @Override
        public double acceleration(Train train) {
            return sim.acceleration() / 400;
        }

        @Override
        public double topSpeed(Train train) {
            return sim.topSpeed() / 20;
        }
    };
    /** Welding progress by mount, falling back when nobody works on it. */
    /** The barrier under a train while no player is on the server. */
    private static final String NOBODY = "nobody_here";
    private final Map<String, Float> welding = new HashMap<>();
    private final Map<String, Long> weldedAt = new HashMap<>();
    @Nullable
    private Train bound;
    private boolean forced;
    private double sentThrottle;
    private double sentBrake;
    private boolean sentEmergency;
    private long hornUntil;
    private float crank;

    private TrainSystems(ServerLevel level) {
        this.level = level;
        sim = new TrainSim(TuningLoader.get(), level.getSeed() ^ 0x7241494EL);
        feedback = new Feedback(this);
    }

    public static TrainSystems get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(() -> new TrainSystems(over), (tag, lookup) -> {
            TrainSystems s = new TrainSystems(over);
            s.read(tag);
            return s;
        }), KEY);
    }

    public ServerLevel level() {
        return level;
    }

    /** The machine itself. Change it only on the server thread. */
    public TrainSim sim() {
        return sim;
    }

    /** The simulated train, or null when there is none or when it belongs to a test on another route. */
    @Nullable
    public Train train() {
        Train t = TrainManager.get(level).train();
        return t != null && (forced || t.route().id().equals("main")) ? t : null;
    }

    /** Also simulates trains on routes other than "main". */
    public TrainSystems simulate(boolean on) {
        forced = on;
        return this;
    }

    public boolean active() {
        return train() != null;
    }

    /** Rows of the supply locker, for the team that keeps its contents: more with the storage upgrade. */
    public int lockerRows() {
        return sim.hasUpgrade(Upgrades.STORAGE) ? sim.tuning().locker.rowsWithStorage : sim.tuning().locker.rows;
    }

    // ------------------------------------------------------------------ tick

    /** Runs right after the train has moved, so that the speed it sees is this tick's. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void beforeLevel(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            get(sl).tick();
        }
    }

    /** A train that was saved while it moved stands still from the first tick of the new server until somebody is back. */
    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        Train t = get(event.getServer().overworld()).train();
        if (t != null) {
            t.setBarrier(NOBODY, t.s());
        }
    }

    private void tick() {
        Train t = train();
        if (t == null) {
            bound = null;
            return;
        }
        if (t != bound) {
            bind(t);
        }
        if (level.getServer().getPlayerCount() == 0) {
            t.setBarrier(NOBODY, t.s());
            return; // nobody aboard to refuel or repair anything: the machine waits for its crew
        }
        t.clearBarrier(NOBODY);
        adoptLevers(t);
        double speed = t.speedMetresPerSecond();
        sim.tick(DT, speed);
        sentThrottle = sim.effectiveThrottle();
        sentBrake = sim.effectiveBrake(speed);
        sentEmergency = sim.effectiveEmergencyBrake(speed);
        t.setThrottle(sentThrottle);
        t.setBrake(sentBrake);
        t.setEmergencyBrake(sentEmergency);
        Map<String, Double> caps = sim.caps();
        for (String source : TrainSim.CAP_SOURCES) {
            if (caps.containsKey(source)) {
                t.setSpeedCap(source, caps.get(source));
            } else {
                t.clearSpeedCap(source);
            }
        }
        guardWindows(t);
        sim.drain().forEach(h -> feedback.on(t, h));
        feedback.tick(t);
        Ramming.tick(this, t);
        publish(t);
    }

    private void bind(Train t) {
        bound = t;
        t.setEngine(engine);
        if (t.value("fuel", -1) < 0) { // newly built, not restored from a save
            reset();
        }
        sentThrottle = t.throttle();
        sentBrake = t.brake();
        sentEmergency = t.emergencyBrake();
    }

    /** The state of a new adventure. */
    public void reset() {
        sim.reset();
        welding.clear();
        hornUntil = 0;
        crank = 0;
        Train t = train();
        if (t != null) {
            sentThrottle = 0;
            sentBrake = 0;
            sentEmergency = false;
            t.setThrottle(0);
            t.setBrake(0);
            t.setEmergencyBrake(false);
            for (int c = 0; c < t.carriages(); c++) {
                for (String part : t.def(c).dynamic.keySet()) {
                    t.setValue(c + "/" + part + "/fault", 0);
                }
            }
        }
    }

    /** {@link #reset} plus every door and window shut. */
    public void newTrain() {
        reset();
        Train t = train();
        if (t != null) {
            for (int c = 0; c < t.carriages(); c++) {
                for (String part : t.def(c).dynamic.keySet()) {
                    t.setOpen(c, part, false);
                }
            }
        }
    }

    /** A checkpoint, a boss or a test may move the train's levers directly; the ones in the cab follow. */
    private void adoptLevers(Train t) {
        if (Math.abs(t.throttle() - sentThrottle) > 1.0E-6) {
            sim.setThrottle(t.throttle());
        }
        if (Math.abs(t.brake() - sentBrake) > 1.0E-6) {
            sim.setBrake(t.brake());
        }
        if (t.emergencyBrake() != sentEmergency) {
            sim.setEmergencyBrake(t.emergencyBrake());
        }
    }

    /** Barred windows stay shut even when something opens them without asking for damage. */
    private void guardWindows(Train t) {
        if (!sim.hasUpgrade(Upgrades.WINDOWS)) {
            return;
        }
        for (String part : t.def(2).dynamic.keySet()) {
            if (TrainSim.isWindow("2/" + part) && t.isOpen(2, part)) {
                t.setOpen(2, part, false);
            }
        }
    }

    private void publish(Train t) {
        t.setValue("0/throttle", (float) sim.throttle());
        t.setValue("0/brake", (float) sim.brake());
        t.setValue("0/ebrake", sim.emergencyBrake() ? 1 : 0);
        t.setValue("0/ignition", sim.running() ? 1 : 0);
        t.setValue("0/headlights", sim.headlightsLit() ? 1 : 0);
        t.setValue("0/headlight_level", Math.round(sim.headlightLevel() * 100) / 100F);
        t.setValue("0/horn", level.getGameTime() < hornUntil ? 1 : 0);
        t.setValue("power", sim.power() ? 1 : 0);
        t.setValue("0/boost", (float) sim.boostShare());
        t.setValue("boost_ready", (float) sim.boostReady());
        t.setValue("rpm", Math.max((float) sim.rpm(), crank));
        t.setValue("fuel", (float) sim.fuel());
        t.setValue("battery", (float) sim.charge());
        t.setValue("0/battery_slot", sim.hasBattery() ? 1 : 0);
        t.setValue("brake_condition", (float) sim.brakeCondition());
        t.setValue("temperature", (float) sim.temperature());
        t.setValue("cooling", (float) sim.cooling());
        for (int c = 0; c < TrainSim.CARRIAGES; c++) {
            t.setValue(c + "/hull", (float) sim.hull(c));
        }
        for (String system : TrainSim.SYSTEMS) {
            t.setValue(system + "/fault", sim.isBroken(system) ? 1 : 0);
        }
        crank = Math.max(0, crank - 0.02F);
        long now = level.getGameTime();
        for (String mount : Upgrades.ALL) {
            if (sim.hasUpgrade(mount)) {
                t.setValue(mount, 1);
                continue;
            }
            float w = welding.getOrDefault(mount, 0F);
            if (w > 0 && now - weldedAt.getOrDefault(mount, 0L) > 6) {
                w = Math.max(0, w - 0.04F);
                welding.put(mount, w);
            }
            t.setValue(mount, w);
        }
    }

    // ------------------------------------------------------------------ actions

    /** The starter turning over: the rev counter twitches. */
    void crank() {
        crank = (float) (sim.tuning().engine.crankRpm * (0.8 + 0.4 * level.random.nextFloat()));
    }

    void horn() {
        hornUntil = level.getGameTime() + (long) (sim.tuning().controls.hornSeconds * 20);
    }

    /** Welding progress 0..1 of a mount somebody is working on. */
    public void weld(String mount, float progress) {
        long now = level.getGameTime();
        // Two people at one mount: the one who is further along counts.
        float other = weldedAt.getOrDefault(mount, -1L) == now ? welding.getOrDefault(mount, 0F) : 0;
        welding.put(mount, Math.max(other, Math.min(0.99F, progress)));
        weldedAt.put(mount, now);
    }

    /** Applies damage as if a {@link LastTrainEvent.TrainDamaged} had been posted. */
    public void damage(String part, double amount, String cause) {
        Train t = train();
        if (t == null) {
            return;
        }
        double dealt = sim.damage(part, amount, cause);
        if (dealt > 0) {
            feedback.hit(t, part, dealt);
        }
    }

    /** Breaks a part whatever protects it. */
    public void breakPart(String part) {
        if (part.endsWith("/hull")) {
            sim.setHull(part.charAt(0) - '0', 0);
        } else {
            sim.breakPart(part);
        }
    }

    /** Repairs a part completely; a broken door or window is closed again. */
    public void repair(String part, boolean withKit) {
        if (part.endsWith("/hull")) {
            sim.setHull(part.charAt(0) - '0', 1);
        } else {
            sim.repair(part, withKit);
        }
    }

    /** Every part and every hull as good as new. */
    public void repairAll() {
        sim.faults().forEach(p -> sim.repair(p, false));
        for (int c = 0; c < TrainSim.CARRIAGES; c++) {
            sim.setHull(c, 1);
        }
    }

    @SubscribeEvent
    static void damaged(LastTrainEvent.TrainDamaged event) {
        get(event.level()).damage(event.part, event.amount, event.cause);
    }

    @SubscribeEvent
    static void chapter(LastTrainEvent.ChapterStarted event) {
        get(event.level()).sim.forgetRepairs();
    }

    /** Installs an upgrade at once, without a kit. False when it was there already. */
    public boolean install(String mount, @Nullable net.minecraft.server.level.ServerPlayer player) {
        if (!sim.install(mount)) {
            return false;
        }
        welding.remove(mount);
        NeoForge.EVENT_BUS.post(new LastTrainEvent.UpgradeInstalled(level, mount, player));
        return true;
    }

    // ------------------------------------------------------------------ saving

    private CompoundTag write(CompoundTag tag) {
        tag.putInt("version", VERSION);
        tag.putString("machine", sim.save().toString());
        tag.putBoolean("forced", forced);
        return tag;
    }

    /** An empty tag means a new adventure. */
    private void read(CompoundTag tag) {
        if (tag.contains("machine")) {
            sim.load(JsonParser.parseString(tag.getString("machine")).getAsJsonObject());
        } else {
            sim.reset();
        }
        forced = tag.getBoolean("forced");
        welding.clear();
        hornUntil = 0;
        crank = 0;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        return write(tag);
    }

    @Override
    public boolean isDirty() {
        return bound != null || super.isDirty();
    }

    /** Checkpoints. The train itself (position, levers, open doors) is saved by its owner; both may be restored in either order. */
    static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "mechanical";
        }

        @Override
        public int version() {
            return VERSION;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).write(new CompoundTag());
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            TrainSystems s = get(level);
            s.read(tag);
            // The levers in the saved machine win over whatever the train holds at this moment.
            Train t = s.train();
            if (t != null) {
                s.sentThrottle = t.throttle();
                s.sentBrake = t.brake();
                s.sentEmergency = t.emergencyBrake();
            }
            s.setDirty();
        }
    }
}
