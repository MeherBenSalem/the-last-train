package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the head of a melee weapon reaches its target. Follows a {@link InputPayload} that started the swing. */
public record StrikePayload(int swing, Aimed aimed) implements CustomPacketPayload {
    public static final Type<StrikePayload> TYPE = new Type<>(LastTrain.id("combat_strike"));
    public static final StreamCodec<FriendlyByteBuf, StrikePayload> CODEC = StreamCodec.ofMember((p, b) -> {
        b.writeVarInt(p.swing);
        p.aimed.write(b);
    }, b -> new StrikePayload(b.readVarInt(), Aimed.read(b)));

    @Override
    public Type<StrikePayload> type() {
        return TYPE;
    }
}
