package com.thelasttrain.environment;

import com.thelasttrain.LastTrain;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The whole {@link EnvironmentState}, sent on login and after each change. */
public record EnvironmentPayload(CompoundTag state) implements CustomPacketPayload {
    public static final Type<EnvironmentPayload> TYPE = new Type<>(LastTrain.id("environment"));
    public static final StreamCodec<FriendlyByteBuf, EnvironmentPayload> CODEC =
        StreamCodec.of((b, p) -> b.writeNbt(p.state), b -> new EnvironmentPayload(b.readNbt()));

    @Override
    public Type<EnvironmentPayload> type() {
        return TYPE;
    }
}
