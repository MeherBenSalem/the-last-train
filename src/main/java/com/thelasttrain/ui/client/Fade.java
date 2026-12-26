package com.thelasttrain.ui.client;

import net.minecraft.util.Mth;

/** A value from 0 to 1 that eases towards on or off in real time. */
public final class Fade {
    private float v;

    float to(boolean on, float in, float out, float dt) {
        v = Mth.clamp(v + (on ? dt / in : -dt / out), 0, 1);
        return value();
    }

    /** Smoothed. */
    float value() {
        return v * v * (3 - 2 * v);
    }

    void set(float value) {
        v = value;
    }

    /** Fast start, soft landing. */
    public static float out(float t) {
        t = 1 - Mth.clamp(t, 0, 1);
        return 1 - t * t * t;
    }

    /** 0 to 1 to 0 over a lifetime, in seconds. */
    public static float envelope(float age, float length, float in, float out) {
        return smooth(Math.min(age / in, (length - age) / out));
    }

    public static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
