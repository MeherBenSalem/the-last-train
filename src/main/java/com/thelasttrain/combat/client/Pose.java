package com.thelasttrain.combat.client;

import java.util.HashMap;
import java.util.Map;

/** Offsets of bones from rest: rotation in radians, position in model units, scale. Weapon axes: right, up, back. */
final class Pose {
    private static final float[] REST = {0, 0, 0, 0, 0, 0, 1, 1, 1};

    private final Map<String, float[]> bones = new HashMap<>();

    float[] edit(String bone) {
        return bones.computeIfAbsent(bone, k -> REST.clone());
    }

    float[] of(String bone) {
        return bones.getOrDefault(bone, REST);
    }

    boolean moves(String bone) {
        return bones.containsKey(bone);
    }

    /** Replaces the bones that {@code other} moves, by a share. */
    void override(Pose other, float share) {
        other.bones.forEach((bone, y) -> {
            float[] o = edit(bone);
            for (int k = 0; k < 9; k++) {
                o[k] += (y[k] - o[k]) * share;
            }
        });
    }

    /** {@code t} 0 gives {@code a}, 1 gives {@code b}. */
    static Pose mix(Pose a, Pose b, float t) {
        if (t <= 0) {
            return a;
        }
        if (t >= 1) {
            return b;
        }
        Pose out = new Pose();
        for (Pose side : new Pose[] {a, b}) {
            for (String bone : side.bones.keySet()) {
                float[] x = a.of(bone);
                float[] y = b.of(bone);
                float[] o = out.edit(bone);
                for (int k = 0; k < 9; k++) {
                    o[k] = x[k] + (y[k] - x[k]) * t;
                }
            }
        }
        return out;
    }
}
