package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.environment.client.ClientEnvironment;
import com.thelasttrain.rendering.fx.FxCatalog.Budget;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Smoke, steam, sparks, dust, jets and headlight beams of the running train, worked out from its synced state without any packets. */
final class TrainFx {
    private record Emitter(int carriage, String id, String kind, Vec3 pos, Vec3 dir, String part, String mount, Spot spot) {}

    private record Light(int carriage, String kind, Vec3 pos, Vec3 dir, float angle, float radius, int rgb, String mount) {}

    private static final List<Emitter> EMITTERS = new ArrayList<>();
    private static final List<Light> LIGHTS = new ArrayList<>();
    private static final ParticleSpec EXHAUST = ParticleSpec.get("smoke_engine");
    private static final ParticleSpec THIN = ParticleSpec.get("smoke_thin");
    private static final ParticleSpec STEAM = ParticleSpec.get("steam");
    private static final ParticleSpec SPARK = ParticleSpec.get("spark");
    private static final ParticleSpec FINE = ParticleSpec.get("spark_fine");
    private static final ParticleSpec DUST = ParticleSpec.get("dust_wheel");
    private static final ParticleSpec SPRAY = ParticleSpec.get("spray");
    private static final ParticleSpec POWDER = ParticleSpec.get("snow_powder");
    private static float brake;
    private static int hiss;
    private static float boost;
    private static float prevBoost;
    private static float lamp;
    private static float prevLamp;

    private TrainFx() {}

    private static boolean loaded;

    private static void load() {
        loaded = true;
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            JsonObject raw = TrainView.defOf(c).raw;
            int carriage = c;
            each(raw, "emitters", c, o -> {
                Vec3 pos = vec(o.getAsJsonArray("pos"));
                Vec3 dir = vec(o.getAsJsonArray("dir")).normalize();
                EMITTERS.add(new Emitter(carriage, text(o, "id"), text(o, "kind"), pos, dir, text(o, "part"), text(o, "mount"),
                    new Spot(FxTarget.carriage(carriage, pos, dir), new CompoundTag())));
            });
            each(raw, "lights", c, o -> {
                if (!text(o, "group").equals("headlights")) {
                    return;
                }
                JsonArray k = o.getAsJsonArray("color");
                int rgb = (int) (k.get(0).getAsFloat() * 255) << 16 | (int) (k.get(1).getAsFloat() * 255) << 8 | (int) (k.get(2).getAsFloat() * 255);
                LIGHTS.add(new Light(carriage, text(o, "kind"), vec(o.getAsJsonArray("pos")), o.has("dir") ? vec(o.getAsJsonArray("dir")).normalize() : Vec3.ZERO,
                    o.has("angle") ? o.get("angle").getAsFloat() : 0, o.get("radius").getAsFloat(), rgb, text(o, "mount")));
            });
        }
    }

    /** Reads the entries of a list in a carriage file; one that cannot be read is logged and left out. */
    private static void each(JsonObject raw, String list, int carriage, java.util.function.Consumer<JsonObject> reader) {
        if (!(raw.get(list) instanceof JsonArray entries)) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            try {
                reader.accept(entries.get(i).getAsJsonObject());
            } catch (RuntimeException e) {
                com.thelasttrain.LastTrain.LOG.error("Carriage {}, {} {} is left out: {} in {}", carriage, list, i, e.toString(), entries.get(i));
            }
        }
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : "";
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static boolean installed(ClientTrain t, int carriage, String mount) {
        return mount.isEmpty() || t.value(carriage + "/" + mount) >= 1;
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level) {
        ClientTrain t = ClientTrain.get();
        if (!loaded) {
            load();
        }
        prevLamp = lamp;
        prevBoost = boost;
        if (t == null) {
            lamp = boost = 0;
            return;
        }
        float power = t.value("power", 1);
        // Wired to the battery, so they outlive a blown fuse. trainsys already moves the level smoothly.
        lamp = Mth.clamp(t.value("0/headlight_level", t.value("0/headlights")), 0, 1);
        boost += ((t.value("0/boost") > 0 ? 1 : 0) - boost) * 0.3F;

        double speed = t.speed();
        float throttle = t.value("0/throttle");
        float rpm = t.value("rpm", throttle * 0.8F);
        float heat = t.value("temperature");
        float now = Math.max(t.value("0/brake"), t.value("0/ebrake") >= 1 ? 1 : 0);
        if (brake > 0.25F && now < 0.05F || now > 0.3F && brake < 0.1F && speed < 0.05) {
            hiss = 16; // air rushes out of the cylinders
        }
        brake = now;
        hiss = Math.max(0, hiss - 1);
        double curve = curvature(t);
        float snow = snowOnTrack();
        if (snow > 0) {
            bow(t, speed, snow);
        }
        for (Emitter e : EMITTERS) {
            if (!installed(t, e.carriage, e.mount)) {
                continue;
            }
            double d = e.spot.distance();
            if (d > Quality.reach(Budget.HIGH)) {
                continue;
            }
            float fault = e.part.isEmpty() ? 0 : t.value(e.carriage + "/" + e.part + "/fault");
            switch (e.kind) {
                case "exhaust" -> {
                    boolean raised = installed(t, 0, "mount_engine");
                    if (raised == e.id.startsWith("exhaust_up")) {
                        exhaust(e, d, rpm, throttle, heat);
                    }
                }
                case "smoke" -> {
                    if (power > 0 || t.value("0/ignition") >= 1 || speed > 0.02) {
                        Particles.P p = Particles.amount(0.4F, Budget.LOW, d) > 0 ? e.spot.spray(THIN, e.dir, 0.04, 0.05, 0.008) : null;
                        if (p != null) {
                            p.scale *= 1.5F;
                            p.life += 16;
                        }
                    }
                }
                case "steam" -> steam(e, d, heat, fault);
                case "sparks" -> {
                    if (fault > 0 || heat > 0.9F) {
                        burst(e, d, FINE, 0.05F + 0.1F * Math.max(fault, (heat - 0.9F) * 8), 9);
                    }
                }
                case "arc" -> {
                    if (fault > 0 && Particles.rnd() < 0.09F + 0.08F * fault) {
                        CompoundTag p = new CompoundTag();
                        p.putInt("duration", 4 + Particles.RANDOM.nextInt(8));
                        p.putFloat("scale", 0.55F);
                        Vec3 to = e.dir.scale(0.25).add(Particles.bell() * 0.6, Particles.bell() * 0.7, Particles.bell() * 0.6);
                        p.putDouble("to_x", to.x);
                        p.putDouble("to_y", to.y);
                        p.putDouble("to_z", to.z);
                        Effects.play("fx.electrical_arc", FxTarget.carriage(e.carriage, e.pos, e.dir), p);
                    }
                }
                case "leak" -> {
                    if (fault > 0) {
                        for (int n = Particles.amount(1.4F * (0.4F + fault), Budget.LOW, d); n > 0; n--) {
                            Particles.P p = e.spot.spray(ParticleSpec.get("drip"), e.dir, 0.02, 0.05, 0.012);
                            if (p != null) {
                                p.tint = 0xC79A48;
                                p.scale *= 1.6F;
                            }
                        }
                    }
                }
                case "wheel" -> wheel(t, e, d, speed, curve);
                case "tail" -> tail(t, e, d, speed);
                case "booster" -> {
                    if (boost > 0.5F) {
                        Effects.exhaustOfJet(e.spot, d, 0.8F, 1);
                    }
                }
                default -> {}
            }
        }
        if (boost > 0.5F) {
            CameraShake.at(FxFrame.NOW.distance(t.pose(1).x, t.pose(1).y + 3, t.pose(1).z), 0.07F, 34, 6);
        }
    }

    private static void exhaust(Emitter e, double d, float rpm, float throttle, float heat) {
        if (rpm < 0.02F) {
            return;
        }
        float load = Mth.clamp(rpm * 0.4F + throttle * 0.6F, 0, 1);
        for (int n = Particles.amount(0.75F + 2.1F * load, Budget.MED, d); n > 0; n--) {
            Particles.P p = e.spot.spray(EXHAUST, new Vec3(0, 1, 0), 0.05, 0.13 + 0.26 * load, 0.02);
            if (p != null) {
                // The engine drags its smoke along for a moment; without this it would hang in the air in a sharp line.
                p.vx *= 0.8;
                p.vz *= 0.8;
                p.scale *= 0.75F + 0.4F * load;
                p.alpha = 0.45F + 0.55F * load;
                p.tint = load > 0.65F || heat > 0.8F ? 0xB8B0AA : 0xFFFFFF;
            }
        }
        if (load > 0.85F && Particles.amount(0.35F, Budget.LOW, d) > 0) {
            e.spot.spray(FINE, new Vec3(0, 1, 0), 0.04, 0.4, 0.05);
        }
    }

    private static void steam(Emitter e, double d, float heat, float fault) {
        float amount;
        float press;
        if (!e.part.isEmpty()) {
            amount = fault > 0 ? 1.5F + 3 * fault : 0;
            press = 0.26F;
        } else if (e.id.startsWith("brake")) {
            amount = hiss * 0.28F;
            press = 0.1F + hiss * 0.018F;
        } else if (e.id.startsWith("cooling")) {
            amount = Math.max(0, heat - 0.35F) * 1.6F;
            press = 0.09F;
        } else {
            amount = Math.max(0, heat - 0.7F) * 9;
            press = 0.12F + Math.max(0, heat - 0.7F) * 0.7F;
        }
        for (int n = Particles.amount(amount, Budget.MED, d); n > 0; n--) {
            Particles.P p = e.spot.spray(STEAM, e.spot.dir(), 0.04, press, 0.022);
            if (p != null && e.spot.indoors) {
                p.scale *= 0.65F;
            }
        }
    }

    private static void burst(Emitter e, double d, ParticleSpec spec, float chance, int n) {
        if (Particles.rnd() < chance) {
            for (int i = Particles.amount(n, Budget.LOW, d); i > 0; i--) {
                e.spot.spray(spec, e.spot.dir(), 0.02, 0.13, 0.07);
            }
        }
    }

    /** Heading change of the line under the train, radians per block. */
    private static double curvature(ClientTrain t) {
        double s = t.s() - 30;
        Vec3 a = t.route().tangent(s - 8);
        Vec3 b = t.route().tangent(s + 8);
        return (a.x * b.z - a.z * b.x) / 16;
    }

    private static void wheel(ClientTrain t, Emitter e, double d, double speed, double curve) {
        if (speed < 0.02) {
            return;
        }
        CarriagePose pose = t.pose(e.carriage);
        Vec3 back = pose.dirToWorld(0, 0, -1);
        double side = e.pos.x > 0 ? 1 : -1;
        Vec3 out = pose.dirToWorld(side, 0, 0);
        float v = (float) Math.min(speed / 0.65, 1.4);
        float wet = ClientEnvironment.wetness();
        float snow = snowOnTrack();
        for (int n = Particles.amount((snow > 0 ? 0.9F : 0.36F) * v * v, Budget.LOW, d); n > 0; n--) {
            Particles.P p = e.spot.spawn(snow > 0 ? POWDER : wet > 0.2F ? SPRAY : DUST, out.x * 0.25 + Particles.bell() * 0.2, 0.05, out.z * 0.25 + Particles.bell() * 0.2,
                out.x * 0.045 * v - back.x * -0.02, 0.018 * v, out.z * 0.045 * v - back.z * -0.02);
            drop(p, 0.35);
        }
        // Brake blocks glow and throw sparks backwards off the rim; flanges scrape on the outer rail of a tight curve.
        float grind = brake * v * (t.value("0/ebrake") >= 1 ? 2.6F : 0.75F);
        float flange = curve * side > 0 ? (float) Math.max(0, Math.abs(curve) - 0.0035) * 190 * v * v : 0;
        for (int n = Particles.amount(Math.min(6, grind * 2.2F + flange), Budget.MED, d); n > 0; n--) {
            double s = 0.10 + 0.22 * v * Particles.rnd();
            Particles.P p = e.spot.spawn(n % 2 == 0 ? SPARK : FINE, out.x * 0.05, 0.05, out.z * 0.05, back.x * s + out.x * 0.05 + Particles.bell() * 0.05,
                0.05 + 0.09 * Particles.rnd() * v, back.z * s + out.z * 0.05 + Particles.bell() * 0.05);
            drop(p, 0.9);
        }
    }

    /** Snow lies wherever more than a stray flake is falling. */
    private static float snowOnTrack() {
        return ClientEnvironment.active() ? Mth.clamp((ClientEnvironment.get(Key.SNOW) - 0.1F) * 4, 0, 1) : 0;
    }

    /** The locomotive ploughs: two waves of powder roll away from its nose. */
    private static void bow(ClientTrain t, double speed, float snow) {
        float v = (float) Math.min(speed / 0.65, 1.4);
        CarriagePose pose = t.pose(0);
        double d = FxFrame.NOW.distance(pose.x, pose.y, pose.z);
        if (v < 0.12F || d > Quality.reach(Budget.HIGH)) {
            return;
        }
        Vec3 carried = t.velocity(0);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 out = pose.dirToWorld(side, 0, 0);
            for (int n = Particles.amount(2.6F * v * snow, Budget.MED, d); n > 0; n--) {
                double along = 7.9 - Particles.rnd() * 1.6;
                Vec3 at = pose.toWorld(new Vec3(side * (1.3 + 0.5 * Particles.rnd()), 0.15 + 0.3 * Particles.rnd(), along)).subtract(carried.scale(Particles.rnd()));
                double push = (0.07 + 0.13 * Particles.rnd()) * v;
                Particles.P p = Particles.spawn(POWDER, -1, at.x, at.y, at.z, out.x * push + carried.x * 0.55, (0.05 + 0.09 * Particles.rnd()) * v,
                    out.z * push + carried.z * 0.55);
                if (p != null) {
                    p.scale *= 0.8F + 0.5F * v;
                }
            }
        }
    }

    /** Leaves only a share of the train's own speed in a particle that was thrown up by the ground. */
    private static void drop(Particles.P p, double keep) {
        ClientTrain t = ClientTrain.get();
        if (p != null && t != null) {
            Vec3 v = t.velocity(0);
            p.vx -= v.x * (1 - keep);
            p.vz -= v.z * (1 - keep);
        }
    }

    private static void tail(ClientTrain t, Emitter e, double d, double speed) {
        if (speed < 0.12) {
            return;
        }
        float v = (float) Math.min(speed / 0.65, 1.4);
        float wet = ClientEnvironment.wetness();
        float snow = snowOnTrack();
        for (int n = Particles.amount((snow > 0 ? 3.2F : 1.1F) * v, Budget.MED, d); n > 0; n--) {
            Particles.P p = e.spot.spawn(snow > 0 ? POWDER : wet > 0.2F ? SPRAY : DUST, Particles.bell() * 1.6, Particles.rnd() * 0.4, Particles.bell() * 1.6, Particles.bell() * 0.05,
                0.035 * v, Particles.bell() * 0.05);
            drop(p, 0.55);
            if (p != null) {
                p.scale *= 1.9F;
                p.life += 14;
            }
        }
    }

    // ------------------------------------------------------------------ lamps and jets

    static void collect(FxBatch out, FxFrame f) {
        ClientTrain t = f.train;
        if (t == null) {
            return;
        }
        float power = Mth.lerp(f.partial, prevLamp, lamp);
        float jets = Mth.lerp(f.partial, prevBoost, boost);
        if (power > 0.01F) {
            for (Light l : LIGHTS) {
                if (installed(t, l.carriage, l.mount)) {
                    lamp(out, f, l, power);
                }
            }
        }
        if (jets > 0.02F) {
            for (int i = 0; i < EMITTERS.size(); i++) {
                Emitter e = EMITTERS.get(i);
                if (e.kind.equals("booster") && installed(t, e.carriage, e.mount)) {
                    CarriagePose p = f.pose(e.carriage);
                    Effects.jet(out, f, p.toWorld(e.pos), p.dirToWorld(e.dir), 0.85F, jets, i * 37);
                }
            }
        }
    }

    private static void lamp(FxBatch out, FxFrame f, Light full, float power) {
        // On a weak battery the light turns amber, reaches less far and fades.
        float weak = Mth.clamp((1 - power) / 0.65F, 0, 1);
        Light l = weak <= 0 ? full : new Light(full.carriage, full.kind, full.pos, full.dir, full.angle, full.radius * (1 - 0.45F * weak),
            blend(full.rgb, 0xFFA548, weak * 0.8F), full.mount);
        CarriagePose pose = f.pose(l.carriage);
        Vec3 at = pose.toWorld(l.pos);
        if (l.dir.lengthSqr() < 0.5) {
            out.glow(at.x - f.x, at.y - f.y, at.z - f.z, 0.55F, (int) (power * 150) << 24 | l.rgb, 0.3F, true);
            SceneLights.point(at, l.rgb, l.radius, power * 1.1F);
            return;
        }
        Vec3 dir = pose.dirToWorld(l.dir);
        SceneLights.spot(at, dir, l.angle, l.rgb, l.radius, power * (l.kind.equals("flood") ? 1.25F : 1.4F));
        beam(out, f, at, dir, l.angle, l.radius * 0.62F, l.rgb, power * (l.kind.equals("flood") ? 0.55F : 1), l.kind.equals("flood") ? 0.13F : 0.17F);
    }

    private static int blend(int a, int b, float t) {
        return (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(t, a & 255, b & 255);
    }

    /** The visible shaft of a lamp and the glare in its glass. Dusty, misty and rainy air shows more of the shaft. */
    static void beam(FxBatch out, FxFrame f, Vec3 at, Vec3 dir, float halfAngle, float length, int rgb, float power, float lens) {
        double x = at.x - f.x;
        double y = at.y - f.y;
        double z = at.z - f.z;
        double d = Math.sqrt(x * x + y * y + z * z);
        double facing = d < 0.01 ? 0 : -(x * dir.x + y * dir.y + z * dir.z) / d;
        if (facing > 0) {
            float glare = (float) (0.3 + 0.7 * Math.pow(facing, 6));
            out.glow(x + dir.x * 0.06, y + dir.y * 0.06, z + dir.z * 0.06, lens * 2.0F, (int) (Math.min(1, power) * 255) << 24 | 0xFFFBEF, 0, true);
            out.glow(x + dir.x * 0.1, y + dir.y * 0.1, z + dir.z * 0.1, lens * (4 + 10 * glare) + (float) d * 0.02F * glare,
                (int) (Math.min(1, power) * 150 * glare) << 24 | rgb, 0.5F, true);
        }
        if (!ClientSettings.lightShafts()) {
            return;
        }
        float air = ClientEnvironment.active() ? 0.045F + 0.05F * ClientEnvironment.get(Key.HAZE) + 0.12F * Math.min(1, ClientEnvironment.get(Key.MIST))
            + 0.05F * Math.min(1, ClientEnvironment.get(Key.RAIN)) + 0.05F * Math.min(1, ClientEnvironment.get(Key.ASH)) : 0.06F;
        // Looking along the shaft, the flat strip would fill the view; its light then comes from the lit scene alone.
        double mx = x + dir.x * length * 0.4;
        double my = y + dir.y * length * 0.4;
        double mz = z + dir.z * length * 0.4;
        double md = Math.sqrt(mx * mx + my * my + mz * mz);
        double along = Math.abs(mx * dir.x + my * dir.y + mz * dir.z) / Math.max(md, 0.01);
        float side = (float) Mth.clamp((1 - along) * 9, 0, 1);
        float a = power * air * side;
        if (a < 0.004F) {
            return;
        }
        float w = (float) Math.tan(Math.toRadians(halfAngle)) * length;
        int extra = FxBatch.extra(1, 1, 1.6F, FxBatch.BEAM);
        // A broad soft cone and a denser one inside it; each colour fades to nothing at the far end by itself.
        for (int layer = 0; layer < 2; layer++) {
            int c = (int) (Mth.clamp(a * (layer == 0 ? 1.0F : 1.3F), 0, 1) * 255) << 24 | rgb;
            float k = layer == 0 ? 0.95F : 0.5F;
            out.strip(x, y, z, x + dir.x * length, y + dir.y * length, z + dir.z * length, lens, w * k, c, c, extra);
        }
    }
}
