package com.thelasttrain.train.client;

import com.thelasttrain.networking.TrainMovePayload;
import com.thelasttrain.networking.TrainStatePayload;
import com.thelasttrain.networking.TrainValuesPayload;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;

/** The client's copy of the train. It runs on its own clock and is steered gently towards the server's position. */
public final class ClientTrain extends TrainView {
    private static final double SNAP = 6;

    private double serverS;
    private double serverV;
    private double serverA;
    private int age;

    private ClientTrain(RailRoute route, double s) {
        super(route, s);
        serverS = s;
    }

    @Nullable
    public static ClientTrain get() {
        return (ClientTrain) TrainAccess.client;
    }

    public static void accept(TrainStatePayload p) {
        if (p.route().isEmpty()) {
            TrainAccess.client = null;
            return;
        }
        ClientTrain t = get();
        if (t == null || !t.route.id().equals(p.route())) {
            t = new ClientTrain(RailRoute.get(p.route()), p.s());
            t.speed = p.speed();
            TrainAccess.client = t;
        }
        t.open.clear();
        t.open.addAll(p.open());
        t.rebuildSolid();
        t.set(p.s(), p.speed(), 0);
    }

    public static void accept(TrainMovePayload p) {
        ClientTrain t = get();
        if (t != null) {
            t.set(p.s(), p.speed(), p.accel());
        }
    }

    public static void accept(TrainValuesPayload p) {
        ClientTrain t = get();
        if (t != null) {
            boolean rebuild = p.values().entrySet().stream().anyMatch(e -> affectsSolid(e.getKey(), t.value(e.getKey()), e.getValue()));
            t.values.putAll(p.values());
            if (rebuild) {
                t.rebuildSolid();
            }
        }
    }

    private void set(double s, double v, double a) {
        serverS = s;
        serverV = v;
        serverA = a;
        age = 0;
    }

    void tick() {
        // Extrapolate the server; stop trusting acceleration if packets dry up.
        double a = age < 10 ? serverA : 0;
        double target = serverS + serverV * age + 0.5 * a * age * age;
        double v = Math.max(0, serverV + a * age);
        age++;
        double error = target - s;
        if (Math.abs(error) > SNAP) {
            speed = v;
            advanceTo(target);
            return;
        }
        if (v == 0 && Math.abs(error) < 0.002) {
            speed = 0;
            advanceTo(s);
            return;
        }
        double wanted = v + Mth.clamp(error * 0.12, -0.08, 0.08);
        speed = Math.max(0, Mth.lerp(0.35, speed, wanted));
        advanceTo(s + speed);
    }

    /** Exact pose between ticks, for rendering. */
    public CarriagePose framePose(int i, float partialTick) {
        return prevS == s ? pose(i) : CarriagePose.onRoute(route, Mth.lerp(partialTick, prevS, s) - centreOffset(i));
    }
}
