package com.thelasttrain.cinematics.client;

import com.thelasttrain.LastTrain;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Time of day, weather and fog chosen for a take. They change only what the recording camera's own client shows: the players' game, and the
 * creatures that burn or spawn by daylight, notice nothing. Atmosphere effects can ask here as well.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class StudioWorld {
    public enum Weather {
        /** Whatever the server says. */
        SERVER,
        CLEAR, RAIN, THUNDER
    }

    private static int time = -1;
    private static Weather weather = Weather.SERVER;
    private static float fog = 1;

    private StudioWorld() {}

    /** Ticks of the day, 0 to 23999, or -1 for the server's time. */
    public static int time() {
        return time;
    }

    public static Weather weather() {
        return weather;
    }

    /** Multiplier for the distance at which fog closes in. Below 1 is thicker, 1 leaves it alone. */
    public static float fogDistance() {
        return fog;
    }

    static void setTime(int ticks) {
        time = ticks < 0 ? -1 : ticks % 24000;
    }

    static void setWeather(Weather w) {
        weather = w;
    }

    static void setFog(float distance) {
        fog = distance;
    }

    static void reset() {
        time = -1;
        weather = Weather.SERVER;
        fog = 1;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void fog(ViewportEvent.RenderFog event) {
        if (fog != 1) {
            event.scaleFarPlaneDistance(fog);
            event.scaleNearPlaneDistance(fog);
            event.setCanceled(true);
        }
    }
}
