package com.thelasttrain.combat.client;

import com.thelasttrain.combat.FlareEntity;
import com.thelasttrain.combat.LightSources;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.rendering.fx.client.FxBatch;
import com.thelasttrain.rendering.fx.client.FxFrame;
import com.thelasttrain.rendering.fx.client.SceneLights;
import com.thelasttrain.train.CarriagePose;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The light of flashlights and flares: a beam on what it meets, a faint cone in the air and a glare for whoever looks into it. */
final class Lamps {
    private static final int WARM = 0xFFE9C4;
    private static final int FLARE = 0xFF5A38;
    /** How far each beam reaches before a wall, smoothed so that light does not jump at edges. */
    private static final Map<Integer, Float> REACH = new HashMap<>();

    private Lamps() {}

    static void collect(FxBatch out, FxFrame f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        CarriagePose[] poses = f.train == null ? new CarriagePose[0] : new CarriagePose[f.train.carriages()];
        for (int i = 0; i < poses.length; i++) {
            poses[i] = f.pose(i);
        }
        for (AbstractClientPlayer p : level.players()) {
            if (LightSources.isOn(p)) {
                flashlight(out, f, level, poses, p, p == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson());
            }
        }
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof FlareEntity flare && flare.burning()) {
                flare(out, f, flare);
            }
        }
    }

    private static void flashlight(FxBatch out, FxFrame f, ClientLevel level, CarriagePose[] poses, AbstractClientPlayer p, boolean own) {
        Tuning.Flashlight t = Tuning.flashlight();
        Vec3 dir = p.getViewVector(f.partial);
        Vec3 eye = p.getEyePosition(f.partial);
        Vec3 lens = own ? eye.add(dir.scale(0.35)).subtract(0, 0.16, 0) : lens(p, f.partial);
        Rays.Hit hit = Rays.clip(level, f.train, poses, eye, eye.add(dir.scale(t.range())), Rays.Kind.LIGHT);
        float target = hit == null ? t.range() : (float) hit.distance();
        float reach = REACH.merge(p.getId(), target, (a, b) -> a + (b - a) * 0.4F);
        // The pass that lights surfaces knows no shadows. Ending the light a little behind what the beam meets keeps it on this side of a wall.
        float radius = Math.min(t.range(), reach * 1.12F + 1.6F);
        float near = Mth.clamp(reach / 5, 0.35F, 1);
        if (!LampBlocks.active()) {
            SceneLights.spot(lens, dir, t.halfAngle() * 1.25F, WARM, Math.max(radius, 3.5F), 1.9F * near);
            SceneLights.spot(lens, dir, 46, WARM, Math.min(9, radius), 0.32F * near);
        }

        Vec3 a = new Vec3(lens.x - f.x, lens.y - f.y, lens.z - f.z);
        if (ClientSettings.lightShafts()) {
            double length = Math.min(reach, own ? 7 : 11);
            Vec3 b = a.add(dir.scale(length));
            float wide = (float) (Math.tan(Math.toRadians(t.halfAngle() * 0.75)) * length);
            int alpha = own ? 12 : 30;
            Vec3 start = own ? a.add(dir.scale(0.8)) : a;
            out.strip(start.x, start.y, start.z, b.x, b.y, b.z, own ? 0.25F : 0.05F, wide, alpha << 24 | WARM, WARM,
                FxBatch.extra(1, 1, 0.6F, FxBatch.BEAM | FxBatch.INDOORS));
        }
        if (!own) {
            double facing = -dir.dot(a.normalize());
            float glare = (float) Mth.clamp((facing - 0.55) / 0.45, 0, 1);
            out.glow(a.x, a.y, a.z, 0.10F + 0.55F * glare * glare, (int) (60 + 150 * glare) << 24 | WARM, 0.1F, true);
        }
    }

    private static Vec3 lens(AbstractClientPlayer p, float partial) {
        return Hands.point(p, "muzzle", partial);
    }

    private static void flare(FxBatch out, FxFrame f, FlareEntity e) {
        Vec3 at = Hands.drawnFeet(e, f.partial).add(0, 0.16, 0);
        double time = e.tickCount + f.partial;
        float flicker = 0.86F + 0.09F * Mth.sin((float) time * 1.9F) + 0.08F * Mth.sin((float) time * 4.7F + e.getId());
        float left = Mth.clamp((1 - e.burnt()) * 12, 0, 1);
        if (!LampBlocks.active()) {
            SceneLights.point(at, FLARE, Tuning.flare().radius() * (0.55F + 0.45F * left), 1.7F * flicker * left);
        }
        out.glow(at.x - f.x, at.y - f.y, at.z - f.z, 0.55F * flicker, (int) (170 * left) << 24 | 0xFF7A50, 0.2F, true);
        out.glow(at.x - f.x, at.y - f.y, at.z - f.z, 0.16F, (int) (230 * left) << 24 | 0xFFE6D0, 0.05F, true);
    }

    static void clear() {
        REACH.clear();
    }
}
