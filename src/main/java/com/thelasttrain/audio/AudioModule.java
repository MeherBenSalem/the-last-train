package com.thelasttrain.audio;

import com.thelasttrain.audio.client.AudioClient;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CheckpointParticipant;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class AudioModule implements CheckpointParticipant {
    private AudioModule() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
                .playToClient(Cue.TYPE,Cue.CODEC,(p,ctx) -> AudioClient.receive(p)));
        ActionRegistry.register("set_music",(ctx,p) -> {
            if (p.has("state")) AudioDirector.music(ctx.level(),p.get("state").getAsString());
            if (p.has("stinger")) AudioDirector.stinger(ctx.level(),p.get("stinger").getAsString());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sync(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> sync(e));
        CheckpointParticipant.register(new AudioModule());
    }

    private static void sync(PlayerEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) AudioDirector.sync(player);
    }

    @Override public String id() { return "audio"; }
    @Override public int version() { return 1; }
    @Override public CompoundTag save(ServerLevel level) {
        CompoundTag tag=new CompoundTag();
        tag.putString("state",AudioDirector.current(level));
        return tag;
    }
    @Override public void load(ServerLevel level,CompoundTag tag,int version) {
        AudioDirector.music(level,tag.contains("state") ? tag.getString("state") : "depot");
    }
}
