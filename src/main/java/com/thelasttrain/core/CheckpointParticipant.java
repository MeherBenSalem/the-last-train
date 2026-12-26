package com.thelasttrain.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** A system whose state belongs in a checkpoint. Register once from the module's init. */
public interface CheckpointParticipant {
    List<CheckpointParticipant> ALL = new CopyOnWriteArrayList<>();

    static void register(CheckpointParticipant participant) {
        if (ALL.stream().anyMatch(p -> p.id().equals(participant.id()))) {
            throw new IllegalStateException("Checkpoint participant registered twice: " + participant.id());
        }
        ALL.add(participant);
    }

    String id();

    /** Raise when the saved form changes; {@link #load} receives the version that was written. */
    int version();

    CompoundTag save(ServerLevel level);

    void load(ServerLevel level, CompoundTag tag, int version);
}
