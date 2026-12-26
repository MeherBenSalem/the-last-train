package com.thelasttrain.ui;

import com.thelasttrain.ui.client.CrewPanel;
import com.thelasttrain.ui.client.StoryClient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class UiModule {
    private UiModule() {}

    public static void init(IEventBus modBus) {
        StoryActions.register();
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToClient(CrewPayload.TYPE, CrewPayload.CODEC, (p, ctx) -> CrewPanel.accept(p))
            .playToClient(StoryPayloads.Morse.TYPE, StoryPayloads.Morse.CODEC, (p, ctx) -> StoryClient.accept(p))
            .playToClient(StoryPayloads.Note.TYPE, StoryPayloads.Note.CODEC, (p, ctx) -> StoryClient.accept(p)));
    }
}
