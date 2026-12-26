package com.thelasttrain.missions;

import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.director.Director;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.missions.net.CardPayload;
import com.thelasttrain.missions.net.HintPayload;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.missions.net.StatsPayload;
import com.thelasttrain.narrative.RadioPayload;
import com.thelasttrain.narrative.client.RadioClient;
import com.thelasttrain.persistence.Checkpoints;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class MissionsModule {
    private MissionsModule() {}

    public static void init(IEventBus modBus) {
        Checkpoints.init();
        CheckpointParticipant.register(new SupplyStations.Checkpoint());
        CheckpointParticipant.register(new Director.Checkpoint());
        CheckpointParticipant.register(new Missions.Checkpoint());
        MissionActions.register();
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("1");
            r.playToClient(ObjectivesPayload.TYPE, ObjectivesPayload.CODEC, (p, c) -> MissionClient.accept(p));
            r.playToClient(CardPayload.TYPE, CardPayload.CODEC, (p, c) -> MissionClient.accept(p));
            r.playToClient(HintPayload.TYPE, HintPayload.CODEC, (p, c) -> MissionClient.accept(p));
            r.playToClient(StatsPayload.TYPE, StatsPayload.CODEC, (p, c) -> MissionClient.accept(p));
            r.playToClient(RadioPayload.TYPE, RadioPayload.CODEC, (p, c) -> RadioClient.accept(p));
        });
    }
}
