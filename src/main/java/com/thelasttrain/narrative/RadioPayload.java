package com.thelasttrain.narrative;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A transmission starts. Look the line up in {@link RadioLines}. An empty id cuts off whatever is playing. */
public record RadioPayload(String line, int ticks) implements CustomPacketPayload {
    public static final Type<RadioPayload> TYPE = new Type<>(LastTrain.id("radio"));
    public static final StreamCodec<FriendlyByteBuf, RadioPayload> CODEC = StreamCodec.ofMember(
        (p, b) -> b.writeUtf(p.line).writeVarInt(p.ticks), b -> new RadioPayload(b.readUtf(), b.readVarInt()));

    @Override
    public Type<RadioPayload> type() {
        return TYPE;
    }
}
