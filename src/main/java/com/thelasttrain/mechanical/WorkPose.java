package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.client.WorkPoses;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Tells every client who is working on the train and how, so that arms and tools move for everybody. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class WorkPose {
    public static final int NONE = 0;
    public static final int POUR = 1;
    public static final int REPAIR = 2;
    public static final int WELD = 3;
    public static final int PUSH = 4;

    private record Work(int kind, int tick) {}

    private static final Map<UUID, Work> WORKING = new HashMap<>();

    private WorkPose() {}

    static void init(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) ->
            event.registrar("1").playToClient(Payload.TYPE, Payload.CODEC, (p, ctx) -> WorkPoses.accept(p.entity(), p.kind())));
    }

    /** Call every tick while a player works. It ends by itself two ticks after the last call. */
    public static void working(ServerPlayer player, int kind) {
        Work was = WORKING.put(player.getUUID(), new Work(kind, player.getServer().getTickCount()));
        if (was == null || was.kind != kind) {
            send(player, kind);
        }
    }

    private static void send(ServerPlayer player, int kind) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Payload(player.getId(), (byte) kind));
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        for (Iterator<Map.Entry<UUID, Work>> it = WORKING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Work> e = it.next();
            if (now - e.getValue().tick > 2) {
                it.remove();
                ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
                if (p != null) {
                    send(p, NONE);
                }
            }
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        WORKING.clear();
    }

    record Payload(int entity, byte kind) implements CustomPacketPayload {
        static final Type<Payload> TYPE = new Type<>(LastTrain.id("work_pose"));
        static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.ofMember(
            (p, b) -> b.writeVarInt(p.entity).writeByte(p.kind), b -> new Payload(b.readVarInt(), b.readByte()));

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }
}
