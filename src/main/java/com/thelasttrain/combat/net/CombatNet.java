package com.thelasttrain.combat.net;

import com.thelasttrain.combat.ServerInput;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.client.CombatClientNet;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Packets of the combat module. Handlers run on the main thread. */
public final class CombatNet {
    private CombatNet() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("1");
            r.playToClient(TuningPayload.TYPE, TuningPayload.CODEC, (p, ctx) -> Tuning.accept(p.files()));
            r.playToClient(ActionPayload.TYPE, ActionPayload.CODEC, (p, ctx) -> CombatClientNet.action(p));
            r.playToClient(StancePayload.TYPE, StancePayload.CODEC, (p, ctx) -> CombatClientNet.stance(p));
            r.playToClient(ShotResultPayload.TYPE, ShotResultPayload.CODEC, (p, ctx) -> CombatClientNet.result(p));
            r.playToClient(ShotFxPayload.TYPE, ShotFxPayload.CODEC, (p, ctx) -> CombatClientNet.shot(p));
            r.playToClient(TurretStatePayload.TYPE, TurretStatePayload.CODEC, (p, ctx) -> CombatClientNet.turret(p));
            r.playToServer(ShotPayload.TYPE, ShotPayload.CODEC, (p, ctx) -> ServerInput.shot(ctx.player(), p));
            r.playToServer(StrikePayload.TYPE, StrikePayload.CODEC, (p, ctx) -> ServerInput.strike(ctx.player(), p));
            r.playToServer(InputPayload.TYPE, InputPayload.CODEC, (p, ctx) -> ServerInput.input(ctx.player(), p));
            r.playToServer(TurretAimPayload.TYPE, TurretAimPayload.CODEC, (p, ctx) -> ServerInput.turretAim(ctx.player(), p));
            r.playToClient(PingPayload.TYPE, PingPayload.CODEC, (p, ctx) -> CombatClientNet.ping(p));
        });
    }

    /** Shows an action of the player's held item to everyone who sees them, and to themselves when {@code self} is set. */
    public static void action(ServerPlayer player, String action, boolean self) {
        ActionPayload p = new ActionPayload(player.getId(), action);
        if (self) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, p);
        } else {
            PacketDistributor.sendToPlayersTrackingEntity(player, p);
        }
    }
}
