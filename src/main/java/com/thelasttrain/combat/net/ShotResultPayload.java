package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the shooter: what became of a shot or a blow.
 *
 * @param rounds left in the weapon, or -1 when that does not apply
 */
public record ShotResultPayload(int shot, Outcome outcome, int rounds) implements CustomPacketPayload {
    public enum Outcome { REFUSED, MISSED, STOPPED, HIT, HEAD, KILLED }

    public static final Type<ShotResultPayload> TYPE = new Type<>(LastTrain.id("combat_shot_result"));
    public static final StreamCodec<FriendlyByteBuf, ShotResultPayload> CODEC = StreamCodec.ofMember(
        (p, b) -> b.writeVarInt(p.shot).writeEnum(p.outcome).writeVarInt(p.rounds + 1),
        b -> new ShotResultPayload(b.readVarInt(), b.readEnum(Outcome.class), b.readVarInt() - 1));

    @Override
    public Type<ShotResultPayload> type() {
        return TYPE;
    }
}
