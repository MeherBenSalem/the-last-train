package com.thelasttrain.combat.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.combat.Tuning;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where an item sits in the hands and in the inventory, from {@code data/lasttrain/lasttrain/combat/view.json}. The previewer in
 * tools/modelkit/combat reads the same file. Positions are model units, rotations degrees about right, up and back.
 */
record Handling(Vector3f hip, Vector3f hipRot, float aimDistance, float armScale, Vector3f elbowRight, Vector3f elbowLeft, Vector3f sprint,
                Vector3f sprintRot, Vector3f tpOffset, Vector3f tpRot, float tpScale, Vector3f guiRot, float slideRelease) {
    private static final JsonObject FILE = read();
    private static final Map<String, Handling> ALL = new HashMap<>();

    private static JsonObject read() {
        try (var in = Tuning.class.getResourceAsStream("/data/lasttrain/lasttrain/combat/view.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Handling of(String id) {
        return ALL.computeIfAbsent(id, k -> new Handling(vec(k, "hip"), vec(k, "hip_rot"), value(k, "aim_distance").getAsFloat(), value(k, "arm_scale").getAsFloat(),
            vec(k, "elbow_right"), vec(k, "elbow_left"), vec(k, "sprint"), vec(k, "sprint_rot"), vec(k, "tp_offset"), vec(k, "tp_rot"), value(k, "tp_scale").getAsFloat(),
            vec(k, "gui_rot"), value(k, "slide_release").getAsFloat()));
    }

    private static JsonElement value(String id, String key) {
        JsonObject own = FILE.getAsJsonObject(id);
        return own != null && own.has(key) ? own.get(key) : FILE.getAsJsonObject("default").get(key);
    }

    private static Vector3f vec(String id, String key) {
        JsonArray a = value(id, key).getAsJsonArray();
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    static Quaternionf turn(Vector3f degrees) {
        return new Quaternionf().rotateZ((float) Math.toRadians(degrees.z)).rotateY((float) Math.toRadians(degrees.y)).rotateX((float) Math.toRadians(degrees.x));
    }
}
