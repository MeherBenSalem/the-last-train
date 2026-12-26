package com.thelasttrain.combat.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.EasingType;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.animation.keyframe.KeyframeStack;
import software.bernie.geckolib.loading.math.MathValue;

/**
 * One GeckoLib clip in a form that can be sampled at any time and mixed with others. GeckoLib's own controllers play one state per item stack,
 * while a weapon in hand combines aim, recoil and reload within a frame.
 */
final class Clip {
    /** Values at key times. Rotations are radians about weapon axes, positions model units with X as GeckoLib keeps it (mirrored). */
    private record Track(float[] at, float[][] value, boolean[] smooth) {
        void sample(float t, float[] out) {
            int n = at.length;
            if (n == 1 || t <= at[0]) {
                System.arraycopy(value[0], 0, out, 0, 3);
                return;
            }
            for (int i = 0; i < n - 1; i++) {
                if (t <= at[i + 1]) {
                    float f = at[i + 1] - at[i] < 1.0E-5F ? 1 : (t - at[i]) / (at[i + 1] - at[i]);
                    float[] a = value[i];
                    float[] b = value[i + 1];
                    float[] before = value[Math.max(0, i - 1)];
                    float[] after = value[Math.min(n - 1, i + 2)];
                    for (int k = 0; k < 3; k++) {
                        out[k] = smooth[i + 1] ? Mth.catmullrom(f, before[k], a[k], b[k], after[k]) : Mth.lerp(f, a[k], b[k]);
                    }
                    return;
                }
            }
            System.arraycopy(value[n - 1], 0, out, 0, 3);
        }
    }

    private record Bone(@Nullable Track rotation, @Nullable Track position, @Nullable Track scale) {}

    /** Seconds. */
    final float length;
    final boolean loops;
    private final Map<String, Bone> bones = new HashMap<>();

    Clip(Animation a) {
        length = (float) (a.length() / 20);
        loops = a.loopType() == Animation.LoopType.LOOP;
        for (BoneAnimation b : a.boneAnimations()) {
            bones.put(b.boneName(), new Bone(track(b.rotationKeyFrames()), track(b.positionKeyFrames()), track(b.scaleKeyFrames())));
        }
    }

    @Nullable
    private static Track track(KeyframeStack<Keyframe<MathValue>> s) {
        List<Keyframe<MathValue>> x = s.xKeyframes();
        if (x.isEmpty()) {
            return null;
        }
        int n = x.size();
        float[] at = new float[n];
        float[][] value = new float[n][];
        boolean[] smooth = new boolean[n];
        double t = 0;
        for (int i = 0; i < n; i++) {
            t += x.get(i).length();
            at[i] = (float) (t / 20);
            value[i] = new float[] {(float) x.get(i).endValue().get(), (float) s.yKeyframes().get(i).endValue().get(), (float) s.zKeyframes().get(i).endValue().get()};
            smooth[i] = x.get(i).easingType() == EasingType.CATMULLROM;
        }
        return new Track(at, value, smooth);
    }

    float wrap(float seconds) {
        return loops ? seconds % length : Math.min(seconds, length);
    }

    /** Adds this clip to a pose. */
    void addTo(Pose pose, float seconds, float weight) {
        float t = wrap(seconds);
        float[] v = new float[3];
        bones.forEach((name, b) -> {
            float[] p = pose.edit(name);
            if (b.rotation != null) {
                b.rotation.sample(t, v);
                p[0] += v[0] * weight;
                p[1] += v[1] * weight;
                p[2] += v[2] * weight;
            }
            if (b.position != null) {
                b.position.sample(t, v);
                p[3] -= v[0] * weight; // GeckoLib mirrors X when it moves a bone
                p[4] += v[1] * weight;
                p[5] += v[2] * weight;
            }
            if (b.scale != null) {
                b.scale.sample(t, v);
                for (int k = 0; k < 3; k++) {
                    p[6 + k] *= Math.max(0, 1 + (v[k] - 1) * weight);
                }
            }
        });
    }
}
