package com.thelasttrain.core;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: a one-shot sound fixed to a spot on a carriage. */
public record TrainSoundPayload(String id, int carriage, float x, float y, float z, float volume, float pitch) implements CustomPacketPayload {
    public static final Type<TrainSoundPayload> TYPE = new Type<>(LastTrain.id("train_sound"));
    public static final StreamCodec<FriendlyByteBuf, TrainSoundPayload> CODEC = StreamCodec.ofMember(TrainSoundPayload::write, TrainSoundPayload::read);

    private void write(FriendlyByteBuf b) {
        b.writeUtf(id).writeByte(carriage);
        b.writeFloat(x).writeFloat(y).writeFloat(z).writeFloat(volume).writeFloat(pitch);
    }

    private static TrainSoundPayload read(FriendlyByteBuf b) {
        return new TrainSoundPayload(b.readUtf(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
    }

    @Override
    public Type<TrainSoundPayload> type() {
        return TYPE;
    }
}
