package com.thelasttrain.train;

import com.thelasttrain.core.Anchors;
import com.thelasttrain.networking.TrainMovePayload;
import com.thelasttrain.networking.TrainStatePayload;
import com.thelasttrain.networking.TrainValuesPayload;
import com.thelasttrain.railway.RailRoute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/** The authoritative train. Speeds are blocks per tick; the setters that take metres per second say so. */
public final class Train extends TrainView {
    private static final double SERVICE_BRAKE = 0.0042;
    private static final double EMERGENCY_BRAKE = 0.0100;
    private static final double COAST = 0.0005;

    /** Supplies what the engine can do this tick. The mechanical module replaces the default. */
    public interface Engine {
        /** Tractive acceleration at full throttle, blocks per tick squared. */
        double acceleration(Train train);

        /** Highest speed the engine can hold at full throttle, blocks per tick. */
        double topSpeed(Train train);
    }

    private Engine engine = new Engine() {
        @Override
        public double acceleration(Train train) {
            return 0.0022;
        }

        @Override
        public double topSpeed(Train train) {
            return 7.0 / 20.0;
        }
    };

    private double throttle;
    private double brake;
    private boolean emergencyBrake;
    private double accel;
    /** Named places the train may not pass: blocked track, closed gates, stations. */
    private final Map<String, Double> barriers = new LinkedHashMap<>();
    /** Highest speeds imposed by faults, chapters and bosses, blocks per tick, by source. */
    private final Map<String, Double> speedCaps = new LinkedHashMap<>();
    private final Map<String, Float> changedValues = new HashMap<>();
    private boolean stateDirty = true;
    private int age;

    Train(RailRoute route, double s) {
        super(route, s);
    }

    void tick() {
        double top = engine.topSpeed(this) * throttle;
        for (double cap : speedCaps.values()) {
            top = Math.min(top, cap);
        }
        double a;
        if (emergencyBrake) {
            a = -EMERGENCY_BRAKE;
        } else if (brake > 0) {
            a = -SERVICE_BRAKE * brake;
        } else if (speed < top) {
            a = Math.min(engine.acceleration(this) * throttle, top - speed);
        } else {
            // A cap below the current speed pulls the train down firmly; easing off the throttle only lets it coast.
            boolean capped = speedCaps.values().stream().anyMatch(cap -> cap < speed);
            a = Math.max(capped ? -SERVICE_BRAKE : -COAST, top - speed);
        }
        double v = Math.max(0, speed + a);
        double room = nextBarrier() - s;
        v = Math.min(v, Math.sqrt(Math.max(0, 2 * SERVICE_BRAKE * room)));
        if (room < 0.02) {
            v = 0;
        }
        accel = v - speed;
        speed = v;
        advanceTo(s + v);
        age++;
    }

    private double nextBarrier() {
        double limit = route.length() - 4;
        for (double b : barriers.values()) {
            if (b >= s - 0.05) {
                limit = Math.min(limit, b);
            }
        }
        return limit;
    }

    boolean moveSyncDue() {
        return age % 4 == 0 || Math.abs(accel) > 0.006;
    }

    boolean takeStateDirty() {
        boolean d = stateDirty;
        stateDirty = false;
        return d;
    }

    public TrainMovePayload movePayload() {
        return new TrainMovePayload(s, (float) speed, (float) accel);
    }

    public TrainStatePayload statePayload() {
        return new TrainStatePayload(route.id(), s, (float) speed, new ArrayList<>(open));
    }

    public void setEngine(Engine engine) {
        this.engine = engine;
    }

    public double throttle() {
        return throttle;
    }

    public void setThrottle(double value) {
        throttle = Mth.clamp(value, 0, 1);
    }

    public double brake() {
        return brake;
    }

    public void setBrake(double value) {
        brake = Mth.clamp(value, 0, 1);
    }

    public boolean emergencyBrake() {
        return emergencyBrake;
    }

    public void setEmergencyBrake(boolean on) {
        emergencyBrake = on;
    }

    public double speedMetresPerSecond() {
        return speed * 20;
    }

    public void setBarrier(String name, double at) {
        barriers.put(name, at);
    }

    public void clearBarrier(String name) {
        barriers.remove(name);
    }

    /** Stops the train two blocks short of a map anchor until {@link #clearBarrier} is called with the same name. */
    public void setBarrier(String anchor) {
        setBarrier(anchor, Anchors.get(anchor).s() - 2);
    }

    /** Limits speed until {@link #clearSpeedCap}. Several sources may cap at once; the lowest wins. */
    public void setSpeedCap(String source, double metresPerSecond) {
        speedCaps.put(source, metresPerSecond / 20);
    }

    public void clearSpeedCap(String source) {
        speedCaps.remove(source);
    }

    /** Sets a synced value. Small changes are sent at most five times a second. */
    public void setValue(String key, float value) {
        Float old = values.put(key, value);
        if (old == null || Math.abs(old - value) > 1.0E-4) {
            changedValues.put(key, value);
        }
        if (affectsSolid(key, old == null ? 0 : old, value)) {
            rebuildSolid();
        }
    }

    TrainValuesPayload takeChangedValues() {
        if (changedValues.isEmpty()) {
            return null;
        }
        TrainValuesPayload p = new TrainValuesPayload(new HashMap<>(changedValues));
        changedValues.clear();
        return p;
    }

    public TrainValuesPayload allValues() {
        return new TrainValuesPayload(new HashMap<>(values));
    }

    public Set<String> barrierNames() {
        return barriers.keySet();
    }

    /** Opens, breaks or removes a dynamic part, or puts it back. */
    public void setOpen(int carriage, String part, boolean isOpen) {
        String key = carriage + "/" + part;
        if (isOpen ? open.add(key) : open.remove(key)) {
            rebuildSolid();
            stateDirty = true;
        }
    }

    /** Puts the train somewhere else at once. Only for checkpoints, resets and tests. */
    public void relocate(double at) {
        reset(at);
        speed = 0;
        accel = 0;
        stateDirty = true;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("route", route.id());
        tag.putDouble("s", s);
        tag.putDouble("speed", speed);
        tag.putDouble("throttle", throttle);
        tag.putDouble("brake", brake);
        tag.putBoolean("emergency", emergencyBrake);
        ListTag parts = new ListTag();
        open.forEach(p -> parts.add(StringTag.valueOf(p)));
        tag.put("open", parts);
        CompoundTag b = new CompoundTag();
        barriers.forEach(b::putDouble);
        tag.put("barriers", b);
        CompoundTag caps = new CompoundTag();
        speedCaps.forEach(caps::putDouble);
        tag.put("caps", caps);
        CompoundTag v = new CompoundTag();
        values.forEach(v::putFloat);
        tag.put("values", v);
        return tag;
    }

    static Train load(CompoundTag tag) {
        Train t = new Train(RailRoute.get(tag.getString("route")), tag.getDouble("s"));
        t.speed = tag.getDouble("speed");
        t.throttle = tag.getDouble("throttle");
        t.brake = tag.getDouble("brake");
        t.emergencyBrake = tag.getBoolean("emergency");
        tag.getList("open", Tag.TAG_STRING).forEach(p -> t.open.add(p.getAsString()));
        CompoundTag b = tag.getCompound("barriers");
        b.getAllKeys().forEach(k -> t.barriers.put(k, b.getDouble(k)));
        CompoundTag caps = tag.getCompound("caps");
        caps.getAllKeys().forEach(k -> t.speedCaps.put(k, caps.getDouble(k)));
        CompoundTag v = tag.getCompound("values");
        v.getAllKeys().forEach(k -> t.values.put(k, v.getFloat(k)));
        t.rebuildSolid();
        return t;
    }
}
