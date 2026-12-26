package com.thelasttrain.rendering.train.client;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** Everything the moving parts of one carriage can depend on in one frame. */
final class Frame {
    /** Shown until the train's systems have sent their first values. */
    private static final Map<String, Float> UNKNOWN = Map.of("power", 1F, "battery", 0.8F, "fuel", 0.6F, "brake_condition", 1F, "0/battery_slot", 1F);

    final ClientTrain train;
    final int carriage;
    final CarriagePose[] poses;
    /** Distance run by the wheels, blocks. */
    final double run;
    /** Blocks per second. */
    final float speed;
    /** Seconds, from the world's clock, so everything stands still while the game is paused. */
    final double time;
    /** Seconds since the previous frame. */
    final float dt;
    final boolean raining;
    final TrainLamps lamps;

    Frame(ClientTrain train, int carriage, CarriagePose[] poses, double run, double time, float dt, boolean raining, TrainLamps lamps) {
        this.train = train;
        this.carriage = carriage;
        this.poses = poses;
        this.run = run;
        this.speed = (float) (train.speed() * 20);
        this.time = time;
        this.dt = dt;
        this.raining = raining;
        this.lamps = lamps;
    }

    static float value(TrainView t, String key) {
        return t.value(key, key.endsWith("/hull") ? 1F : UNKNOWN.getOrDefault(key, 0F));
    }

    float value(String key) {
        return value(train, key);
    }

    float hull() {
        return value(TrainLamps.HULL[carriage]);
    }

    /** Turns a name from the rig file into a number between 0 and 1. */
    static ToDoubleFunction<Frame> source(String key) {
        if (key.startsWith("fault:")) {
            String k = key.substring(6) + "/fault";
            return f -> f.value(k);
        }
        return switch (key) {
            case "speed" -> f -> f.speed / 26.0;
            case "mains" -> f -> f.lamps.mains(f.carriage);
            case "emergency" -> f -> f.lamps.emergency(f.carriage);
            case "headlights" -> f -> f.lamps.headlights();
            case "instrument" -> f -> f.lamps.instruments();
            case "fire" -> f -> f.lamps.fire();
            case "beacon" -> f -> f.lamps.beacon();
            case "heat" -> f -> Math.clamp((f.value("temperature") - 0.55) / 0.45, 0, 1);
            case "warn_temp" -> f -> f.lamps.warning(f.value("temperature") >= 0.8);
            case "warn_fuel" -> f -> f.lamps.warning(f.value("fuel") <= 0.2);
            case "warn_battery" -> f -> f.lamps.warning(f.value("battery") <= 0.2);
            case "warn_brake" -> f -> f.lamps.warning(f.value("brake_condition") <= 0.35);
            case "warn_hull" -> f -> f.lamps.warning(f.lamps.weakestHull() <= 0.35);
            default -> f -> f.value(key);
        };
    }
}
