package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.core.LTSounds;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A voice that stays with a creature running beside the train. */
final class FollowingSound extends AbstractTickableSoundInstance {
    private final Supplier<Vec3> place;
    private final BooleanSupplier alive;
    private final DoubleSupplier loudness;

    FollowingSound(String id, boolean loop, float pitch, Supplier<Vec3> place, BooleanSupplier alive, DoubleSupplier loudness) {
        super(LTSounds.get(id), SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
        this.place = place;
        this.alive = alive;
        this.loudness = loudness;
        this.pitch = pitch;
        looping = loop;
        volume = loop ? 0.001F : (float) loudness.getAsDouble();
        move();
    }

    static void voice(String id, float volume, float pitch, Supplier<Vec3> place, BooleanSupplier alive) {
        Minecraft.getInstance().getSoundManager().play(new FollowingSound(id, false, pitch, place, alive, () -> volume));
    }

    static void later(String id, int ticks, float volume, float pitch, Supplier<Vec3> place, BooleanSupplier alive) {
        Minecraft.getInstance().getSoundManager().playDelayed(new FollowingSound(id, false, pitch, place, alive, () -> volume), ticks);
    }

    private void move() {
        Vec3 p = place.get();
        x = p.x;
        y = p.y;
        z = p.z;
    }

    @Override
    public boolean canStartSilent() {
        return looping;
    }

    @Override
    public void tick() {
        if (!alive.getAsBoolean()) {
            // Fades out instead of being cut off.
            volume *= 0.7F;
            if (volume < 0.02F) {
                stop();
            }
            return;
        }
        volume = Mth.lerp(0.15F, volume, (float) loudness.getAsDouble());
        move();
    }
}
