package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client, about five times a second: the train's place on the line, its speed and acceleration in blocks per tick. */
public record TrainMovePayload(double s, float speed, float accel) implements CustomPacketPayload {
    public static final Type<TrainMovePayload> TYPE = new Type<>(LastTrain.id("train_move"));
    public static final StreamCodec<ByteBuf, TrainMovePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, TrainMovePayload::s, ByteBufCodecs.FLOAT, TrainMovePayload::speed, ByteBufCodecs.FLOAT, TrainMovePayload::accel,
        TrainMovePayload::new);

    @Override
    public Type<TrainMovePayload> type() {
        return TYPE;
    }
}
