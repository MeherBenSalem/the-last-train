package com.thelasttrain.train;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Static layout of one carriage type, in carriage-local coordinates. Written by tools/modelkit together with the geometry. */
public final class CarriageDef {
    public static final double LENGTH = 16.0;
    public static final double GAP = 1.0;

    public final String id;
    /** Always solid. */
    public final AABB[] boxes;
    /** Solid while the part of the same name is closed or present. */
    public final Map<String, AABB[]> dynamic;
    /** Boxes of an installed upgrade, solid once the value "carriage/name" reaches 1. */
    public final Map<String, AABB[]> mounts;
    public final AABB[] ladders;
    /** Feet inside any of these: the entity rides this carriage. */
    public final AABB[] ride;
    /** The untouched JSON, for systems that read their own sections (parts, nav, lights, emitters, mounts, seats). */
    public final JsonObject raw;

    private CarriageDef(JsonObject json) {
        this.id = json.get("id").getAsString();
        this.boxes = readBoxes(json.getAsJsonArray("boxes"));
        Map<String, AABB[]> dyn = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("dynamic").entrySet()) {
            dyn.put(e.getKey(), readBoxes(e.getValue().getAsJsonArray()));
        }
        this.dynamic = dyn;
        Map<String, AABB[]> up = new LinkedHashMap<>();
        if (json.has("mounts")) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("mounts").entrySet()) {
                JsonArray solids = e.getValue().getAsJsonObject().getAsJsonArray("solids");
                if (solids != null && !solids.isEmpty()) {
                    up.put(e.getKey(), readBoxes(solids));
                }
            }
        }
        this.mounts = up;
        this.ladders = readBoxes(json.getAsJsonArray("ladders"));
        this.ride = readBoxes(json.getAsJsonArray("ride"));
        this.raw = json;
    }

    public static AABB readBox(JsonArray a) {
        return new AABB(
            a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(),
            a.get(3).getAsDouble(), a.get(4).getAsDouble(), a.get(5).getAsDouble());
    }

    private static AABB[] readBoxes(JsonArray array) {
        List<AABB> out = new ArrayList<>(array.size());
        for (JsonElement e : array) {
            out.add(readBox(e.getAsJsonArray()));
        }
        return out.toArray(AABB[]::new);
    }

    public static CarriageDef load(String id) {
        try (InputStream in = CarriageDef.class.getResourceAsStream("/lasttrain/carriages/" + id + ".json")) {
            if (in == null) {
                throw new IllegalStateException("Unknown carriage: " + id);
            }
            return new CarriageDef(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public boolean rides(Vec3 local, double margin) {
        for (AABB b : ride) {
            if (local.x >= b.minX - margin && local.x <= b.maxX + margin && local.y >= b.minY - margin && local.y <= b.maxY + margin
                && local.z >= b.minZ - margin && local.z <= b.maxZ + margin) {
                return true;
            }
        }
        return false;
    }
}
