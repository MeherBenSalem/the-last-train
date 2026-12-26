package com.thelasttrain.train;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Side-neutral lookup of the train in a level. */
public final class TrainAccess {
    /** Set by the client; stays null on a dedicated server. */
    @Nullable
    public static volatile TrainView client;

    private TrainAccess() {}

    @Nullable
    public static TrainView get(Level level) {
        if (level.isClientSide) {
            return client;
        }
        return level instanceof ServerLevel sl && level.dimension() == Level.OVERWORLD ? TrainManager.get(sl).train() : null;
    }
}
