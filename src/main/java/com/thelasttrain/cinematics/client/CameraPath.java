package com.thelasttrain.cinematics.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A camera movement: views with times, in the world or in the frame of a carriage. Saved as JSON under lasttrain/camera_paths/. */
public final class CameraPath {
    /** How the camera gets from one keyframe to the next. */
    public enum Ease {
        /** Flows through the keyframes and rests at both ends. */
        SMOOTH,
        /** Constant speed. */
        LINEAR,
        /** Starts from rest. */
        IN,
        /** Ends at rest. */
        OUT,
        IN_OUT,
        /** Holds the view, then cuts. */
        CUT
    }

    /** @param ease movement from this keyframe to the next */
    public record Key(float time, Vec3 pos, float yaw, float pitch, float roll, float fov, Ease ease) {
        Key at(float t) {
            return new Key(t, pos, yaw, pitch, roll, fov, ease);
        }

        Key with(Ease e) {
            return new Key(time, pos, yaw, pitch, roll, fov, e);
        }

        Key turned(float newYaw) {
            return new Key(time, pos, newYaw, pitch, roll, fov, ease);
        }

        private double value(int i) {
            return switch (i) {
                case 0 -> pos.x;
                case 1 -> pos.y;
                case 2 -> pos.z;
                case 3 -> yaw;
                case 4 -> pitch;
                case 5 -> roll;
                default -> fov;
            };
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final float SHORTEST = 0.05F;

    String name;
    /** The carriage whose axes the positions use, or -1 for the world. */
    int frame = CameraRig.WORLD;
    /** Runs with the game's speed: in slow motion the camera slows down too. */
    boolean gameTime;
    /** The carriage kept in view, or -1. Then the angles of the keyframes do not matter. */
    int aim = -1;
    final List<Key> keys = new ArrayList<>();

    CameraPath(String name) {
        this.name = name;
    }

    float length() {
        return keys.isEmpty() ? 0 : keys.get(keys.size() - 1).time;
    }

    // ------------------------------------------------------------------ editing

    /** Adds a view at its time and keeps the order. Returns its index. */
    int add(Key k) {
        int i = 0;
        while (i < keys.size() && keys.get(i).time <= k.time) {
            i++;
        }
        keys.add(i, k);
        unwrap();
        return i;
    }

    void replace(int i, Key k) {
        keys.set(i, k);
        unwrap();
    }

    void remove(int i) {
        keys.remove(i);
        if (!keys.isEmpty() && keys.get(0).time > 0) {
            float shift = keys.get(0).time;
            keys.replaceAll(k -> k.at(k.time - shift));
        }
        unwrap();
    }

    /** Moves a keyframe in time, and all later ones with it. */
    void retime(int i, float time) {
        float least = i == 0 ? 0 : keys.get(i - 1).time + SHORTEST;
        float shift = (i == 0 ? 0 : Math.max(least, time)) - keys.get(i).time;
        for (int n = i; n < keys.size(); n++) {
            keys.set(n, keys.get(n).at(keys.get(n).time + shift));
        }
    }

    /** Makes every turn go the short way round. */
    private void unwrap() {
        for (int i = 1; i < keys.size(); i++) {
            float before = keys.get(i - 1).yaw;
            keys.set(i, keys.get(i).turned(before + Mth.wrapDegrees(keys.get(i).yaw - before)));
        }
    }

    // ------------------------------------------------------------------ sampling

    int segment(float t) {
        int i = 0;
        while (i < keys.size() - 2 && keys.get(i + 1).time <= t) {
            i++;
        }
        return i;
    }

    private double slope(int i, int v) {
        return (keys.get(i + 1).value(v) - keys.get(i).value(v)) / Math.max(1.0E-4, keys.get(i + 1).time - keys.get(i).time);
    }

    /** Whether the movement after keyframe {@code i} starts from rest, or the one before it ends at rest. */
    private boolean rests(int i) {
        Ease after = i < keys.size() - 1 ? keys.get(i).ease : Ease.CUT;
        Ease before = i > 0 ? keys.get(i - 1).ease : Ease.CUT;
        return after == Ease.IN || after == Ease.IN_OUT || before == Ease.OUT || before == Ease.IN_OUT;
    }

    /**
     * Speed at a keyframe, seen from the movement that starts at it or, with {@code arriving}, from the one that ends there. Both are the
     * same except beside a cut and where an even movement meets a rest, so that the camera never jolts.
     */
    private double speed(int i, int v, boolean arriving) {
        int segment = arriving ? i - 1 : i;
        Ease own = keys.get(segment).ease;
        double slope = slope(segment, v);
        if (own == Ease.LINEAR) {
            return slope;
        }
        int other = arriving ? i : i - 1;
        boolean end = other < 0 || other >= keys.size() - 1 || keys.get(other).ease == Ease.CUT;
        if (end) { // of the path, or beside a cut: at rest, unless the easing asks for speed here
            return own == (arriving ? Ease.IN : Ease.OUT) ? slope * 1.5 : 0;
        }
        if (rests(i)) {
            return 0;
        }
        if (keys.get(other).ease == Ease.LINEAR) {
            return slope(other, v);
        }
        // That of the parabola through the neighbours
        double a = keys.get(i).time - keys.get(i - 1).time;
        double b = keys.get(i + 1).time - keys.get(i).time;
        double before = slope(i - 1, v);
        double after = slope(i, v);
        double through = (before * b + after * a) / (a + b);
        if (v < 3) {
            return through;
        }
        // Angles and lens never overshoot.
        return before * after <= 0 ? 0 : Math.copySign(Math.min(Math.abs(through), 3 * Math.min(Math.abs(before), Math.abs(after))), through);
    }

    /** The view at a time, in the path's frame of reference. */
    Key at(float t) {
        if (keys.size() < 2) {
            return keys.get(0);
        }
        t = Mth.clamp(t, 0, length());
        int i = segment(t);
        Key a = keys.get(i);
        Key b = keys.get(i + 1);
        double h = Math.max(1.0E-4, b.time - a.time);
        double s = Mth.clamp((t - a.time) / h, 0, 1);
        if (a.ease == Ease.CUT) {
            return s < 1 ? a : b;
        }
        double s2 = s * s;
        double s3 = s2 * s;
        double[] out = new double[7];
        for (int v = 0; v < 7; v++) {
            double p = a.value(v);
            double q = b.value(v);
            out[v] = a.ease == Ease.LINEAR ? p + (q - p) * s
                : (2 * s3 - 3 * s2 + 1) * p + (s3 - 2 * s2 + s) * h * speed(i, v, false) + (3 * s2 - 2 * s3) * q + (s3 - s2) * h * speed(i + 1, v, true);
        }
        out[4] = Mth.clamp(out[4], -90, 90);
        out[6] = Mth.clamp(out[6], 3, 130);
        return new Key(t, new Vec3(out[0], out[1], out[2]), (float) out[3], (float) out[4], (float) out[5], (float) out[6], a.ease);
    }

    // ------------------------------------------------------------------ files

    static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("lasttrain").resolve("camera_paths");
    }

    /** Letters, digits, dashes and underscores; anything else could leave the folder. */
    static String safe(String name) {
        String s = name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_");
        return s.isEmpty() ? "path" : s.substring(0, Math.min(48, s.length()));
    }

    static List<String> saved() {
        if (!Files.isDirectory(folder())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    void save() throws IOException {
        name = safe(name);
        JsonObject o = new JsonObject();
        o.addProperty("frame", frame);
        o.addProperty("game_time", gameTime);
        o.addProperty("aim", aim);
        JsonArray list = new JsonArray();
        for (Key k : keys) {
            JsonObject e = new JsonObject();
            e.addProperty("time", k.time);
            JsonArray p = new JsonArray();
            p.add(k.pos.x);
            p.add(k.pos.y);
            p.add(k.pos.z);
            e.add("pos", p);
            e.addProperty("yaw", k.yaw);
            e.addProperty("pitch", k.pitch);
            e.addProperty("roll", k.roll);
            e.addProperty("fov", k.fov);
            e.addProperty("ease", k.ease.name().toLowerCase(Locale.ROOT));
            list.add(e);
        }
        o.add("keys", list);
        Files.createDirectories(folder());
        Path file = folder().resolve(name + ".json");
        Path fresh = folder().resolve(name + ".json.new");
        Files.writeString(fresh, GSON.toJson(o));
        Files.move(fresh, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING); // never leaves half a file behind
    }

    /** Reads a saved path. */
    static CameraPath load(String name) throws IOException {
        CameraPath path = new CameraPath(safe(name));
        try {
            JsonObject o = JsonParser.parseString(Files.readString(folder().resolve(path.name + ".json"))).getAsJsonObject();
            path.frame = Mth.clamp(o.get("frame").getAsInt(), -1, 3);
            path.gameTime = o.get("game_time").getAsBoolean();
            path.aim = Mth.clamp(o.get("aim").getAsInt(), -1, 3);
            float before = -1;
            for (var e : o.getAsJsonArray("keys")) {
                JsonObject k = e.getAsJsonObject();
                JsonArray p = k.getAsJsonArray("pos");
                float time = Math.max(before < 0 ? 0 : before + SHORTEST, k.get("time").getAsFloat());
                path.keys.add(new Key(time, new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()), k.get("yaw").getAsFloat(),
                    k.get("pitch").getAsFloat(), k.get("roll").getAsFloat(), Mth.clamp(k.get("fov").getAsFloat(), 3, 130),
                    Ease.valueOf(k.get("ease").getAsString().toUpperCase(Locale.ROOT))));
                before = time;
            }
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException | NullPointerException | UnsupportedOperationException e) {
            throw new IOException("Not a camera path: " + path.name, e);
        }
        path.unwrap();
        return path;
    }
}
