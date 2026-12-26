package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: another player raises or lowers a gun. */
public record StancePayload(int entity, boolean aiming) implements CustomPacketPayload {
    public static final Type<StancePayload> TYPE = new Type<>(LastTrain.id("combat_stance"));
    public static final StreamCodec<ByteBuf, StancePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, StancePayload::entity, ByteBufCodecs.BOOL, StancePayload::aiming, StancePayload::new);

    @Override
    public Type<StancePayload> type() {
        return TYPE;
    }
}
