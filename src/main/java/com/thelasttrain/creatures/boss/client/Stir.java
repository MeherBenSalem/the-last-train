package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Short ways to make noise and dust on this client. Everything drawn goes through the effects module, which keeps to the player's settings. */
final class Stir {
    static final Vec3 UP = new Vec3(0, 1, 0);

    private Stir() {}

    static void sound(String id, Vec3 at, float volume, float pitch) {
        Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, LTSounds.get(id), SoundSource.HOSTILE, volume, pitch, false);
    }

    /** @param pairs names and numbers or texts, in turn */
    static void play(String id, FxTarget target, Object... pairs) {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] instanceof String s) {
                t.putString((String) pairs[i], s);
            } else {
                t.putFloat((String) pairs[i], ((Number) pairs[i + 1]).floatValue());
            }
        }
        Fx.playLocal(id, target, t);
    }

    static void shake(Vec3 at, float strength, float radius, int duration) {
        play("fx.camera_shake", FxTarget.world(at), "strength", strength, "radius", radius, "duration", duration);
    }

    /** Lumps of whatever the ground is made of. */
    static void debris(Vec3 at, float count, float radius) {
        BlockState ground = Minecraft.getInstance().level.getBlockState(BlockPos.containing(at).below());
        if (!ground.isAir()) {
            play("fx.falling_debris", FxTarget.world(at.add(0, 0.5, 0), UP), "block", BuiltInRegistries.BLOCK.getKey(ground.getBlock()).toString(),
                "count", count, "radius", radius);
        }
    }
}
