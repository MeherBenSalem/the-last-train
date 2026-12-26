package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.environment.EnvironmentData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** The particle atlas drawn by tools/modelkit/fx/particles.py. */
final class Sprites {
    static final ResourceLocation ATLAS = LastTrain.id("textures/fx/particles.png");
    static final ResourceLocation NOISE = LastTrain.id("textures/fx/noise.png");
    private static final Map<String, int[]> INDEX = new HashMap<>();
    private static final int COLUMNS;

    static {
        JsonObject json = EnvironmentData.load("sprites");
        COLUMNS = json.get("columns").getAsInt();
        json.getAsJsonObject("sprites").entrySet().forEach(e -> INDEX.put(e.getKey(),
            new int[] {e.getValue().getAsJsonArray().get(0).getAsInt(), e.getValue().getAsJsonArray().get(1).getAsInt()}));
    }

    private Sprites() {}

    static int first(String name) {
        int[] s = INDEX.get(name);
        if (s == null) {
            throw new IllegalArgumentException("Unknown particle sprite: " + name);
        }
        return s[0];
    }

    static int frames(String name) {
        return INDEX.get(name)[1];
    }

    static float u(int cell) {
        return (float) (cell % COLUMNS) / COLUMNS;
    }

    static float v(int cell) {
        return (float) (cell / COLUMNS) / COLUMNS;
    }

    static float size() {
        return 1F / COLUMNS;
    }

    static float[] cell(String name, int frame) {
        int c = first(name) + frame % frames(name);
        return new float[] {u(c), v(c), u(c) + size(), v(c) + size()};
    }
}
