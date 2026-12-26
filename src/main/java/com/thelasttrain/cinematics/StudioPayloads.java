package com.thelasttrain.cinematics;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Messages between the recording camera and the server. */
public final class StudioPayloads {
    private StudioPayloads() {}

    /** Whether this client is a recording camera now. */
    public record State(boolean on, boolean slowMotion) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(LastTrain.id("studio_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.ofMember(
            (p, b) -> b.writeBoolean(p.on).writeBoolean(p.slowMotion), b -> new State(b.readBoolean(), b.readBoolean()));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** A command that the camera's own client carries out, such as "go" with a bookmark or "play" with a path. */
    public record Order(String verb, String name, int a, int b) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(LastTrain.id("studio_order"));
        public static final StreamCodec<FriendlyByteBuf, Order> CODEC = StreamCodec.ofMember(
            (p, buf) -> buf.writeUtf(p.verb, 32).writeUtf(p.name, 128).writeVarInt(p.a).writeVarInt(p.b),
            buf -> new Order(buf.readUtf(32), buf.readUtf(128), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }

    /** Where the camera is. Replaces vanilla's movement packets, which refuse jumps between bookmarks. */
    public record Move(double x, double y, double z, float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<Move> TYPE = new Type<>(LastTrain.id("studio_move"));
        public static final StreamCodec<FriendlyByteBuf, Move> CODEC = StreamCodec.ofMember(
            (p, b) -> b.writeDouble(p.x).writeDouble(p.y).writeDouble(p.z).writeFloat(p.yaw).writeFloat(p.pitch),
            b -> new Move(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat()));

        @Override
        public Type<Move> type() {
            return TYPE;
        }
    }

    /** Asks for slow motion. {@code rate} is the share of normal speed, 1 to end it. */
    public record Speed(float rate) implements CustomPacketPayload {
        public static final Type<Speed> TYPE = new Type<>(LastTrain.id("studio_speed"));
        public static final StreamCodec<FriendlyByteBuf, Speed> CODEC = StreamCodec.ofMember((p, b) -> b.writeFloat(p.rate), b -> new Speed(b.readFloat()));

        @Override
        public Type<Speed> type() {
            return TYPE;
        }
    }
}
