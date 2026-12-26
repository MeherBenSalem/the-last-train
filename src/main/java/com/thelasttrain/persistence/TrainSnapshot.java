package com.thelasttrain.persistence;

import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** Where the train is, how fast it goes, its levers, doors, barriers and synced values. The machine inside is saved by its own team. */
final class TrainSnapshot implements CheckpointParticipant {
    @Override
    public String id() {
        return "train";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public CompoundTag save(ServerLevel level) {
        Train t = TrainManager.get(level).train();
        return t == null ? new CompoundTag() : t.save();
    }

    @Override
    public void load(ServerLevel level, CompoundTag tag, int version) {
        if (tag.isEmpty()) {
            TrainManager.get(level).remove();
        } else {
            TrainManager.get(level).restore(tag);
        }
    }
}
