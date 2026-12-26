package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.environment.EnvironmentData;
import com.thelasttrain.rendering.fx.FxCatalog.Budget;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Look and behaviour of one kind of particle, from environment/particles.json. */
final class ParticleSpec {
    enum Anim { AGE, LOOP, PICK }

    enum Collide { NONE, BOUNCE, STAY, DIE }

    private static final Map<String, ParticleSpec> ALL = new HashMap<>();

    static {
        for (Map.Entry<String, JsonElement> e : EnvironmentData.load("particles").entrySet()) {
            if (e.getValue().isJsonObject()) {
                ALL.put(e.getKey(), new ParticleSpec(e.getValue().getAsJsonObject()));
            }
        }
    }

    final Budget budget;
    final int shape;
    /** First cells of the sprite variants, and frames per variant. */
    final int[] cells;
    final int frames;
    final Anim anim;
    final float size0;
    final float size1;
    final int life0;
    final int life1;
    final int colour0;
    final int colour1;
    final float alpha;
    final float add0;
    final float add1;
    final float glow0;
    final float glow1;
    final float fadeIn;
    final float fadeOut;
    final float soft;
    final float gravity;
    final float drag;
    final float wind;
    final float curl;
    final float spin;
    final float stretch;
    final Collide collide;
    final boolean flat;
    final boolean upright;

    private ParticleSpec(JsonObject o) {
        budget = Budget.valueOf(o.get("cls").getAsString());
        List<String> sprites = new ArrayList<>();
        if (o.get("sprite").isJsonArray()) {
            o.getAsJsonArray("sprite").forEach(s -> sprites.add(s.getAsString()));
        } else {
            sprites.add(o.get("sprite").getAsString());
        }
        switch (sprites.getFirst()) {
            case "glow" -> shape = FxBatch.GLOW;
            case "line" -> shape = FxBatch.LINE;
            default -> shape = FxBatch.SPRITE;
        }
        cells = shape == FxBatch.SPRITE ? sprites.stream().mapToInt(Sprites::first).toArray() : new int[] {0};
        frames = shape == FxBatch.SPRITE ? Sprites.frames(sprites.getFirst()) : 1;
        anim = o.has("anim") ? Anim.valueOf(o.get("anim").getAsString().toUpperCase(java.util.Locale.ROOT)) : Anim.PICK;
        size0 = pair(o, "size", 0, 1);
        size1 = pair(o, "size", 1, 1);
        life0 = (int) pair(o, "life", 0, 20);
        life1 = (int) pair(o, "life", 1, 20);
        colour0 = Integer.parseInt(o.getAsJsonArray("color").get(0).getAsString().substring(1), 16);
        colour1 = Integer.parseInt(o.getAsJsonArray("color").get(1).getAsString().substring(1), 16);
        alpha = o.get("alpha").getAsFloat();
        add0 = pair(o, "add", 0, 0);
        add1 = pair(o, "add", 1, 0);
        glow0 = pair(o, "glow", 0, 0);
        glow1 = pair(o, "glow", 1, 0);
        fadeIn = pair(o, "fade", 0, 0);
        fadeOut = pair(o, "fade", 1, 1);
        soft = num(o, "soft", 0);
        gravity = num(o, "grav", 0);
        drag = num(o, "drag", 0.98F);
        wind = num(o, "wind", 0);
        curl = num(o, "curl", 0);
        spin = num(o, "spin", 0);
        stretch = num(o, "stretch", 0);
        collide = o.has("collide") ? Collide.valueOf(o.get("collide").getAsString().toUpperCase(java.util.Locale.ROOT)) : Collide.NONE;
        flat = o.has("flat");
        upright = o.has("upright");
    }

    static ParticleSpec get(String name) {
        ParticleSpec s = ALL.get(name);
        if (s == null) {
            throw new IllegalArgumentException("Unknown particle: " + name);
        }
        return s;
    }

    private static float num(JsonObject o, String key, float fallback) {
        return o.has(key) ? o.get(key).getAsFloat() : fallback;
    }

    private static float pair(JsonObject o, String key, int i, float fallback) {
        JsonArray a = o.getAsJsonArray(key);
        return a == null ? fallback : a.get(i).getAsFloat();
    }
}
