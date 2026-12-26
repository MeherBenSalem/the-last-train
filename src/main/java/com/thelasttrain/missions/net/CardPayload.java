package com.thelasttrain.missions.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A full-screen title. Players keep control under a chapter card; a blackout hides the world while a checkpoint is restored. */
public record CardPayload(Kind kind, int chapter, Component title, Component subtitle, int ticks) implements CustomPacketPayload {
    public enum Kind { CHAPTER, BLACKOUT }

    public static final Type<CardPayload> TYPE = new Type<>(LastTrain.id("card"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardPayload> CODEC = StreamCodec.ofMember(CardPayload::write, CardPayload::read);

    private void write(RegistryFriendlyByteBuf b) {
        b.writeEnum(kind);
        b.writeVarInt(chapter);
        ComponentSerialization.STREAM_CODEC.encode(b, title);
        ComponentSerialization.STREAM_CODEC.encode(b, subtitle);
        b.writeVarInt(ticks);
    }

    private static CardPayload read(RegistryFriendlyByteBuf b) {
        return new CardPayload(b.readEnum(Kind.class), b.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(b),
            ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt());
    }

    @Override
    public Type<CardPayload> type() {
        return TYPE;
    }
}
