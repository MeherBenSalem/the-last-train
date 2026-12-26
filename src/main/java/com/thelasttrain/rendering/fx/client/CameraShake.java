package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Moves the picture, never the aim: the camera shifts by centimetres, rolls around its viewing axis and breathes in field of view. All three
 * leave the centre of the screen pointing where the player points, so shots land under the crosshair during the heaviest shaking.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class CameraShake {
    private static final float MAX_SHIFT = 0.13F;
    private static final float MAX_ROLL = 2.4F;
    private static final double JOINT = 12.5;

    private static final class Hit {
        float strength;
        int duration;
        int age;
        float phase;
    }

    private static final List<Hit> HITS = new ArrayList<>();
    private static double clock;
    private static float bump;
    private static float prevBump;
    private static float ride;
    private static float prevRide;

    private CameraShake() {}

    /** Strength 1 is an explosion next to the player. Overlapping shakes add up softly. */
    public static void add(float strength, int duration) {
        if (strength < 0.01F || HITS.size() > 24) {
            return;
        }
        Hit h = new Hit();
        h.strength = strength;
        h.duration = Math.max(duration, 4);
        h.phase = Particles.rnd(0, 100);
        HITS.add(h);
    }

    /** A shake with a source: full strength within a quarter of the radius, none beyond it. */
    static void at(double distance, float strength, float radius, int duration) {
        double fall = Mth.clamp(1 - (distance - radius * 0.25) / (radius * 0.75), 0, 1);
        add((float) (strength * fall * fall), duration);
    }

    static void clear() {
        HITS.clear();
        bump = prevBump = ride = prevRide = 0;
    }

    static void tick() {
        clock++;
        HITS.removeIf(h -> ++h.age > h.duration);
        prevBump = bump;
        prevRide = ride;
        bump *= 0.55F;
        float target = 0;
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        if (t != null && mc.player != null && mc.getCameraEntity() == mc.player && TrainPhysics.ride(mc.player).carriage >= 0) {
            target = (float) Mth.clamp(t.speed() * 20 / 13, 0, 1.2);
            double c = com.thelasttrain.train.TrainView.centreOffset(TrainPhysics.ride(mc.player).carriage);
            if (Math.floor((t.s() - c) / JOINT) != Math.floor((t.prevS() - c) / JOINT)) {
                bump = 0.35F + 0.65F * target; // the bogie runs over a rail joint
            }
        }
        ride = Mth.lerp(0.15F, ride, target);
    }

    private static float noise(double t, float seed) {
        return (float) (Math.sin(t * 1.00 + seed) * 0.5 + Math.sin(t * 2.17 + seed * 1.7) * 0.32 + Math.sin(t * 4.31 + seed * 2.3) * 0.18);
    }

    /** Trauma of this frame, 0 to 1, and the phase its waves run on. */
    private static float trauma(float partial) {
        float sum = 0;
        for (Hit h : HITS) {
            float t = Math.min((h.age + partial) / h.duration, 1);
            float env = Math.min(1, (h.age + partial) / 1.5F) * (1 - t) * (1 - t);
            sum += h.strength * env;
        }
        return 1 - (float) Math.exp(-sum * 1.3);
    }

    /** {sideways, up, back, roll, zoom} of this frame. */
    static float[] now(float partial) {
        float setting = ClientSettings.cameraShake();
        if (setting <= 0) {
            return new float[5];
        }
        double t = clock + partial;
        float k = trauma(partial) * setting;
        float r = Mth.lerp(partial, prevRide, ride) * setting;
        float b = Mth.lerp(partial, prevBump, bump) * setting;
        return new float[] {
            noise(t * 1.55, 3) * MAX_SHIFT * k * 0.8F + noise(t * 0.36, 11) * 0.011F * r,
            noise(t * 1.9, 17) * MAX_SHIFT * k + noise(t * 1.1, 23) * 0.004F * r - b * 0.012F,
            noise(t * 1.3, 31) * MAX_SHIFT * k * 0.6F,
            noise(t * 1.15, 41) * MAX_ROLL * k + noise(t * 0.27, 47) * 0.22F * r + b * 0.05F,
            noise(t * 0.9, 53) * 0.02F * k * ClientSettings.distortion()};
    }

    @SubscribeEvent
    static void roll(ViewportEvent.ComputeCameraAngles event) {
        event.setRoll(event.getRoll() + now((float) event.getPartialTick())[3]);
    }

    @SubscribeEvent
    static void zoom(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) {
            event.setFOV(event.getFOV() * (1 + now((float) event.getPartialTick())[4]));
        }
    }
}
