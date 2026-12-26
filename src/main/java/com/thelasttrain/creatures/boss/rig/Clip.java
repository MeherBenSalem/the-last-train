package com.thelasttrain.creatures.boss.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** One baked animation. All keys are straight lines; the authoring tool has already smoothed them. */
public final class Clip {
    /** Something that happens at a moment of the clip, such as a foot landing. */
    public record Event(float time, String name) {}

    record Track(float[] times, float[][] values) {
        void sample(float t, float[] out) {
            int last = times.length - 1;
            if (t <= times[0] || last == 0) {
                System.arraycopy(values[0], 0, out, 0, 3);
                return;
            }
            if (t >= times[last]) {
                System.arraycopy(values[last], 0, out, 0, 3);
                return;
            }
            int lo = 0;
            int hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= t) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            float f = (t - times[lo]) / (times[hi] - times[lo]);
            for (int i = 0; i < 3; i++) {
                out[i] = values[lo][i] + (values[hi][i] - values[lo][i]) * f;
            }
        }
    }

    public final String name;
    /** Seconds. */
    public final float length;
    public final boolean loop;
    public final List<Event> events;
    final Track[] rotation;
    final Track[] position;
    final Track[] scale;

    Clip(String name, JsonObject json, Map<String, Integer> bones) {
        this.name = name;
        length = json.get("animation_length").getAsFloat();
        loop = json.has("loop") && json.get("loop").getAsJsonPrimitive().isBoolean() && json.get("loop").getAsBoolean();
        rotation = new Track[bones.size()];
        position = new Track[bones.size()];
        scale = new Track[bones.size()];
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("bones").entrySet()) {
            Integer bone = bones.get(e.getKey());
            if (bone == null) {
                throw new IllegalStateException("Clip " + name + " moves unknown bone " + e.getKey());
            }
            JsonObject channels = e.getValue().getAsJsonObject();
            rotation[bone] = track(channels.getAsJsonObject("rotation"));
            position[bone] = track(channels.getAsJsonObject("position"));
            scale[bone] = track(channels.getAsJsonObject("scale"));
        }
        List<Event> list = new ArrayList<>();
        if (json.has("timeline")) {
            json.getAsJsonObject("timeline").entrySet()
                .forEach(e -> list.add(new Event(Float.parseFloat(e.getKey()), e.getValue().getAsString().replace(";", ""))));
        }
        list.sort(Comparator.comparingDouble(Event::time));
        events = List.copyOf(list);
    }

    private static Track track(JsonObject keys) {
        if (keys == null) {
            return null;
        }
        List<Map.Entry<String, JsonElement>> sorted = new ArrayList<>(keys.entrySet());
        sorted.sort(Comparator.comparingDouble(e -> Double.parseDouble(e.getKey())));
        float[] times = new float[sorted.size()];
        float[][] values = new float[sorted.size()][3];
        for (int i = 0; i < times.length; i++) {
            times[i] = Float.parseFloat(sorted.get(i).getKey());
            JsonArray v = sorted.get(i).getValue().getAsJsonObject().getAsJsonArray("vector");
            for (int a = 0; a < 3; a++) {
                values[i][a] = v.get(a).getAsFloat();
            }
        }
        return new Track(times, values);
    }

    /** Seconds since the start to a time inside the clip. */
    public float wrap(float t) {
        return loop ? t - length * (float) Math.floor(t / length) : Math.clamp(t, 0, length);
    }
}
