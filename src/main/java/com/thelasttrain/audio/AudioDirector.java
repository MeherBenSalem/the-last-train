package com.thelasttrain.audio;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.LTSounds;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-thread score control. Current state survives login, world saves and checkpoint restores. */
public final class AudioDirector extends SavedData {
    private String state="depot";
    private AudioDirector() {}

    private static AudioDirector get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(AudioDirector::new, (tag, lookup) -> {
                AudioDirector value=new AudioDirector();
                if (Mix.STATES.contains(tag.getString("state"))) value.state=tag.getString("state");
                return value;
            }),"lasttrain_audio");
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putString("state",state);
        return tag;
    }

    public static String current(ServerLevel level) { return get(level).state; }

    public static void music(ServerLevel level, String name) {
        String id=Mix.state(name);
        if (id.startsWith("stinger_")) { stinger(level,id); return; }
        if (!Mix.STATES.contains(id)) {
            LastTrain.LOG.warn("Unknown score state {}",name);
            return;
        }
        AudioDirector d=get(level);
        if (d.state.equals(id)) return;
        d.state=id;
        d.setDirty();
        PacketDistributor.sendToPlayersInDimension(level,new Cue(false,id));
    }

    public static void stinger(ServerLevel level, String name) {
        String id=Mix.state(name);
        if (!id.startsWith("stinger_")) id="stinger_"+id;
        if (LTSounds.exists("music."+id)) PacketDistributor.sendToPlayersInDimension(level,new Cue(true,id));
    }

    static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player,new Cue(false,current(player.serverLevel())));
    }
}
