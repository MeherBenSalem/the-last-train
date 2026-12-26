package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The state of the Colossus, sent when something changes and a few times a second while it moves. About 100 bytes. */
public record ColossusPayload(ColossusState state) implements CustomPacketPayload {
    public static final Type<ColossusPayload> TYPE = new Type<>(LastTrain.id("colossus"));
    public static final StreamCodec<FriendlyByteBuf, ColossusPayload> CODEC =
        StreamCodec.of((b, p) -> p.state.write(b), b -> new ColossusPayload(ColossusState.read(b)));

    @Override
    public Type<ColossusPayload> type() {
        return TYPE;
    }
}
