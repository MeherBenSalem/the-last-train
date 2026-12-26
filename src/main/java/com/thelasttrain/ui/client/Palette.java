package com.thelasttrain.ui.client;

import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** The interface's few colours: warm white type, amber for attention, red for danger, on near-black. */
public final class Palette {
    public static final int INK = 0xFFF0EBE0;
    public static final int DIM = 0xFFBDB7AA;
    public static final int FAINT = 0xFF8A857B;
    public static final int AMBER = 0xFFF5A63C;
    public static final int RED = 0xFFF0502F;
    public static final int GREEN = 0xFFA9C46C;
    public static final int COLD = 0xFF9CC4DC;
    public static final int PANEL = 0xFF0B0D0E;
    public static final int BLACK = 0xFF000000;

    private Palette() {}

    /** Multiplies the opacity. */
    public static int a(int color, float alpha) {
        int a = Math.round(FastColor.ARGB32.alpha(color) * Mth.clamp(alpha, 0, 1));
        return a << 24 | color & 0xFFFFFF;
    }

    public static int mix(int from, int to, float t) {
        return FastColor.ARGB32.lerp(Mth.clamp(t, 0, 1), from, to);
    }

    /** White while healthy, amber when it needs attention, red when critical. */
    public static int health(float share) {
        return share > 0.6F ? INK : share > 0.3F ? AMBER : RED;
    }
}
