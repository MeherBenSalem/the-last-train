package com.thelasttrain.environment;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.environment.Look.Key;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;

/** The planned look of every place along the line. A pure function of the arc length, so clients need no packets to follow it. */
public final class Atmosphere {
    record Zone(String id, double from, double blend, double shift, Look look, float timeEnd) {}

    private static final List<Zone> ZONES = new ArrayList<>();
    private static final JsonObject WEATHER;

    static {
        JsonObject json = EnvironmentData.load("atmosphere");
        JsonObject defaults = json.getAsJsonObject("defaults");
        for (JsonElement e : json.getAsJsonArray("zones")) {
            JsonObject o = e.getAsJsonObject();
            Look look = Look.empty().read(defaults).read(o);
            float end;
            if (o.get("time").isJsonArray()) {
                look.set(Key.TIME, o.getAsJsonArray("time").get(0).getAsFloat());
                end = o.getAsJsonArray("time").get(1).getAsFloat();
            } else {
                end = look.get(Key.TIME);
            }
            ZONES.add(new Zone(o.get("id").getAsString(), o.get("from").getAsDouble(), o.get("blend").getAsDouble(),
                o.has("shift") ? o.get("shift").getAsDouble() : 0, look, end));
        }
        WEATHER = json.getAsJsonObject("weather");
    }

    private Atmosphere() {}

    public static Set<String> weathers() {
        return WEATHER.keySet();
    }

    public static List<String> zones() {
        return ZONES.stream().map(Zone::id).toList();
    }

    /** Where a zone starts, for tests and commands. */
    public static double startOf(String zone) {
        return ZONES.stream().filter(z -> z.id.equals(zone)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown zone: " + zone)).from;
    }

    public static String zoneAt(double s) {
        return ZONES.get(index(s)).id;
    }

    private static int index(double s) {
        int i = 0;
        while (i + 1 < ZONES.size() && s >= ZONES.get(i + 1).from) {
            i++;
        }
        return i;
    }

    /** The values that a named weather changes, or null for an unknown name. */
    @Nullable
    static Look weather(String name) {
        return WEATHER.has(name) ? Look.empty().read(WEATHER.getAsJsonObject(name)) : null;
    }

    public static Look at(double s) {
        Look out = timed(0, s);
        for (int i = 1; i < ZONES.size(); i++) {
            Zone z = ZONES.get(i);
            float t = (float) Mth.clamp((s - (z.from + z.shift - z.blend / 2)) / z.blend, 0, 1);
            if (t <= 0) {
                break;
            }
            out.towards(timed(i, s), t * t * (3 - 2 * t));
        }
        return out;
    }

    private static Look timed(int i, double s) {
        Zone z = ZONES.get(i);
        Look l = z.look.copy();
        if (z.timeEnd != l.get(Key.TIME)) {
            double end = i + 1 < ZONES.size() ? ZONES.get(i + 1).from : com.thelasttrain.railway.RailRoute.get(Environment.MAIN_ROUTE).length();
            l.set(Key.TIME, (float) Mth.clampedLerp(l.get(Key.TIME), z.timeEnd, (s - z.from) / (end - z.from)));
        }
        return l;
    }
}
