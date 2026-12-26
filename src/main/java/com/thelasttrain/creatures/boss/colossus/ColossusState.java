package com.thelasttrain.creatures.boss.colossus;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The few numbers that describe the Colossus. The server decides them and sends them a few times a second; both sides advance them in the
 * same way in between, and {@link ColossusBody} turns them into limbs. Places are given along the railway, relative to the train.
 */
public final class ColossusState {
    public enum Mode { GONE, REVEAL, CHASE, GRAPPLE, TUNNEL, SEVERED }

    public Mode mode = Mode.GONE;
    public Act act = Act.NONE;
    public int actTicks;
    /** 1 to 4 as in the mission; 0 outside the fight. */
    public int phase;
    /** Distance along the line from the locomotive's front, negative behind it. Used while {@link #fixedS} is NaN. */
    public double rel;
    public double relV;
    public double goalRel;
    /** Blocks to the left of the track, negative to the right. */
    public double side;
    public double sideV;
    public double goalSide;
    /** Its place on the line when it no longer follows the train. */
    public double fixedS = Double.NaN;
    /** From this place on the line onwards it goes on all fours, because of the tunnel's roof. NaN: never. */
    public double crawlS = Double.NaN;
    /** Feet and facing in {@link Mode#REVEAL}. */
    public Vec3 stand = Vec3.ZERO;
    public float standYaw;
    /** What the arm reaches for, in the carriage's frame. */
    public int carriage;
    public Vec3 grip = Vec3.ZERO;
    /** Where a leap began. */
    public double leapFrom;
    public final float[] health = {1, 1, 1, 1};

    public boolean burst(WeakPoint w) {
        return health[w.ordinal()] <= 0;
    }

    /** Whether a weak point lies open. A closed one glows faintly and takes little damage. */
    public boolean open(WeakPoint w) {
        if (burst(w) || mode == Mode.REVEAL || mode == Mode.SEVERED) {
            return false;
        }
        return switch (w) {
            case SHOULDER_L -> phase <= 2;
            case SHOULDER_R -> phase == 1 || phase == 3;
            case CHEST -> mode == Mode.GRAPPLE || act == Act.ROAR;
            case FOREARM -> mode == Mode.TUNNEL || act == Act.SLAM;
        };
    }

    /** The lane it runs in: 1 left of the track, -1 right of it. */
    public int lane() {
        return goalSide >= 0 ? 1 : -1;
    }

    public void start(Act next) {
        act = next;
        actTicks = 0;
    }

    /** Takes over what the server says. Its own place is kept where it is close, and drawn towards the server's, so nothing jumps. */
    public void follow(ColossusState server) {
        boolean far = mode != server.mode && (mode == Mode.GONE || mode == Mode.REVEAL || server.mode == Mode.REVEAL)
            || Math.abs(server.rel - rel) > 12 || Math.abs(server.side - side) > 6 || Double.isNaN(fixedS) != Double.isNaN(server.fixedS);
        double pull = far ? 1 : 0.12;
        rel += (server.rel - rel) * pull;
        side += (server.side - side) * pull;
        if (far) {
            relV = server.relV;
            sideV = server.sideV;
        }
        if (act != server.act || Math.abs(actTicks - server.actTicks) > 3) {
            actTicks = server.actTicks;
        }
        mode = server.mode;
        act = server.act;
        phase = server.phase;
        goalRel = server.goalRel;
        goalSide = server.goalSide;
        fixedS = server.fixedS;
        crawlS = server.crawlS;
        stand = server.stand;
        standYaw = server.standYaw;
        carriage = server.carriage;
        grip = server.grip;
        leapFrom = server.leapFrom;
        System.arraycopy(server.health, 0, health, 0, health.length);
    }

    /** One tick of movement towards the goals. Its speed over the ground stays between standing and its top speed. */
    public void advance(double trainSpeed) {
        actTicks++;
        ColossusTuning.Motion m = ColossusTuning.GET.motion();
        if (Double.isNaN(fixedS)) {
            double want = Mth.clamp((goalRel - rel) * 0.09, -m.catchUpSpeed() / 20, m.catchUpSpeed() / 20);
            want = Mth.clamp(want, -trainSpeed, m.topSpeed() / 20 - trainSpeed);
            double a = m.catchUpAcceleration() / 400;
            relV = Mth.clamp(want, relV - a, relV + a);
            relV = Math.max(relV, -trainSpeed);
            rel += relV;
        }
        if (act == Act.LEAP) {
            float f = leap(actTicks);
            double before = side;
            side = Mth.lerp(f, leapFrom, goalSide);
            sideV = side - before;
        } else {
            double want = Mth.clamp((goalSide - side) * 0.11, -m.sideSpeed() / 20, m.sideSpeed() / 20);
            double a = m.sideAcceleration() / 400;
            sideV = Mth.clamp(want, sideV - a, sideV + a);
            side += sideV;
        }
    }

    /** Share of the way across the track at a tick of the leap. */
    public static float leap(float ticks) {
        return Mth.clamp((ticks / 20F - 0.62F) / (Act.LEAP.contact - 0.62F), 0, 1);
    }

    public double s(double trainS) {
        return Double.isNaN(fixedS) ? trainS + rel : fixedS;
    }

    // ------------------------------------------------------------------ copies

    public void write(FriendlyByteBuf b) {
        b.writeEnum(mode);
        b.writeEnum(act);
        b.writeVarInt(actTicks);
        b.writeByte(phase);
        b.writeDouble(rel);
        b.writeFloat((float) relV);
        b.writeFloat((float) goalRel);
        b.writeFloat((float) side);
        b.writeFloat((float) sideV);
        b.writeFloat((float) goalSide);
        b.writeDouble(fixedS);
        b.writeDouble(crawlS);
        b.writeVec3(stand);
        b.writeFloat(standYaw);
        b.writeByte(carriage);
        b.writeFloat((float) grip.x);
        b.writeFloat((float) grip.y);
        b.writeFloat((float) grip.z);
        b.writeFloat((float) leapFrom);
        for (float h : health) {
            b.writeFloat(h);
        }
    }

    public static ColossusState read(FriendlyByteBuf b) {
        ColossusState s = new ColossusState();
        s.mode = b.readEnum(Mode.class);
        s.act = b.readEnum(Act.class);
        s.actTicks = b.readVarInt();
        s.phase = b.readByte();
        s.rel = b.readDouble();
        s.relV = b.readFloat();
        s.goalRel = b.readFloat();
        s.side = b.readFloat();
        s.sideV = b.readFloat();
        s.goalSide = b.readFloat();
        s.fixedS = b.readDouble();
        s.crawlS = b.readDouble();
        s.stand = b.readVec3();
        s.standYaw = b.readFloat();
        s.carriage = b.readByte();
        s.grip = new Vec3(b.readFloat(), b.readFloat(), b.readFloat());
        s.leapFrom = b.readFloat();
        for (int i = 0; i < s.health.length; i++) {
            s.health[i] = b.readFloat();
        }
        return s;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("mode", mode.name());
        t.putInt("phase", phase);
        t.putDouble("rel", rel);
        t.putDouble("goal_rel", goalRel);
        t.putDouble("side", side);
        t.putDouble("goal_side", goalSide);
        t.putDouble("fixed_s", fixedS);
        t.putDouble("crawl_s", crawlS);
        t.putDouble("x", stand.x);
        t.putDouble("y", stand.y);
        t.putDouble("z", stand.z);
        t.putFloat("yaw", standYaw);
        for (WeakPoint w : WeakPoint.values()) {
            t.putFloat(w.id, health[w.ordinal()]);
        }
        return t;
    }

    /** Acts are not kept: after loading it is on its feet and starts afresh. */
    public static ColossusState load(CompoundTag t) {
        ColossusState s = new ColossusState();
        s.mode = Mode.valueOf(t.getString("mode"));
        s.phase = t.getInt("phase");
        s.rel = t.getDouble("rel");
        s.goalRel = t.getDouble("goal_rel");
        s.side = t.getDouble("side");
        s.goalSide = t.getDouble("goal_side");
        s.fixedS = t.getDouble("fixed_s");
        s.crawlS = t.getDouble("crawl_s");
        s.stand = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
        s.standYaw = t.getFloat("yaw");
        for (WeakPoint w : WeakPoint.values()) {
            s.health[w.ordinal()] = t.getFloat(w.id);
        }
        if (s.mode == Mode.GRAPPLE) {
            s.mode = Mode.CHASE;
        }
        return s;
    }
}
