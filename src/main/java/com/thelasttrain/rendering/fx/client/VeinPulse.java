package com.thelasttrain.rendering.fx.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** Lets a creature's renderer light its veins in step with {@code fx.colossus_vein_pulse}: multiply the glow layer by {@link #of}. */
public final class VeinPulse {
    private record Pulse(long start, int duration, float strength) {}

    private static final Map<Integer, Pulse> RUNNING = new HashMap<>();

    private VeinPulse() {}

    static void start(int entity, float strength, int duration) {
        if (entity >= 0) {
            RUNNING.put(entity, new Pulse(Minecraft.getInstance().level.getGameTime(), Math.max(1, duration), strength));
        }
    }

    /** Two beats, the first one stronger. */
    static float wave(float t) {
        return (float) (Math.exp(-Math.pow((t - 0.18) / 0.10, 2)) + 0.6 * Math.exp(-Math.pow((t - 0.52) / 0.14, 2)));
    }

    /** Extra glow of an entity's veins, 0 at rest and about 1 on the beat. */
    public static float of(int entity, float partial) {
        Pulse p = RUNNING.get(entity);
        if (p == null || Minecraft.getInstance().level == null) {
            return 0;
        }
        float t = (Minecraft.getInstance().level.getGameTime() - p.start + partial) / p.duration;
        if (t >= 1 || t < 0) {
            RUNNING.remove(entity);
            return 0;
        }
        return Mth.clamp(wave(t) * p.strength, 0, 2);
    }
}
