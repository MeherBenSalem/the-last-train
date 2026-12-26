package com.thelasttrain.combat.client;

/** A damped spring. Weapons hang on a few of these, which gives them weight and follow-through. */
final class Spring {
    private final float stiffness;
    private final float damping;
    float x;
    private float v;

    /** @param rate how fast it answers, in radians per second; {@code ratio} 1 never overshoots, 0.5 overshoots visibly */
    Spring(float rate, float ratio) {
        stiffness = rate * rate;
        damping = 2 * rate * ratio;
    }

    /** Pushes it so that it swings out to about {@code peak}. */
    void kick(float peak) {
        v += peak * (float) Math.sqrt(stiffness) * 2.2F;
    }

    float follow(float target, float dt) {
        for (float left = dt; left > 0; left -= 0.004F) {
            float h = Math.min(left, 0.004F);
            v += ((target - x) * stiffness - v * damping) * h;
            x += v * h;
        }
        return x;
    }

    void reset() {
        x = 0;
        v = 0;
    }
}
