package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to everyone, each tick while someone mans the gun. {@code gunner} is an entity id or -1; {@code reload} counts down to 0. */
public record TurretStatePayload(int gunner, float yaw, float pitch, float heat, int ammo, boolean locked, int reload) implements CustomPacketPayload {
    public static final Type<TurretStatePayload> TYPE = new Type<>(LastTrain.id("combat_turret"));
    public static final StreamCodec<FriendlyByteBuf, TurretStatePayload> CODEC = StreamCodec.ofMember((p, b) -> {
        b.writeVarInt(p.gunner + 1);
        b.writeFloat(p.yaw);
        b.writeFloat(p.pitch);
        b.writeFloat(p.heat);
        b.writeVarInt(p.ammo);
        b.writeBoolean(p.locked);
        b.writeVarInt(p.reload);
    }, b -> new TurretStatePayload(b.readVarInt() - 1, b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readBoolean(), b.readVarInt()));

    @Override
    public Type<TurretStatePayload> type() {
        return TYPE;
    }
}
