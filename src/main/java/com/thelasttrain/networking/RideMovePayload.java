package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the sender's own position in carriage space. Carriage -1 means "I have left the train". Validated on arrival. */
public record RideMovePayload(int ack, int carriage, float x, float y, float z, float yRot, float xRot, boolean onGround)
    implements CustomPacketPayload {
    public static final Type<RideMovePayload> TYPE = new Type<>(LastTrain.id("ride_move"));
    public static final StreamCodec<FriendlyByteBuf, RideMovePayload> CODEC = StreamCodec.ofMember(RideMovePayload::write, RideMovePayload::read);

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(ack).writeByte(carriage);
        b.writeFloat(x).writeFloat(y).writeFloat(z).writeFloat(yRot).writeFloat(xRot).writeBoolean(onGround);
    }

    private static RideMovePayload read(FriendlyByteBuf b) {
        return new RideMovePayload(b.readVarInt(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readBoolean());
    }

    @Override
    public Type<RideMovePayload> type() {
        return TYPE;
    }
}
