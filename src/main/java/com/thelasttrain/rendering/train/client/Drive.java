package com.thelasttrain.rendering.train.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.train.CarriagePose;
import java.util.function.ToDoubleFunction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What moves, hides or lights one bone. Each entry of a model's rig file becomes one Drive. A model exists once per train, so a Drive may
 * remember where its part was in the last frame.
 */
abstract class Drive {
    private final Vector3f pivot;
    /** Rest pose of the parent when it is tilted, else null. */
    private Matrix4f above;
    private Matrix4f aboveInverse;
    private final Matrix4f scratch = new Matrix4f();
    /** Strength of the glowing faces of this bone. */
    float shine = 1;

    private Drive(Vector3f pivot) {
        this.pivot = pivot;
    }

    /** Adds the motion to {@code m}, which stands at the pivot. Returns false to hide the bone with everything on it. */
    protected abstract boolean move(Frame f, Matrix4f m);

    /** Multiplies the motion about the pivot into {@code out}. */
    final boolean apply(Frame f, Matrix4f out) {
        scratch.translation(pivot);
        if (!move(f, scratch)) {
            return false;
        }
        scratch.translate(-pivot.x, -pivot.y, -pivot.z);
        if (above == null) {
            out.mul(scratch);
        } else {
            out.mul(above).mul(scratch).mul(aboveInverse);
        }
        return true;
    }

    private interface Motion {
        boolean move(Frame f, Matrix4f m, Drive self);
    }

    static Drive of(JsonObject o, Vector3f pivot, Matrix4f above) {
        Motion motion = motion(o, pivot);
        if (motion == null) {
            return null;
        }
        Drive d = new Drive(pivot) {
            @Override
            protected boolean move(Frame f, Matrix4f m) {
                return motion.move(f, m, this);
            }
        };
        if ((above.properties() & Matrix4f.PROPERTY_IDENTITY) == 0) {
            d.above = above;
            d.aboveInverse = new Matrix4f(above).invert();
        }
        return d;
    }

    /** A number that follows its target smoothly. */
    private static final class Follow {
        private final float rate;
        private float v = Float.NaN;

        Follow(float rate) {
            this.rate = rate;
        }

        float to(double target, float dt) {
            v = Float.isNaN(v) ? (float) target : v + (float) (target - v) * (1 - (float) Math.exp(-dt * rate));
            return v;
        }
    }

    /** 0 to 1 at constant speed, eased at both ends. */
    private static final class Travel {
        private final float seconds;
        private float v = Float.NaN;

        Travel(float seconds) {
            this.seconds = seconds;
        }

        float to(boolean on, float dt) {
            float goal = on ? 1 : 0;
            v = Float.isNaN(v) ? goal : Mth.approach(v, goal, dt / seconds);
            return v * v * (3 - 2 * v);
        }
    }

    /** An angle in degrees that keeps turning at a changing speed. */
    private static final class Turning {
        private final Follow speed;
        private double angle;

        Turning(float rate) {
            speed = new Follow(rate);
        }

        float to(double degreesPerSecond, float dt) {
            angle = (angle + speed.to(degreesPerSecond, dt) * dt) % 360;
            return (float) angle;
        }
    }

    private static void turn(Matrix4f m, char axis, float degrees) {
        float a = degrees * Mth.DEG_TO_RAD;
        switch (axis) {
            case 'x' -> m.rotateX(a);
            case 'y' -> m.rotateY(a);
            default -> m.rotateZ(a);
        }
    }

    private static float num(JsonObject o, String key, float fallback) {
        return o.has(key) ? o.get(key).getAsFloat() : fallback;
    }

    private static Vector3f vec(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    private static Motion motion(JsonObject o, Vector3f pivot) {
        char axis = o.has("axis") ? o.get("axis").getAsString().charAt(0) : 'x';
        String key = o.has("key") ? o.get("key").getAsString() : "";
        ToDoubleFunction<Frame> value = Frame.source(key);
        float from = num(o, "from", 0);
        float to = o.has("to") && o.get("to").isJsonPrimitive() ? o.get("to").getAsFloat() : 0;
        String type = o.get("type").getAsString();
        switch (type) {
            case "static":
                return null;
            case "show": {
                String part = o.get("part").getAsString();
                boolean open = o.get("when").getAsString().equals("open");
                return (f, m, self) -> f.train.isOpen(f.carriage, part) == open;
            }
            case "hull": {
                boolean above = o.has("above");
                float level = o.get(above ? "above" : "below").getAsFloat();
                return (f, m, self) -> above == f.hull() >= level;
            }
            case "slide": {
                String part = o.get("part").getAsString();
                Vector3f way = vec(o, "to");
                Travel t = new Travel(0.55F);
                Travel broken = new Travel(0.3F);
                float stuck = way.x != 0 ? 0.34F : way.z > 0 ? 0.42F : 0.18F; // the two leaves of a side door jam at different places
                return (f, m, self) -> {
                    float k = t.to(f.train.isOpen(f.carriage, part), f.dt);
                    float b = broken.to(f.value(f.carriage + "/" + part + "/fault") > 0.5F, f.dt);
                    k *= 1 - stuck * b;
                    m.translate(way.x * k, way.y * k, way.z * k);
                    if (b > 0) { // out of its rail: it leans into the doorway and rattles
                        float rattle = (TrainLamps.noise(f.time * 9 + way.z * 3 + f.carriage) - 0.5F) * Math.min(1, f.speed / 12) * 1.6F;
                        float lean = (4 + stuck * 7 + rattle) * b * Mth.DEG_TO_RAD;
                        m.rotateX(-Math.signum(way.z) * lean).rotateZ(Math.signum(way.x) * lean);
                    }
                    return true;
                };
            }
            case "hinge": {
                String part = o.get("part").getAsString();
                float angle = o.get("angle").getAsFloat();
                Travel t = new Travel(0.5F);
                return (f, m, self) -> {
                    turn(m, axis, angle * t.to(f.train.isOpen(f.carriage, part), f.dt));
                    return true;
                };
            }
            case "wheel": {
                float radius = o.get("radius").getAsFloat();
                double phase = Math.toRadians(num(o, "phase", 0));
                return (f, m, self) -> {
                    m.rotateX((float) ((f.run / radius + phase) % (Math.PI * 2)));
                    return true;
                };
            }
            case "rod": {
                float radius = o.get("radius").getAsFloat();
                float crank = o.get("crank").getAsFloat();
                double phase = Math.toRadians(num(o, "phase", 0));
                return (f, m, self) -> {
                    double a = f.run / radius + phase;
                    m.translate(0, (float) (Math.cos(a) * crank), (float) (Math.sin(a) * crank));
                    return true;
                };
            }
            case "bogie": {
                double z = o.get("z").getAsDouble();
                return (f, m, self) -> {
                    CarriagePose p = f.poses[f.carriage];
                    double s = f.run - com.thelasttrain.train.TrainView.centreOffset(f.carriage) + z;
                    Vec3 d = p.dirToLocal(f.train.route().tangent(s));
                    m.rotateY((float) Math.atan2(d.x, d.z)).rotateX((float) -Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
                    return true;
                };
            }
            case "spring": {
                double phase = o.get("phase").getAsDouble();
                return (f, m, self) -> {
                    // Rail joints every 12.5 blocks press the springs one after another.
                    double joint = Mth.positiveModulo((f.run + phase) / 12.5, 1.0) * 12.5;
                    float hit = (float) (Math.exp(-joint * 1.4) * Math.sin(joint * 5)) * Math.min(1, f.speed / 8);
                    m.scale(1, 1 + 0.10F * hit + 0.02F * Mth.sin((float) (f.time * 9 + phase)) * Math.min(1, f.speed / 12), 1);
                    return true;
                };
            }
            case "coupler": {
                int end = o.get("end").getAsInt();
                Vector3f other = new Vector3f(0, pivot.y, -pivot.z);
                return (f, m, self) -> {
                    int n = f.carriage - end;
                    if (n >= 0 && n < f.poses.length) {
                        Vec3 l = f.poses[f.carriage].toLocal(f.poses[n].toWorld(other.x, other.y, other.z));
                        double dz = (l.z - pivot.z) * end;
                        double dx = (l.x - pivot.x) * end;
                        double dy = (l.y - pivot.y) * end;
                        m.rotateY((float) Math.atan2(dx, dz)).rotateX((float) -Math.atan2(dy, dz));
                    }
                    return true;
                };
            }
            case "glow": {
                ToDoubleFunction<Frame> group = Frame.source(o.get("group").getAsString());
                return (f, m, self) -> {
                    self.shine = (float) group.applyAsDouble(f);
                    return true;
                };
            }
            case "dial": {
                float scale = num(o, "scale", 1);
                boolean needle = o.has("scale");
                Follow v = new Follow(needle ? 5 : 12);
                double seed = pivot.x * 7 + pivot.y * 13 + pivot.z * 31;
                return (f, m, self) -> {
                    float k = v.to(Math.clamp(value.applyAsDouble(f) * scale, 0, 1), f.dt);
                    if (needle && k > 0.02F) { // needles tremble with the engine
                        k += (TrainLamps.noise(f.time * 14 + seed) - 0.5F) * 0.012F;
                    }
                    turn(m, axis, from + (to - from) * k);
                    return true;
                };
            }
            case "move": {
                Vector3f way = vec(o, "to");
                Follow v = new Follow(o.has("sharp") ? 30 : 12);
                ToDoubleFunction<Frame> lamp = o.has("glow") ? Frame.source(o.get("glow").getAsString()) : null;
                return (f, m, self) -> {
                    double on = value.applyAsDouble(f);
                    float k = v.to(o.has("sharp") ? on > 0 ? 1 : 0 : Math.clamp(on, 0, 1), f.dt);
                    m.translate(way.x * k, way.y * k, way.z * k);
                    if (lamp != null) {
                        self.shine = (float) lamp.applyAsDouble(f);
                    }
                    return true;
                };
            }
            case "spin": {
                float rate = o.get("rate").getAsFloat();
                Turning t = new Turning(1.3F);
                return (f, m, self) -> {
                    turn(m, axis, t.to(rate * value.applyAsDouble(f), f.dt));
                    return true;
                };
            }
            case "piston": {
                float phase = num(o, "phase", 0);
                float travel = o.get("travel").getAsFloat();
                Turning t = new Turning(2);
                return (f, m, self) -> {
                    float a = t.to(1500 * value.applyAsDouble(f), f.dt) + phase;
                    m.translate(0, travel * 0.5F * (1 + Mth.sin(a * Mth.DEG_TO_RAD)), 0);
                    return true;
                };
            }
            case "wiper": {
                Follow run = new Follow(4);
                double[] clock = new double[1];
                return (f, m, self) -> {
                    float k = run.to(f.raining && f.value("power") > 0.5F ? 1 : 0, f.dt);
                    clock[0] += f.dt * k * 3.6;
                    float swing = k < 0.01F ? 0 : (0.5F - 0.5F * Mth.cos((float) (clock[0] % (Math.PI * 2)))) * Math.min(1, k * 1.5F);
                    turn(m, axis, from + (to - from) * swing);
                    return true;
                };
            }
            case "unless": {
                String mount = o.get("mount").getAsString();
                return (f, m, self) -> f.value(mount) < 0.35F;
            }
            case "when": {
                float min = o.get("min").getAsFloat();
                return (f, m, self) -> value.applyAsDouble(f) >= min;
            }
            case "scale": {
                Follow v = new Follow(3);
                return (f, m, self) -> {
                    float k = Math.max(0.001F, v.to(Math.clamp(value.applyAsDouble(f), 0, 1), f.dt));
                    m.scale(axis == 'x' ? k : 1, axis == 'y' ? k : 1, axis == 'z' ? k : 1);
                    return true;
                };
            }
            case "shake": {
                float amount = o.get("amount").getAsFloat() * 0.01F;
                float rate = o.get("rate").getAsFloat();
                Follow v = new Follow(3);
                return (f, m, self) -> {
                    float k = v.to(value.applyAsDouble(f), f.dt) * amount * ClientSettings.cameraShake();
                    double t = f.time * rate;
                    m.translate((TrainLamps.noise(t) - 0.5F) * k, (TrainLamps.noise(t + 400) - 0.5F) * 2 * k, (TrainLamps.noise(t + 900) - 0.5F) * k);
                    return true;
                };
            }
            case "mount": { // one piece of an upgrade: it arrives between two shares of the installation
                String mount = o.get("mount").getAsString();
                Vector3f way = vec(o, "way");
                Follow v = new Follow(7);
                return (f, m, self) -> {
                    float share = f.value(mount);
                    if (share < from && !(share >= 1)) {
                        v.v = 0;
                        return false;
                    }
                    float k = 1 - v.to(share >= to ? 1 : (share - from) / Math.max(1e-3F, to - from), f.dt);
                    m.translate(way.x * k, way.y * k, way.z * k);
                    return true;
                };
            }
            case "aim": {
                float sign = num(o, "sign", 1);
                Follow v = new Follow(22);
                float[] last = {Float.NaN};
                return (f, m, self) -> {
                    float goal = f.value(key);
                    // Follow the short way round.
                    last[0] = Float.isNaN(last[0]) ? goal : last[0] + Mth.wrapDegrees(goal - last[0]);
                    turn(m, axis, sign * v.to(last[0], f.dt));
                    return true;
                };
            }
            case "recoil": {
                float back = o.get("back").getAsFloat();
                double side = num(o, "phase", 0);
                Follow v = new Follow(18);
                return (f, m, self) -> {
                    double heat = f.value(key);
                    float k = v.to(heat > 0 ? 1 : 0, f.dt);
                    m.translate(0, 0, -back * k * (0.5F + 0.5F * Mth.sin((float) ((f.time * 62 + side) % (Math.PI * 2)))));
                    return true;
                };
            }
            case "turret": { // recoil, belt, cover and reload of the mounted gun belong to the combat team
                String part = o.get("part").getAsString();
                return (f, m, self) -> {
                    GunParts.move(part, m);
                    return true;
                };
            }
            default:
                throw new IllegalArgumentException("Unknown rig entry: " + type);
        }
    }
}
