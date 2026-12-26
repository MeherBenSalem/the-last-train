package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: stand here inside the train. The client echoes {@code ack} from then on. */
public record RidePlacePayload(int ack, int carriage, float x, float y, float z, float yRot, float xRot) implements CustomPacketPayload {
    public static final Type<RidePlacePayload> TYPE = new Type<>(LastTrain.id("ride_place"));
    public static final StreamCodec<FriendlyByteBuf, RidePlacePayload> CODEC = StreamCodec.ofMember(RidePlacePayload::write, RidePlacePayload::read);

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(ack).writeByte(carriage);
        b.writeFloat(x).writeFloat(y).writeFloat(z).writeFloat(yRot).writeFloat(xRot);
    }

    private static RidePlacePayload read(FriendlyByteBuf b) {
        return new RidePlacePayload(b.readVarInt(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
    }

    @Override
    public Type<RidePlacePayload> type() {
        return TYPE;
    }
}
