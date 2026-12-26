package com.thelasttrain.mechanical.sim;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Every number of the machine, from {@code data/lasttrain/lasttrain/mechanical/train.json}. A missing number is an error, not a silent zero. */
public final class Tuning {
    public static final String PATH = "/data/lasttrain/lasttrain/mechanical/train.json";
    private static final Gson GSON = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

    public Speed speed;
    public Acceleration acceleration;
    public Controls controls;
    public Fuel fuel;
    public Heat heat;
    public Electric electric;
    public EngineTuning engine;
    public Boost boost;
    public Brakes brakes;
    public Damage damage;
    public Protection protection;
    public Ramming ramming;
    public HoldTicks holdTicks;
    public Carry carry;
    public Locker locker;

    public static final class Speed {
        public double damaged, upgraded, boost, limpFuse, limpLeak, limpOverheat, limpFumes, engineDamageFactor, weakHullBelow, weakHullFactor, minimum;
    }

    public static final class Acceleration {
        public double damaged, upgraded, boost;
    }

    public static final class Controls {
        public double throttleStep, throttleClick, brakeStep, forceStopBrake, hornSeconds;
    }

    public static final class Fuel {
        public double capacity, start, canister, biggerTankExtra, idlePerSecond, loadPerSecond, boostPerSecond, leakPerSecond, leakFloor, startMinimum,
            fueledAt, lowWarning, reserveAfter, reserveShare;
    }

    public static final class Heat {
        public double ambient, dissipation, idle, load, upgradedLoad, boost, strain, strainThrottle, warning, recoveredBelow, coolBelow, coolantCanister,
            coolantUsefulAbove, manifoldFaultFactor, weakHullFactor, engineDamageAfter;
    }

    public static final class Electric {
        public double newBattery, reserve, startCost, chargePerSecond, idleDrainPerSecond, headlightDrainPerSecond, floodlightDrainPerSecond, headlightReserveLevel,
            headlightFadeSeconds;
    }

    public static final class EngineTuning {
        public double idleRpm, loadRpm, boostRpm, spinUpSeconds, startDelay, crankRpm;
    }

    public static final class Boost {
        public double duration, cooldown, refuseAboveHeat, minimumFuel;
    }

    public static final class Brakes {
        public double emergencyWearPerSecond, serviceWearPerSecond, floor, wornStrength;
    }

    public static final class Damage {
        public double hullFloor, secondaryFromHit, secondaryChance, failureGap, kitHull, patchHull, kitBrakes;
    }

    public static final class Protection {
        public double armorOwnCarriage, armorOtherCarriages, armorDoors, plow, windowsOtherCarriages, roofcage, coolingUpgrade;
        public List<String> plowCauses;
    }

    public static final class Ramming {
        public double fromSpeed, damagePerSpeed, plowFactor, hullCost;
        @com.google.gson.annotations.SerializedName("throw")
        public double toss;
    }

    public static final class HoldTicks {
        public int ignition, battery, fuel, coolant, repair, fuse, doorRepair, windowRepair, weld, hullPatch;
    }

    public static final class Carry {
        public double held, stowed, most;
        public Map<String, Double> weights;
    }

    public static final class Locker {
        public int rows, rowsWithStorage;
    }

    public static Tuning parse(Reader reader) {
        JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
        Tuning t = GSON.fromJson(json, Tuning.class);
        for (Field section : Tuning.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(section.getModifiers())) {
                continue;
            }
            String name = FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES.translateName(section);
            if (!json.has(name)) {
                throw new IllegalArgumentException("train.json has no section " + name);
            }
            for (Field f : section.getType().getFields()) {
                var alias = f.getAnnotation(com.google.gson.annotations.SerializedName.class);
                String key = alias != null ? alias.value() : FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES.translateName(f);
                if (!json.getAsJsonObject(name).has(key)) {
                    throw new IllegalArgumentException("train.json has no " + name + "." + key);
                }
            }
        }
        return t;
    }

    /** The values shipped in the jar. */
    public static Tuning builtIn() {
        try (InputStream in = Tuning.class.getResourceAsStream(PATH)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + PATH);
            }
            return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
