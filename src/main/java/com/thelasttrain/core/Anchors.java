package com.thelasttrain.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriageDef;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Named places on the map, exported by the map builder. All other code refers to places by these names only. */
public final class Anchors {
    /**
     * @param box world-space bounds, or null for a point
     * @param track the exact volume in track coordinates (from s, side, dy to s, side, dy), following curves; null for a point
     * @param s arc length along the route
     * @param side blocks from the track centre, positive to the left
     * @param journalZone scripted destruction is allowed inside the box
     */
    public record Anchor(String name, Vec3 pos, float yaw, @Nullable AABB box, @Nullable AABB track, double s, double side, double dy, boolean journalZone) {
        public boolean contains(Vec3 p) {
            if (box == null || track == null) {
                return pos.distanceToSqr(p) < 9;
            }
            if (!box.inflate(1).contains(p)) {
                return false;
            }
            RailRoute route = RailRoute.get("main");
            double at = route.nearest(p, (track.minX + track.maxX) / 2, track.getXsize() / 2 + 40);
            Vec3 rail = route.position(at);
            Vec3 left = route.pointAt(at, 1, 0).subtract(rail);
            Vec3 d = p.subtract(rail);
            // Half a block of tolerance below, because feet rest exactly on floors.
            return track.expandTowards(0, 0, -0.5).contains(new Vec3(at, d.x * left.x + d.z * left.z, d.y));
        }
    }

    private static final Map<String, Anchor> ALL = load();

    private Anchors() {}

    private static Map<String, Anchor> load() {
        Map<String, Anchor> out = new LinkedHashMap<>();
        try (InputStream in = Anchors.class.getResourceAsStream("/lasttrain/anchors.json")) {
            if (in == null) {
                return out;
            }
            JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("anchors");
            for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                var p = o.getAsJsonArray("pos");
                AABB box = null;
                AABB track = null;
                if (o.has("track_box")) {
                    var t = o.getAsJsonArray("track_box");
                    track = new AABB(t.get(0).getAsDouble(), t.get(2).getAsDouble(), t.get(4).getAsDouble(),
                        t.get(1).getAsDouble(), t.get(3).getAsDouble(), t.get(5).getAsDouble());
                }
                if (o.has("box") && o.get("box").isJsonObject()) {
                    var a = o.getAsJsonObject("box").getAsJsonArray("min");
                    var b = o.getAsJsonObject("box").getAsJsonArray("max");
                    var flat = a.deepCopy();
                    flat.addAll(b);
                    box = CarriageDef.readBox(flat);
                }
                out.put(e.getKey(), new Anchor(e.getKey(), new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()),
                    o.get("facing").getAsFloat(), box, track, o.get("s").getAsDouble(), o.get("side").getAsDouble(), o.get("dy").getAsDouble(),
                    o.has("journal_zone") && o.get("journal_zone").getAsBoolean()));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Anchor get(String name) {
        Anchor a = ALL.get(name);
        if (a == null) {
            throw new IllegalArgumentException("Unknown map anchor: " + name);
        }
        return a;
    }

    public static boolean exists(String name) {
        return ALL.containsKey(name);
    }

    public static Collection<Anchor> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }
}
