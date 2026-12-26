package com.thelasttrain.networking;

import com.thelasttrain.LastTrain;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client, ten times a second: where every rider stands, in carriage space. Carriage -1 releases an entity. */
public record RideSyncPayload(List<Entry> riders) implements CustomPacketPayload {
    public record Entry(int entity, int carriage, float x, float y, float z) {}

    public static final Type<RideSyncPayload> TYPE = new Type<>(LastTrain.id("ride_sync"));
    public static final StreamCodec<FriendlyByteBuf, RideSyncPayload> CODEC = StreamCodec.ofMember(RideSyncPayload::write, RideSyncPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeCollection(riders, (b, e) -> {
            b.writeVarInt(e.entity).writeByte(e.carriage);
            if (e.carriage >= 0) {
                b.writeShort(Math.round(e.x * 1024)).writeShort(Math.round(e.y * 1024)).writeShort(Math.round(e.z * 1024));
            }
        });
    }

    private static RideSyncPayload read(FriendlyByteBuf buf) {
        return new RideSyncPayload(buf.readList(b -> {
            int id = b.readVarInt();
            int c = b.readByte();
            return c < 0 ? new Entry(id, c, 0, 0, 0) : new Entry(id, c, b.readShort() / 1024F, b.readShort() / 1024F, b.readShort() / 1024F);
        }));
    }

    @Override
    public Type<RideSyncPayload> type() {
        return TYPE;
    }
}
