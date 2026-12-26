package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: a player does something with the held item. The name is the clip without its prefix, "reload" or "swing_a"; "" stops. */
public record ActionPayload(int entity, String action) implements CustomPacketPayload {
    public static final Type<ActionPayload> TYPE = new Type<>(LastTrain.id("combat_action"));
    public static final StreamCodec<ByteBuf, ActionPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ActionPayload::entity, ByteBufCodecs.STRING_UTF8, ActionPayload::action, ActionPayload::new);

    @Override
    public Type<ActionPayload> type() {
        return TYPE;
    }
}
