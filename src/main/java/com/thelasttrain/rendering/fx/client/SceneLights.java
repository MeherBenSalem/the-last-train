package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Lights that really brighten the world around them, without block updates and without a shader pack: a pass over the finished opaque scene
 * adds each lamp's light to the surfaces it reaches. Submit lights every frame from {@link FxPipeline#onCollect}.
 */
public final class SceneLights {
    private static final class Lamp {
        double x;
        double y;
        double z;
        float r;
        float g;
        float b;
        float radius;
        float power;
        float dx;
        float dy;
        float dz;
        float cone;
        double weight;
    }

    private static final List<Lamp> POOL = new ArrayList<>();
    private static int used;
    private static final List<Lamp> ACTIVE = new ArrayList<>();
    /** The flash of a distant strike: direction the light travels, and strength. */
    private static final Vector3f FLASH = new Vector3f();
    private static float flash;

    private SceneLights() {}

    static void begin() {
        used = 0;
        flash = 0;
    }

    /** A lamp shining all around. Colour 0xRRGGBB; power 1 is a bright lamp. */
    public static void point(double x, double y, double z, int rgb, float radius, float power) {
        cone(x, y, z, rgb, radius, power, 0, 0, 0, -1);
    }

    public static void point(Vec3 at, int rgb, float radius, float power) {
        point(at.x, at.y, at.z, rgb, radius, power);
    }

    /** A spotlight. {@code halfAngle} in degrees. */
    public static void spot(Vec3 at, Vec3 dir, float halfAngle, int rgb, float radius, float power) {
        Vec3 d = dir.normalize();
        cone(at.x, at.y, at.z, rgb, radius, power, (float) d.x, (float) d.y, (float) d.z, (float) Math.cos(Math.toRadians(halfAngle)));
    }

    private static void cone(double x, double y, double z, int rgb, float radius, float power, float dx, float dy, float dz, float cone) {
        FxFrame f = FxFrame.NOW;
        if (power <= 0.01F || radius <= 0) {
            return;
        }
        double dist = f.distance(x, y, z);
        if (dist > radius + 180) {
            return;
        }
        // Behind the camera and out of reach.
        double ahead = (x - f.x) * f.forward.x + (y - f.y) * f.forward.y + (z - f.z) * f.forward.z;
        if (ahead < -radius) {
            return;
        }
        if (used == POOL.size()) {
            POOL.add(new Lamp());
        }
        Lamp l = POOL.get(used++);
        l.x = x;
        l.y = y;
        l.z = z;
        l.r = (rgb >> 16 & 255) / 255F;
        l.g = (rgb >> 8 & 255) / 255F;
        l.b = (rgb & 255) / 255F;
        l.radius = radius;
        l.power = power;
        l.dx = dx;
        l.dy = dy;
        l.dz = dz;
        l.cone = cone;
        l.weight = power * radius / (4 + Math.max(0, dist - radius * 0.7));
    }

    /** Light from one direction over the whole scene, for lightning and very large explosions. The strongest of a frame wins. */
    public static void flash(double dx, double dy, double dz, float strength) {
        if (strength > flash) {
            flash = strength;
            FLASH.set((float) dx, (float) dy, (float) dz).normalize();
        }
    }

    public static float flashStrength() {
        return flash;
    }

    /** Keeps the most important lamps within the quality setting. */
    static void choose() {
        ACTIVE.clear();
        ACTIVE.addAll(POOL.subList(0, used));
        ACTIVE.sort((a, b) -> Double.compare(b.weight, a.weight));
        int max = Quality.lights();
        if (ACTIVE.size() > max) {
            ACTIVE.subList(max, ACTIVE.size()).clear();
        }
    }

    static boolean any() {
        return !ACTIVE.isEmpty() || flash > 0.01F;
    }

    static int count() {
        return ACTIVE.size();
    }

    static void write(BufferBuilder out) {
        FxFrame f = FxFrame.NOW;
        for (Lamp l : ACTIVE) {
            quad(out, (float) (l.x - f.x), (float) (l.y - f.y), (float) (l.z - f.z), l.r, l.g, l.b, l.radius, l.power, l.dx, l.dy, l.dz, l.cone);
        }
        if (flash > 0.01F) {
            quad(out, 0, 0, 0, 0.72F, 0.82F, 1, -1, flash, FLASH.x, FLASH.y, FLASH.z, -1);
        }
    }

    private static void quad(BufferBuilder out, float x, float y, float z, float r, float g, float b, float radius, float power, float dx, float dy, float dz,
        float cone) {
        int colour = 0xFF000000 | (int) (r * 255) << 16 | (int) (g * 255) << 8 | (int) (b * 255);
        int uv1 = fraction(dx) | fraction(dy) << 16;
        int uv2 = fraction(dz) | fraction(cone) << 16;
        for (int i = 0; i < 4; i++) {
            out.addVertex(x, y, z, colour, radius, power, uv1, uv2, 0, 1, 0);
        }
    }

    private static int fraction(float v) {
        return (int) (Math.clamp(v, -1F, 1F) * 32767) & 0xFFFF;
    }

    /** Light of last frame's lamps at a point, packed as 0xRRGGBB halves of what the shader adds. Used to tint smoke, rain and debris. */
    public static int sample(double x, double y, double z) {
        float r = 0;
        float g = 0;
        float b = 0;
        for (int i = 0; i < ACTIVE.size(); i++) {
            Lamp l = ACTIVE.get(i);
            double dx = x - l.x;
            double dy = y - l.y;
            double dz = z - l.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 >= l.radius * l.radius) {
                continue;
            }
            double d = Math.sqrt(d2);
            double q = 1 - d / l.radius;
            double p = q * q * l.power * 0.8;
            if (l.cone > -0.99F) {
                double c = d < 0.01 ? 1 : (dx * l.dx + dy * l.dy + dz * l.dz) / d;
                p *= Math.clamp((c - l.cone) / ((1 - l.cone) * 0.5), 0, 1) * 1.6;
            }
            r += (float) (l.r * p);
            g += (float) (l.g * p);
            b += (float) (l.b * p);
        }
        r += flash * 0.25F;
        g += flash * 0.3F;
        b += flash * 0.36F;
        return (int) (Math.min(r, 1) * 255) << 16 | (int) (Math.min(g, 1) * 255) << 8 | (int) (Math.min(b, 1) * 255);
    }

    /** Vanilla light at a point for things drawn by the effect system. */
    static int blockLight(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos) {
        return level.hasChunkAt(pos) ? net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos) : LightTexture.pack(0, 12);
    }
}
