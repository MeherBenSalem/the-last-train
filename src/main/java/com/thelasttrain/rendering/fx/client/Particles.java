package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.rendering.fx.FxCatalog.Budget;
import com.thelasttrain.rendering.fx.client.ParticleSpec.Anim;
import com.thelasttrain.rendering.fx.client.ParticleSpec.Collide;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.SplittableRandom;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** All live particles: one array, one update per tick, one sorted draw. Coordinates are world space, or carriage space when aboard. */
public final class Particles {
    static final SplittableRandom RANDOM = new SplittableRandom();

    /** One particle. Callers may adjust the public fields right after spawning. */
    public static final class P {
        ParticleSpec spec;
        /** Carriage whose space the coordinates are in, or -1 for the world. */
        int carriage;
        double x;
        double y;
        double z;
        double px;
        double py;
        double pz;
        public double vx;
        public double vy;
        public double vz;
        public int life;
        /** Multiplies the size from the specification. */
        public float scale;
        public float alpha;
        /** Multiplies the colour, 0xRRGGBB. */
        public int tint;
        int age;
        float rot;
        float prevRot;
        float spin;
        int cell;
        int seed;
        int light;
        int dynamic;
        boolean resting;
    }

    private static P[] live = new P[1024];
    private static int count;
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();
    /** Wind in blocks per tick, set by the atmosphere. */
    public static Vec3 wind = Vec3.ZERO;

    private Particles() {}

    static float rnd() {
        return (float) RANDOM.nextDouble();
    }

    static float rnd(float a, float b) {
        return a + (b - a) * (float) RANDOM.nextDouble();
    }

    /** -1 to 1, denser around 0. */
    static float bell() {
        return (float) (RANDOM.nextDouble() + RANDOM.nextDouble() - 1);
    }

    static int count() {
        return count;
    }

    static void clear() {
        java.util.Arrays.fill(live, null);
        count = 0;
    }

    /** How many of {@code n} particles to emit at a distance, after density setting, distance and a full pool. */
    static int amount(float n, Budget budget, double distance) {
        double reach = Quality.reach(budget);
        if (distance > reach) {
            return 0;
        }
        double near = 1 - 0.65 * Mth.clamp(distance / reach, 0, 1);
        double density = com.thelasttrain.configuration.ClientSettings.particleDensity();
        // Hero effects keep their shape on the lowest setting.
        double want = n * near * (budget == Budget.CRITICAL ? Math.max(density, 0.7) : density);
        int whole = (int) want;
        return whole + (RANDOM.nextDouble() < want - whole ? 1 : 0);
    }

    /** Adds a particle, or returns null when its class has used up its share of the budget. */
    @Nullable
    public static P spawn(ParticleSpec spec, int carriage, double x, double y, double z, double vx, double vy, double vz) {
        P p;
        if (count >= Quality.room(spec.budget)) {
            if (spec.budget != Budget.CRITICAL || count == 0) {
                return null;
            }
            p = null;
            for (int k = 0; k < 12 && p == null; k++) { // replace something small
                P other = live[RANDOM.nextInt(count)];
                p = other.spec.budget.ordinal() <= Budget.MED.ordinal() ? other : null;
            }
            if (p == null) {
                return null;
            }
        } else {
            if (count == live.length) {
                live = java.util.Arrays.copyOf(live, count * 2);
            }
            p = live[count];
            if (p == null) {
                p = live[count] = new P();
            }
            count++;
        }
        p.spec = spec;
        p.carriage = carriage;
        p.x = p.px = x;
        p.y = p.py = y;
        p.z = p.pz = z;
        p.vx = vx;
        p.vy = vy;
        p.vz = vz;
        p.life = spec.life0 + RANDOM.nextInt(spec.life1 - spec.life0 + 1);
        p.scale = rnd(0.8F, 1.25F);
        p.alpha = 1;
        p.tint = 0xFFFFFF;
        p.age = 0;
        p.seed = RANDOM.nextInt() & 0x7FFFFFFF;
        p.rot = p.prevRot = spec.upright || spec.flat && spec.spin == 0 ? 0 : rnd(0, 360);
        p.spin = spec.spin * rnd(-1, 1);
        p.cell = spec.cells[p.seed % spec.cells.length];
        p.resting = false;
        p.light = LightTexture.pack(0, 12);
        p.dynamic = 0;
        relight(p, Minecraft.getInstance().level);
        return p;
    }

    /** Adds a particle by the name of its specification. */
    @Nullable
    public static P spawn(String spec, int carriage, double x, double y, double z, double vx, double vy, double vz) {
        return spawn(ParticleSpec.get(spec), carriage, x, y, z, vx, vy, vz);
    }

    private static void relight(P p, @Nullable ClientLevel level) {
        if (level == null || p.spec.glow0 >= 1 && p.spec.glow1 >= 1) {
            return;
        }
        double x = p.x;
        double y = p.y;
        double z = p.z;
        ClientTrain t = ClientTrain.get();
        if (p.carriage >= 0) {
            if (t == null) {
                return;
            }
            Vec3 w = t.pose(p.carriage).toWorld(x, y, z);
            x = w.x;
            y = w.y;
            z = w.z;
        }
        p.light = SceneLights.blockLight(level, AT.set(x, y, z));
        p.dynamic = SceneLights.sample(x, y, z);
    }

    static void tick(ClientLevel level) {
        ClientTrain train = ClientTrain.get();
        double time = level.getGameTime() * 0.05;
        for (int i = 0; i < count; ) {
            P p = live[i];
            if (++p.age >= p.life || p.carriage >= 0 && train == null) {
                P last = live[--count];
                live[count] = p;
                live[i] = last;
                continue;
            }
            step(p, level, time);
            if ((p.age + p.seed & 3) == 0) {
                relight(p, level);
            }
            i++;
        }
    }

    private static void step(P p, ClientLevel level, double time) {
        ParticleSpec s = p.spec;
        p.px = p.x;
        p.py = p.y;
        p.pz = p.z;
        p.prevRot = p.rot;
        if (p.resting) {
            return;
        }
        p.rot += p.spin;
        double wx = p.carriage < 0 ? wind.x * s.wind : 0;
        double wz = p.carriage < 0 ? wind.z * s.wind : 0;
        p.vx = wx + (p.vx - wx) * s.drag;
        p.vy = p.vy * s.drag - s.gravity;
        p.vz = wz + (p.vz - wz) * s.drag;
        if (s.curl > 0) { // cheap swirl: each particle rides its own phase of a slowly changing field
            double a = p.seed % 628 * 0.01 + p.y * 0.35 + time;
            double b = p.seed % 977 * 0.013 + p.x * 0.3 - time * 0.8;
            p.vx += Math.sin(a) * s.curl;
            p.vz += Math.cos(b) * s.curl;
            p.vy += Math.sin(a + b) * s.curl * 0.5;
        }
        double nx = p.x + p.vx;
        double ny = p.y + p.vy;
        double nz = p.z + p.vz;
        if (s.collide != Collide.NONE) {
            if (p.carriage >= 0) {
                if (ny < 1.27 && p.vy < 0) {
                    ny = 1.27;
                    hit(p, 1);
                }
                if (Math.abs(nx) > 2.18 && Math.abs(p.x) <= 2.18) {
                    nx = p.x;
                    p.vx *= -0.4;
                }
            } else if (solid(level, nx, ny, nz)) {
                boolean floor = solid(level, p.x, ny, p.z);
                if (floor) {
                    ny = p.vy < 0 ? Math.floor(ny) + 1.01 : p.y;
                    hit(p, 1);
                } else {
                    nx = p.x;
                    nz = p.z;
                    hit(p, 0);
                }
            }
            if (s.collide == Collide.DIE && p.resting) {
                p.age = p.life;
                return;
            }
        }
        p.x = nx;
        p.y = ny;
        p.z = nz;
    }

    private static boolean solid(ClientLevel level, double x, double y, double z) {
        return level.getBlockState(AT.set(x, y, z)).blocksMotion();
    }

    private static void hit(P p, int floor) {
        if (p.spec.collide != Collide.BOUNCE) {
            p.resting = true;
            return;
        }
        if (floor == 1) {
            p.vy = -p.vy * rnd(0.25F, 0.5F);
            p.vx = p.vx * 0.7 + bell() * 0.03;
            p.vz = p.vz * 0.7 + bell() * 0.03;
            p.spin *= 0.6F;
            if (Math.abs(p.vy) < 0.03 && p.spec.shape == FxBatch.SPRITE) {
                p.resting = true;
            }
        } else {
            p.vx *= -0.4;
            p.vz *= -0.4;
        }
    }

    static void collect(FxBatch out) {
        FxFrame f = FxFrame.NOW;
        for (int i = 0; i < count; i++) {
            P p = live[i];
            double x = Mth.lerp(f.partial, p.px, p.x);
            double y = Mth.lerp(f.partial, p.py, p.y);
            double z = Mth.lerp(f.partial, p.pz, p.z);
            double vx = p.vx;
            double vy = p.vy;
            double vz = p.vz;
            CarriagePose pose = null;
            if (p.carriage >= 0) {
                if (f.train == null) {
                    continue;
                }
                pose = f.pose(p.carriage);
                Vec3 w = pose.toWorld(x, y, z);
                x = w.x;
                y = w.y;
                z = w.z;
            }
            draw(out, f, p, x - f.x, y - f.y, z - f.z, vx, vy, vz, pose);
        }
    }

    private static void draw(FxBatch out, FxFrame f, P p, double x, double y, double z, double vx, double vy, double vz, @Nullable CarriagePose pose) {
        ParticleSpec s = p.spec;
        float t = Math.min((p.age + f.partial) / p.life, 1);
        float size = Mth.lerp(s.size1 > s.size0 ? 1 - (1 - t) * (1 - t) : t, s.size0, s.size1) * p.scale;
        // Nothing behind the camera needs sorting or drawing.
        if (x * f.forward.x + y * f.forward.y + z * f.forward.z < -size * 1.5 - s.stretch) {
            return;
        }
        float alpha = s.alpha * p.alpha;
        if (t < s.fadeIn) {
            alpha *= t / s.fadeIn;
        } else if (t > s.fadeOut) {
            alpha *= 1 - (t - s.fadeOut) / (1 - s.fadeOut);
        }
        int colour = mix(s.colour0, s.colour1, t, p.tint) | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24;
        int extra = FxBatch.extra(Mth.lerp(t, s.add0, s.add1), Mth.lerp(t, s.glow0, s.glow1), Math.min(s.soft, size * 0.8F + 0.05F),
            s.shape | (p.carriage >= 0 ? FxBatch.INDOORS : 0));
        if (s.stretch > 0) {
            if (pose != null) {
                Vec3 w = pose.dirToWorld(vx, vy, vz);
                vx = w.x;
                vy = w.y;
                vz = w.z;
            }
            // The streak a camera would record: movement relative to the viewer, but never shorter than the spark itself.
            double k = s.stretch * 0.5;
            double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double min = l < 1.0E-4 ? 0 : Math.max(k, size * 1.5 / l);
            size = Math.max(size, (float) Math.sqrt(x * x + y * y + z * z) * 0.0011F); // never thinner than a pixel
            out.strip(x - vx * min, y - vy * min, z - vz * min, x + vx * min, y + vy * min, z + vz * min, size, size, colour, colour, extra);
            return;
        }
        float u0 = 0;
        float v0 = 0;
        float d = 1;
        if (s.shape == FxBatch.SPRITE) {
            int frame = switch (s.anim) {
                case AGE -> Math.min((int) (t * s.frames), s.frames - 1);
                case LOOP -> (p.age * 4 / 5 + p.seed) % s.frames;
                case PICK -> p.seed / 7 % s.frames;
            };
            u0 = Sprites.u(p.cell + frame);
            v0 = Sprites.v(p.cell + frame);
            d = Sprites.size();
        }
        float u1 = u0 + d;
        if (!s.upright && s.anim != Anim.AGE && (p.seed & 64) != 0 || s.upright && (p.seed & 64) != 0) {
            float swap = u0;
            u0 = u1;
            u1 = swap;
        }
        float ax;
        float ay;
        float az;
        float bx;
        float by;
        float bz;
        float rot = Mth.lerp(f.partial, p.prevRot, p.rot) * Mth.DEG_TO_RAD;
        float cos = Mth.cos(rot) * size;
        float sin = Mth.sin(rot) * size;
        if (s.flat) {
            ax = cos;
            ay = 0;
            az = sin;
            bx = -sin;
            by = 0;
            bz = cos;
            y += 0.012;
        } else if (s.upright) { // turns around the vertical only; the sprite stands on its lower edge
            double h = Math.max(Math.sqrt(x * x + z * z), 1.0E-4);
            ax = (float) (-z / h) * size;
            ay = 0;
            az = (float) (x / h) * size;
            bx = 0;
            by = size;
            bz = 0;
            y += size * 0.96;
        } else {
            ax = f.right.x * cos + f.up.x * sin;
            ay = f.right.y * cos + f.up.y * sin;
            az = f.right.z * cos + f.up.z * sin;
            bx = f.up.x * cos - f.right.x * sin;
            by = f.up.y * cos - f.right.y * sin;
            bz = f.up.z * cos - f.right.z * sin;
        }
        float cx = (float) x;
        float cy = (float) y;
        float cz = (float) z;
        out.quad(cx - ax - bx, cy - ay - by, cz - az - bz, cx + ax - bx, cy + ay - by, cz + az - bz, cx + ax + bx, cy + ay + by, cz + az + bz,
            cx - ax + bx, cy - ay + by, cz - az + bz, u0, v0, u1, v0 + d, colour, colour, p.light, extra, p.dynamic);
    }

    static int mix(int a, int b, float t, int tint) {
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) * (tint >> 16 & 255) / 255;
        int g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) * (tint >> 8 & 255) / 255;
        int l = (int) Mth.lerp(t, a & 255, b & 255) * (tint & 255) / 255;
        return r << 16 | g << 8 | l;
    }
}
