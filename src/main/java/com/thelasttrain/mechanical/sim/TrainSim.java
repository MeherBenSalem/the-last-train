package com.thelasttrain.mechanical.sim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * The train as a machine: fuel, heat, electricity, wear, faults and upgrades. Plain Java without any game classes, so it can be run at
 * any speed in a test. The game feeds it the real speed and time step, applies {@link #topSpeed}, {@link #acceleration}, {@link #caps} and
 * the effective controls, and reacts to {@link #drain happenings}.
 *
 * <p>Two rules hold whatever breaks: no fault stops the train for good (every limp speed is at least {@code speed.minimum}, an empty tank
 * still crawls, the battery always keeps a start), and every fault names the part that has to be repaired.
 */
public final class TrainSim {
    public static final int CARRIAGES = 4;
    public static final String ENGINE = "0/engine_panel";
    public static final String FUSE = "1/fuse_box";
    public static final String FUEL_LINE = "1/fuel_line";
    public static final String MANIFOLD = "1/cooling_manifold";
    public static final List<String> SYSTEMS = List.of(ENGINE, FUSE, FUEL_LINE, MANIFOLD);
    /** Speed-cap sources this class may use, so that the caller can clear the ones that no longer apply. */
    public static final List<String> CAP_SOURCES = List.of("mechanical.fuse", "mechanical.leak", "mechanical.heat", "mechanical.fumes");

    public enum Kind {
        ENGINE_STARTED, ENGINE_START_FAILED, ENGINE_STOPPED, ENGINE_STALLED, HEAT_WARNING, OVERHEATED, ENGINE_STRAINED, COOLED, BOOST_STARTED, BOOST_ENDED, BOOST_READY,
        PART_BROKE, PART_REPAIRED, SPARE_FUSE_USED, FUEL_LOW, FUEL_EMPTY, RESERVE_OPENED, POWER_LOST, POWER_RESTORED, HULL_CRITICAL
    }

    /** Something worth a sound, a message or an effect. {@code part} is "" when no single part is concerned. */
    public record Happening(Kind kind, String part) {}

    /** Why the engine will not start. */
    public enum StartProblem { NO_BATTERY, LOW_FUEL }

    /** Why the boost cannot be used. */
    public enum BoostProblem { NO_BOOSTER, ENGINE_OFF, NO_POWER, TOO_HOT, LOW_FUEL, RECHARGING, ACTIVE }

    private final Tuning t;
    private final Random random;
    private final Queue<Happening> happenings = new ArrayDeque<>();

    private boolean battery;
    private double charge;
    private double litres;
    private double temperature;
    private double rpm;
    private boolean running;
    /** Seconds since the engine caught, while it spins up; the train gets traction after {@code engine.start_delay}. */
    private double runningFor;
    private boolean everStarted;
    private double throttle;
    private double brake;
    private boolean emergencyBrake;
    private boolean headlights;
    /** How bright the headlights are at this moment, 0..1. */
    private double lamps;
    private boolean forcedStop;
    private double brakeCondition;
    private final double[] hull = new double[CARRIAGES];
    /** Health of doors, windows and systems; missing means 1. */
    private final Map<String, Double> integrity = new LinkedHashMap<>();
    private final Set<String> faults = new TreeSet<>();
    private final Set<String> serviced = new TreeSet<>();
    private final Set<String> upgrades = new TreeSet<>();
    private boolean spareFuse;
    private double boostLeft;
    private double boostWait;
    private int freeBoosts;
    private double fuelSaving;
    private double torqueFloor;
    private boolean overheated;
    private double strainedFor;
    private double sinceFailure;
    private double strandedFor;
    private boolean hadPower;
    private boolean warnedHeat;
    private boolean warnedFuel;

    public TrainSim(Tuning tuning, long seed) {
        t = tuning;
        random = new Random(seed);
        reset();
    }

    /** The locomotive as it is found in the depot. */
    public void reset() {
        battery = false;
        charge = 0;
        litres = t.fuel.start;
        temperature = t.heat.ambient;
        rpm = 0;
        running = false;
        runningFor = 0;
        everStarted = false;
        throttle = 0;
        brake = 0;
        emergencyBrake = false;
        headlights = false;
        lamps = 0;
        forcedStop = false;
        brakeCondition = 1;
        Arrays.fill(hull, 1);
        integrity.clear();
        faults.clear();
        serviced.clear();
        upgrades.clear();
        spareFuse = false;
        boostLeft = 0;
        boostWait = 0;
        freeBoosts = 0;
        fuelSaving = 0;
        torqueFloor = 0;
        overheated = false;
        strainedFor = 0;
        sinceFailure = 0;
        strandedFor = 0;
        hadPower = false;
        warnedHeat = false;
        warnedFuel = true;
        happenings.clear();
    }

    // ------------------------------------------------------------------ time

    /** Advances by {@code dt} seconds while the train moves at {@code speed} m/s. */
    public void tick(double dt, double speed) {
        sinceFailure += dt;
        if (running) {
            runningFor += dt;
        }
        if (forcedStop && speed < 0.05) {
            forcedStop = false;
        }
        double load = load(speed);
        burnFuel(dt, load);
        heat(dt, load, speed);
        electricity(dt);
        wearBrakes(dt, speed);
        tickBoost(dt);
        double target = 0;
        if (running) {
            target = t.engine.idleRpm + t.engine.loadRpm * load + (boosting() ? t.engine.boostRpm : 0);
            if (isBroken(ENGINE)) {
                target *= 0.82 + 0.18 * Math.sin(runningFor * 5.1) * Math.sin(runningFor * 1.7); // misfires
            }
        }
        rpm += (Math.min(1, target) - rpm) * Math.min(1, dt / t.engine.spinUpSeconds * 2.2);
        if (rpm < 0.002) {
            rpm = 0;
        }
    }

    private double load(double speed) {
        if (!running) {
            return 0;
        }
        return effectiveThrottle() * (0.55 + 0.45 * clamp(speed / topSpeed(), 0, 1));
    }

    private void burnFuel(double dt, double load) {
        if (isBroken(FUEL_LINE)) {
            double floor = t.fuel.leakFloor * capacity();
            if (litres > floor) {
                litres = Math.max(floor, litres - t.fuel.leakPerSecond * dt);
            }
        }
        if (running && litres > 0) {
            double use = t.fuel.idlePerSecond + t.fuel.loadPerSecond * load + (boosting() ? t.fuel.boostPerSecond : 0);
            litres = Math.max(0, litres - use * (1 - fuelSaving) * dt);
            if (litres == 0) {
                happen(Kind.FUEL_EMPTY, "0/fuel_port");
            }
        }
        if (!warnedFuel && fuel() < t.fuel.lowWarning) {
            warnedFuel = true;
            happen(Kind.FUEL_LOW, "0/fuel_port");
        } else if (fuel() > t.fuel.lowWarning + 0.05) {
            warnedFuel = false;
        }
        // Dead engine and no canister anywhere: after a long wait the reserve line gives enough to go on.
        strandedFor = everStarted && !running && startProblem() == StartProblem.LOW_FUEL ? strandedFor + dt : 0;
        if (strandedFor > t.fuel.reserveAfter) {
            litres = t.fuel.reserveShare * capacity();
            strandedFor = 0;
            happen(Kind.RESERVE_OPENED, "0/fuel_port");
        }
    }

    private void heat(double dt, double load, double speed) {
        double in = 0;
        if (running) {
            in = t.heat.idle + (upgrades.contains(Upgrades.ENGINE) ? t.heat.upgradedLoad : t.heat.load) * load;
            if (boosting()) {
                in += t.heat.boost;
            }
            if (overheated && effectiveThrottle() > t.heat.strainThrottle) {
                in += t.heat.strain;
            }
        }
        temperature += (in - t.heat.dissipation * cooling() * (temperature - t.heat.ambient)) * dt;
        temperature = clamp(temperature, t.heat.ambient, 1);
        if (!warnedHeat && temperature >= t.heat.warning) {
            warnedHeat = true;
            happen(Kind.HEAT_WARNING, "0/coolant_port");
        } else if (temperature < t.heat.warning - 0.08) {
            warnedHeat = false;
        }
        if (!overheated && temperature >= 0.9999) {
            overheated = true;
            endBoost();
            happen(Kind.OVERHEATED, "0/coolant_port");
        } else if (overheated && temperature < t.heat.recoveredBelow) {
            overheated = false;
            happen(Kind.COOLED, "0/coolant_port");
        }
        // Driving on hard with a boiling engine is the one way to wreck it without being hit. A burst manifold does
        // not count: easing off would not cool that engine, so the crew could not prevent the second failure.
        boolean straining = overheated && !isBroken(MANIFOLD) && !isBroken(ENGINE) && running && effectiveThrottle() > t.heat.strainThrottle;
        double before = strainedFor;
        strainedFor = straining ? strainedFor + dt : 0;
        double limit = t.heat.engineDamageAfter;
        if (before < limit / 2 && strainedFor >= limit / 2) {
            happen(Kind.ENGINE_STRAINED, ENGINE);
        }
        if (strainedFor > limit) {
            strainedFor = 0;
            breakPart(ENGINE);
        }
    }

    private void electricity(double dt) {
        if (battery) {
            if (running && !isBroken(FUSE)) {
                charge = Math.min(1, charge + t.electric.chargePerSecond * dt);
            } else {
                double drain = t.electric.idleDrainPerSecond;
                if (headlights) {
                    drain += t.electric.headlightDrainPerSecond + (upgrades.contains(Upgrades.FLOODLIGHTS) ? t.electric.floodlightDrainPerSecond : 0);
                }
                // The last part of the charge is kept for the starter.
                charge = Math.max(Math.min(charge, t.electric.reserve), charge - drain * dt);
            }
        }
        double goal = lampGoal();
        double fade = goal == 0 ? 0.15 : goal > lamps ? 0.35 : t.electric.headlightFadeSeconds;
        lamps += clamp(goal - lamps, -dt / fade, dt / fade);
        boolean now = power();
        if (now != hadPower) {
            happen(now ? Kind.POWER_RESTORED : Kind.POWER_LOST, FUSE);
            hadPower = now;
        }
    }

    private void wearBrakes(double dt, double speed) {
        if (speed > 0.2) {
            double wear = emergencyBrake ? t.brakes.emergencyWearPerSecond : t.brakes.serviceWearPerSecond * brake * speed / 10;
            brakeCondition = Math.max(t.brakes.floor, brakeCondition - wear * dt);
        }
    }

    private void tickBoost(double dt) {
        if (boostLeft > 0) {
            boostLeft -= dt;
            if (boostLeft <= 0 || !running || isBroken(FUSE)) {
                endBoost();
            }
        } else if (boostWait > 0) {
            boostWait = Math.max(0, boostWait - dt);
            if (boostWait == 0 && upgrades.contains(Upgrades.BOOSTER)) {
                happen(Kind.BOOST_READY, "0/boost");
            }
        }
    }

    private void endBoost() {
        if (boostLeft != 0) {
            boostLeft = 0;
            boostWait = t.boost.cooldown;
            happen(Kind.BOOST_ENDED, "0/boost");
        }
    }

    // ------------------------------------------------------------------ what the train can do

    /** Highest speed at full throttle in m/s, before the limits in {@link #caps}. */
    public double topSpeed() {
        if (boosting()) {
            return t.speed.boost;
        }
        double v = upgrades.contains(Upgrades.ENGINE) ? t.speed.upgraded : t.speed.damaged;
        if (isBroken(ENGINE)) {
            v *= t.speed.engineDamageFactor;
        }
        if (hull[0] < t.speed.weakHullBelow) {
            v *= t.speed.weakHullFactor;
        }
        return Math.max(t.speed.minimum, v);
    }

    /** Acceleration at full throttle in m/s2. */
    public double acceleration() {
        if (!running && torqueFloor <= 0 || running && runningFor < t.engine.startDelay) {
            return 0;
        }
        double a = boosting() ? t.acceleration.boost : upgrades.contains(Upgrades.ENGINE) ? t.acceleration.upgraded : t.acceleration.damaged;
        return isBroken(ENGINE) && !boosting() ? a * t.speed.engineDamageFactor : a;
    }

    /** Speed limits caused by faults, by source. Sources that do not appear do not apply. */
    public Map<String, Double> caps() {
        Map<String, Double> out = new LinkedHashMap<>();
        if (isBroken(FUSE)) {
            out.put("mechanical.fuse", limp(t.speed.limpFuse));
        }
        if (isBroken(FUEL_LINE)) {
            out.put("mechanical.leak", limp(t.speed.limpLeak));
        }
        if (overheated || isBroken(MANIFOLD)) {
            out.put("mechanical.heat", limp(t.speed.limpOverheat));
        }
        if (litres <= 0) {
            out.put("mechanical.fumes", limp(t.speed.limpFumes));
        }
        return out;
    }

    private double limp(double v) {
        return Math.max(t.speed.minimum, v);
    }

    /** What reaches the wheels: the lever while the engine runs, and never less than an active torque floor needs. */
    public double effectiveThrottle() {
        double lever = running && !forcedStop ? throttle : 0;
        return torqueFloor > 0 ? Math.max(lever, Math.min(1, torqueFloor / topSpeed())) : lever;
    }

    /** Brake force 0..1 at the given speed in m/s, weakened by worn brakes and released by an active torque floor. */
    public double effectiveBrake(double speed) {
        if (torqueFloor > 0 && speed <= torqueFloor + 0.3) {
            return 0;
        }
        double wanted = Math.max(brake, forcedStop ? t.controls.forceStopBrake : 0);
        return wanted * (t.brakes.wornStrength + (1 - t.brakes.wornStrength) * brakeCondition);
    }

    public boolean effectiveEmergencyBrake(double speed) {
        return emergencyBrake && !(torqueFloor > 0 && speed <= torqueFloor + 0.3);
    }

    /** 1 is the original system in good order. */
    public double cooling() {
        double c = upgrades.contains(Upgrades.COOLING) ? t.protection.coolingUpgrade : 1;
        if (isBroken(MANIFOLD)) {
            c *= t.heat.manifoldFaultFactor;
        }
        return hull[0] < t.speed.weakHullBelow ? c * t.heat.weakHullFactor : c;
    }

    // ------------------------------------------------------------------ controls

    public StartProblem startProblem() {
        if (!battery) {
            return StartProblem.NO_BATTERY;
        }
        return fuel() < t.fuel.startMinimum ? StartProblem.LOW_FUEL : null;
    }

    /** Turns the engine over. False, with a happening, when it only coughs. */
    public boolean start() {
        if (running) {
            return true;
        }
        if (battery) {
            charge = Math.max(Math.min(charge, t.electric.reserve), charge - t.electric.startCost);
        }
        if (startProblem() != null) {
            happen(Kind.ENGINE_START_FAILED, startProblem() == StartProblem.NO_BATTERY ? "0/battery_slot" : "0/fuel_port");
            return false;
        }
        running = true;
        runningFor = 0;
        if (!everStarted) {
            headlights = true; // the first time the old engine comes to life, so do its lamps
        }
        everStarted = true;
        forcedStop = false;
        happen(Kind.ENGINE_STARTED, "0/ignition");
        return true;
    }

    public void stop() {
        if (running) {
            running = false;
            endBoost();
            happen(Kind.ENGINE_STOPPED, "0/ignition");
        }
    }

    /** The engine dies and the train rolls to a halt. It can be started again once {@link #startProblem} is null. */
    public void forceStop() {
        forcedStop = true;
        if (running) {
            running = false;
            endBoost();
            happen(Kind.ENGINE_STALLED, "0/ignition");
        }
    }

    /** For checkpoints that begin with a running train: everything the engine needs is there and it is warm. */
    public void startAtOnce() {
        if (!battery) {
            installBattery();
        }
        litres = Math.max(litres, t.fuel.startMinimum * 1.5 * capacity());
        forcedStop = false;
        everStarted = true;
        if (!running) {
            running = true;
            happen(Kind.ENGINE_STARTED, "0/ignition");
        }
        runningFor = Math.max(runningFor, 60);
        rpm = Math.max(rpm, t.engine.idleRpm);
    }

    public BoostProblem boostProblem() {
        if (boostLeft > 0) {
            return BoostProblem.ACTIVE;
        }
        if (!upgrades.contains(Upgrades.BOOSTER) && freeBoosts == 0) {
            return BoostProblem.NO_BOOSTER;
        }
        if (!running) {
            return BoostProblem.ENGINE_OFF;
        }
        if (!power()) {
            return BoostProblem.NO_POWER;
        }
        if (fuel() < t.boost.minimumFuel) {
            return BoostProblem.LOW_FUEL;
        }
        if (temperature > t.boost.refuseAboveHeat) {
            return BoostProblem.TOO_HOT;
        }
        return boostWait > 0 && freeBoosts == 0 ? BoostProblem.RECHARGING : null;
    }

    public boolean boost() {
        if (boostProblem() != null) {
            return false;
        }
        if (boostWait > 0 || !upgrades.contains(Upgrades.BOOSTER)) {
            freeBoosts--;
        }
        boostLeft = t.boost.duration;
        happen(Kind.BOOST_STARTED, "0/boost");
        return true;
    }

    public void grantBoost(int charges) {
        freeBoosts += Math.max(0, charges);
    }

    public void setThrottle(double v) {
        throttle = clamp(v, 0, 1);
    }

    public void setBrake(double v) {
        brake = clamp(v, 0, 1);
    }

    public void setEmergencyBrake(boolean on) {
        emergencyBrake = on;
    }

    public void setHeadlights(boolean on) {
        headlights = on;
    }

    public void setTorqueFloor(double metresPerSecond) {
        torqueFloor = Math.max(0, metresPerSecond);
    }

    // ------------------------------------------------------------------ supplies

    public void installBattery() {
        battery = true;
        charge = Math.max(charge, t.electric.newBattery);
        serviced.add("0/battery_slot");
    }

    public void addFuel(double amount) {
        litres = clamp(litres + amount, 0, capacity());
        strandedFor = 0;
    }

    public void pourCanister() {
        addFuel(t.fuel.canister);
    }

    public void setFuel(double share) {
        litres = clamp(share, 0, 1) * capacity();
    }

    public void setTemperature(double v) {
        temperature = clamp(v, t.heat.ambient, 1);
        if (temperature < t.heat.recoveredBelow) {
            overheated = false;
        }
    }

    public void saveFuel(double share) {
        fuelSaving = clamp(Math.max(fuelSaving, share), 0, 0.6);
    }

    public void pourCoolant() {
        temperature = Math.max(t.heat.ambient, temperature - t.heat.coolantCanister);
        serviced.add("0/coolant_port");
    }

    // ------------------------------------------------------------------ damage and repair

    public static boolean isWindow(String part) {
        return part.startsWith("window", 2) || part.startsWith("windscreen", 2);
    }

    public static boolean isDoor(String part) {
        return part.startsWith("door", 2) || part.startsWith("hatch", 2) || part.startsWith("rear_gate", 2);
    }

    private static int carriage(String part) {
        int c = part.isEmpty() ? -1 : part.charAt(0) - '0';
        if (c < 0 || c >= CARRIAGES || part.length() < 3 || part.charAt(1) != '/') {
            throw new IllegalArgumentException("Not a train part: " + part);
        }
        return c;
    }

    /**
     * Applies a hit of 0..1, where 1 breaks an unprotected part. Parts without a health of their own pass the hit on to the hull.
     *
     * @return the damage left after armour, plow and window bars
     */
    public double damage(String part, double amount, String cause) {
        int c = carriage(part);
        if (amount <= 0) {
            return 0;
        }
        if (isDoor(part) || isWindow(part) || SYSTEMS.contains(part)) {
            double hit = amount * protection(part);
            if (hit <= 0 || faults.contains(part)) {
                return 0;
            }
            double left = integrity.getOrDefault(part, 1.0) - hit;
            integrity.put(part, Math.max(0, left));
            if (left <= 1.0E-6) {
                breakPart(part);
            }
            return hit;
        }
        double factor = !upgrades.contains(Upgrades.ARMOR) ? 1 : c == 2 ? t.protection.armorOwnCarriage : t.protection.armorOtherCarriages;
        if (c == 0 && upgrades.contains(Upgrades.PLOW) && t.protection.plowCauses.contains(cause)) {
            factor *= t.protection.plow;
        }
        double hit = amount * factor;
        double before = hull[c];
        hull[c] = Math.max(Math.min(before, t.damage.hullFloor), before - hit);
        if (before >= t.speed.weakHullBelow && hull[c] < t.speed.weakHullBelow) {
            happen(Kind.HULL_CRITICAL, c + "/hull");
        }
        if (hit >= t.damage.secondaryFromHit) {
            shake(c);
        }
        return hit;
    }

    /** Share of a hit that reaches a door, window or system. */
    public double protection(String part) {
        if (isWindow(part)) {
            return !upgrades.contains(Upgrades.WINDOWS) ? 1 : carriage(part) == 2 ? 0 : t.protection.windowsOtherCarriages;
        }
        return isDoor(part) && upgrades.contains(Upgrades.ARMOR) ? t.protection.armorDoors : 1;
    }

    /** A heavy blow can shake one system loose, but only when everything else works and nothing failed for a while. */
    private void shake(int carriage) {
        if (carriage > 1 || sinceFailure < t.damage.failureGap || SYSTEMS.stream().anyMatch(faults::contains) || random.nextDouble() > t.damage.secondaryChance) {
            return;
        }
        breakPart(carriage == 0 ? ENGINE : random.nextBoolean() ? FUEL_LINE : FUSE);
    }

    /** Breaks a part outright, whatever protects it. */
    public void breakPart(String part) {
        carriage(part);
        if (part.equals(FUSE) && spareFuse) {
            spareFuse = false;
            serviced.add(FUSE);
            integrity.remove(FUSE);
            sinceFailure = 0;
            happen(Kind.SPARE_FUSE_USED, FUSE);
            return;
        }
        integrity.put(part, 0.0);
        serviced.remove(part);
        if (faults.add(part)) {
            if (SYSTEMS.contains(part)) {
                sinceFailure = 0;
            }
            if (part.equals(FUSE)) {
                endBoost();
            }
            happen(Kind.PART_BROKE, part);
        }
    }

    /** The scripted boil-over of chapter 5. */
    public void overheat() {
        temperature = 1;
        endBoost();
        if (!overheated) {
            overheated = true;
            happen(Kind.OVERHEATED, "0/coolant_port");
        }
        breakPart(MANIFOLD);
    }

    /** @return true when there was something to repair */
    public boolean repair(String part, boolean withKit) {
        int c = carriage(part);
        boolean fixed = faults.remove(part);
        integrity.remove(part);
        serviced.add(part);
        if (withKit) {
            hull[c] = Math.min(1, hull[c] + t.damage.kitHull);
        }
        if (fixed) {
            happen(Kind.PART_REPAIRED, part);
        }
        return fixed;
    }

    /** Puts a fuse in the holder beside the working one. It takes over when the first one blows. */
    public boolean fitSpareFuse() {
        if (spareFuse || faults.contains(FUSE)) {
            return false;
        }
        spareFuse = true;
        serviced.add(FUSE);
        return true;
    }

    /** A repair kit used on the carriage itself. */
    public void patchHull(int c) {
        hull[c] = Math.min(1, hull[c] + t.damage.patchHull);
        if (c == 0) {
            brakeCondition = Math.min(1, brakeCondition + t.damage.kitBrakes);
        }
    }

    public void setHull(int c, double value) {
        hull[c] = clamp(value, t.damage.hullFloor, 1);
    }

    /** "Repaired" objectives of a new chapter ask for repairs made in that chapter. */
    public void forgetRepairs() {
        serviced.removeIf(p -> !p.equals("0/battery_slot"));
        if (spareFuse) {
            serviced.add(FUSE);
        }
    }

    // ------------------------------------------------------------------ upgrades

    /** @return false when it was there already */
    public boolean install(String mount) {
        if (!Upgrades.ALL.contains(mount)) {
            throw new IllegalArgumentException("Not an upgrade mount: " + mount);
        }
        if (!upgrades.add(mount)) {
            return false;
        }
        if (mount.equals(Upgrades.FUEL_TANK)) {
            litres += t.fuel.biggerTankExtra; // the new tank arrives full
        }
        if (mount.equals(Upgrades.COOLING)) {
            repair(MANIFOLD, false);
        }
        if (mount.equals(Upgrades.ENGINE)) {
            repair(ENGINE, false);
        }
        if (mount.equals(Upgrades.WINDOWS)) {
            faults.stream().filter(p -> isWindow(p) && protection(p) == 0).toList().forEach(p -> repair(p, false));
        }
        return true;
    }

    // ------------------------------------------------------------------ reading

    private void happen(Kind kind, String part) {
        happenings.add(new Happening(kind, part));
    }

    public List<Happening> drain() {
        List<Happening> out = new ArrayList<>(happenings);
        happenings.clear();
        return out;
    }

    public Tuning tuning() {
        return t;
    }

    public double capacity() {
        return t.fuel.capacity + (upgrades.contains(Upgrades.FUEL_TANK) ? t.fuel.biggerTankExtra : 0);
    }

    public double fuel() {
        return litres / capacity();
    }

    public double litres() {
        return litres;
    }

    public double temperature() {
        return temperature;
    }

    public boolean overheated() {
        return overheated;
    }

    public double rpm() {
        return rpm;
    }

    public boolean running() {
        return running;
    }

    public boolean hasBattery() {
        return battery;
    }

    public double charge() {
        return battery ? charge : 0;
    }

    /** Interior lights, instruments and the boost pump. */
    public boolean power() {
        return battery && !isBroken(FUSE) && (running || charge > t.electric.reserve + 0.001);
    }

    public boolean headlightSwitch() {
        return headlights;
    }

    /** Wired straight to the battery, so they survive a blown fuse but not a flat battery. */
    public boolean headlightsLit() {
        return headlights && battery && (running || charge > t.electric.reserve + 0.001);
    }

    /** Full with the generator turning; the battery alone gives an amber glow that weakens with its charge. */
    private double lampGoal() {
        if (!headlightsLit()) {
            return 0;
        }
        double left = clamp((charge - t.electric.reserve) / (1 - t.electric.reserve), 0, 1);
        return running ? 1 : t.electric.headlightReserveLevel * (0.6 + 0.4 * left);
    }

    /** Brightness of the headlights, 0..1. It changes smoothly; anything unsteady about it is drawn by the client. */
    public double headlightLevel() {
        return lamps;
    }

    public double throttle() {
        return throttle;
    }

    public double brake() {
        return brake;
    }

    public boolean emergencyBrake() {
        return emergencyBrake;
    }

    public double brakeCondition() {
        return brakeCondition;
    }

    public double hull(int c) {
        return hull[c];
    }

    public double integrity(String part) {
        return integrity.getOrDefault(part, 1.0);
    }

    public boolean isBroken(String part) {
        return faults.contains(part);
    }

    public boolean isServiced(String part) {
        return serviced.contains(part);
    }

    public Collection<String> faults() {
        return List.copyOf(faults);
    }

    public boolean hasUpgrade(String mount) {
        return upgrades.contains(mount);
    }

    public Collection<String> upgrades() {
        return List.copyOf(upgrades);
    }

    public boolean hasSpareFuse() {
        return spareFuse;
    }

    public boolean boosting() {
        return boostLeft > 0;
    }

    /** Share of the running boost that is left. */
    public double boostShare() {
        return Math.max(0, boostLeft / t.boost.duration);
    }

    /** 1 when the boost can be fired, rising from 0 during the cooldown; 0 without a booster. */
    public double boostReady() {
        if (freeBoosts > 0 && boostLeft <= 0) {
            return 1;
        }
        return !upgrades.contains(Upgrades.BOOSTER) || boostLeft > 0 ? 0 : 1 - boostWait / t.boost.cooldown;
    }

    public int freeBoosts() {
        return freeBoosts;
    }

    public double torqueFloor() {
        return torqueFloor;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------ saving

    public JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("battery", battery);
        o.addProperty("charge", charge);
        o.addProperty("litres", litres);
        o.addProperty("temperature", temperature);
        o.addProperty("rpm", rpm);
        o.addProperty("running", running);
        o.addProperty("runningFor", runningFor);
        o.addProperty("everStarted", everStarted);
        o.addProperty("throttle", throttle);
        o.addProperty("brake", brake);
        o.addProperty("emergencyBrake", emergencyBrake);
        o.addProperty("headlights", headlights);
        o.addProperty("forcedStop", forcedStop);
        o.addProperty("brakeCondition", brakeCondition);
        JsonArray h = new JsonArray();
        for (double v : hull) {
            h.add(v);
        }
        o.add("hull", h);
        JsonObject i = new JsonObject();
        integrity.forEach(i::addProperty);
        o.add("integrity", i);
        o.add("faults", strings(faults));
        o.add("serviced", strings(serviced));
        o.add("upgrades", strings(upgrades));
        o.addProperty("spareFuse", spareFuse);
        o.addProperty("boostLeft", boostLeft);
        o.addProperty("boostWait", boostWait);
        o.addProperty("freeBoosts", freeBoosts);
        o.addProperty("fuelSaving", fuelSaving);
        o.addProperty("torqueFloor", torqueFloor);
        o.addProperty("overheated", overheated);
        o.addProperty("sinceFailure", sinceFailure);
        o.addProperty("strandedFor", strandedFor);
        return o;
    }

    private static JsonArray strings(Collection<String> values) {
        JsonArray a = new JsonArray();
        values.forEach(a::add);
        return a;
    }

    public void load(JsonObject o) {
        reset();
        battery = o.get("battery").getAsBoolean();
        charge = o.get("charge").getAsDouble();
        litres = o.get("litres").getAsDouble();
        temperature = o.get("temperature").getAsDouble();
        rpm = o.get("rpm").getAsDouble();
        running = o.get("running").getAsBoolean();
        runningFor = o.get("runningFor").getAsDouble();
        everStarted = o.get("everStarted").getAsBoolean();
        throttle = o.get("throttle").getAsDouble();
        brake = o.get("brake").getAsDouble();
        emergencyBrake = o.get("emergencyBrake").getAsBoolean();
        headlights = o.get("headlights").getAsBoolean();
        forcedStop = o.get("forcedStop").getAsBoolean();
        brakeCondition = o.get("brakeCondition").getAsDouble();
        for (int c = 0; c < CARRIAGES; c++) {
            hull[c] = o.getAsJsonArray("hull").get(c).getAsDouble();
        }
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("integrity").entrySet()) {
            integrity.put(e.getKey(), e.getValue().getAsDouble());
        }
        o.getAsJsonArray("faults").forEach(e -> faults.add(e.getAsString()));
        o.getAsJsonArray("serviced").forEach(e -> serviced.add(e.getAsString()));
        o.getAsJsonArray("upgrades").forEach(e -> upgrades.add(e.getAsString()));
        spareFuse = o.get("spareFuse").getAsBoolean();
        boostLeft = o.get("boostLeft").getAsDouble();
        boostWait = o.get("boostWait").getAsDouble();
        freeBoosts = o.get("freeBoosts").getAsInt();
        fuelSaving = o.get("fuelSaving").getAsDouble();
        torqueFloor = o.get("torqueFloor").getAsDouble();
        overheated = o.get("overheated").getAsBoolean();
        sinceFailure = o.get("sinceFailure").getAsDouble();
        strandedFor = o.get("strandedFor").getAsDouble();
        lamps = lampGoal();
        hadPower = power();
        warnedHeat = temperature >= t.heat.warning;
        warnedFuel = fuel() < t.fuel.lowWarning;
    }
}
