package com.thelasttrain.combat.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.net.TurretStatePayload;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.object.BakedAnimations;

/**
 * Moving parts of the mounted gun: recoil of each barrel, the raised cover of an overheated gun, and the reload. The mesh belongs to the
 * train's renderer, which asks here for every bone of the gun it knows.
 */
public final class TurretRig {
    @Nullable
    private static BakedAnimations source;
    private static final Map<String, Clip> CLIPS = new HashMap<>();
    /** When each barrel last fired, by {@link Util#getMillis}. */
    private static long firedLeft;
    private static long firedRight;
    /** 0 while the gun works, 1 while it is locked by heat. */
    private static float locked;
    private static Pose pose = new Pose();
    private static long posed;

    private TurretRig() {}

    static void fired(boolean left) {
        if (left) {
            firedLeft = Util.getMillis();
        } else {
            firedRight = Util.getMillis();
        }
    }

    /**
     * Adds the motion of a bone to {@code m}, which stands at the bone's pivot in the axes of the gun: +X to its left, +Y up, +Z along the barrels.
     * Bones: gun, barrel_l, barrel_r, belt, drum, cover, handle. Yaw and pitch are not part of it.
     */
    public static void move(String bone, Matrix4f m) {
        long now = Util.getMillis();
        if (now - posed > 4) { // all bones of a frame share one pose
            pose = pose(now, Math.min(0.1F, (now - posed) / 1000F));
            posed = now;
        }
        float[] p = pose.of(bone);
        // The clips look along -Z with +X to the right: half a turn about Y.
        m.translate(-p[3] / 16, p[4] / 16, -p[5] / 16).rotateZ(-p[2]).rotateY(p[1]).rotateX(-p[0]).scale(p[6], p[7], p[8]);
    }

    private static Pose pose(long now, float dt) {
        BakedAnimations a = GeckoLibCache.getBakedAnimations().get(LastTrain.id("animations/item/mounted_turret.animation.json"));
        if (a != source) {
            source = a;
            CLIPS.clear();
            if (a != null) {
                a.animations().forEach((name, clip) -> CLIPS.put(name, new Clip(clip)));
            }
        }
        Pose out = new Pose();
        TurretStatePayload s = TurretView.state();
        locked = Mth.approach(locked, s.locked() && s.reload() == 0 ? 1 : 0, dt / 0.18F);
        play(out, "turret_fire_l", (now - firedLeft) / 1000F, 1 - locked);
        play(out, "turret_fire_r", (now - firedRight) / 1000F, 1 - locked);
        if (locked > 0) {
            Clip c = CLIPS.get("turret_overheat");
            if (c != null) {
                c.addTo(out, now % 100_000 / 1000F, locked);
            }
        }
        if (s.reload() > 0) {
            play(out, "turret_reload", (Tuning.turret().reloadTicks() - s.reload()) / 20F + Math.min(0.1F, TurretView.sinceState()), 1);
        } else if (s.ammo() == 0) {
            float[] belt = out.edit("belt");
            belt[6] = belt[7] = belt[8] = 0; // shot empty
        }
        return out;
    }

    private static void play(Pose out, String name, float seconds, float weight) {
        Clip c = CLIPS.get(name);
        if (c != null && seconds >= 0 && seconds < c.length && weight > 0) {
            c.addTo(out, seconds, weight);
        }
    }
}
