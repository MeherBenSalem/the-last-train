package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: a key of this module. {@code value} is the swing number for SWING, otherwise 1 for on and 0 for off. */
public record InputPayload(Input input, int value) implements CustomPacketPayload {
    public enum Input { AIM, RELOAD, SWING, FLASHLIGHT, LEAVE_TURRET }

    public static final Type<InputPayload> TYPE = new Type<>(LastTrain.id("combat_input"));
    public static final StreamCodec<FriendlyByteBuf, InputPayload> CODEC = StreamCodec.ofMember(
        (p, b) -> b.writeEnum(p.input).writeVarInt(p.value), b -> new InputPayload(b.readEnum(Input.class), b.readVarInt()));

    @Override
    public Type<InputPayload> type() {
        return TYPE;
    }
}
