package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client on login and after /reload: the balance files. */
public record TuningPayload(Map<String, String> files) implements CustomPacketPayload {
    public static final Type<TuningPayload> TYPE = new Type<>(LastTrain.id("combat_tuning"));
    public static final StreamCodec<FriendlyByteBuf, TuningPayload> CODEC = StreamCodec.ofMember(
        TuningPayload::write,
        TuningPayload::read);

    private static TuningPayload read(FriendlyByteBuf b) {
        Map<String, String> files = new HashMap<>();
        for (int n = b.readVarInt(); n > 0; n--) {
            files.put(b.readUtf(), b.readUtf());
        }
        return new TuningPayload(files);
    }

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(files.size());
        files.forEach((k, v) -> b.writeUtf(k).writeUtf(v));
    }

    @Override
    public Type<TuningPayload> type() {
        return TYPE;
    }
}
