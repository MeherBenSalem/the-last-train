package com.thelasttrain.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * How many people the adventure is set for. They are counted once, when the story starts, so that nothing changes in the middle of a fight when
 * somebody joins late or loses the connection. Spectators and cameras do not count.
 */
public final class CrewSize extends SavedData {
    /** The adventure is balanced for this many. */
    public static final int NORMAL = 4;
    public static final int MOST = 5;
    private static final double EACH_MORE = 0.25;

    private int counted;

    private static CrewSize data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(CrewSize::new, CrewSize::read), "lasttrain_crew");
    }

    /** Counts who is there. Only for the moment in which a new adventure starts, not for a retry or the next chapter. */
    public static int count(ServerLevel level) {
        CrewSize d = data(level);
        d.counted = here(level);
        d.setDirty();
        return d.counted;
    }

    /** Forgets the number, when the adventure is reset. */
    public static void clear(ServerLevel level) {
        CrewSize d = data(level);
        d.counted = 0;
        d.setDirty();
    }

    /** The number of players counted at the start, 1 to 5. Outside an adventure: the players there now. */
    public static int of(ServerLevel level) {
        int n = data(level).counted;
        return n > 0 ? n : here(level);
    }

    /** 1 for up to four players, 1.25 for five. */
    public static double factor(ServerLevel level) {
        return factor(of(level));
    }

    /** A number of creatures or supplies meant for four players, for the crew that plays. A single one stays single. */
    public static int scale(ServerLevel level, int n) {
        return scale(of(level), n);
    }

    static double factor(int players) {
        return 1 + EACH_MORE * Math.max(0, Math.min(players, MOST) - NORMAL);
    }

    static int scale(int players, int n) {
        return n <= 1 ? n : (int) Math.round(n * factor(players));
    }

    private static int here(ServerLevel level) {
        return Mth.clamp((int) level.getServer().getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator()).count(), 1, MOST);
    }

    private static CrewSize read(CompoundTag tag, HolderLookup.Provider registries) {
        CrewSize d = new CrewSize();
        d.counted = tag.getInt("players");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("players", counted);
        return tag;
    }
}
