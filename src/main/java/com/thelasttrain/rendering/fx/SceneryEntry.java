package com.thelasttrain.rendering.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;

/**
 * One checked entry of a scenery file. Every value is read here, once, when the file is loaded: tick and render only use the fields, so a
 * wrong entry is left out with a line in the log and can never stop the game later.
 */
public final class SceneryEntry {
    public static final Set<String> KINDS = Set.of("lamp", "searchlight", "beacon", "lighthouse", "fire", "smokestack", "smoke", "machine", "arc",
        "steam", "explosion", "funnel");
    public static final Set<String> MACHINES = Set.of("fan", "gear", "pump", "crane", "radar");

    public final String kind;
    public final String group;
    public final boolean on;
    /** Where it is: {@code pos}, else {@code anchor} with {@code ahead} and {@code side} seen from the way it faces, else {@code s} with {@code side};
     * {@code dy} is added to the last two. */
    @Nullable
    public final double[] pos;
    @Nullable
    public final String anchor;
    public final double s;
    /** Blocks to the left. */
    public final float side;
    public final float ahead;
    public final float dy;
    public final boolean ground;
    /** Degrees. */
    public final float yaw;
    public final int rgb;
    public final float radius;
    public final float scale;
    public final double reach;
    public final boolean smoke;
    public final boolean fire;
    public final boolean down;
    public final boolean rotate;
    public final float flicker;
    public final float power;
    public final float angle;
    public final float sweep;
    public final float speed;
    public final float pitch;
    public final float length;
    public final float chance;
    public final float spread;
    public final int every;
    public final String type;

    /** @param placed whether the entry must say where it is; entries for blocks need not */
    public SceneryEntry(JsonObject o, boolean placed) {
        kind = text(o, "kind", "");
        check(KINDS.contains(kind), "unknown kind '" + kind + "'");
        group = text(o, "group", "");
        on = num(o, "on", 1) > 0;
        if (o.has("pos")) {
            JsonArray p = o.getAsJsonArray("pos");
            check(p.size() == 3, "pos needs three numbers");
            pos = new double[] {p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()};
        } else {
            pos = null;
        }
        anchor = o.has("anchor") ? text(o, "anchor", "") : null;
        check(!placed || pos != null || anchor != null || o.has("s"), "no pos, anchor or s");
        s = o.has("s") ? o.get("s").getAsDouble() : 0;
        side = num(o, "side", 0);
        ahead = num(o, "ahead", 0);
        dy = num(o, "dy", placed ? 0 : 0.5F);
        ground = num(o, "ground", 0) > 0;
        yaw = num(o, "yaw", 0);
        String colour = text(o, "color", "#FFC98A");
        check(colour.matches("#[0-9A-Fa-f]{6}"), "color must look like #FFC98A");
        rgb = Integer.parseInt(colour.substring(1), 16);
        radius = num(o, "radius", 9);
        scale = num(o, "scale", 1);
        reach = num(o, "reach", switch (kind) {
            case "explosion", "smokestack", "searchlight", "lighthouse", "funnel" -> 420;
            case "beacon" -> 260;
            case "machine", "fire" -> 150;
            default -> 90;
        });
        smoke = num(o, "smoke", 1) > 0;
        fire = num(o, "fire", 0) > 0;
        down = num(o, "down", 0) > 0;
        rotate = num(o, "rotate", 0) > 0;
        flicker = num(o, "flicker", 0.25F);
        power = num(o, "power", 1);
        angle = num(o, "angle", kind.equals("searchlight") ? 6 : 38);
        sweep = num(o, "sweep", 55);
        speed = num(o, "speed", 1);
        pitch = num(o, "pitch", -14);
        length = num(o, "length", kind.equals("machine") ? 7 : 90);
        chance = num(o, "chance", 0.05F);
        spread = num(o, "spread", 30);
        every = (int) num(o, "every", 260);
        check(every > 0, "every must be at least 1");
        type = text(o, "type", "fan");
        check(!kind.equals("machine") || MACHINES.contains(type), "unknown machine '" + type + "'");
    }

    /** The entries of one file; a bad one is logged with its number and left out. */
    public static List<SceneryEntry> read(JsonObject file, String name) {
        List<SceneryEntry> out = new ArrayList<>();
        if (!(file.get("items") instanceof JsonArray items)) {
            LastTrain.LOG.error("{} has no list of items", name);
            return out;
        }
        for (int i = 0; i < items.size(); i++) {
            SceneryEntry e = readOne(items.get(i), true, name, "item " + i);
            if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    /** Null, with a line in the log, when the entry cannot be used. */
    @Nullable
    public static SceneryEntry readOne(JsonElement json, boolean placed, String name, String where) {
        try {
            return new SceneryEntry(json.getAsJsonObject(), placed);
        } catch (RuntimeException e) {
            LastTrain.LOG.error("{}, {} is left out: {} in {}", name, where, e.toString(), json);
            return null;
        }
    }

    /** Map files say true and false where others say 1 and 0; both mean the same. */
    static float num(JsonObject o, String key, float fallback) {
        if (!o.has(key)) {
            return fallback;
        }
        JsonPrimitive v = o.getAsJsonPrimitive(key);
        float n = v.isBoolean() ? (v.getAsBoolean() ? 1 : 0) : v.getAsFloat();
        check(Float.isFinite(n), key + " is not a number");
        return n;
    }

    private static String text(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static void check(boolean ok, String problem) {
        if (!ok) {
            throw new IllegalArgumentException(problem);
        }
    }
}
