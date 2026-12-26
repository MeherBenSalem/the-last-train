package com.thelasttrain.environment;

import com.thelasttrain.environment.Look.Key;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/** What missions changed about the planned environment. The server owns one and sends it whole; each client keeps the last one received. */
public final class EnvironmentState {
    /** A stretch of the line, from arc length to arc length, that has fallen. */
    public record Gap(double from, double to) {}

    /** False in worlds without the adventure, where vanilla sky and weather stay untouched. */
    public boolean active;
    Look override = Look.empty();
    /** The override before the latest change, so that a transition starts from what was visible. */
    Look previous = Look.empty();
    /** The atmosphere zone the override belongs to; it fades once the train leaves. Empty: until replaced. */
    String zone = "";
    long changedAt;
    int duration = 1;
    public final Map<String, Boolean> scenery = new TreeMap<>();
    public final List<Gap> gaps = new ArrayList<>();

    /** Starts a transition from the look visible now to new values. An empty look returns to the plan. */
    void change(Look to, String inZone, long now, int ticks) {
        previous = settled(now);
        override = to;
        zone = inZone;
        changedAt = now;
        duration = Math.max(1, ticks);
    }

    private Look settled(long now) {
        return progress(now, 0) >= 1 ? override : previous;
    }

    float progress(long now, float partial) {
        float t = Mth.clamp((now - changedAt + partial) / duration, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** The look at arc length {@code s}. */
    public Look look(double s, long now, float partial) {
        Look before = Atmosphere.at(s).towards(previous, 1);
        Look after = Atmosphere.at(s).towards(override, 1);
        return before.towards(after, progress(now, partial));
    }

    public CompoundTag save(long now) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("active", active);
        t.put("override", write(override));
        t.put("previous", write(previous));
        t.putString("zone", zone);
        t.putLong("age", now - changedAt);
        t.putInt("duration", duration);
        CompoundTag groups = new CompoundTag();
        scenery.forEach(groups::putBoolean);
        t.put("scenery", groups);
        ListTag g = new ListTag();
        for (Gap gap : gaps) {
            CompoundTag c = new CompoundTag();
            c.putDouble("from", gap.from);
            c.putDouble("to", gap.to);
            g.add(c);
        }
        t.put("gaps", g);
        return t;
    }

    public void load(CompoundTag t, long now) {
        active = t.getBoolean("active");
        override = read(t.getCompound("override"));
        previous = read(t.getCompound("previous"));
        zone = t.getString("zone");
        changedAt = now - t.getLong("age");
        duration = Math.max(1, t.getInt("duration"));
        scenery.clear();
        CompoundTag groups = t.getCompound("scenery");
        groups.getAllKeys().forEach(k -> scenery.put(k, groups.getBoolean(k)));
        gaps.clear();
        for (Tag e : t.getList("gaps", Tag.TAG_COMPOUND)) {
            gaps.add(new Gap(((CompoundTag) e).getDouble("from"), ((CompoundTag) e).getDouble("to")));
        }
    }

    private static CompoundTag write(Look l) {
        CompoundTag t = new CompoundTag();
        for (Key k : Key.values()) {
            if (l.has(k)) {
                t.putFloat(k.name(), l.get(k));
            }
        }
        return t;
    }

    private static Look read(CompoundTag t) {
        Look l = Look.empty();
        for (Key k : Key.values()) {
            if (t.contains(k.name())) {
                l.set(k, t.getFloat(k.name()));
            }
        }
        return l;
    }
}
