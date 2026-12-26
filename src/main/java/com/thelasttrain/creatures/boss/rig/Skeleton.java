package com.thelasttrain.creatures.boss.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.joml.Vector3f;

/**
 * Bones and clips of one boss, read from the same model and animation files that are drawn. The server uses them too: weak points, blows and
 * footprints are where the picture shows them.
 *
 * <p>Coordinates are the game's (the file's X negated) in model units, 16 to a block. The creature faces -Z and its left is -X.
 */
public final class Skeleton {
    public static final Skeleton COLOSSUS = load("colossus");
    public static final Skeleton BRUTE = load("brute");

    public final String id;
    public final String[] names;
    /** Index of the parent bone, or -1. Parents always come first. */
    public final int[] parent;
    /** Joints in the bind pose. */
    public final Vector3f[] pivot;
    private final Map<String, Integer> index = new HashMap<>();
    private final Map<String, Clip> clips = new LinkedHashMap<>();

    private Skeleton(String id) {
        this.id = id;
        JsonArray bones = read("geo/entity/boss/" + id + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        names = new String[bones.size()];
        parent = new int[names.length];
        pivot = new Vector3f[names.length];
        for (int i = 0; i < names.length; i++) {
            JsonObject b = bones.get(i).getAsJsonObject();
            names[i] = b.get("name").getAsString();
            parent[i] = b.has("parent") ? bone(b.get("parent").getAsString()) : -1;
            JsonArray p = b.getAsJsonArray("pivot");
            pivot[i] = new Vector3f(-p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
            index.put(names[i], i);
        }
        for (Map.Entry<String, JsonElement> e : read("animations/entity/boss/" + id + ".animation.json").getAsJsonObject("animations").entrySet()) {
            clips.put(e.getKey(), new Clip(e.getKey(), e.getValue().getAsJsonObject(), index));
        }
    }

    private static Skeleton load(String id) {
        return new Skeleton(id);
    }

    /** A model or animation file of this mod. */
    public static JsonObject read(String path) {
        String full = "/assets/" + LastTrain.MOD_ID + "/" + path;
        try (InputStream in = Skeleton.class.getResourceAsStream(full)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + full);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public int bone(String name) {
        Integer i = index.get(name);
        if (i == null) {
            throw new IllegalArgumentException(id + " has no bone " + name);
        }
        return i;
    }

    public Clip clip(String name) {
        Clip c = clips.get(name);
        if (c == null) {
            throw new IllegalArgumentException(id + " has no clip " + name);
        }
        return c;
    }

    public int size() {
        return names.length;
    }

    /** Whether {@code bone} is {@code top} or hangs from it. */
    public boolean under(int bone, int top) {
        for (int b = bone; b >= 0; b = parent[b]) {
            if (b == top) {
                return true;
            }
        }
        return false;
    }
}
