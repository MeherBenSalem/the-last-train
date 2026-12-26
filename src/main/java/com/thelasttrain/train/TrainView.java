package com.thelasttrain.train;

import com.thelasttrain.railway.RailRoute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What both sides know about the train. The server and each client hold one; only the server decides. */
public abstract class TrainView {
    public static final String[] CONSIST = {"locomotive", "engineering", "living", "defensive"};
    private static final CarriageDef[] DEFS = loadDefs();

    protected final RailRoute route;
    /** Arc length of the locomotive's front. */
    protected double s;
    protected double prevS;
    protected double speed;
    private final CarriagePose[] pose = new CarriagePose[CONSIST.length];
    private final CarriagePose[] prevPose = new CarriagePose[CONSIST.length];
    /** Names of dynamic parts, "carriage/part", that are currently open, broken or removed and so not solid. */
    protected final Set<String> open = new HashSet<>();
    /**
     * Synced numbers that drive animation, gauges and the HUD: "0/throttle", "fuel", "temperature", "1/mount_booster" and so on.
     * The keys are listed in docs/ARCHITECTURE.md section 4.
     */
    protected final Map<String, Float> values = new HashMap<>();
    private final AABB[][] solid = new AABB[CONSIST.length][];

    protected TrainView(RailRoute route, double s) {
        this.route = route;
        reset(s);
        rebuildSolid();
    }

    private static CarriageDef[] loadDefs() {
        CarriageDef[] defs = new CarriageDef[CONSIST.length];
        for (int i = 0; i < defs.length; i++) {
            defs[i] = CarriageDef.load(CONSIST[i]);
        }
        return defs;
    }

    public static double centreOffset(int carriage) {
        return CarriageDef.LENGTH / 2 + carriage * (CarriageDef.LENGTH + CarriageDef.GAP);
    }

    protected final void reset(double at) {
        s = at;
        prevS = at;
        for (int i = 0; i < pose.length; i++) {
            pose[i] = CarriagePose.onRoute(route, at - centreOffset(i));
            prevPose[i] = pose[i];
        }
    }

    /** Moves the train to {@code to}, keeping last tick's poses for carrying riders and for interpolation. */
    protected final void advanceTo(double to) {
        prevS = s;
        s = to;
        for (int i = 0; i < pose.length; i++) {
            prevPose[i] = pose[i];
            pose[i] = prevS == s ? pose[i] : CarriagePose.onRoute(route, to - centreOffset(i));
        }
    }

    protected final void rebuildSolid() {
        for (int i = 0; i < DEFS.length; i++) {
            List<AABB> list = new ArrayList<>(List.of(DEFS[i].boxes));
            for (var e : DEFS[i].dynamic.entrySet()) {
                if (!open.contains(i + "/" + e.getKey())) {
                    list.addAll(List.of(e.getValue()));
                }
            }
            for (var e : DEFS[i].mounts.entrySet()) {
                if (value(i + "/" + e.getKey()) >= 1) {
                    list.addAll(List.of(e.getValue()));
                }
            }
            solid[i] = list.toArray(AABB[]::new);
        }
    }

    /** True when a change of this value adds or removes an upgrade's collision boxes. */
    protected static boolean affectsSolid(String key, float before, float now) {
        return before >= 1 != now >= 1 && key.contains("/mount_");
    }

    public RailRoute route() {
        return route;
    }

    public int carriages() {
        return CONSIST.length;
    }

    public CarriageDef def(int i) {
        return DEFS[i];
    }

    public static CarriageDef defOf(int i) {
        return DEFS[i];
    }

    public float value(String key) {
        return values.getOrDefault(key, 0F);
    }

    public float value(String key, float fallback) {
        return values.getOrDefault(key, fallback);
    }

    public CarriagePose pose(int i) {
        return pose[i];
    }

    public CarriagePose prevPose(int i) {
        return prevPose[i];
    }

    public AABB[] solid(int i) {
        return solid[i];
    }

    public boolean isOpen(int carriage, String part) {
        return open.contains(carriage + "/" + part);
    }

    public double s() {
        return s;
    }

    public double prevS() {
        return prevS;
    }

    /** Blocks per tick along the line. */
    public double speed() {
        return speed;
    }

    /** World velocity of a carriage in blocks per tick. */
    public Vec3 velocity(int i) {
        return pose[i].origin().subtract(prevPose[i].origin());
    }

    /** The carriage whose ride volume contains the world position, or -1. {@code current} wins ties inside {@code margin}. */
    public int carriageAt(Vec3 world, int current, double margin) {
        int best = -1;
        double bestZ = Double.MAX_VALUE;
        for (int i = 0; i < pose.length; i++) {
            if (Math.abs(world.x - pose[i].x) > 12 || Math.abs(world.z - pose[i].z) > 12) {
                continue;
            }
            Vec3 l = pose[i].toLocal(world);
            if (DEFS[i].rides(l, current >= 0 ? margin : 0) && Math.abs(l.z) < bestZ) {
                bestZ = Math.abs(l.z);
                best = i;
            }
        }
        return best;
    }
}
