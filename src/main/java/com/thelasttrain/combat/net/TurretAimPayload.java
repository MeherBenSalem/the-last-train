package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: where the gunner looks, in the axes of carriage 3. */
public record TurretAimPayload(float yaw, float pitch) implements CustomPacketPayload {
    public static final Type<TurretAimPayload> TYPE = new Type<>(LastTrain.id("combat_turret_aim"));
    public static final StreamCodec<ByteBuf, TurretAimPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.FLOAT, TurretAimPayload::yaw, ByteBufCodecs.FLOAT, TurretAimPayload::pitch, TurretAimPayload::new);

    @Override
    public Type<TurretAimPayload> type() {
        return TYPE;
    }
}
