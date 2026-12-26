package com.thelasttrain.combat;

import com.thelasttrain.core.LTSounds;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Server-side sounds that stay with the train when their source is aboard. */
final class CombatSounds {
    private CombatSounds() {}

    static void at(Entity e, String id, float volume, float pitch) {
        if (e.level() instanceof ServerLevel level) {
            int c = TrainPhysics.ride(e).carriage;
            Vec3 l = TrainPhysics.localPosition(e);
            float p = pitch * (0.96F + level.random.nextFloat() * 0.08F);
            if (c >= 0 && l != null) {
                LTSounds.playOnTrain(level, id, c, l.add(0, e.getBbHeight() * 0.7, 0), volume, p);
            } else {
                LTSounds.play(level, id, e.position().add(0, e.getBbHeight() * 0.7, 0), SoundSource.PLAYERS, volume, p);
            }
        }
    }

    /** A sound at a world position near an entity; aboard when the entity is. */
    static void place(Entity near, Vec3 at, String id, float volume, float pitch) {
        if (near.level() instanceof ServerLevel level) {
            int c = TrainPhysics.ride(near).carriage;
            TrainView t = TrainAccess.get(level);
            float p = pitch * (0.95F + level.random.nextFloat() * 0.1F);
            if (c >= 0 && t != null) {
                LTSounds.playOnTrain(level, id, c, t.pose(c).toLocal(at), volume, p);
            } else {
                LTSounds.play(level, id, at, SoundSource.PLAYERS, volume, p);
            }
        }
    }
}
