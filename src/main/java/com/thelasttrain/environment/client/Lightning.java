package com.thelasttrain.environment.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.rendering.fx.client.CameraShake;
import com.thelasttrain.rendering.fx.client.FxBatch;
import com.thelasttrain.rendering.fx.client.FxFrame;
import com.thelasttrain.rendering.fx.client.FxPipeline;
import com.thelasttrain.rendering.fx.client.SceneLights;
import com.thelasttrain.rendering.fx.client.Shaders;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Thunderstorms. Strikes follow from the game time, so all players see the same bolt at the same moment without a packet. A strike lights
 * sky, fog, landscape and train from its own side, and its thunder arrives as late as its distance demands.
 */
public final class Lightning {
    private static final int SLOT = 70;
    private static final double SOUND_BLOCKS_PER_TICK = 11;
    private static final float[] PULSES = {1, 0.55F, 0.25F, 0.8F, 0.6F, 0.4F, 0.28F, 0.2F, 0.13F, 0.08F, 0.05F, 0.02F};

    private static final class Strike {
        Vec3 at;
        boolean bolt;
        boolean close;
        float power;
        int age;
        double[] path;
        int thunder;
        long seed;
    }

    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final Vector3f DIRECTION = new Vector3f(0, 1, 0);
    private static float now;
    private static float before;
    private static long lastSlot = -1;

    private Lightning() {}

    /** Light of the current flash, 0 to 1, already scaled by the player's flash setting. */
    public static float brightness() {
        return Mth.lerp(FxFrame.NOW.partial, before, now) * (ClientSettings.flashes() <= 0 ? 0 : 0.15F + 0.85F * ClientSettings.flashes());
    }

    static Vector3f direction() {
        return DIRECTION;
    }

    static void tick(ClientLevel level) {
        before = now;
        now = 0;
        long time = level.getGameTime();
        long slot = time / SLOT;
        if (ClientEnvironment.active() && slot != lastSlot) {
            SplittableRandom r = new SplittableRandom(slot * 0x9E3779B97F4A7C15L);
            if (time % SLOT >= r.nextInt(SLOT - 10)) {
                lastSlot = slot;
                float storm = ClientEnvironment.get(Key.THUNDER);
                if (r.nextDouble() < storm * 0.62) {
                    double angle = r.nextDouble() * Math.PI * 2;
                    double distance = 110 + 330 * r.nextDouble();
                    Vec3 c = centre();
                    add(new Vec3(c.x + Math.sin(angle) * distance, c.y, c.z + Math.cos(angle) * distance), r.nextDouble() < 0.6,
                        (float) Mth.clamp(1.15 - distance / 520, 0.3, 1), r.nextLong(), false);
                }
            }
        }
        for (int i = STRIKES.size() - 1; i >= 0; i--) {
            Strike s = STRIKES.get(i);
            if (s.age < PULSES.length) {
                float b = PULSES[s.age] * s.power;
                if (b > now) {
                    now = b;
                    Vec3 d = s.at.subtract(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z);
                    DIRECTION.set((float) d.x, (float) Math.max(d.y + 110, d.horizontalDistance() * 0.35), (float) d.z).normalize();
                }
            }
            if (s.age == s.thunder) {
                double distance = Math.sqrt(s.at.distanceToSqr(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z));
                boolean near = distance < 170;
                float volume = (float) Mth.clamp(1.25 - distance / 520, 0.25, 1); // the audio mixer applies the sliders
                Vec3 d = s.at.subtract(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z).normalize().scale(4);
                level.playLocalSound(FxFrame.NOW.x + d.x, FxFrame.NOW.y + 2, FxFrame.NOW.z + d.z,
                    LTSounds.get(near ? "ambient.thunder_near" : "ambient.thunder_far"), SoundSource.WEATHER, volume * 1.6F,
                    0.92F + (s.seed & 15) * 0.01F, false);
                if (near) {
                    CameraShake.add((float) (0.35 * (1 - distance / 200)), 26);
                }
            }
            if (++s.age > Math.max(PULSES.length, s.thunder + 1)) {
                STRIKES.remove(i);
            }
        }
    }

    /** Storms belong to the line, not to the viewer, so that everybody sees a bolt in the same place. */
    private static Vec3 centre() {
        com.thelasttrain.train.client.ClientTrain t = com.thelasttrain.train.client.ClientTrain.get();
        return t != null ? t.pose(0).origin() : new Vec3(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z);
    }

    /** A strike at a place in the world, for {@code fx.lightning}. */
    public static void strike(Vec3 at, float power) {
        add(at, true, power, Double.doubleToLongBits(at.x * 31 + at.z) ^ Minecraft.getInstance().level.getGameTime(), true);
    }

    private static void add(Vec3 at, boolean bolt, float power, long seed, boolean close) {
        Strike s = new Strike();
        s.at = at;
        s.bolt = bolt;
        s.power = power;
        s.close = close;
        s.seed = seed;
        double distance = at.distanceTo(new Vec3(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z));
        s.thunder = 1 + (int) (distance / SOUND_BLOCKS_PER_TICK);
        if (bolt) {
            s.path = path(new SplittableRandom(seed), close ? 90 : 170);
        }
        STRIKES.add(s);
    }

    /** Segments {x0, y0, z0, x1, y1, z1, width} from the cloud to the ground, relative to the place it strikes. */
    private static double[] path(SplittableRandom r, double height) {
        List<double[]> out = new ArrayList<>();
        double[] main = jagged(r, (r.nextDouble() - 0.5) * height * 0.5, height, (r.nextDouble() - 0.5) * height * 0.5, 0, 0, 0, 5, height * 0.10);
        segments(out, main, 1, 1);
        int n = main.length / 3;
        for (int b = 0; b < 6; b++) {
            int k = 2 + r.nextInt(n - 8);
            double x = main[k * 3];
            double y = main[k * 3 + 1];
            double z = main[k * 3 + 2];
            double l = y * (0.25 + 0.4 * r.nextDouble());
            double a = r.nextDouble() * Math.PI * 2;
            segments(out, jagged(r, x, y, z, x + Math.sin(a) * l * 0.8, y - l, z + Math.cos(a) * l * 0.8, 3 + r.nextInt(2), l * 0.13), 0.5, 0.05);
        }
        double[] flat = new double[out.size() * 7];
        for (int i = 0; i < out.size(); i++) {
            System.arraycopy(out.get(i), 0, flat, i * 7, 7);
        }
        return flat;
    }

    private static double[] jagged(SplittableRandom r, double x0, double y0, double z0, double x1, double y1, double z1, int depth, double wobble) {
        int n = (1 << depth) + 1;
        double[] p = new double[n * 3];
        p[0] = x0;
        p[1] = y0;
        p[2] = z0;
        p[n * 3 - 3] = x1;
        p[n * 3 - 2] = y1;
        p[n * 3 - 1] = z1;
        for (int step = n - 1; step > 1; step /= 2) {
            for (int i = step / 2; i < n - 1; i += step) {
                for (int c = 0; c < 3; c++) {
                    double mid = (p[(i - step / 2) * 3 + c] + p[(i + step / 2) * 3 + c]) / 2;
                    p[i * 3 + c] = mid + (r.nextDouble() - 0.5) * 2 * wobble * (c == 1 ? 0.35 : 1);
                }
            }
            wobble *= 0.56;
        }
        return p;
    }

    private static void segments(List<double[]> out, double[] p, double w0, double w1) {
        int n = p.length / 3;
        for (int i = 0; i + 1 < n; i++) {
            out.add(new double[] {p[i * 3], p[i * 3 + 1], p[i * 3 + 2], p[i * 3 + 3], p[i * 3 + 4], p[i * 3 + 5], Mth.lerp(i / (double) n, w0, w1)});
        }
    }

    /** Where a bolt stands in the sky right now, or null; for tests that want a picture of it. */
    @Nullable
    public static Vec3 visibleNow() {
        return STRIKES.stream().filter(s -> s.bolt && s.age > 0 && s.age < 5).map(s -> s.at).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ drawing

    private static float visible(Strike s, float partial) {
        int i = s.age - 1;
        if (i < 0 || i >= PULSES.length - 1) {
            return 0;
        }
        return Mth.lerp(partial, PULSES[i], PULSES[i + 1]);
    }

    private static void bolt(FxBatch out, Strike s, double cx, double cy, double cz, float alpha, double scale) {
        double ox = (s.at.x - cx) * scale;
        double oy = (s.at.y - cy) * scale;
        double oz = (s.at.z - cz) * scale;
        double d = Math.sqrt(ox * ox + oy * oy + oz * oz);
        float width = (float) Math.max(0.22 * scale, d * 0.0024);
        int extra = FxBatch.extra(1, 1, 0, FxBatch.LINE | FxBatch.INDOORS);
        for (int i = 0; i < s.path.length; i += 7) {
            double[] p = s.path;
            float w = (float) (width * (0.35 + 0.65 * p[i + 6]));
            int c = (int) (Mth.clamp(alpha * (0.3 + 0.7 * p[i + 6]), 0, 1) * 255) << 24 | 0xCFDEFF;
            out.strip(ox + p[i] * scale, oy + p[i + 1] * scale, oz + p[i + 2] * scale, ox + p[i + 3] * scale, oy + p[i + 4] * scale, oz + p[i + 5] * scale,
                w * 2.4F, w * 2.4F, c, c, extra);
        }
    }

    private static final FxBatch SKY = new FxBatch();

    /** Distant bolts belong to the sky: landscape covers them, and the fog of the zone does not swallow them. */
    static void drawSky(Camera camera) {
        SKY.reset();
        Vec3 c = camera.getPosition();
        for (Strike s : STRIKES) {
            float a = visible(s, FxFrame.NOW.partial);
            if (s.bolt && !s.close && a > 0.03F) {
                double distance = s.at.distanceTo(c);
                bolt(SKY, s, c.x, c.y, c.z, a * (float) Mth.clamp(1.2 - distance / 600, 0.35, 1), Math.min(1, 180 / distance));
            }
        }
        if (SKY.size() == 0) {
            return;
        }
        ShaderInstance shader = Shaders.get("fx_particle");
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(5000);
        RenderSystem.setShaderFogEnd(9000);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        shader.safeGetUniform("Soft").set(0F);
        shader.safeGetUniform("InCar").set(0F);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        SKY.write(b);
        FxPipeline.draw(b, shader);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
    }

    /** Light on the scene, and bolts that strike close by. */
    public static void collect(FxBatch out, FxFrame f) {
        float b = brightness();
        if (b > 0.02F) {
            SceneLights.flash(-DIRECTION.x, -DIRECTION.y, -DIRECTION.z, b * 0.55F);
        }
        for (Strike s : STRIKES) {
            float a = visible(s, f.partial);
            if (s.bolt && a > 0.03F && (s.close || !Shaders.own())) {
                bolt(out, s, f.x, f.y, f.z, a, 1);
                out.glow(s.at.x - f.x, s.at.y - f.y + 0.5, s.at.z - f.z, 5, (int) (a * 200) << 24 | 0xBFD4FF, 1, false);
                SceneLights.point(s.at.x, s.at.y + 3, s.at.z, 0xBFD4FF, 46, a * 2.2F);
            }
        }
    }
}
