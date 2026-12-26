package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client on login and on change: which line, where, and the open parts. An empty route means there is no train. */
public record TrainStatePayload(String route, double s, float speed, List<String> open) implements CustomPacketPayload {
    public static final TrainStatePayload NONE = new TrainStatePayload("", 0, 0, List.of());
    public static final Type<TrainStatePayload> TYPE = new Type<>(LastTrain.id("train_state"));
    public static final StreamCodec<ByteBuf, TrainStatePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, TrainStatePayload::route, ByteBufCodecs.DOUBLE, TrainStatePayload::s,
        ByteBufCodecs.FLOAT, TrainStatePayload::speed,
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(512)), TrainStatePayload::open, TrainStatePayload::new);

    @Override
    public Type<TrainStatePayload> type() {
        return TYPE;
    }
}
