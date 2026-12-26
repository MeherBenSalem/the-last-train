package com.thelasttrain.rendering.train.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.util.Mth;

/**
 * How bright the train's lamps are right now, with their flicker. Effects that belong to a lamp, such as the headlight beams, should
 * multiply by these values so that they flicker together with the glass. Client render thread only.
 */
public final class TrainLamps {
    static final String[] HULL = {"0/hull", "1/hull", "2/hull", "3/hull"};
    private static final TrainLamps CURRENT = new TrainLamps();

    private double time;
    private float power = 1;
    private float head;
    private float instruments = 1;
    private float weakest = 1;
    private float speed;
    private float flashes = 1;
    private final float[] mains = {1, 1, 1, 1};

    private TrainLamps() {}

    /** The lamps of the train this client sees. */
    public static TrainLamps get() {
        return CURRENT;
    }

    void update(ClientTrain t, double time, float dt) {
        this.time = time;
        flashes = ClientSettings.flashes();
        speed = (float) (t.speed() * 20);
        float k = 1 - (float) Math.exp(-dt * 9);
        power += (Frame.value(t, "power") - power) * k;
        // The level moves smoothly by itself and falls while the lamps run on the battery. Trains without systems only have on and off.
        head += (t.value("0/headlight_level", t.value("0/headlights", 0)) - head) * (1 - (float) Math.exp(-dt * 30));
        boolean any = Frame.value(t, "battery") > 0.01F || t.value("0/ignition") > 0;
        instruments += ((any ? 1 : 0) - instruments) * k;
        weakest = 1;
        float battery = Frame.value(t, "battery");
        boolean fuse = t.value("1/fuse_box/fault") > 0;
        for (int i = 0; i < 4; i++) {
            float hull = Frame.value(t, HULL[i]);
            weakest = Math.min(weakest, hull);
            // Lamps grow unsteady as the battery runs down, the hull tears open or the fuses go.
            float trouble = Mth.clamp((0.25F - battery) * 3, 0, 0.7F) + Mth.clamp((0.4F - hull) * 1.6F, 0, 0.6F) + (fuse ? 0.35F : 0);
            float n = noise(time * 11 + i * 37) * 0.65F + noise(time * 2.3 + i * 91) * 0.35F;
            float dip = trouble <= 0 ? 0 : Mth.clamp((n - (1 - trouble * 0.8F)) * 6, 0, 1) * 0.85F * flashes;
            mains[i] = power * (1 - dip) * (0.985F + 0.015F * noise(time * 5 + i * 13));
        }
    }

    /** Smooth random curve between 0 and 1. */
    static float noise(double t) {
        long i = Mth.lfloor(t);
        float f = (float) (t - i);
        f = f * f * (3 - 2 * f);
        return Mth.lerp(f, hash(i), hash(i + 1));
    }

    private static float hash(long i) {
        long h = i * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return ((h >>> 40) & 0xFFFF) / 65535F;
    }

    /** Ceiling lamps, 0 to 1. */
    public float mains(int carriage) {
        return mains[carriage];
    }

    /** The red lamps that take over when the power fails. They swell slowly. */
    public float emergency(int carriage) {
        return (1 - power) * (1 - 0.35F * flashes * (0.5F + 0.5F * Mth.sin((float) (time * 3.4 % (Math.PI * 2)))));
    }

    public float headlights() {
        return head;
    }

    float instruments() {
        return instruments;
    }

    /** Stove and lantern. */
    public float fire() {
        return 0.82F + 0.18F * noise(time * 6.5);
    }

    /** The orange lamp on the cab roof turns while the train moves. */
    public float beacon() {
        if (speed < 0.4F || power < 0.5F) {
            return 0;
        }
        float swing = Math.max(0, Mth.sin((float) (time * 5.2 % (Math.PI * 2))));
        return Mth.lerp(flashes, 0.45F, swing * swing);
    }

    float warning(boolean on) {
        return !on ? 0 : flashes > 0 && time * 2.2 % 1 > 0.55 ? 0.15F : instruments;
    }

    float weakestHull() {
        return weakest;
    }
}
