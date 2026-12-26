package com.thelasttrain.audio.client;

import com.thelasttrain.configuration.VolumeChannel;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/** Route engine-external one-shots (including core's moving TrainSound) through player gains. */
final class ExternalSound implements TickableSoundInstance {
    private final SoundInstance inner;
    private final VolumeChannel bus;

    ExternalSound(SoundInstance inner,VolumeChannel bus) {
        this.inner=inner;
        this.bus=bus;
    }

    @Override public boolean isStopped() { return inner instanceof TickableSoundInstance t && t.isStopped(); }
    @Override public void tick() { if (inner instanceof TickableSoundInstance t) t.tick(); }
    @Override public float getVolume() {
        float v=inner.getVolume()*AudioClient.gain(bus);
        return bus==VolumeChannel.TRAIN ? v*AudioClient.headroom() : v;
    }
    @Override public ResourceLocation getLocation() { return inner.getLocation(); }
    @Override public WeighedSoundEvents resolve(SoundManager sm) { return inner.resolve(sm); }
    @Override public Sound getSound() { return inner.getSound(); }
    @Override public SoundSource getSource() { return inner.getSource(); }
    @Override public boolean isLooping() { return inner.isLooping(); }
    @Override public boolean isRelative() { return inner.isRelative(); }
    @Override public int getDelay() { return inner.getDelay(); }
    @Override public float getPitch() { return inner.getPitch(); }
    @Override public double getX() { return inner.getX(); }
    @Override public double getY() { return inner.getY(); }
    @Override public double getZ() { return inner.getZ(); }
    @Override public Attenuation getAttenuation() { return inner.getAttenuation(); }
    @Override public boolean canPlaySound() { return inner.canPlaySound(); }
    @Override public boolean canStartSilent() { return inner.canStartSilent(); }
}
