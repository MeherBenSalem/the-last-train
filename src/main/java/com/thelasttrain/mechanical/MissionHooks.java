package com.thelasttrain.mechanical;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.train.Train;
import java.util.List;
import java.util.Set;

/** The words chapter files use for the machine: {@code train_event} and {@code part_state}. Listed in docs/reference/trainsys-vocabulary.md. */
final class MissionHooks {
    static final Set<String> EVENTS = Set.of("new_train", "reset", "set_fuel", "set_heat", "refuel", "install", "install_upgrade", "damage_part", "repair_part", "leak_fuel",
        "blow_fuse", "overheat", "ignition", "force_stop", "grant_boost", "efficiency", "fuel_efficiency", "set_speed_cap", "clear_speed_cap", "torque_floor",
        "open_part", "close_part", "set_controls");
    static final Set<String> STATES = Set.of("installed", "missing", "repaired", "working", "broken", "on", "off", "open", "closed", "fueled", "cool", "hot");
    private static final String DEFAULT_CAP = "mission";

    private MissionHooks() {}

    static void register() {
        ActionRegistry.register("train_event", MissionHooks::event);
        ConditionRegistry.register("part_state", MissionHooks::state);
    }

    private static double number(JsonObject o, String key, double fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber() ? o.get(key).getAsDouble() : fallback;
    }

    private static boolean flag(JsonObject o, String key) {
        var v = o.getAsJsonPrimitive(key);
        return v.isBoolean() ? v.getAsBoolean() : v.getAsDouble() > 0;
    }

    /** {@code part}, or a text {@code value}. */
    private static String part(JsonObject o) {
        if (o.has("part")) {
            return o.get("part").getAsString();
        }
        if (o.has("value") && o.getAsJsonPrimitive("value").isString()) {
            return o.get("value").getAsString();
        }
        throw new IllegalArgumentException("train_event needs a part: " + o);
    }

    private static void event(MissionContext context, JsonObject o) {
        TrainSystems systems = TrainSystems.get(context.level());
        Train t = systems.train();
        String type = o.get("type").getAsString();
        if (!EVENTS.contains(type)) {
            throw new IllegalArgumentException("Unknown train_event: " + type);
        }
        if (t == null) {
            LastTrain.LOG.warn("train_event {} without a train", type);
            return;
        }
        TrainSim sim = systems.sim();
        switch (type) {
            case "new_train", "reset" -> systems.newTrain();
            case "set_fuel" -> sim.setFuel(number(o, "value", 1));
            case "set_heat" -> sim.setTemperature(number(o, "value", 0));
            case "refuel" -> sim.addFuel(number(o, "value", 0) * sim.capacity());
            case "install", "install_upgrade" -> install(systems, part(o));
            case "damage_part" -> {
                String part = part(o);
                double amount = number(o, "value", number(o, "amount", 1));
                if (part.endsWith("/hull")) {
                    systems.damage(part, amount, "mission");
                } else if (amount >= 1) {
                    sim.breakPart(part);
                } else {
                    systems.damage(part, amount, "mission");
                }
            }
            case "repair_part" -> {
                if (o.has("part") || o.has("value")) {
                    systems.repair(part(o), false);
                } else {
                    systems.repairAll();
                }
            }
            case "leak_fuel" -> sim.breakPart(TrainSim.FUEL_LINE);
            case "blow_fuse" -> sim.breakPart(TrainSim.FUSE);
            case "overheat" -> sim.overheat();
            case "ignition" -> {
                if (!o.has("value") || flag(o, "value")) {
                    sim.startAtOnce();
                } else {
                    sim.stop();
                }
            }
            case "force_stop" -> {
                if (o.has("value")) {
                    sim.setFuel(Math.min(sim.fuel(), number(o, "value", 1)));
                }
                sim.forceStop();
            }
            case "grant_boost" -> sim.grantBoost((int) Math.max(1, number(o, "value", 1)));
            case "efficiency", "fuel_efficiency" -> sim.saveFuel(number(o, "value", 0.15));
            case "set_speed_cap" -> {
                String source = o.has("source") ? o.get("source").getAsString() : DEFAULT_CAP;
                double cap = number(o, "value", 0);
                if (cap > 0) {
                    t.setSpeedCap(source, cap);
                } else {
                    t.clearSpeedCap(source);
                }
            }
            case "clear_speed_cap" -> t.clearSpeedCap(o.has("source") ? o.get("source").getAsString() : DEFAULT_CAP);
            case "torque_floor" -> sim.setTorqueFloor(number(o, "value", 0));
            case "open_part", "close_part" -> {
                String part = part(o);
                if (type.equals("close_part") && sim.isBroken(part)) {
                    systems.repair(part, false);
                }
                t.setOpen(PartSpots.carriage(part), part.substring(2), type.equals("open_part"));
            }
            case "set_controls" -> {
                if (o.has("throttle")) {
                    sim.setThrottle(number(o, "throttle", 0));
                }
                if (o.has("brake")) {
                    sim.setBrake(number(o, "brake", 0));
                }
                if (o.has("ebrake")) {
                    sim.setEmergencyBrake(flag(o, "ebrake"));
                }
                if (o.has("headlights")) {
                    sim.setHeadlights(flag(o, "headlights"));
                }
            }
            default -> throw new IllegalStateException(type);
        }
    }

    private static void install(TrainSystems systems, String what) {
        if (what.equals("0/battery_slot") || what.equals("battery")) {
            if (!systems.sim().hasBattery()) {
                systems.sim().installBattery();
            }
            return;
        }
        List<String> mounts = switch (what) {
            case "core" -> Upgrades.CORE;
            case "all" -> Upgrades.ALL;
            default -> List.of(Upgrades.mount(what));
        };
        mounts.forEach(m -> systems.install(m, null));
    }

    private static boolean state(MissionContext context, JsonObject o) {
        String part = o.get("part").getAsString();
        String state = o.get("state").getAsString();
        if (!STATES.contains(state)) {
            throw new IllegalArgumentException("Unknown part_state: " + state);
        }
        TrainSystems systems = TrainSystems.get(context.level());
        Train t = systems.train();
        return t != null && is(systems, t, part, state, o);
    }

    static boolean is(TrainSystems systems, Train t, String part, String state, JsonObject o) {
        TrainSim sim = systems.sim();
        return switch (state) {
            case "installed" -> part.equals("0/battery_slot") ? sim.hasBattery() : sim.hasUpgrade(part);
            case "missing" -> part.equals("0/battery_slot") ? !sim.hasBattery() : !sim.hasUpgrade(part);
            case "repaired" -> sim.isServiced(part) && !sim.isBroken(part);
            case "working" -> !sim.isBroken(part);
            case "broken" -> sim.isBroken(part);
            case "on" -> on(sim, t, part);
            case "off" -> !on(sim, t, part);
            case "open" -> t.isOpen(PartSpots.carriage(part), part.substring(2));
            case "closed" -> !t.isOpen(PartSpots.carriage(part), part.substring(2));
            case "fueled" -> sim.fuel() >= number(o, "min", sim.tuning().fuel.fueledAt) - 1.0E-6;
            case "cool" -> !sim.overheated() && sim.temperature() < sim.tuning().heat.coolBelow;
            case "hot" -> sim.temperature() >= sim.tuning().heat.warning;
            default -> false;
        };
    }

    private static boolean on(TrainSim sim, Train t, String part) {
        return switch (part) {
            case "0/ignition" -> sim.running();
            case "0/headlights" -> sim.headlightsLit();
            case "0/boost" -> sim.boosting();
            case "0/throttle" -> sim.throttle() > 0;
            case "0/brake" -> sim.brake() > 0;
            case "0/ebrake" -> sim.emergencyBrake();
            case TrainSim.FUSE -> sim.power();
            default -> t.value(part) > 0;
        };
    }
}
