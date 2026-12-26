package com.thelasttrain.networking;

import com.thelasttrain.core.Fx;
import com.thelasttrain.core.TrainSoundPayload;
import com.thelasttrain.core.client.TrainSound;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientRide;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the train's own packets. Handlers run on the main thread. */
public final class CoreNetworking {
    private CoreNetworking() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(CoreNetworking::register);
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(TrainStatePayload.TYPE, TrainStatePayload.CODEC, (p, ctx) -> ClientTrain.accept(p));
        r.playToClient(TrainMovePayload.TYPE, TrainMovePayload.CODEC, (p, ctx) -> ClientTrain.accept(p));
        r.playToClient(TrainValuesPayload.TYPE, TrainValuesPayload.CODEC, (p, ctx) -> ClientTrain.accept(p));
        r.playToClient(Fx.Payload.TYPE, Fx.Payload.CODEC, (p, ctx) -> Fx.playLocal(p.id(), p.target(), p.params()));
        r.playToClient(TrainSoundPayload.TYPE, TrainSoundPayload.CODEC, (p, ctx) -> TrainSound.play(p));
        r.playToClient(RideSyncPayload.TYPE, RideSyncPayload.CODEC, (p, ctx) -> ClientRide.accept(p, ctx.player()));
        r.playToClient(RidePlacePayload.TYPE, RidePlacePayload.CODEC, (p, ctx) -> ClientRide.accept(p, ctx.player()));
        r.playToServer(RideMovePayload.TYPE, RideMovePayload.CODEC, (p, ctx) -> TrainPhysics.handleMove((ServerPlayer) ctx.player(), p));
    }
}
