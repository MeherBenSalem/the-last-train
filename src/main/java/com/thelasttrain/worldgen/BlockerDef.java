package com.thelasttrain.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One gate, door or heap of rubble that can block the track, from "blockers" in blocks.json. Boxes and offsets are in blocks along the
 * track: x to the left, y up from the rail top, z forward.
 *
 * @param passableAt how far it must be open before the train may pass, 0 to 1
 * @param clears how the closed volume gives way: up, sides, jaws, or all at once
 * @param solid volume that is solid while closed
 * @param frame always solid, for the left side and mirrored to the right
 * @param rest solid while open, or null
 */
public record BlockerDef(String anchor, boolean rubble, boolean startsClosed, int openTicks, int closeTicks, float passableAt, String ease, String clears,
                         @Nullable AABB solid, List<AABB> frame, @Nullable AABB rest, String sound, @Nullable String endSound, @Nullable String endFx,
                         boolean shake, List<Part> parts) {
    /** One model of a gate. Turns are in degrees around x, y and z. "when" is null, "open" or "not_open". */
    public record Part(String model, Vec3 closed, Vec3 open, Vec3 closedTurn, Vec3 openTurn, float from, float to, int repeat, Vec3 step, double hideAbove,
                       @Nullable String when) {}

    private static final Map<String, BlockerDef> ALL = new LinkedHashMap<>();

    static {
        MapBlocks.DATA.getAsJsonObject("blockers").entrySet().forEach(e -> ALL.put(e.getKey(), read(e.getKey(), e.getValue().getAsJsonObject())));
    }

    public static Map<String, BlockerDef> all() {
        return ALL;
    }

    public static BlockerDef get(String anchor) {
        BlockerDef d = ALL.get(anchor);
        if (d == null) {
            throw new IllegalArgumentException("Nothing can block the track at " + anchor + ". Known: " + ALL.keySet());
        }
        return d;
    }

    private static BlockerDef read(String anchor, JsonObject o) {
        List<Part> parts = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("parts")) {
            JsonObject p = e.getAsJsonObject();
            Vec3 closed = vec(p, "closed", Vec3.ZERO);
            Vec3 turn = vec(p, "closed_turn", Vec3.ZERO);
            JsonArray w = p.getAsJsonArray("window");
            parts.add(new Part(p.get("model").getAsString(), closed, vec(p, "open", closed), turn, vec(p, "open_turn", turn),
                w == null ? 0 : w.get(0).getAsFloat(), w == null ? 1 : w.get(1).getAsFloat(), p.has("repeat") ? p.get("repeat").getAsInt() : 1,
                vec(p, "step", Vec3.ZERO), p.has("hide_above") ? p.get("hide_above").getAsDouble() : Double.MAX_VALUE, text(p, "when")));
        }
        List<AABB> frame = new ArrayList<>();
        if (o.has("frame")) {
            o.getAsJsonArray("frame").forEach(b -> frame.add(box(b.getAsJsonArray())));
        }
        return new BlockerDef(anchor, o.get("kind").getAsString().equals("rubble"), o.get("initial").getAsString().equals("closed"),
            Math.round(o.get("open_s").getAsFloat() * 20), Math.round(o.get("close_s").getAsFloat() * 20), o.get("passable_at").getAsFloat(),
            o.has("ease") ? o.get("ease").getAsString() : "motor", o.has("clears") ? o.get("clears").getAsString() : "all",
            o.has("solid") ? box(o.getAsJsonArray("solid")) : null, List.copyOf(frame), o.has("rest") ? box(o.getAsJsonArray("rest")) : null,
            o.get("sound").getAsString(), text(o, "end_sound"), text(o, "end_fx"), o.has("shake") && o.get("shake").getAsBoolean(), List.copyOf(parts));
    }

    @Nullable
    private static String text(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : null;
    }

    private static Vec3 vec(JsonObject o, String key, Vec3 otherwise) {
        JsonArray a = o.getAsJsonArray(key);
        return a == null ? otherwise : new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    /** [left0, left1, up0, up1, forward0, forward1] */
    private static AABB box(JsonArray a) {
        return new AABB(a.get(0).getAsDouble(), a.get(2).getAsDouble(), a.get(4).getAsDouble(), a.get(1).getAsDouble(), a.get(3).getAsDouble(), a.get(5).getAsDouble());
    }

    /** Share of the opening time that has passed: 0 closed, 1 open. {@code since} is when the movement began. */
    public float openness(boolean closed, long since, double now) {
        int ticks = closed ? closeTicks : openTicks;
        float t = ticks == 0 ? 1 : (float) Mth.clamp((now - since) / ticks, 0, 1);
        return closed ? 1 - t : t;
    }

    /** The start time that makes a movement carry on from {@code openness} instead of jumping. */
    long startFrom(boolean closed, float openness, long now) {
        return now - Math.round(closed ? (1 - openness) * closeTicks : openness * openTicks);
    }

    /** Where the moving parts are at this openness: 0 closed, 1 open. */
    public float eased(boolean closed, float u) {
        if (closed && ease.equals("drop")) {     // falls, hits the sill and settles
            float t = 1 - u;
            float fall = Math.min(1, (t / 0.84F) * (t / 0.84F));
            return 1 - fall + (t > 0.84F ? 0.016F * Mth.sin(Mth.PI * (t - 0.84F) / 0.16F) : 0);
        }
        return ease.equals("motor") ? u * u * (3 - 2 * u) : u * u * u * (u * (u * 6 - 15) + 10);
    }

    /** Whether the moving parts leave the block centred at these track coordinates free. */
    boolean isFree(double left, double up, float eased) {
        if (solid == null) {
            return true;
        }
        double h = solid.maxY;
        return switch (clears) {
            case "up" -> up + 0.5 <= eased * (h + 0.3);
            case "sides" -> Math.abs(left) + 0.5 <= eased * (solid.maxX + 0.5);
            case "jaws" -> up - 0.5 >= 4.1 * (1 - eased) - 0.05 && up + 0.5 <= 4.1 + eased * (h - 3.7);
            default -> eased > 0;
        };
    }
}
