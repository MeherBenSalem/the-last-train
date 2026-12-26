package com.thelasttrain.environment.client;

import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.rendering.fx.client.FxBatch;
import com.thelasttrain.rendering.fx.client.FxFrame;
import com.thelasttrain.rendering.fx.client.Particles;
import com.thelasttrain.rendering.fx.client.Quality;
import com.thelasttrain.rendering.fx.client.SceneLights;
import com.thelasttrain.rendering.fx.client.Sprite;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.SplittableRandom;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Rain, ash and spores. Every drop is a formula of the time, not an object: a field of points falls through a box that repeats around the
 * camera. Drops are fixed to the world, so from a moving train the rain slants towards you by itself. Nothing is drawn under a roof, be it of
 * blocks or of a carriage.
 */
public final class Precipitation {
    private static final int MAP = 48;
    private static final double RAIN_BOX = 26;
    private static final double RAIN_HEIGHT = 20;
    private static final double FALL = 1.15;
    private static final int[] ROOF = new int[MAP * MAP];
    private static final int DROPS = 4096;
    private static final float[] SEEDS = new float[DROPS * 4];
    private static final double ROOF_TOP = 4.95;

    private static int mapX;
    private static int mapZ;
    private static double fallen;
    private static double windX;
    private static double windZ;
    private static int light = LightTexture.pack(0, 12);

    static {
        SplittableRandom r = new SplittableRandom(7);
        for (int i = 0; i < SEEDS.length; i++) {
            SEEDS[i] = (float) r.nextDouble();
        }
    }

    private Precipitation() {}

    public static void tick(ClientLevel level) {
        if (!ClientEnvironment.active()) {
            return;
        }
        FxFrame f = FxFrame.NOW;
        fallen++;
        windX += Particles.wind.x;
        windZ += Particles.wind.z;
        mapX = Mth.floor(f.x) - MAP / 2;
        mapZ = Mth.floor(f.z) - MAP / 2;
        for (int z = 0; z < MAP; z++) {
            for (int x = 0; x < MAP; x++) {
                ROOF[z * MAP + x] = level.getHeight(Heightmap.Types.MOTION_BLOCKING, mapX + x, mapZ + z);
            }
        }
        light = LightTexture.pack(0, 15);
        splashes(level, ClientEnvironment.get(Key.RAIN));
        wisps(ClientEnvironment.get(Key.MIST));
    }

    /** Single banks of mist that drift past; the even ground mist behind them is a shader. */
    private static void wisps(float mist) {
        FxFrame f = FxFrame.NOW;
        // They live about 210 ticks.
        if (mist < 0.2F || Math.random() > Quality.mistSprites() * Math.min(1, mist * 1.3) / 210) {
            return;
        }
        double a = Math.random() * Math.PI * 2;
        double d = 7 + Math.random() * 15;
        // Ahead of a moving train, or it would leave them all behind.
        double x = f.x + Math.sin(a) * d + f.velocity.x * 60;
        double z = f.z + Math.cos(a) * d + f.velocity.z * 60;
        int h = roof(f.x + Math.sin(a) * d, f.z + Math.cos(a) * d);
        if (h == Integer.MIN_VALUE || Math.abs(h - f.y) > 16 || inTrain(f, x, h + 1.5, z)) {
            return;
        }
        Particles.P p = Particles.spawn("mist", -1, x, h + 0.6 + Math.random() * 1.6, z, 0, 0, 0);
        if (p != null) {
            p.tint = Math.min(255, (int) (ClientEnvironment.get(Key.FOG_R) * 460)) << 16 | Math.min(255, (int) (ClientEnvironment.get(Key.FOG_G) * 460)) << 8
                | Math.min(255, (int) (ClientEnvironment.get(Key.FOG_B) * 460));
        }
    }

    private static int roof(double x, double z) {
        int ix = Mth.floor(x) - mapX;
        int iz = Mth.floor(z) - mapZ;
        return ix < 0 || iz < 0 || ix >= MAP || iz >= MAP ? Integer.MIN_VALUE : ROOF[iz * MAP + ix];
    }

    /** Under the roof of a carriage, or between its floor and the track. */
    private static boolean inTrain(FxFrame f, double x, double y, double z) {
        if (f.train == null) {
            return false;
        }
        for (int i = 0; i < f.train.carriages(); i++) {
            CarriagePose p = f.pose(i);
            double dx = x - p.x;
            double dz = z - p.z;
            if (dx * dx + dz * dz < 100) {
                Vec3 l = p.dirToLocal(dx, y - p.y, dz);
                if (Math.abs(l.x) < 2.5 && Math.abs(l.z) < 8.1 && l.y < ROOF_TOP && l.y > -0.5) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void collect(FxBatch out, FxFrame f) {
        if (!ClientEnvironment.active()) {
            return;
        }
        float rain = ClientEnvironment.get(Key.RAIN);
        float ash = ClientEnvironment.get(Key.ASH);
        float spores = ClientEnvironment.get(Key.SPORES);
        double t = fallen + f.partial;
        double wx = windX + Particles.wind.x * f.partial;
        double wz = windZ + Particles.wind.z * f.partial;
        if (rain > 0.02F) {
            rain(out, f, t, wx, wz, rain);
        }
        int flakes = Quality.flakes();
        float snow = ClientEnvironment.get(Key.SNOW);
        if (snow > 0.02F) {
            snow(out, f, t, wx * 1.1, wz * 1.1, snow);
        }
        if (ash > 0.02F) {
            flakes(out, f, t, wx * 0.8, wz * 0.8, (int) (flakes * Math.min(ash, 1.6F)), "ash", 0.028, 0xA29C95, 0.045F, 0, 0);
        }
        if (spores > 0.02F) {
            flakes(out, f, t, wx * 0.35, wz * 0.35, (int) (flakes * 0.6F * spores), "spore", -0.004, 0xFFFFFF, 0.06F, 0.3F, 0.6F);
        }
    }

    private static void rain(FxBatch out, FxFrame f, double t, double wx, double wz, float strength) {
        int n = Math.min((int) (Quality.rain() * Math.min(strength, 1.2F)), DROPS);
        double slantX = Particles.wind.x * 1.6;
        double slantZ = Particles.wind.z * 1.6;
        // A shutter of half a tick, seen from the moving camera.
        double sx = (slantX - f.velocity.x) * 0.5;
        double sy = (-FALL - f.velocity.y) * 0.5;
        double sz = (slantZ - f.velocity.z) * 0.5;
        double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
        double cap = len > 1.1 ? 1.1 / len : 1;
        sx *= cap;
        sy *= cap;
        sz *= cap;
        float flash = Lightning.brightness();
        for (int i = 0; i < n; i++) {
            // A second, wider layer gives depth without filling the space close to the eyes.
            double box = (i & 3) == 0 ? RAIN_BOX * 1.7 : RAIN_BOX;
            float s = SEEDS[i * 4 + 3];
            double fall = FALL * (0.85 + 0.3 * s);
            double x = Mth.positiveModulo(SEEDS[i * 4] * box + wx * 1.6 - f.x, box) - box / 2;
            double z = Mth.positiveModulo(SEEDS[i * 4 + 2] * box + wz * 1.6 - f.z, box) - box / 2;
            double y = Mth.positiveModulo(SEEDS[i * 4 + 1] * RAIN_HEIGHT - t * fall - f.y, RAIN_HEIGHT) - RAIN_HEIGHT / 2;
            if (x * f.forward.x + y * f.forward.y + z * f.forward.z < 0.3) {
                continue;
            }
            double px = x + f.x;
            double py = y + f.y;
            double pz = z + f.z;
            if (py < roof(px, pz) || inTrain(f, px, py, pz)) {
                continue;
            }
            double d = Math.sqrt(x * x + y * y + z * z);
            double edge = 1 - Mth.clamp((d - box * 0.34) / (box * 0.16), 0, 1);
            float a = (float) (edge * Mth.clamp((d - 0.7) / 1.4, 0, 1) * (0.24 + 0.17 * s));
            if (a < 0.01F) {
                continue;
            }
            int dyn = SceneLights.sample(px, py, pz);
            // Drops are lenses: they show a little of the bright sky and much of any lamp close by.
            float lamp = ((dyn >> 16 & 255) + (dyn >> 8 & 255) + (dyn & 255)) / 765F;
            a = Math.min(0.7F, a * (1 + lamp * 2.2F + flash * 1.2F));
            int c = (int) (a * 255) << 24 | 0xB4C4D2;
            // The wide layer stands for many drops behind each other: longer, broader, softer.
            boolean far = (i & 3) == 0;
            float w = (float) Math.max(far ? 0.016 : 0.0095, d * 0.0012);
            double l = far ? 1.7 : 1;
            strip(out, x, y, z, sx * l, sy * l, sz * l, w, c, dyn);
        }
    }

    /** Soft flakes that sway; from a moving train the near ones draw short streaks. */
    private static void snow(FxBatch out, FxFrame f, double t, double wx, double wz, float strength) {
        int n = Math.min((int) (Quality.flakes() * 3.6F * Math.min(strength, 1.6F)), DROPS);
        double high = 17;
        double sx = -f.velocity.x * 0.22;
        double sy = -f.velocity.y * 0.22;
        double sz = -f.velocity.z * 0.22;
        boolean fast = sx * sx + sy * sy + sz * sz > 0.0016;
        int extra = FxBatch.extra(0, 0.16F, 0.1F, FxBatch.GLOW);
        for (int i = 0; i < n; i++) {
            double box = (i & 3) == 0 ? 38 : 23;
            float s = SEEDS[i * 4 + 3];
            double a = t * 0.05 * (0.6 + s) + s * 40;
            double x = Mth.positiveModulo(SEEDS[i * 4] * box + wx + Math.sin(a) * 0.45 - f.x, box) - box / 2;
            double z = Mth.positiveModulo(SEEDS[i * 4 + 2] * box + wz + Math.cos(a * 0.8) * 0.45 - f.z, box) - box / 2;
            double y = Mth.positiveModulo(SEEDS[i * 4 + 1] * high - t * (0.055 + 0.05 * s) - f.y, high) - high / 2;
            if (x * f.forward.x + y * f.forward.y + z * f.forward.z < 0.2) {
                continue;
            }
            double px = x + f.x;
            double py = y + f.y;
            double pz = z + f.z;
            if (py < roof(px, pz) || inTrain(f, px, py, pz)) {
                continue;
            }
            double d = Math.sqrt(x * x + y * y + z * z);
            float fade = (float) (Mth.clamp((d - 0.6) / 1.4, 0, 1) * (1 - Mth.clamp((d - box * 0.36) / (box * 0.14), 0, 1)));
            if (fade < 0.02F) {
                continue;
            }
            float w = (float) Math.max(0.045 * (0.55 + 0.9 * s), d * 0.0022);
            int c = (int) (fade * 235) << 24 | 0xF1F5FC;
            int dyn = SceneLights.sample(px, py, pz);
            if (fast && d < 9) {
                strip(out, x, y, z, sx, sy, sz, w * 0.7F, (int) (fade * 120) << 24 | 0xF1F5FC, dyn);
            }
            float ax = f.right.x * w;
            float ay = f.right.y * w;
            float az = f.right.z * w;
            float bx = f.up.x * w;
            float by = f.up.y * w;
            float bz = f.up.z * w;
            float cx = (float) x;
            float cy = (float) y;
            float cz = (float) z;
            out.quad(cx - ax - bx, cy - ay - by, cz - az - bz, cx + ax - bx, cy + ay - by, cz + az - bz, cx + ax + bx, cy + ay + by, cz + az + bz,
                cx - ax + bx, cy - ay + by, cz - az + bz, 0, 0, 1, 1, c, c, light, extra, dyn);
        }
    }

    private static void strip(FxBatch out, double x, double y, double z, double sx, double sy, double sz, float w, int colour, int dyn) {
        double nx = sy * z - sz * y;
        double ny = sz * x - sx * z;
        double nz = sx * y - sy * x;
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0E-6) {
            return;
        }
        w /= (float) l;
        float ax = (float) nx * w;
        float ay = (float) ny * w;
        float az = (float) nz * w;
        float[] uv = Sprite.STREAK;
        out.quad((float) x - ax, (float) y - ay, (float) z - az, (float) x + ax, (float) y + ay, (float) z + az,
            (float) (x - sx) + ax, (float) (y - sy) + ay, (float) (z - sz) + az, (float) (x - sx) - ax, (float) (y - sy) - ay, (float) (z - sz) - az,
            uv[0], uv[1], uv[2], uv[3], colour, colour, light, FxBatch.extra(0, 0.12F, 0, FxBatch.SPRITE), dyn);
    }

    private static void flakes(FxBatch out, FxFrame f, double t, double wx, double wz, int n, String sprite, double fall, int rgb, float size, float add,
        float glow) {
        n = Math.min(n, DROPS);
        double box = 22;
        double high = 14;
        int extra = FxBatch.extra(add, glow, 0.1F, FxBatch.SPRITE);
        for (int i = 0; i < n; i++) {
            float s = SEEDS[i * 4 + 3];
            double a = t * 0.045 * (0.6 + s) + s * 40;
            double x = Mth.positiveModulo(SEEDS[i * 4] * box + wx + Math.sin(a) * 0.5 - f.x, box) - box / 2;
            double z = Mth.positiveModulo(SEEDS[i * 4 + 2] * box + wz + Math.cos(a * 0.8) * 0.5 - f.z, box) - box / 2;
            double y = Mth.positiveModulo(SEEDS[i * 4 + 1] * high - t * fall * (0.6 + 0.8 * s) + Math.sin(a * 1.3) * 0.2 - f.y, high) - high / 2;
            if (x * f.forward.x + y * f.forward.y + z * f.forward.z < 0.2) {
                continue;
            }
            double px = x + f.x;
            double py = y + f.y;
            double pz = z + f.z;
            if (py < roof(px, pz) || inTrain(f, px, py, pz)) {
                continue;
            }
            double d = Math.sqrt(x * x + y * y + z * z);
            float fade = (float) (Mth.clamp((d - 0.6) / 1.2, 0, 1) * (1 - Mth.clamp((d - box * 0.36) / (box * 0.14), 0, 1)));
            if (glow > 0) { // motes breathe
                fade *= (float) (0.55 + 0.45 * Math.sin(a * 2.3));
            }
            if (fade < 0.02F) {
                continue;
            }
            float w = (float) Math.max(size * (0.6 + 0.8 * s), d * 0.0016);
            float turn = (float) (a * 1.7);
            float cos = Mth.cos(turn) * w;
            float sin = Mth.sin(turn) * w;
            float ax = f.right.x * cos + f.up.x * sin;
            float ay = f.right.y * cos + f.up.y * sin;
            float az = f.right.z * cos + f.up.z * sin;
            // Flakes tumble: their second axis shrinks and grows.
            float flip = glow > 0 ? 1 : (float) (0.35 + 0.65 * Math.abs(Math.sin(a * 2.1)));
            float bx = (f.up.x * cos - f.right.x * sin) * flip;
            float by = (f.up.y * cos - f.right.y * sin) * flip;
            float bz = (f.up.z * cos - f.right.z * sin) * flip;
            float[] uv = Sprite.cell(sprite, i);
            int c = (int) (fade * 225) << 24 | rgb;
            float cx = (float) x;
            float cy = (float) y;
            float cz = (float) z;
            out.quad(cx - ax - bx, cy - ay - by, cz - az - bz, cx + ax - bx, cy + ay - by, cz + az - bz, cx + ax + bx, cy + ay + by, cz + az + bz,
                cx - ax + bx, cy - ay + by, cz - az + bz, uv[0], uv[1], uv[2], uv[3], c, c, light, extra, SceneLights.sample(px, py, pz));
        }
    }

    // ------------------------------------------------------------------ where the rain lands

    private static void splashes(ClientLevel level, float rain) {
        if (rain < 0.05F) {
            return;
        }
        FxFrame f = FxFrame.NOW;
        SplittableRandom r = new SplittableRandom(level.getGameTime() * 31);
        float per = Quality.rain() / 2400F * rain;
        int ground = (int) (26 * per);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < ground; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = 1.5 + 13 * r.nextDouble();
            double x = f.x + Math.sin(a) * d;
            double z = f.z + Math.cos(a) * d;
            int h = roof(x, z);
            if (h == Integer.MIN_VALUE || Math.abs(h - f.y) > 14 || inTrain(f, x, h + 0.05, z)) {
                continue;
            }
            at.set(x, h - 1, z);
            double top = h - 1 + level.getBlockState(at).getShape(level, at).max(net.minecraft.core.Direction.Axis.Y);
            if (top > h - 1 && top <= h) {
                splash(-1, x, top + 0.01, z, r);
            }
        }
        ClientTrain t = f.train;
        if (t == null) {
            return;
        }
        for (int c = 0; c < t.carriages(); c++) {
            double d = t.pose(c).origin().distanceTo(new Vec3(f.x, f.y, f.z));
            if (d > 30) {
                continue;
            }
            int n = (int) ((d < 11 ? 20 : 8) * per);
            for (int i = 0; i < n; i++) {
                double x = (r.nextDouble() - 0.5) * 4.2;
                double z = (r.nextDouble() - 0.5) * 15.6;
                double y = roofAt(t, c, x, z);
                Vec3 w = t.pose(c).toWorld(x, y, z);
                if (y > 2 && w.y >= roof(w.x, w.z)) {
                    splash(c, x, y + 0.01, z, r);
                }
            }
            // Water runs off the edge of the roof, and the airstream pulls it backwards.
            for (int i = 0; i < 3 * per; i++) {
                double side = r.nextBoolean() ? 2.45 : -2.45;
                double z = (r.nextDouble() - 0.5) * 15.8;
                Vec3 w = t.pose(c).toWorld(side, 4.35, z);
                if (w.y >= roof(w.x, w.z)) {
                    Vec3 v = t.velocity(c).scale(0.8);
                    Particles.spawn("drip", -1, w.x, w.y, w.z, v.x, v.y - 0.05, v.z);
                }
            }
        }
    }

    private static void splash(int carriage, double x, double y, double z, SplittableRandom r) {
        Particles.spawn(r.nextInt(3) == 0 ? "crown" : "ripple", carriage, x, y, z, 0, 0, 0);
    }

    /** Height of the topmost solid surface of a carriage at a place on its plan. */
    static double roofAt(ClientTrain t, int carriage, double x, double z) {
        double top = 0;
        for (net.minecraft.world.phys.AABB b : t.solid(carriage)) {
            if (b.maxY > top && x >= b.minX && x <= b.maxX && z >= b.minZ && z <= b.maxZ) {
                top = b.maxY;
            }
        }
        return top;
    }
}
