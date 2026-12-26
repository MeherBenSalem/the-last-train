package com.thelasttrain.environment;

import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.environment.client.ClientEnvironment;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Fog, sky, weather, scenery switches and collapsing structures. */
public final class EnvironmentModule {
    private EnvironmentModule() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(EnvironmentModule::payloads);
        ActionRegistry.register("set_weather", Environment::setWeather);
        ActionRegistry.register("trigger_collapse", Collapses::trigger);
        ActionRegistry.register("fx.scenery", Environment::setScenery);
        CheckpointParticipant.register(Environment.CHECKPOINT);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(EnvironmentPayload.TYPE, EnvironmentPayload.CODEC, (p, ctx) -> ClientEnvironment.accept(p));
        r.playToClient(PiecePayload.TYPE, PiecePayload.CODEC, (p, ctx) -> ClientEnvironment.accept(p));
    }
}
