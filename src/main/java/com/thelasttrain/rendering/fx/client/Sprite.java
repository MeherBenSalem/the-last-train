package com.thelasttrain.rendering.fx.client;

import java.util.HashMap;
import java.util.Map;

/** Texture coordinates {u0, v0, u1, v1} of atlas sprites, for renderers outside this package. */
public final class Sprite {
    private static final Map<String, float[][]> CELLS = new HashMap<>();
    public static final float[] STREAK = cell("streak", 0);

    private Sprite() {}

    public static float[] cell(String name, int frame) {
        float[][] all = CELLS.computeIfAbsent(name, k -> {
            float[][] c = new float[Sprites.frames(k)][];
            for (int i = 0; i < c.length; i++) {
                c[i] = Sprites.cell(k, i);
            }
            return c;
        });
        return all[Math.floorMod(frame, all.length)];
    }
}
