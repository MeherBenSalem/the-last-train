package com.thelasttrain.missions.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** One short line of help, such as "A spare fuse is back in the yard crates". */
public record HintPayload(Component text, int ticks) implements CustomPacketPayload {
    public static final Type<HintPayload> TYPE = new Type<>(LastTrain.id("hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HintPayload> CODEC = StreamCodec.ofMember(HintPayload::write, HintPayload::read);

    private void write(RegistryFriendlyByteBuf b) {
        ComponentSerialization.STREAM_CODEC.encode(b, text);
        b.writeVarInt(ticks);
    }

    private static HintPayload read(RegistryFriendlyByteBuf b) {
        return new HintPayload(ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt());
    }

    @Override
    public Type<HintPayload> type() {
        return TYPE;
    }
}
