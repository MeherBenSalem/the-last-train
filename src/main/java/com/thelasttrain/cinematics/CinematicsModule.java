package com.thelasttrain.cinematics;

import com.thelasttrain.cinematics.client.Studio;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The recording camera: a spectator who takes no part in the adventure, with a free camera, camera paths and controlled slow motion. */
public final class CinematicsModule {
    private CinematicsModule() {}

    public static void init(IEventBus modBus) {
        RecordingMode.init(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var net = event.registrar("1");
            net.playToClient(StudioPayloads.State.TYPE, StudioPayloads.State.CODEC, (p, ctx) -> Studio.accept(p));
            net.playToClient(StudioPayloads.Order.TYPE, StudioPayloads.Order.CODEC, (p, ctx) -> Studio.accept(p));
            net.playToServer(StudioPayloads.Move.TYPE, StudioPayloads.Move.CODEC, (p, ctx) -> RecordingMode.move((ServerPlayer) ctx.player(), p));
            net.playToServer(StudioPayloads.Speed.TYPE, StudioPayloads.Speed.CODEC, (p, ctx) -> SlowMotion.request((ServerPlayer) ctx.player(), p.rate()));
        });
    }
}
