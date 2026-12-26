package com.thelasttrain.audio.client;

import com.thelasttrain.audio.Mix;
import com.thelasttrain.configuration.VolumeChannel;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Minecraft owns decoding and channel lifetime. Only moving sources are mono. */
final class Layer extends AbstractTickableSoundInstance {
    final String id;
    final VolumeChannel bus;
    final int car;
    final Vec3 local;
    float goal, rate, fade;
    private final float range;

    Layer(String id,VolumeChannel bus,int car,Vec3 local,float range,boolean loop) {
        super(LTSounds.get(id),SoundSource.MASTER,SoundInstance.createUnseededRandom());
        this.id=id;
        this.bus=bus;
        this.car=car;
        this.local=local;
        this.range=range;
        relative=car<0;
        // Keep directional panning but use distance to the train, independent of the gain slider.
        attenuation=Attenuation.NONE;
        looping=loop;
        volume=0;
        rate=1;
        follow();
    }

    private void follow() {
        if (relative) return;
        ClientTrain t=ClientTrain.get();
        if (t==null) { stop(); return; }
        var mc=Minecraft.getInstance();
        Vec3 world=t.framePose(car,mc.getTimer().getGameTimeDeltaPartialTick(false)).toWorld(local);
        x=world.x;
        y=world.y;
        z=world.z;
    }

    @Override public boolean canStartSilent() { return looping; }

    @Override public float getVolume() {
        float gain=volume*AudioClient.gain(bus);
        if (bus==VolumeChannel.TRAIN && !looping) gain*=AudioClient.headroom();
        if (!relative) {
            Vec3 ears=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            gain*=Mix.clip(1-Math.max(0,ears.distanceTo(new Vec3(x,y,z))-3)/range);
        }
        return gain;
    }

    @Override public void tick() {
        follow();
        pitch=Mix.approach(pitch,rate,.022f);
    }

    void advance() { volume=Mix.approach(volume,goal,fade); }
    boolean faded() { return volume<=0 && goal<=0; }
    void end() { stop(); Minecraft.getInstance().getSoundManager().stop(this); }
    void start(float v) {
        volume=v;
        pitch=rate;
        Minecraft.getInstance().getSoundManager().play(this);
    }
}
