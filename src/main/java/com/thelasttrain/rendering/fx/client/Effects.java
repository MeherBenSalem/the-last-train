package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.environment.client.Lightning;
import com.thelasttrain.rendering.fx.FxCatalog;
import com.thelasttrain.rendering.fx.FxCatalog.Budget;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The client side of every id in {@link FxCatalog}. */
public final class Effects {
    private Effects() {}

    private static float num(CompoundTag p, String key, float fallback) {
        return p.contains(key) ? p.getFloat(key) : fallback;
    }

    private static int duration(CompoundTag p, int fallback) {
        return p.contains("duration") ? p.getInt("duration") : p.contains("seconds") ? Math.round(p.getFloat("seconds") * 20) : fallback;
    }

    private static int colour(CompoundTag p, int fallback) {
        return p.contains("color") ? p.getInt("color") & 0xFFFFFF : fallback;
    }

    private static void on(String name, BiConsumer<Spot, CompoundTag> play) {
        String id = "fx." + name;
        if (!FxCatalog.ids().contains(id)) {
            throw new IllegalStateException(id + " is missing in FxCatalog");
        }
        Fx.registerClient(id, (target, params) -> {
            if (Minecraft.getInstance().level != null) {
                play.accept(new Spot(target, params), params);
            }
        });
    }

    /** An effect that runs for some ticks at a spot. */
    private abstract static class Lasting implements Effect {
        final Spot at;
        final CompoundTag params;
        final int duration;
        final float scale;
        final float count;
        final int seed = Particles.RANDOM.nextInt(10000);
        int age;

        Lasting(Spot at, CompoundTag p, int fallback) {
            this.at = at;
            params = p;
            duration = Math.max(1, duration(p, fallback));
            scale = num(p, "scale", 1);
            count = num(p, "count", 1);
        }

        @Override
        public final boolean tick() {
            if (age >= duration || !at.exists()) {
                return false;
            }
            run(at.distance());
            age++;
            return true;
        }

        abstract void run(double distance);

        /** 1 while running, 0 at the end; {@code out} is the length of the fade in ticks. */
        float fade(float partial, float out) {
            return Mth.clamp((duration - age - partial + 1) / out, 0, 1);
        }

        float flicker(float partial, float amount) {
            double t = (age + partial) * 0.9 + seed;
            return 1 - amount * (float) (0.5 + 0.28 * Math.sin(t) + 0.22 * Math.sin(t * 2.7 + 1.3));
        }
    }

    private static void size(Particles.P p, float scale) {
        if (p != null) {
            p.scale *= scale;
        }
    }

    private static void tint(Particles.P p, int rgb) {
        if (p != null) {
            p.tint = rgb;
        }
    }

    public static void register() {
        ParticleSpec smokeEngine = ParticleSpec.get("smoke_engine");
        ParticleSpec steam = ParticleSpec.get("steam");
        ParticleSpec spark = ParticleSpec.get("spark");
        ParticleSpec sparkFine = ParticleSpec.get("spark_fine");
        ParticleSpec dust = ParticleSpec.get("dust");
        ParticleSpec dustBig = ParticleSpec.get("dust_big");
        ParticleSpec thin = ParticleSpec.get("smoke_thin");
        ParticleSpec spore = ParticleSpec.get("spore");

        on("exhaust_smoke", (at, p) -> FxPipeline.start(new Lasting(at, p, 40) {
            @Override
            void run(double d) {
                for (int n = Particles.amount(2.4F * count, Budget.MED, d); n > 0; n--) {
                    size(at.spray(smokeEngine, at.dir(), 0.12 * scale, 0.20 * scale, 0.03), scale);
                }
            }
        }));

        on("steam_vent", (at, p) -> FxPipeline.start(new Lasting(at, p, 40) {
            @Override
            void run(double d) {
                float press = Math.min(1, (duration - age) / 12F);
                for (int n = Particles.amount(4.5F * count * press, Budget.MED, d); n > 0; n--) {
                    Particles.P s = at.spray(steam, at.dir(), 0.05 * scale, 0.42 * scale * press, 0.035 * scale);
                    size(s, scale * (at.indoors ? 0.7F : 1));
                    tint(s, colour(params, 0xFFFFFF));
                }
            }

            @Override
            public void collect(FxBatch out, FxFrame f) {
                Vec3 w = at.drawn(f.partial).add(at.worldDir().scale(0.5 * scale));
                FxPipeline.warp(w.x, w.y, w.z, 0.7F * scale, 0.7F * fade(f.partial, 10), false);
            }
        }));

        on("engine_sparks", (at, p) -> {
            FxPipeline.start(new Lasting(at, p, 9) {
                @Override
                void run(double d) {
                    int n = Particles.amount((age == 0 ? 26 : 5 * (1 - age / 9F)) * count, Budget.MED, d);
                    for (; n > 0; n--) {
                        Particles.P s = at.spray(spark, at.dir(), 0.06 * scale, 0.22 * scale, 0.13 * scale);
                        tint(s, colour(params, 0xFFFFFF));
                    }
                    if (age == 0) {
                        for (n = Particles.amount(4 * count, Budget.LOW, d); n > 0; n--) {
                            at.spray(thin, at.dir(), 0.1, 0.04, 0.02);
                        }
                    }
                }

                @Override
                public void collect(FxBatch out, FxFrame f) {
                    float a = (float) Math.pow(fade(f.partial, 9), 2) * flicker(f.partial, 0.4F);
                    Vec3 w = at.drawn(f.partial);
                    out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 0.55F * scale, (int) (a * 190) << 24 | 0xFFB45A, 0.3F, true);
                    SceneLights.point(w, 0xFF9A3C, 6.5F * scale, 1.6F * a);
                }
            });
        });

        on("electrical_arc", (at, p) -> FxPipeline.start(new Arc(at, p)));

        on("dust_cloud", (at, p) -> {
            double d = at.distance();
            float scale = num(p, "scale", 1);
            Vec3 up = at.dir();
            int n = Particles.amount(22 * num(p, "count", 1), Budget.MED, d);
            for (int i = 0; i < n; i++) {
                double a = Particles.rnd(0, Mth.TWO_PI);
                double v = 0.10 * scale * Particles.rnd(0.3F, 1.2F);
                Particles.P s = at.spawn(scale > 1.6F && i % 3 == 0 ? dustBig : dust, Math.sin(a) * 0.4 * scale, 0.2 * scale * Particles.rnd(), Math.cos(a) * 0.4 * scale,
                    Math.sin(a) * v + up.x * 0.05, 0.03 * scale * Particles.rnd() + up.y * 0.03, Math.cos(a) * v + up.z * 0.05);
                size(s, Mth.sqrt(scale) * (at.indoors ? 0.45F : 1));
                tint(s, colour(p, 0xFFFFFF));
            }
        });

        on("falling_debris", (at, p) -> {
            ClientLevel level = Minecraft.getInstance().level;
            float radius = num(p, "radius", 2);
            BlockState of = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            ResourceLocation id = ResourceLocation.tryParse(p.getString("block"));
            if (!p.getString("block").isEmpty() && id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                of = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
            }
            BlockState[] states = {of};
            Vec3 w = at.world();
            FxPipeline.start(new Lasting(at, p, 26) {
                @Override
                void run(double d) {
                    Pieces.rubble(level, w.x, w.y, w.z, radius, (age < 6 ? 9 : 2.5F) * count * scale, states, new Vec3(0, -0.05, 0), 0.05);
                    for (int n = Particles.amount(2.2F * count, Budget.MED, d); n > 0; n--) {
                        size(Particles.spawn(dust, -1, w.x + Particles.bell() * radius, w.y, w.z + Particles.bell() * radius, 0, -0.16, 0), 0.7F * scale);
                    }
                }
            });
        });

        on("toxic_fog", (at, p) -> {
            ParticleSpec gas = ParticleSpec.get("gas");
            FxPipeline.start(new Lasting(at, p, 200) {
                final float radius = num(params, "radius", 4);

                @Override
                void run(double d) {
                    float per = radius * radius * 0.022F * count * (age < 20 ? 2.5F : 1);
                    for (int n = Particles.amount(per, Budget.HIGH, d); n > 0; n--) {
                        double a = Particles.rnd(0, Mth.TWO_PI);
                        double r = Math.sqrt(Particles.rnd()) * radius;
                        Particles.P s = at.spawn(gas, Math.sin(a) * r, Particles.rnd(0.1F, 1.3F) * Math.min(1.4F, radius * 0.3F), Math.cos(a) * r, Particles.bell() * 0.012, 0.002, Particles.bell() * 0.012);
                        size(s, scale * Mth.clamp(radius / 4, 0.25F, 1.3F));
                        tint(s, colour(params, 0xFFFFFF));
                    }
                    for (int n = Particles.amount(0.25F * count, Budget.MED, d); n > 0; n--) {
                        at.spawn(spore, Particles.bell() * radius, Particles.rnd(0.2F, 2), Particles.bell() * radius, 0, 0.006, 0);
                    }
                }
            });
        });

        on("rain_impact", (at, p) -> {
            double d = at.distance();
            float radius = num(p, "radius", 0.55F);
            // A gust drops several at once; each drop throws up a crown, a ring and a few beads.
            for (int n = Particles.amount(9 * num(p, "count", 1), Budget.LOW, d); n > 0; n--) {
                double x = Particles.bell() * radius;
                double z = Particles.bell() * radius;
                at.spawn(ParticleSpec.get("crown"), x, 0, z, 0, 0, 0);
                at.spawn(ParticleSpec.get("ripple"), x, 0.005, z, 0, 0, 0);
                for (int k = 0; k < 2; k++) {
                    at.spawn(ParticleSpec.get("drip"), x, 0.03, z, Particles.bell() * 0.05, 0.12 * Particles.rnd(0.5F, 1.2F), Particles.bell() * 0.05);
                }
            }
        });

        on("bullet_impact", Effects::impact);

        on("infection_spores", (at, p) -> FxPipeline.start(new Lasting(at, p, 60) {
            final float radius = num(params, "radius", 1.5F);

            @Override
            void run(double d) {
                for (int n = Particles.amount(1.6F * count, Budget.MED, d); n > 0; n--) {
                    Particles.P s = at.spawn(spore, Particles.bell() * radius, Particles.bell() * radius * 0.6, Particles.bell() * radius, Particles.bell() * 0.02, 0.012 * Particles.rnd(), Particles.bell() * 0.02);
                    size(s, scale);
                    tint(s, colour(params, 0xFFFFFF));
                }
                if (age % 6 == 0 && Particles.amount(0.8F * count, Budget.LOW, d) > 0) {
                    size(at.spawn(ParticleSpec.get("ichor_mist"), Particles.bell() * radius * 0.5, 0, Particles.bell() * radius * 0.5, 0, 0.01, 0), 1.6F);
                }
            }
        }));

        on("fire_embers", (at, p) -> {
            boolean fire = p.getInt("fire") == 1;
            FxPipeline.start(new Fire(at, p, 100, num(p, "radius", 0.5F), fire ? 1 : 0, fire));
        });

        on("fire", (at, p) -> FxPipeline.start(new Fire(at, p, 400, num(p, "radius", 0.8F), 1, true)));

        on("booster_flames", (at, p) -> FxPipeline.start(new Lasting(at, p, 20) {
            @Override
            void run(double d) {
                exhaustOfJet(at, d, scale, count);
            }

            @Override
            public void collect(FxBatch out, FxFrame f) {
                float power = Math.min(1, (age + f.partial) / 3) * fade(f.partial, 5);
                jet(out, f, at.drawn(f.partial), at.worldDir(), scale, power, seed);
            }
        }));

        on("ground_shockwave", (at, p) -> {
            float radius = num(p, "radius", 10);
            double d = at.distance();
            CameraShake.at(d, 0.9F * num(p, "scale", 1), radius * 4, 24);
            int n = Particles.amount(radius * 4.5F * num(p, "count", 1), Budget.CRITICAL, d);
            double speed = radius * 0.072;
            for (int i = 0; i < n; i++) {
                double a = (i + Particles.rnd()) / n * Math.PI * 2;
                double v = speed * Particles.rnd(0.72F, 1.05F);
                Particles.P s = at.spawn(i % 4 == 0 ? dustBig : dust, Math.sin(a) * 0.6, 0.25, Math.cos(a) * 0.6, Math.sin(a) * v, 0.02 + 0.05 * Particles.rnd(), Math.cos(a) * v);
                size(s, 0.6F + radius * 0.035F);
                tint(s, colour(p, 0xFFFFFF));
            }
            BlockState ground = groundAt(at.world());
            Vec3 w = at.world();
            Pieces.rubble(Minecraft.getInstance().level, w.x, w.y + 0.3, w.z, radius * 0.15, 8 + radius, new BlockState[] {ground}, new Vec3(0, 0.22, 0), 0.3);
            FxPipeline.start(new Lasting(at, p, 12) {
                @Override
                void run(double distance) {}

                @Override
                public void collect(FxBatch out, FxFrame f) {
                    float t = Math.min(1, (age + f.partial - 1) / 11F);
                    Vec3 c = at.drawn(f.partial);
                    FxPipeline.warp(c.x, c.y + 0.8, c.z, radius * (0.15F + 0.95F * t), (1 - t) * 1.0F, true);
                }
            });
        });

        on("weld_install", (at, p) -> FxPipeline.start(new Lasting(at, p, 50) {
            float light;
            float prevLight;

            @Override
            void run(double d) {
                prevLight = light;
                // The arc holds for a moment, breaks, and strikes again.
                boolean burning = Math.sin(age * 0.55 + seed) + 0.55 * Math.sin(age * 1.7 + seed) > -0.35;
                light = burning ? Particles.rnd(0.7F, 1.1F) : light * 0.3F;
                if (!burning) {
                    return;
                }
                for (int n = Particles.amount(6 * count, Budget.MED, d); n > 0; n--) {
                    at.spray(ParticleSpec.get("spark_weld"), at.dir(), 0.02, 0.13 * scale, 0.085 * scale);
                }
                if (Particles.amount(0.5F, Budget.LOW, d) > 0) {
                    at.spray(thin, new Vec3(0, 1, 0), 0.05, 0.03, 0.01);
                }
            }

            @Override
            public void collect(FxBatch out, FxFrame f) {
                float a = Mth.lerp(f.partial, prevLight, light);
                Vec3 w = at.drawn(f.partial).add(at.worldDir().scale(0.04));
                out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 0.12F * scale, (int) (Math.min(1, a) * 255) << 24 | 0xFFFFFF, 0, true);
                out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 0.75F * scale, (int) (Math.min(1, a) * 150) << 24 | 0x9CC8FF, 0.3F, true);
                SceneLights.point(w, 0xA8CEFF, 8.5F * scale, 2.2F * a);
            }
        }));

        on("flare_smoke", (at, p) -> FxPipeline.start(new Lasting(at, p, 600) {
            final int red = colour(params, 0xFF3420);

            @Override
            void run(double d) {
                float left = Math.min(1, (duration - age) / 40F);
                for (int n = Particles.amount(1.5F * count * left, Budget.MED, d); n > 0; n--) {
                    Particles.P s = at.spray(ParticleSpec.get("smoke_flare"), new Vec3(0, 1, 0), 0.05, 0.10, 0.02);
                    size(s, scale);
                    if (params.contains("color")) {
                        tint(s, red);
                    }
                }
                for (int n = Particles.amount(2.2F * count * left, Budget.LOW, d); n > 0; n--) {
                    tint(at.spray(sparkFine, at.dir(), 0.02, 0.12, 0.05), 0xFFC0B0);
                }
            }

            @Override
            public void collect(FxBatch out, FxFrame f) {
                float a = fade(f.partial, 40) * flicker(f.partial, 0.35F);
                Vec3 w = at.drawn(f.partial).add(at.worldDir().scale(0.08));
                out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 0.16F * scale, (int) (a * 255) << 24 | 0xFFE6D8, 0, true);
                out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 1.15F * scale, (int) (a * 150) << 24 | red, 0.5F, true);
                SceneLights.point(w.x, w.y + 0.4, w.z, red, 15 * scale, 1.9F * a);
            }
        }));

        on("explosion_distant", (at, p) -> FxPipeline.start(new Explosion(at, p)));

        on("muzzle_flash", Effects::muzzle);

        on("colossus_vein_pulse", (at, p) -> {
            VeinPulse.start(p.contains("entity") ? p.getInt("entity") : -1, num(p, "strength", 1), duration(p, 30));
            FxPipeline.start(new Lasting(at, p, 30) {
                final float strength = num(params, "strength", 1);

                @Override
                void run(double d) {
                    if (age < duration * 0.6F) {
                        for (int n = Particles.amount(1.1F * strength * count, Budget.MED, d); n > 0; n--) {
                            at.spawn(spore, Particles.bell() * 1.4 * scale, Particles.bell() * 1.6 * scale, Particles.bell() * 1.4 * scale, Particles.bell() * 0.05, 0.02, Particles.bell() * 0.05);
                        }
                    }
                }

                @Override
                public void collect(FxBatch out, FxFrame f) {
                    float t = Mth.clamp((age + f.partial - 1) / duration, 0, 1);
                    float a = VeinPulse.wave(t) * strength;
                    Vec3 w = at.drawn(f.partial);
                    int c = colour(params, 0xC8E03A);
                    out.glow(w.x - f.x, w.y - f.y, w.z - f.z, 2.6F * scale, (int) (Mth.clamp(a * 0.38F, 0, 1) * 255) << 24 | c, 1.4F, false);
                    SceneLights.point(w, c, 11 * scale, 1.7F * a);
                }
            });
        });

        on("camera_shake", (at, p) -> CameraShake.at(at.distance(), num(p, "strength", 0.45F), num(p, "radius", 260), duration(p, 20)));

        on("lightning", (at, p) -> Lightning.strike(at.world(), num(p, "scale", 1)));

        on("screen_flash", (at, p) -> ScreenFlash.add(num(p, "strength", 0.6F), colour(p, 0xFFFFFF), duration(p, 8)));
    }

    // ------------------------------------------------------------------ jets

    static void exhaustOfJet(Spot at, double d, float scale, float count) {
        Vec3 dir = at.worldDir();
        for (int n = Particles.amount(1.5F * count, Budget.MED, d); n > 0; n--) {
            Particles.P s = at.spray(ParticleSpec.get("smoke_engine"), dir, 0.15 * scale, 0.75 * scale, 0.05);
            size(s, 1.1F * scale);
            if (s != null) {
                s.alpha = 0.6F;
            }
        }
        for (int n = Particles.amount(3 * count, Budget.MED, d); n > 0; n--) {
            at.spray(ParticleSpec.get("spark"), dir, 0.1 * scale, 0.9 * scale, 0.07);
        }
    }

    /** A burning jet with hot core, light and shimmering air. Power runs from 0 to 1. */
    static void jet(FxBatch out, FxFrame f, Vec3 at, Vec3 dir, float scale, float power, int seed) {
        if (power <= 0.02F) {
            return;
        }
        double time = (Minecraft.getInstance().level.getGameTime() % 100000 + f.partial) * 1.35 + seed;
        float pulse = 0.92F + 0.08F * Mth.sin((float) time * 3.1F);
        float length = 4.6F * scale * (0.45F + 0.55F * power) * pulse;
        double x = at.x - f.x;
        double y = at.y - f.y;
        double z = at.z - f.z;
        for (int layer = 0; layer < 2; layer++) {
            float[] uv = Sprite.cell("jet", (int) (time + layer * 3.5));
            float w = (layer == 0 ? 0.62F : 0.40F) * scale;
            float l = layer == 0 ? length : length * 0.62F;
            int alpha = (int) (Mth.clamp(power * (layer == 0 ? 0.95F : 0.8F), 0, 1) * 255) << 24;
            strip(out, x, y, z, x + dir.x * l, y + dir.y * l, z + dir.z * l, w, w * 1.15F, uv, alpha | 0xFFFFFF, alpha | 0xFFE0C0,
                FxBatch.extra(0.9F, 1, 0.5F, FxBatch.SPRITE));
        }
        out.glow(x, y, z, 0.75F * scale, (int) (power * 220) << 24 | 0xFFC070, 0.4F, false);
        out.glow(x + dir.x * 0.1, y + dir.y * 0.1, z + dir.z * 0.1, 0.30F * scale, (int) (power * 255) << 24 | 0xDDEBFF, 0, false);
        out.glow(x + dir.x * length * 0.45, y + dir.y * length * 0.45, z + dir.z * length * 0.45, 2.1F * scale, (int) (power * 80) << 24 | 0xFF7A2A, 1, false);
        SceneLights.point(at.x + dir.x * 1.4, at.y + dir.y * 1.4, at.z + dir.z * 1.4, 0xFF8A3A, 17 * scale, 2.3F * power * pulse);
        FxPipeline.warp(at.x + dir.x * length * 0.8, at.y + dir.y * length * 0.8 + 0.3, at.z + dir.z * length * 0.8, 1.6F * scale, power, false);
    }

    /** A camera-facing strip with a sprite: v runs from the end back to the start. */
    static void strip(FxBatch out, double x0, double y0, double z0, double x1, double y1, double z1, float w0, float w1, float[] uv, int start, int end, int extra) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double mx = (x0 + x1) / 2;
        double my = (y0 + y1) / 2;
        double mz = (z0 + z1) / 2;
        double sx = dy * mz - dz * my;
        double sy = dz * mx - dx * mz;
        double sz = dx * my - dy * mx;
        double l = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1.0E-6) {
            return;
        }
        sx /= l;
        sy /= l;
        sz /= l;
        out.quad((float) (x0 - sx * w0), (float) (y0 - sy * w0), (float) (z0 - sz * w0), (float) (x0 + sx * w0), (float) (y0 + sy * w0), (float) (z0 + sz * w0),
            (float) (x1 + sx * w1), (float) (y1 + sy * w1), (float) (z1 + sz * w1), (float) (x1 - sx * w1), (float) (y1 - sy * w1), (float) (z1 - sz * w1),
            uv[0], uv[1], uv[2], uv[3], start, end, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, extra, 0);
    }

    // ------------------------------------------------------------------ electricity

    private static final class Arc extends Lasting {
        final boolean hasEnd;
        final Vec3 end;

        Arc(Spot at, CompoundTag p) {
            super(at, p, 14);
            hasEnd = p.contains("to_x") || p.contains("to_y") || p.contains("to_z");
            end = new Vec3(p.getDouble("to_x"), p.getDouble("to_y"), p.getDouble("to_z"));
        }

        /** The arc breaks off now and then. */
        private boolean lit(int tick) {
            return new SplittableRandom(seed * 31L + tick / 2).nextInt(100) < 72;
        }

        @Override
        void run(double d) {
            if (!lit(age)) {
                return;
            }
            Vec3 to = hasEnd ? end : at.dir().scale(0.7 * scale);
            for (int n = Particles.amount(2.6F * count, Budget.LOW, d); n > 0; n--) {
                boolean far = Particles.rnd() < 0.5F;
                at.spawn(ParticleSpec.get(Particles.rnd() < 0.6F ? "spark_blue" : "spark_fine"), far ? to.x : 0, far ? to.y : 0, far ? to.z : 0, Particles.bell() * 0.13, Particles.bell() * 0.1 + 0.05, Particles.bell() * 0.13);
            }
            if (age % 2 == 0 && Particles.amount(1, Budget.HIGH, d) > 0) {
                size(at.spawn(ParticleSpec.get("arc_node"), to.x, to.y, to.z, 0, 0, 0), scale);
            }
        }

        @Override
        public void collect(FxBatch out, FxFrame f) {
            if (!lit(Math.max(age - 1, 0))) {
                return;
            }
            Vec3 from = at.drawn(f.partial);
            Vec3 to = hasEnd ? end : at.dir().scale(0.7 * scale);
            if (at.pose() != null && at.indoors) {
                to = at.pose().dirToWorld(to);
            }
            SplittableRandom r = new SplittableRandom(seed * 77L + age);
            double length = to.length();
            int extra = FxBatch.extra(1, 1, 0, FxBatch.LINE | FxBatch.INDOORS);
            for (int strand = 0; strand < 3; strand++) {
                int n = 7 + (int) Math.min(9, length * 2);
                double x = from.x - f.x;
                double y = from.y - f.y;
                double z = from.z - f.z;
                double px = x;
                double py = y;
                double pz = z;
                float w = (strand == 0 ? 0.034F : 0.017F) * scale;
                int alpha = strand == 0 ? 255 : 150;
                double end = strand == 2 ? 0.4 + 0.4 * r.nextDouble() : 1;
                for (int i = 1; i <= n; i++) {
                    double t = (double) i / n;
                    double bow = Math.sin(t * Math.PI) * length * (strand == 2 ? 0.3 : 0.16);
                    double nx = x + to.x * t * end + (r.nextDouble() - 0.5) * bow * 1.7;
                    double ny = y + to.y * t * end + (r.nextDouble() - 0.4) * bow * 1.7;
                    double nz = z + to.z * t * end + (r.nextDouble() - 0.5) * bow * 1.7;
                    out.strip(px, py, pz, nx, ny, nz, w, w, alpha << 24 | 0xA9D6FF, alpha << 24 | 0xA9D6FF, extra);
                    px = nx;
                    py = ny;
                    pz = nz;
                }
            }
            out.glow(from.x - f.x, from.y - f.y, from.z - f.z, 0.42F * scale, 0x90 << 24 | 0x7FC0FF, 0.2F, true);
            out.glow(from.x + to.x - f.x, from.y + to.y - f.y, from.z + to.z - f.z, 0.55F * scale, 0xA0 << 24 | 0x7FC0FF, 0.2F, true);
            SceneLights.point(from.x + to.x * 0.5, from.y + to.y * 0.5, from.z + to.z * 0.5, 0x8FC4FF, 8 * scale, 1.2F + (float) r.nextDouble());
        }
    }

    // ------------------------------------------------------------------ fire

    /** Flames that lean with the wind, embers and smoke. */
    static final class Fire extends Lasting {
        final float radius;
        final float flames;
        final boolean light;

        Fire(Spot at, CompoundTag p, int fallback, float radius, float flames, boolean light) {
            super(at, p, fallback);
            this.radius = radius * scale;
            this.flames = flames;
            this.light = light;
        }

        @Override
        void run(double d) {
            burn(at, d, radius, flames * count * Math.min(1, (duration - age) / 30F), count, light);
        }

        @Override
        public void collect(FxBatch out, FxFrame f) {
            if (light) {
                glow(out, f, at.drawn(f.partial), radius, fade(f.partial, 30) * Math.min(1, (age + f.partial) / 10) * flicker(f.partial, 0.3F));
            }
        }
    }

    static void burn(Spot at, double d, float radius, float flames, float embers, boolean smoke) {
        float area = Mth.clamp(radius * radius, 0.25F, 9);
        for (int n = Particles.amount(1.9F * flames * area + 0.4F * flames, Budget.MED, d); n > 0; n--) {
            double a = Particles.rnd(0, Mth.TWO_PI);
            double r = Math.sqrt(Particles.rnd()) * radius * 0.8;
            Particles.P s = at.spawn(ParticleSpec.get("flame"), Math.sin(a) * r, 0, Math.cos(a) * r, -Math.sin(a) * 0.004, 0.012, -Math.cos(a) * 0.004);
            // Tall in the middle, low at the rim.
            size(s, (float) ((1.25 - 0.7 * r / radius) * Mth.clamp(0.55 + radius * 0.55, 0.45, 2.6)));
        }
        for (int n = Particles.amount(0.55F * embers * (0.6F + area), Budget.MED, d); n > 0; n--) {
            Particles.P s = at.spawn(ParticleSpec.get("ember"), Particles.bell() * radius, 0.3 * radius, Particles.bell() * radius, Particles.bell() * 0.03, 0.05 + 0.07 * Particles.rnd(), Particles.bell() * 0.03);
            size(s, 0.8F);
        }
        if (smoke) {
            for (int n = Particles.amount(0.28F * flames * (0.5F + area), Budget.MED, d); n > 0; n--) {
                Particles.P s = at.spawn(ParticleSpec.get("smoke_fire"), Particles.bell() * radius * 0.5, 1.1 * radius + 0.4, Particles.bell() * radius * 0.5, 0, 0.07, 0);
                size(s, Mth.clamp(0.35F + radius * 0.45F, 0.3F, 1.7F));
            }
        }
    }

    static void glow(FxBatch out, FxFrame f, Vec3 w, float radius, float a) {
        out.glow(w.x - f.x, w.y - f.y + radius * 0.7, w.z - f.z, 1.1F + radius * 2.3F, (int) (Mth.clamp(a, 0, 1) * 86) << 24 | 0xFF7A26, 1, true);
        SceneLights.point(w.x, w.y + 0.6 + radius * 0.5, w.z, 0xFF8236, 7 + radius * 7, 1.9F * a);
        FxPipeline.warp(w.x, w.y + radius * 1.9 + 0.7, w.z, 0.7F + radius, 0.8F * a, false);
    }

    // ------------------------------------------------------------------ explosions

    private static final class Explosion extends Lasting {
        Explosion(Spot at, CompoundTag p) {
            super(at, p, 90);
        }

        @Override
        void run(double d) {
            float s = scale;
            if (age == 0) {
                Vec3 up = new Vec3(0, 1, 0);
                size(at.spawn(ParticleSpec.get("flash"), 0, 1.5 * s, 0, 0, 0, 0), 7 * s);
                for (int n = Particles.amount(24 * count, Budget.CRITICAL, d); n > 0; n--) {
                    double a = Particles.rnd(0, Mth.TWO_PI);
                    double e = Particles.rnd(-0.1F, 1.2F);
                    double v = 0.62 * s * Particles.rnd(0.25F, 1);
                    size(at.spawn(ParticleSpec.get("fireball"), Particles.bell() * s, Particles.rnd() * s, Particles.bell() * s, Math.sin(a) * Math.cos(e) * v, Math.sin(e) * v, Math.cos(a) * Math.cos(e) * v), s);
                }
                for (int n = Particles.amount(46 * count, Budget.CRITICAL, d); n > 0; n--) {
                    Particles.P q = at.spray(ParticleSpec.get("spark"), up, s, 0.75 * s, 0.75 * s);
                    if (q != null) {
                        q.scale *= 2.2F * s;
                        q.life += 18;
                    }
                }
                for (int n = Particles.amount(20 * count, Budget.HIGH, d); n > 0; n--) {
                    double a = Particles.rnd(0, Mth.TWO_PI);
                    double v = 0.5 * s * Particles.rnd(0.5F, 1.1F);
                    size(at.spawn(ParticleSpec.get("dust_big"), Math.sin(a) * s, 0.3, Math.cos(a) * s, Math.sin(a) * v, 0.03, Math.cos(a) * v), s * 0.9F);
                }
                Vec3 w = at.world();
                Pieces.rubble(Minecraft.getInstance().level, w.x, w.y + 0.5, w.z, s, 26 * count, new BlockState[] {groundAt(w), Blocks.POLISHED_BASALT.defaultBlockState()}, new Vec3(0, 0.5 * s, 0), 0.75 * s);
            }
            // The column climbs out of the fireball for some seconds.
            if (age < 50) {
                float left = 1 - age / 50F;
                for (int n = Particles.amount(1.3F * left * count, Budget.CRITICAL, d); n > 0; n--) {
                    Particles.P q = at.spawn(ParticleSpec.get("smoke_column"), Particles.bell() * 1.4 * s, (0.5 + age * 0.06) * s, Particles.bell() * 1.4 * s, Particles.bell() * 0.05 * s, (0.10 + 0.24 * left) * s, Particles.bell() * 0.05 * s);
                    size(q, 0.55F * s);
                }
                for (int n = Particles.amount(2 * left * count, Budget.MED, d); n > 0; n--) {
                    size(at.spawn(ParticleSpec.get("ember"), Particles.bell() * 2 * s, Particles.rnd() * 2 * s, Particles.bell() * 2 * s, Particles.bell() * 0.14 * s, 0.15 * s, Particles.bell() * 0.14 * s), 1.6F * s);
                }
            }
            if (age == (int) Math.min(80, d / 11)) { // the pressure wave travels with the sound
                CameraShake.at(d, 1.1F * s, 60 + 70 * s, 30);
                if (d < 26 * s) {
                    ScreenFlash.add(0.35F, 0xFFD9A8, 7);
                }
            }
        }

        @Override
        public void collect(FxBatch out, FxFrame f) {
            float t = age + f.partial - 1;
            Vec3 w = at.drawn(f.partial);
            float flash = (float) Math.exp(-t / 3.2);
            float burn = (float) Math.exp(-t / 14) * flicker(f.partial, 0.25F);
            if (flash > 0.02F) {
                out.glow(w.x - f.x, w.y - f.y + 2 * scale, w.z - f.z, 15 * scale, (int) (Math.min(1, flash) * 210) << 24 | 0xFFC37A, 2, false);
            }
            SceneLights.point(w.x, w.y + 3 * scale, w.z, 0xFF9444, 42 * scale, 2.6F * Math.max(flash, burn * 0.7F));
            if (t < 9) {
                FxPipeline.warp(w.x, w.y + scale, w.z, (2 + t * 1.7F) * scale, 1 - t / 9, true);
            }
        }
    }

    // ------------------------------------------------------------------ weapons

    static BlockState groundAt(Vec3 w) {
        ClientLevel level = Minecraft.getInstance().level;
        BlockPos p = BlockPos.containing(w.x, w.y + 0.2, w.z);
        for (int i = 0; i < 4; i++, p = p.below()) {
            BlockState s = level.getBlockState(p);
            if (s.blocksMotion()) {
                return s;
            }
        }
        return Blocks.GRAVEL.defaultBlockState();
    }

    private static String material(Spot at, CompoundTag p) {
        if (p.contains("kind")) {
            return p.getString("kind");
        }
        if (p.contains("entity")) {
            return "flesh";
        }
        if (at.pose() != null) {
            return "metal";
        }
        BlockState s = Minecraft.getInstance().level.getBlockState(BlockPos.containing(at.world().subtract(at.worldDir().scale(0.2))));
        SoundType sound = s.getSoundType();
        if (sound == SoundType.METAL || sound == SoundType.ANVIL || sound == SoundType.CHAIN || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.LANTERN) {
            return "metal";
        }
        if (sound == SoundType.GLASS) {
            return "glass";
        }
        return s.is(BlockTags.MINEABLE_WITH_AXE) || sound == SoundType.WOOD ? "wood" : "stone";
    }

    private static void impact(Spot at, CompoundTag p) {
        double d = at.distance();
        float count = num(p, "count", 1);
        Vec3 n = at.dir();
        String kind = material(at, p);
        ParticleSpec chip = ParticleSpec.get("chip");
        switch (kind) {
            case "metal" -> {
                for (int i = Particles.amount(14 * count, Budget.LOW, d); i > 0; i--) {
                    at.spray(ParticleSpec.get(i % 2 == 0 ? "spark" : "spark_fine"), n, 0.01, 0.30, 0.15);
                }
                flashOf(at, 0xFFC27A, 0.42F, 3, 4.5F, 1.1F);
            }
            case "flesh" -> {
                for (int i = Particles.amount(12 * count, Budget.LOW, d); i > 0; i--) {
                    at.spray(ParticleSpec.get("ichor"), n, 0.05, 0.19, 0.09);
                }
                for (int i = Particles.amount(4 * count, Budget.LOW, d); i > 0; i--) {
                    at.spray(ParticleSpec.get("ichor_mist"), n, 0.06, 0.09, 0.03);
                }
            }
            case "glass" -> {
                for (int i = Particles.amount(16 * count, Budget.LOW, d); i > 0; i--) {
                    tint(at.spray(i % 3 == 0 ? ParticleSpec.get("spark_blue") : chip, n, 0.07, 0.17, 0.12), 0xD8F6FF);
                }
                flashOf(at, 0xDDF0FF, 0.26F, 2, 2.5F, 0.5F);
            }
            default -> {
                boolean wood = kind.equals("wood");
                for (int i = Particles.amount((wood ? 11 : 10) * count, Budget.LOW, d); i > 0; i--) {
                    tint(at.spray(chip, n, 0.04, 0.19, 0.10), wood ? 0xD29A62 : 0xFFFFFF);
                }
                for (int i = Particles.amount(5 * count, Budget.LOW, d); i > 0; i--) {
                    tint(at.spray(ParticleSpec.get("puff"), n, 0.03, 0.20, 0.035), wood ? 0xD9B083 : 0xFFFFFF);
                }
                if (!wood) {
                    for (int i = Particles.amount(3 * count, Budget.LOW, d); i > 0; i--) {
                        at.spray(ParticleSpec.get("spark_fine"), n, 0.01, 0.24, 0.12);
                    }
                    flashOf(at, 0xFFD9A8, 0.2F, 2, 2.5F, 0.5F);
                }
            }
        }
        if (!kind.equals("flesh") && Particles.amount(0.8F, Budget.LOW, d) > 0) {
            size(at.spray(ParticleSpec.get("smoke_thin"), n, 0.01, 0.03, 0.01), 0.5F);
        }
    }

    /** A short glow, with light when {@code radius} is above 0. */
    private static void flashOf(Spot at, int rgb, float size, int ticks, float radius, float power) {
        FxPipeline.start(new Lasting(at, new CompoundTag(), ticks) {
            @Override
            void run(double d) {}

            @Override
            public void collect(FxBatch out, FxFrame f) {
                float a = fade(f.partial, ticks);
                Vec3 w = at.drawn(f.partial);
                out.glow(w.x - f.x, w.y - f.y, w.z - f.z, size, (int) (a * 255) << 24 | rgb, 0, true);
                SceneLights.point(w, rgb, radius, power * a);
            }
        });
    }

    private static void muzzle(Spot at, CompoundTag p) {
        String kind = p.contains("kind") ? p.getString("kind") : "rifle";
        float k = num(p, "scale", 1) * switch (kind) {
            case "pistol" -> 0.6F;
            case "shotgun" -> 1.15F;
            case "turret" -> 1.9F;
            default -> 0.85F;
        };
        double d = at.distance();
        Vec3 dir = at.dir();
        int seed = Particles.RANDOM.nextInt(4);
        for (int n = Particles.amount(kind.equals("shotgun") ? 4 : 1.6F, Budget.LOW, d); n > 0; n--) {
            Particles.P s = at.spray(ParticleSpec.get("smoke_thin"), dir, 0.03 * k, 0.13 * k, 0.015);
            size(s, 0.9F * k);
        }
        for (int n = Particles.amount(kind.equals("shotgun") ? 7 : 2, Budget.LOW, d); n > 0; n--) {
            at.spray(ParticleSpec.get("spark_fine"), dir, 0.01, 0.42, 0.06);
        }
        FxPipeline.start(new Lasting(at, new CompoundTag(), 2) {
            @Override
            void run(double distance) {}

            @Override
            public void collect(FxBatch out, FxFrame f) {
                float t = age + f.partial - 1;
                float a = Mth.clamp(1.15F - t * 0.62F, 0, 1);
                Vec3 w = at.drawn(f.partial);
                Vec3 wd = at.worldDir();
                double x = w.x - f.x;
                double y = w.y - f.y;
                double z = w.z - f.z;
                int c = (int) (a * 255) << 24;
                float l = k * (0.78F + 0.2F * t);
                int extra = FxBatch.extra(0.9F, 1, 0, FxBatch.SPRITE | FxBatch.INDOORS);
                strip(out, x, y, z, x + wd.x * l, y + wd.y * l, z + wd.z * l, 0.23F * k, 0.23F * k, Sprite.cell("muzzle_side", seed), c | 0xFFFFFF, c | 0xFFD9A8, extra);
                // Seen along the barrel the flash is a star.
                double along = Math.abs(wd.x * f.forward.x + wd.y * f.forward.y + wd.z * f.forward.z);
                if (along > 0.5) {
                    float s = 0.30F * k;
                    float[] uv = Sprite.cell("muzzle_front", seed);
                    int fc = (int) (a * (along - 0.5) * 2 * 235) << 24 | 0xFFF0DC;
                    double ox = x + wd.x * 0.08 * k;
                    double oy = y + wd.y * 0.08 * k;
                    double oz = z + wd.z * 0.08 * k;
                    out.quad((float) (ox - (f.right.x + f.up.x) * s), (float) (oy - (f.right.y + f.up.y) * s), (float) (oz - (f.right.z + f.up.z) * s),
                        (float) (ox + (f.right.x - f.up.x) * s), (float) (oy + (f.right.y - f.up.y) * s), (float) (oz + (f.right.z - f.up.z) * s),
                        (float) (ox + (f.right.x + f.up.x) * s), (float) (oy + (f.right.y + f.up.y) * s), (float) (oz + (f.right.z + f.up.z) * s),
                        (float) (ox - (f.right.x - f.up.x) * s), (float) (oy - (f.right.y - f.up.y) * s), (float) (oz - (f.right.z - f.up.z) * s),
                        uv[0], uv[1], uv[2], uv[3], fc, fc, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, extra, 0);
                }
                out.glow(x + wd.x * 0.15 * k, y + wd.y * 0.15 * k, z + wd.z * 0.15 * k, 0.5F * k, (int) (a * 110) << 24 | 0xFFB060, 0.1F, true);
                SceneLights.point(w.x + wd.x * 0.5, w.y + wd.y * 0.5, w.z + wd.z * 0.5, 0xFFB262, 5.5F + 4 * k, 1.8F * a);
            }
        });
    }

    /** Every id once, for the performance test. */
    static List<String> all() {
        return new ArrayList<>(FxCatalog.ids());
    }

    static void play(String id, FxTarget at, CompoundTag params) {
        Fx.playLocal(id, at, params);
    }
}
