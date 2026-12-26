package com.thelasttrain.rendering.fx.client;

import javax.annotation.Nullable;

/** Entry point for the camera mixin. */
public final class CameraShift {
    private CameraShift() {}

    /** Shift in camera axes {right, up, forward}, or null when the camera is still. */
    @Nullable
    public static float[] at(float partial) {
        float[] s = CameraShake.now(partial);
        return s[0] == 0 && s[1] == 0 && s[2] == 0 ? null : s;
    }
}
