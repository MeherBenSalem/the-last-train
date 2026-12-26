package com.thelasttrain.missions.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.narrative.client.RadioClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class MissionClientEvents {
    private MissionClientEvents() {}

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        MissionClient.clear();
        RadioClient.clear();
    }
}
