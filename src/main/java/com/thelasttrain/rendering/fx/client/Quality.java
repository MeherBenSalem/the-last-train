package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonObject;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.environment.EnvironmentData;
import com.thelasttrain.rendering.fx.FxCatalog.Budget;

/** What the player's settings allow right now. The settings themselves live in {@link ClientSettings}. */
public final class Quality {
    private static final JsonObject JSON = EnvironmentData.load("budgets");
    private static final float[] SHARE = new float[Budget.values().length];
    private static final float[] REACH = new float[SHARE.length];
    private static int revision = -1;
    private static JsonObject preset;

    static {
        for (Budget b : Budget.values()) {
            JsonObject o = JSON.getAsJsonObject("classes").getAsJsonObject(b.name());
            SHARE[b.ordinal()] = o.get("share").getAsFloat();
            REACH[b.ordinal()] = o.get("reach").getAsFloat();
        }
    }

    private Quality() {}

    private static int of(String key) {
        if (preset == null || revision != ClientSettings.revision()) {
            revision = ClientSettings.revision();
            preset = JSON.getAsJsonObject("presets").getAsJsonObject(ClientSettings.preset().name());
        }
        return preset.get(key).getAsInt();
    }

    /** Pool size a class may fill. */
    static int room(Budget b) {
        return (int) (ClientSettings.particleBudget() * SHARE[b.ordinal()]);
    }

    static double reach(Budget b) {
        return ClientSettings.effectDistance() * REACH[b.ordinal()];
    }

    public static int rain() {
        return of("rain");
    }

    public static int flakes() {
        return of("flakes");
    }

    static int lights() {
        return of("lights");
    }

    static int pieces() {
        return of("pieces");
    }

    static int chips() {
        return of("chips");
    }

    public static int mistSprites() {
        return ClientSettings.volumetrics() == 0 ? 0 : of("mist_sprites");
    }

    /** Ground mist, and sprites that fade where they meet surfaces. */
    static boolean volumes() {
        return ClientSettings.volumetrics() > 0;
    }

    static float warp() {
        return ClientSettings.volumetrics() > 0 ? ClientSettings.distortion() : 0;
    }
}
