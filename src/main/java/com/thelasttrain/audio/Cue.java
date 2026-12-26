package com.thelasttrain.audio;

import com.thelasttrain.LastTrain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record Cue(boolean sting, String id) implements CustomPacketPayload {
    public static final Type<Cue> TYPE=new Type<>(LastTrain.id("audio_cue"));
    public static final StreamCodec<FriendlyByteBuf,Cue> CODEC=StreamCodec.ofMember(
            (p,b) -> b.writeBoolean(p.sting).writeUtf(p.id,64),
            b -> new Cue(b.readBoolean(),b.readUtf(64)));
    @Override public Type<Cue> type() { return TYPE; }
}
