package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the trigger was pulled. {@code turret} is the mounted gun, otherwise the weapon in the main hand. */
public record ShotPayload(int shot, boolean turret, float spread, Aimed aimed) implements CustomPacketPayload {
    public static final Type<ShotPayload> TYPE = new Type<>(LastTrain.id("combat_shot"));
    public static final StreamCodec<FriendlyByteBuf, ShotPayload> CODEC = StreamCodec.ofMember((p, b) -> {
        b.writeVarInt(p.shot);
        b.writeBoolean(p.turret);
        b.writeFloat(p.spread);
        p.aimed.write(b);
    }, b -> new ShotPayload(b.readVarInt(), b.readBoolean(), b.readFloat(), Aimed.read(b)));

    @Override
    public Type<ShotPayload> type() {
        return TYPE;
    }
}
