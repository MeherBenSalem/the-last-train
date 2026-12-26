package com.thelasttrain.creatures;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Lengths, beats and walking speeds of a creature's animations, read from the very file the client plays, so that a blow lands when it looks like it.
 * stride: blocks per second at which feet or hands do not slide, 0 for clips that ignore speed. */
public record Timeline(int ticks, List<Beat> beats, double stride) {
    public record Beat(int tick, String name) {}

    private static final Map<String, Map<String, Timeline>> ALL = new ConcurrentHashMap<>();

    public static Timeline of(String creature, String clip) {
        Timeline t = ALL.computeIfAbsent(creature, Timeline::load).get(clip);
        if (t == null) {
            throw new IllegalArgumentException(creature + " has no animation " + clip);
        }
        return t;
    }

    public static Map<String, Timeline> all(String creature) {
        return ALL.computeIfAbsent(creature, Timeline::load);
    }

    private static Map<String, Timeline> load(String creature) {
        String path = "/assets/lasttrain/animations/entity/" + creature + ".animation.json";
        try (InputStream in = Timeline.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            Map<String, Timeline> out = new HashMap<>();
            JsonObject clips = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animations");
            for (Map.Entry<String, JsonElement> e : clips.entrySet()) {
                JsonObject clip = e.getValue().getAsJsonObject();
                List<Beat> beats = new ArrayList<>();
                if (clip.has("timeline")) {
                    for (Map.Entry<String, JsonElement> b : clip.getAsJsonObject("timeline").entrySet()) {
                        beats.add(new Beat((int) Math.round(Double.parseDouble(b.getKey()) * 20), b.getValue().getAsString().replace(";", "")));
                    }
                }
                out.put(e.getKey(), new Timeline((int) Math.round(clip.get("animation_length").getAsDouble() * 20), List.copyOf(beats),
                    clip.has("stride") ? clip.get("stride").getAsDouble() : 0));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
