package com.thelasttrain.configuration;

import com.thelasttrain.LastTrain;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Ends the run of {@code SettingsRoundTrip} once every client has done its part and quit. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class SettingsRoundTripServer {
    private static final boolean ON = "ui_settings".equals(System.getProperty("lasttrain.scenario"));
    private static int left;

    private SettingsRoundTripServer() {}

    @SubscribeEvent
    static void quit(PlayerEvent.PlayerLoggedOutEvent event) {
        if (ON && ++left == Integer.getInteger("lasttrain.players", 1)) {
            LastTrain.LOG.info("SCENARIO finished");
        }
    }
}
