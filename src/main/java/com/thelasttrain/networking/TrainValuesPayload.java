package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: changed gauge, lever and upgrade values. */
public record TrainValuesPayload(Map<String, Float> values) implements CustomPacketPayload {
    public static final Type<TrainValuesPayload> TYPE = new Type<>(LastTrain.id("train_values"));
    public static final StreamCodec<FriendlyByteBuf, TrainValuesPayload> CODEC = StreamCodec.ofMember(
        (p, b) -> b.writeMap(p.values, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeFloat),
        b -> new TrainValuesPayload(b.readMap(HashMap::new, FriendlyByteBuf::readUtf, FriendlyByteBuf::readFloat)));

    @Override
    public Type<TrainValuesPayload> type() {
        return TYPE;
    }
}
