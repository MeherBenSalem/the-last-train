package com.thelasttrain.ui;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.physics.TrainPhysics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends the crew's state to every client twice a second, or at once when somebody goes down or gets up. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class CrewSync {
    private static CrewPayload last;
    private static boolean urgent;

    private CrewSync() {}

    @SubscribeEvent
    static void downed(LastTrainEvent.PlayerDowned event) {
        urgent = true;
    }

    @SubscribeEvent
    static void revived(LastTrainEvent.PlayerRevived event) {
        urgent = true;
    }

    @SubscribeEvent
    static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        urgent = true;
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        last = null;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!urgent && event.getServer().getTickCount() % 10 != 0) {
            return;
        }
        List<CrewPayload.Member> crew = new ArrayList<>();
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            if (p.isSpectator()) {
                continue;
            }
            int carriage = TrainPhysics.ride(p).carriage;
            Vec3 local = carriage < 0 ? null : TrainPhysics.localPosition(p);
            crew.add(new CrewPayload.Member(p.getUUID(), p.getScoreboardName(), Math.clamp(p.getHealth() / p.getMaxHealth(), 0, 1),
                Downed.isDown(p), local == null ? -1 : carriage, local == null ? p.position() : local));
        }
        CrewPayload now = new CrewPayload(List.copyOf(crew));
        if (urgent || !now.equals(last)) {
            PacketDistributor.sendToAllPlayers(now);
            last = now;
        }
        urgent = false;
    }
}
