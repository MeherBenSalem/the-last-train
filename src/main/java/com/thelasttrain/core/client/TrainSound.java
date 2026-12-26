package com.thelasttrain.core.client;

import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.TrainSoundPayload;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** One-shot sound that stays with its carriage. */
public final class TrainSound extends AbstractTickableSoundInstance {
    private final int carriage;
    private final Vec3 local;

    private TrainSound(TrainSoundPayload p) {
        super(LTSounds.get(p.id()), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        carriage = p.carriage();
        local = new Vec3(p.x(), p.y(), p.z());
        volume = p.volume();
        pitch = p.pitch();
        follow();
    }

    public static void play(TrainSoundPayload p) {
        if (ClientTrain.get() != null) {
            Minecraft.getInstance().getSoundManager().play(new TrainSound(p));
        }
    }

    private void follow() {
        ClientTrain t = ClientTrain.get();
        if (t == null) {
            stop();
            return;
        }
        Vec3 w = t.pose(carriage).toWorld(local);
        x = w.x;
        y = w.y;
        z = w.z;
    }

    @Override
    public void tick() {
        follow();
    }
}
