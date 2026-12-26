package com.thelasttrain.core;

import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What a mission action or condition gets to work with. */
public record MissionContext(ServerLevel level, int chapter, String step) {
    @Nullable
    public Train train() {
        return TrainManager.get(level).train();
    }

    /** Players taking part; spectators and recording cameras are left out. */
    public List<ServerPlayer> players() {
        return level.getPlayers(p -> !p.isSpectator());
    }
}
