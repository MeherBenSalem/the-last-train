package com.thelasttrain.environment;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import net.minecraft.util.Mth;

/** Everything that describes the air, sky and light of a place, as plain numbers so that two looks can be mixed. */
public final class Look {
    public enum Key {
        TIME, FOG_R, FOG_G, FOG_B, NEAR, FAR, ZENITH_R, ZENITH_G, ZENITH_B, SKY_LIGHT_R, SKY_LIGHT_G, SKY_LIGHT_B, SKY_LEVEL, FLOOR, CLOUD, RAIN,
        THUNDER, ASH, MIST, MIST_HEIGHT, SPORES, SNOW, WIND, SUN, STARS, HAZE, SATURATION, CONTRAST
    }

    private static final int N = Key.values().length;
    private static final Map<String, Key> COLOURS = Map.of("fog", Key.FOG_R, "zenith", Key.ZENITH_R, "sky_light", Key.SKY_LIGHT_R);

    /** NaN means "not set", which only occurs in overrides. */
    final float[] v = new float[N];

    public static Look empty() {
        Look l = new Look();
        java.util.Arrays.fill(l.v, Float.NaN);
        return l;
    }

    public float get(Key k) {
        return v[k.ordinal()];
    }

    public void set(Key k, float value) {
        v[k.ordinal()] = value;
    }

    public boolean has(Key k) {
        return !Float.isNaN(v[k.ordinal()]);
    }

    public Look copy() {
        Look l = new Look();
        System.arraycopy(v, 0, l.v, 0, N);
        return l;
    }

    /** Reads the keys present in the JSON; {@code time} may be a pair and is then left to the caller. */
    Look read(JsonObject json) {
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            Key colour = COLOURS.get(e.getKey());
            if (colour != null) {
                setColour(colour, parseColour(e.getValue().getAsString()));
            } else if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                for (Key k : Key.values()) {
                    if (k.name().equalsIgnoreCase(e.getKey())) {
                        set(k, e.getValue().getAsFloat());
                    }
                }
            }
        }
        return this;
    }

    static int parseColour(String s) {
        return Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16);
    }

    void setColour(Key first, int rgb) {
        v[first.ordinal()] = (rgb >> 16 & 255) / 255F;
        v[first.ordinal() + 1] = (rgb >> 8 & 255) / 255F;
        v[first.ordinal() + 2] = (rgb & 255) / 255F;
    }

    /** Moves this look towards the values that {@code to} sets. */
    Look towards(Look to, float t) {
        for (int i = 0; i < N; i++) {
            if (!Float.isNaN(to.v[i])) {
                v[i] = Float.isNaN(v[i]) ? to.v[i] : Mth.lerp(t, v[i], to.v[i]);
            }
        }
        return this;
    }
}
