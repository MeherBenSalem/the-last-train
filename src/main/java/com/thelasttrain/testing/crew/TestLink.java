package com.thelasttrain.testing.crew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.testing.client.CrewBot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * A side channel between automated clients and the test server: bots report what they do and ask to be placed when they cannot walk
 * somewhere; the server orders deliberate mishaps. It is registered in test sessions only, never in a normal game.
 */
public final class TestLink {
    private static final int MAX = 30000;

    private TestLink() {}

    public record Report(String json) implements CustomPacketPayload {
        public static final Type<Report> TYPE = new Type<>(LastTrain.id("test_report"));
        static final StreamCodec<FriendlyByteBuf, Report> CODEC = StreamCodec.ofMember((r, b) -> b.writeUtf(r.json, MAX), b -> new Report(b.readUtf(MAX)));

        @Override
        public Type<Report> type() {
            return TYPE;
        }
    }

    public record Order(String json) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(LastTrain.id("test_order"));
        static final StreamCodec<FriendlyByteBuf, Order> CODEC = StreamCodec.ofMember((r, b) -> b.writeUtf(r.json, MAX), b -> new Order(b.readUtf(MAX)));

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }

    public static void init(IEventBus modBus) {
        if (!TestMode.CREW) {
            return;
        }
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("test").optional();
            r.playToServer(Report.TYPE, Report.CODEC, (p, c) -> CrewServer.report((ServerPlayer) c.player(), JsonParser.parseString(p.json).getAsJsonObject()));
            r.playToClient(Order.TYPE, Order.CODEC, (p, c) -> CrewBot.order(JsonParser.parseString(p.json).getAsJsonObject()));
        });
    }

    static void order(ServerPlayer player, JsonObject o) {
        PacketDistributor.sendToPlayer(player, new Order(o.toString()));
    }
}
