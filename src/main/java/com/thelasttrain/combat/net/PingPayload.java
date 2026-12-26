package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to client: a crew member marked a place over the radio. {@code pos} is carriage-local unless {@code carriage} is -1. */
public record PingPayload(String player, int carriage, Vec3 pos, int ticks) implements CustomPacketPayload {
    public static final Type<PingPayload> TYPE = new Type<>(LastTrain.id("combat_ping"));
    public static final StreamCodec<FriendlyByteBuf, PingPayload> CODEC = StreamCodec.ofMember(
        (p, b) -> {
            b.writeUtf(p.player).writeByte(p.carriage);
            b.writeVec3(p.pos);
            b.writeVarInt(p.ticks);
        },
        b -> new PingPayload(b.readUtf(), b.readByte(), b.readVec3(), b.readVarInt()));

    @Override
    public Type<PingPayload> type() {
        return TYPE;
    }
}
