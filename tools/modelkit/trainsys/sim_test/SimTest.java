package com.thelasttrain.mechanical.sim;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Runs the machine without the game. Start it with run.py in this folder, or through JUnit with TrainSimTest. Needs nothing but the main
 * classes, the main resources (train.json) and Gson.
 */
public final class SimTest {
    static final double DT = 0.05;
    private static final List<String> FAILURES = new ArrayList<>();
    private static int passed;
    /** Every case by its title. They are independent of each other. */
    static final Map<String, Runnable> CASES = new LinkedHashMap<>();

    /** The train on its rails, moving by the same rule as Train.tick. */
    static final class Rig {
        final TrainSim sim = new TrainSim(Tuning.builtIn(), 7);
        final List<TrainSim.Happening> seen = new ArrayList<>();
        double v;
        double s = 90;
        double time;
        double barrier = Double.MAX_VALUE;
        double missionCap = Double.MAX_VALUE;
        double hottest;
        double leastFuel = 1;

        void step() {
            sim.tick(DT, v);
            double throttle = sim.effectiveThrottle();
            double top = Math.min(missionCap, sim.topSpeed() * throttle);
            for (double cap : sim.caps().values()) {
                top = Math.min(top, cap);
            }
            double limit = top;
            boolean capped = missionCap < v || sim.caps().values().stream().anyMatch(c -> c < v);
            double brake = sim.effectiveBrake(v);
            double a;
            if (sim.effectiveEmergencyBrake(v)) {
                a = -4;
            } else if (brake > 0) {
                a = -1.68 * brake;
            } else if (v < limit) {
                a = Math.min(sim.acceleration() * throttle, (limit - v) / DT);
            } else {
                a = Math.max(capped ? -1.68 : -0.2, (limit - v) / DT);
            }
            v = Math.max(0, v + a * DT);
            v = Math.min(v, Math.sqrt(Math.max(0, 2 * 1.68 * (barrier - s))));
            s += v * DT;
            time += DT;
            hottest = Math.max(hottest, sim.temperature());
            leastFuel = Math.min(leastFuel, sim.fuel());
            seen.addAll(sim.drain());
        }

        Rig run(double seconds) {
            for (double t = 0; t < seconds; t += DT) {
                step();
            }
            return this;
        }

        /** Drives until the position is reached; gives up, and fails, after ten minutes. */
        Rig until(double at) {
            double end = time + 600;
            while (s < at && time < end) {
                step();
            }
            check(s >= at, "reaches s=" + at + " (got " + f(s) + " at " + f(v) + " m/s)");
            return this;
        }

        boolean saw(TrainSim.Kind kind) {
            return seen.stream().anyMatch(h -> h.kind() == kind);
        }

        Rig ready() {
            sim.installBattery();
            sim.setFuel(0.65);
            check(sim.start(), "starts with battery and fuel");
            sim.setThrottle(1);
            return this;
        }
    }

    static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    static void check(boolean ok, String what) {
        if (ok) {
            passed++;
        } else {
            FAILURES.add(what);
        }
    }

    static void near(double got, double want, double within, String what) {
        check(Math.abs(got - want) <= within, what + ": wanted " + f(want) + ", got " + f(got));
    }

    static {
        CASES.put("Starting: battery and fuel are both needed", SimTest::starting);
        CASES.put("Speeds: 7 damaged, 10 upgraded", SimTest::speeds);
        CASES.put("Boost: 13 m/s for 12 s, 25 s cooldown, heat", SimTest::boost);
        CASES.put("Overheating to recovery", SimTest::overheating);
        CASES.put("Chapter 5: burst manifold", SimTest::manifold);
        CASES.put("Blown fuse to repair", SimTest::fuse);
        CASES.put("Leak to a sealed line", SimTest::leak);
        CASES.put("Engine damage", SimTest::engineDamage);
        CASES.put("Doors and windows", SimTest::doors);
        CASES.put("Hull", SimTest::hull);
        CASES.put("Armour, bars and plow protect", SimTest::protection);
        CASES.put("Headlights: full, amber reserve, off", SimTest::headlights);
        CASES.put("Nothing strands the train", SimTest::neverStranded);
        CASES.put("Torque floor, chapter 5", SimTest::torqueFloor);
        CASES.put("Saving and loading", SimTest::saving);
        CASES.put("Overlook: every crew can drive on to s 7700", SimTest::overlook);
        CASES.put("Journey: 7.6 km with the supplies in MISSIONS.md", SimTest::journey);
    }

    /** Runs one case and returns what was wrong; empty means that it passed. */
    static synchronized List<String> run(String title) {
        FAILURES.clear();
        CASES.get(title).run();
        return List.copyOf(FAILURES);
    }

    public static void main(String[] args) {
        int failed = 0;
        for (String title : CASES.keySet()) {
            List<String> wrong = run(title);
            System.out.println((wrong.isEmpty() ? "ok    " : "FAIL  ") + title);
            wrong.forEach(w -> System.out.println("      " + w));
            failed += wrong.size();
        }
        System.out.println(passed + " checks passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    static void starting() {
        Rig r = new Rig();
        near(r.sim.fuel(), 0.05, 1e-9, "a new train has 5 % fuel");
        check(!r.sim.start() && r.sim.startProblem() == TrainSim.StartProblem.NO_BATTERY, "refuses without a battery");
        r.sim.installBattery();
        check(!r.sim.start() && r.sim.startProblem() == TrainSim.StartProblem.LOW_FUEL, "coughs without fuel");
        r.run(1);
        check(r.saw(TrainSim.Kind.ENGINE_START_FAILED), "a failed start is reported");
        check(r.sim.isServiced("0/battery_slot"), "battery counts as fitted");
        r.sim.pourCanister();
        r.sim.pourCanister();
        near(r.sim.fuel(), 0.65, 1e-9, "two canisters fill to 65 %");
        check(r.sim.fuel() >= r.sim.tuning().fuel.fueledAt, "two canisters count as fueled");
        check(!r.sim.headlightsLit() && r.sim.start() && r.sim.running(), "starts with both");
        check(r.sim.headlightsLit(), "the headlights come on with the first start");
        r.sim.setThrottle(1);
        r.run(1);
        near(r.v, 0, 1e-9, "no pull while the engine is still catching");
        r.run(5);
        check(r.v > 1, "pulls after that");
    }

    static void speeds() {
        Rig r = new Rig().ready();
        r.run(60);
        near(r.v, 7, 0.02, "damaged top speed");
        check(r.hottest < 0.62, "the damaged engine stays cool at full speed, hottest " + f(r.hottest));
        r.sim.install(Upgrades.ENGINE);
        r.run(60);
        near(r.v, 10, 0.02, "upgraded top speed");
        check(r.sim.temperature() < r.sim.tuning().heat.warning, "the upgraded engine runs below the warning, at " + f(r.sim.temperature()));
        r.sim.setThrottle(0);
        r.sim.setBrake(1);
        r.run(10);
        near(r.v, 0, 0.001, "brakes to a stop");
    }

    static void boost() {
        Rig r = new Rig().ready();
        r.run(30);
        check(!r.sim.boost() && r.sim.boostProblem() == TrainSim.BoostProblem.NO_BOOSTER, "nothing without the booster");
        r.sim.install(Upgrades.ENGINE);
        r.sim.install(Upgrades.BOOSTER);
        r.run(60);
        double before = r.sim.temperature();
        check(r.sim.boost(), "fires");
        r.run(11.5);
        near(r.v, 13, 0.05, "boost speed");
        check(r.sim.boosting(), "still boosting after 11.5 s");
        r.run(1);
        check(!r.sim.boosting(), "over after 12.5 s");
        check(r.sim.temperature() > before + 0.15, "heats the engine, " + f(before) + " to " + f(r.sim.temperature()));
        check(r.sim.boostProblem() == TrainSim.BoostProblem.RECHARGING, "recharging");
        r.run(24);
        check(r.sim.boostProblem() == TrainSim.BoostProblem.RECHARGING, "still recharging after 24.5 s");
        r.run(1);
        check(r.sim.boostProblem() == null, "ready after 25 s");
        int fired = 0;
        for (int i = 0; i < 6 && !r.sim.overheated(); i++) {
            if (r.sim.boost()) {
                fired++;
            }
            r.run(37.2);
        }
        check(r.saw(TrainSim.Kind.OVERHEATED), "boosting again and again boils the engine, after " + fired);
        Rig g = new Rig().ready();
        g.sim.grantBoost(1);
        g.run(20);
        check(g.sim.boost(), "a granted charge works without a booster");
        g.run(13);
        check(!g.sim.boost(), "but only once");
    }

    static void overheating() {
        Rig r = new Rig().ready();
        r.sim.install(Upgrades.ENGINE);
        r.run(40);
        r.sim.setTemperature(0.999);
        r.sim.install(Upgrades.BOOSTER);
        r.sim.setTemperature(0.95);
        check(r.sim.boost(), "boost at 95 %");
        r.run(6);
        check(r.sim.overheated() && !r.sim.boosting(), "boils over and the boost cuts out");
        r.run(8);
        near(r.v, 5, 0.02, "5 m/s while overheated");
        Rig strained = r;
        strained.run(4);
        check(r.sim.overheated(), "full throttle does not cool it");
        r.sim.setThrottle(0.5);
        double t = r.time;
        while (r.sim.overheated() && r.time < t + 200) {
            r.step();
        }
        check(!r.sim.overheated(), "half throttle cools it");
        check(r.time - t < 60, "within a minute, took " + f(r.time - t) + " s");
        r.sim.setTemperature(0.95);
        r.sim.boost();
        r.run(60);
        r.sim.setThrottle(1);
        r.sim.setTemperature(0.95);
        r.sim.boost();
        r.run(5);
        check(r.sim.overheated(), "boiled over again");
        r.sim.pourCoolant();
        r.run(0.5);
        check(!r.sim.overheated(), "one coolant canister ends it at once");
        r.run(20);
        near(r.v, 10, 0.05, "full speed is back");
        check(r.saw(TrainSim.Kind.COOLED), "recovery is reported");
    }

    static void manifold() {
        Rig r = new Rig().ready();
        r.sim.install(Upgrades.ENGINE);
        r.run(60);
        r.sim.overheat();
        r.run(20);
        near(r.v, 5, 0.02, "limps at 5 m/s");
        check(r.sim.isBroken(TrainSim.MANIFOLD), "manifold broken");
        r.run(60);
        check(!r.sim.isBroken(TrainSim.ENGINE), "full throttle with a burst manifold does not wreck the engine too");
        r.sim.pourCoolant();
        r.run(5);
        near(r.v, 5, 0.02, "coolant alone does not lift the limit");
        check(r.sim.repair(TrainSim.MANIFOLD, false), "repaired");
        check(r.sim.isServiced(TrainSim.MANIFOLD), "counts as repaired");
        r.sim.pourCoolant();
        r.run(25);
        near(r.v, 10, 0.05, "full speed after repair and coolant");
    }

    static void fuse() {
        Rig r = new Rig().ready();
        r.run(40);
        check(!r.sim.isServiced(TrainSim.FUSE), "a fuse that never failed does not count as repaired");
        r.sim.breakPart(TrainSim.FUSE);
        r.run(15);
        near(r.v, 3.5, 0.02, "limp mode at 3.5 m/s");
        check(!r.sim.power(), "no power");
        check(r.sim.running(), "the engine keeps running");
        r.sim.repair(TrainSim.FUSE, false);
        r.run(20);
        check(r.sim.power(), "power is back");
        near(r.v, 7, 0.02, "full speed is back");
        check(r.sim.fitSpareFuse(), "a spare can be fitted in advance");
        r.sim.forgetRepairs();
        check(r.sim.isServiced(TrainSim.FUSE), "a waiting spare still counts in the next chapter");
        r.sim.breakPart(TrainSim.FUSE);
        r.run(5);
        check(!r.sim.isBroken(TrainSim.FUSE) && r.saw(TrainSim.Kind.SPARE_FUSE_USED), "the spare takes over");
        r.sim.breakPart(TrainSim.FUSE);
        check(r.sim.isBroken(TrainSim.FUSE), "the second time there is none left");
    }

    static void leak() {
        Rig r = new Rig().ready();
        r.run(60);
        r.sim.breakPart(TrainSim.FUEL_LINE);
        double before = r.sim.fuel();
        r.run(10);
        near(r.v, 4, 0.02, "4 m/s with a leak");
        check(r.sim.fuel() < before - 0.03, "fuel runs out through the hole");
        while (r.sim.fuel() > 0.101 && r.time < 1000) {
            r.step();
        }
        double atFloor = r.time;
        r.run(60);
        double burnt = 0.10 - r.sim.fuel();
        check(atFloor < 1000 && burnt > 0 && burnt < 60 * 0.0007, "at the floor only the engine still uses fuel, " + f(burnt * 100) + " % in a minute");
        r.run(400);
        near(r.sim.fuel(), 0, 1e-9, "ignored for long enough, the engine burns the rest");
        near(r.v, 3.5, 0.02, "and the train still crawls");
        r.sim.forceStop();
        r.run(40);
        near(r.v, 0, 0.001, "a forced stop halts the train");
        r.sim.setFuel(0.10);
        check(!r.sim.start(), "will not start at the floor");
        r.sim.pourCanister();
        r.run(120);
        near(r.sim.fuel(), 0.10, 0.001, "unsealed, new fuel drains to the floor");
        check(r.sim.repair(TrainSim.FUEL_LINE, false), "sealed");
        for (int i = 0; i < 3; i++) {
            r.sim.pourCanister();
        }
        near(r.sim.fuel(), 1, 0.001, "three canisters fill the tank");
        r.run(30);
        near(r.sim.fuel(), 1, 0.001, "and it stays");
        check(r.sim.start(), "starts again");
        r.run(40);
        near(r.v, 7, 0.02, "full speed after the repair");
    }

    static void engineDamage() {
        Rig r = new Rig().ready();
        r.sim.install(Upgrades.ENGINE);
        r.run(60);
        r.sim.breakPart(TrainSim.ENGINE);
        r.run(20);
        near(r.v, 6, 0.02, "60 % of the speed");
        r.sim.install(Upgrades.BOOSTER);
        check(r.sim.boost(), "the boost still tears free, chapter 7");
        r.run(8);
        near(r.v, 13, 0.05, "at 13 m/s");
        r.sim.repair(TrainSim.ENGINE, true);
        r.run(60);
        near(r.v, 10, 0.05, "repaired");
        Rig w = new Rig().ready();
        w.run(30);
        w.sim.install(Upgrades.BOOSTER);
        w.sim.setTemperature(0.95);
        check(w.sim.boost(), "one boost too many");
        w.run(15);
        check(w.sim.overheated() && !w.sim.isBroken(TrainSim.ENGINE), "boiling, but there is time to ease off");
        w.run(5);
        check(w.saw(TrainSim.Kind.ENGINE_STRAINED), "the crew is warned halfway");
        w.run(15);
        check(w.sim.isBroken(TrainSim.ENGINE), "driving on hard with a boiling engine wrecks it");
    }

    static void doors() {
        Rig r = new Rig().ready();
        for (int i = 0; i < 9; i++) {
            r.sim.damage("2/door_left", 0.1, "infected");
        }
        check(!r.sim.isBroken("2/door_left"), "holds nine blows");
        r.sim.damage("2/door_left", 0.1, "infected");
        check(r.sim.isBroken("2/door_left"), "breaks at the tenth");
        r.sim.repair("2/door_left", false);
        check(!r.sim.isBroken("2/door_left") && r.sim.integrity("2/door_left") == 1, "repaired as new");
        r.sim.damage("3/window_l1", 1, "crawler");
        check(r.sim.isBroken("3/window_l1"), "a window breaks");
        r.run(30);
        near(r.v, 7, 0.02, "neither slows the train");
    }

    static void hull() {
        Rig r = new Rig().ready();
        for (int i = 0; i < 100; i++) {
            r.sim.damage(i % 4 + "/hull", 0.2, "colossus");
        }
        for (int c = 0; c < 4; c++) {
            near(r.sim.hull(c), r.sim.tuning().damage.hullFloor, 1e-9, "carriage " + c + " stops at the floor");
        }
        r.sim.repair(TrainSim.ENGINE, false);
        r.sim.repair(TrainSim.FUEL_LINE, false);
        r.sim.repair(TrainSim.FUSE, false);
        r.run(60);
        check(r.v > 6, "a wreck still drives, at " + f(r.v));
        r.sim.patchHull(0);
        near(r.sim.hull(0), 0.40, 1e-9, "a kit patches the hull");
        int broke = 0;
        for (int seed = 0; seed < 200; seed++) {
            TrainSim s = new TrainSim(Tuning.builtIn(), seed);
            for (int t = 0; t < 1200; t++) { // a hard hit every 3 s for an hour
                for (int k = 0; k < 60; k++) {
                    s.tick(DT, 7);
                }
                s.setHull(0, 1);
                s.damage("0/hull", 0.1, "brute");
                for (String part : s.faults()) {
                    broke++;
                    s.repair(part, false);
                }
            }
        }
        check(broke / 200.0 <= 15, "even constant heavy hits break a system at most every four minutes: " + f(broke / 200.0) + " in an hour");
    }

    static void protection() {
        TrainSim bare = new TrainSim(Tuning.builtIn(), 1);
        TrainSim strong = new TrainSim(Tuning.builtIn(), 1);
        Upgrades.ALL.forEach(strong::install);
        for (String hull : List.of("0/hull", "1/hull", "2/hull", "3/hull")) {
            bare.damage(hull, 0.3, "ram");
            strong.damage(hull, 0.3, "ram");
            check(1 - strong.hull(hull.charAt(0) - '0') < (1 - bare.hull(hull.charAt(0) - '0')) * 0.7, hull + " loses less");
        }
        near(strong.hull(2), 1 - 0.3 * 0.35, 1e-9, "the armoured carriage loses a third");
        for (int i = 0; i < 50; i++) {
            strong.damage("2/window_l1", 1, "crawler");
        }
        check(!strong.isBroken("2/window_l1"), "bars hold for good");
        strong.damage("1/window_l1", 1, "crawler");
        check(!strong.isBroken("1/window_l1"), "other windows take twice as much");
        int blows = 0;
        while (!strong.isBroken("1/door_left")) {
            strong.damage("1/door_left", 0.1, "infected");
            blows++;
        }
        near(blows, 20, 1, "doors take twice as many blows");
        bare.breakPart("2/window_r0");
        bare.install(Upgrades.WINDOWS);
        check(!bare.isBroken("2/window_r0"), "fitting the bars mends broken windows there");
        double f = bare.fuel();
        TrainSim half = new TrainSim(Tuning.builtIn(), 1);
        half.setFuel(0.5);
        half.install(Upgrades.FUEL_TANK);
        near(half.litres(), 90, 1e-9, "the bigger tank arrives full");
        check(half.fuel() > 0.6 && f > 0, "so the gauge does not drop");
        check(strong.cooling() > 1.35, "better cooling");
    }

    static void headlights() {
        Rig r = new Rig();
        r.sim.setHeadlights(true);
        r.run(1);
        near(r.sim.headlightLevel(), 0, 1e-9, "dark without a battery");
        r.ready().run(5);
        near(r.sim.headlightLevel(), 1, 1e-9, "full with the engine running");
        r.sim.breakPart(TrainSim.FUSE);
        r.run(5);
        near(r.sim.headlightLevel(), 1, 1e-9, "also with a blown fuse");
        r.sim.repair(TrainSim.FUSE, false);
        r.sim.forceStop();
        double before = 1;
        boolean smooth = true;
        for (int i = 0; i < 60; i++) {
            r.step();
            smooth &= r.sim.headlightLevel() <= before + 1e-9 && before - r.sim.headlightLevel() < 0.05;
            before = r.sim.headlightLevel();
        }
        check(smooth, "it fades without a jump when the engine cuts out");
        check(before > 0.2 && before <= 0.35, "to a weak reserve, " + f(before));
        r.run(300);
        check(r.sim.headlightLevel() < before && r.sim.headlightLevel() > 0.15, "which weakens with the battery, " + f(r.sim.headlightLevel()));
        r.sim.start();
        r.run(0.5);
        near(r.sim.headlightLevel(), 1, 1e-9, "and flares up when the engine starts");
        TrainSim copy = new TrainSim(Tuning.builtIn(), 1);
        copy.load(r.sim.save());
        near(copy.headlightLevel(), 1, 1e-9, "a loaded train has its lights on at once");
        r.sim.setHeadlights(false);
        r.run(0.3);
        near(r.sim.headlightLevel(), 0, 1e-9, "switched off");
    }

    static void neverStranded() {
        Rig r = new Rig().ready();
        r.run(30);
        for (String s : TrainSim.SYSTEMS) {
            r.sim.breakPart(s);
        }
        r.sim.overheat();
        for (int i = 0; i < 4; i++) {
            r.sim.damage(i + "/hull", 1, "test");
        }
        r.sim.setFuel(0);
        r.run(120);
        near(r.v, 3.5, 0.02, "everything broken and an empty tank still crawl at 3.5 m/s");
        check(r.sim.running(), "the engine did not stop");
        r.sim.stop();
        for (String s : TrainSim.SYSTEMS) {
            r.sim.repair(s, false);
        }
        check(!r.sim.start(), "once switched off, an empty engine does not start");
        r.sim.setHeadlights(true);
        r.run(310);
        check(r.saw(TrainSim.Kind.RESERVE_OPENED) && r.sim.start(), "after five minutes the reserve lets it start");
        Rig b = new Rig().ready();
        b.sim.stop();
        b.sim.setHeadlights(true);
        b.run(3600);
        check(!b.sim.headlightsLit(), "an hour of light empties the battery");
        check(b.sim.start(), "but never the starter's share");
    }

    static void torqueFloor() {
        Rig r = new Rig().ready();
        r.run(40);
        r.sim.setTorqueFloor(3.5);
        r.sim.setThrottle(0);
        r.sim.setBrake(1);
        double slowest = 99;
        for (int i = 0; i < 1200; i++) {
            r.step();
            slowest = Math.min(slowest, r.v);
        }
        check(slowest >= 3.45, "braking does not get below it, slowest " + f(slowest));
        r.sim.setBrake(0);
        r.sim.forceStop();
        slowest = 99;
        for (int i = 0; i < 1200; i++) {
            r.step();
            slowest = Math.min(slowest, r.v);
        }
        check(slowest >= 3.45, "nor does a dead engine, slowest " + f(slowest));
        r.sim.setTorqueFloor(0);
        r.run(60);
        near(r.v, 0, 0.01, "it ends when told");
    }

    static void saving() {
        Rig r = new Rig().ready();
        r.sim.install(Upgrades.BOOSTER);
        r.run(20);
        r.sim.boost();
        r.sim.breakPart("2/door_left");
        r.sim.damage("3/hull", 0.4, "x");
        r.sim.breakPart(TrainSim.FUEL_LINE);
        r.sim.repair(TrainSim.FUEL_LINE, false);
        r.sim.fitSpareFuse();
        r.run(3);
        TrainSim copy = new TrainSim(Tuning.builtIn(), 99);
        copy.load(r.sim.save());
        check(copy.save().toString().equals(r.sim.save().toString()), "the copy saves the same state");
        for (int i = 0; i < 400; i++) {
            copy.tick(DT, 7);
            r.sim.tick(DT, 7);
        }
        check(copy.save().toString().equals(r.sim.save().toString()), "and runs on the same way");
        check(copy.drain().stream().noneMatch(h -> h.kind() == TrainSim.Kind.POWER_RESTORED || h.kind() == TrainSim.Kind.PART_BROKE), "loading announces nothing old");
    }

    /** The whole line with the stops, events and supplies of MISSIONS.md, driven at full throttle and with the engine left idling at stops. */
    /** The worst arrivals at the end of chapter 7, each with 1230 blocks to go. */
    static void overlook() {
        Rig wreck = new Rig().ready();
        wreck.run(30);
        for (String part : TrainSim.SYSTEMS) {
            wreck.sim.breakPart(part);
        }
        wreck.sim.overheat();
        for (int i = 0; i < 4; i++) {
            wreck.sim.damage(i + "/hull", 1, "test");
        }
        wreck.sim.setFuel(0);
        wreck.s = 6470;
        wreck.until(7690);
        check(wreck.sim.running(), "a wreck with an empty tank gets there while the engine runs");

        Rig off = new Rig().ready();
        off.run(30);
        off.sim.setFuel(0.02);
        off.sim.stop();
        off.run(5);
        check(!off.sim.start(), "switched off with 2 % fuel, it does not start");
        off.sim.addFuel(0.3 * off.sim.capacity());
        check(off.sim.start(), "it does with the 30 % that chapter 8 adds");
        off.s = 6470;
        off.until(7690);
        check(off.sim.fuel() > 0.05, "which is enough for the rest of the line: " + f(off.sim.fuel()));

        Rig alone = new Rig().ready();
        alone.run(30);
        alone.sim.setFuel(0);
        alone.sim.stop();
        alone.run(310);
        check(alone.sim.start(), "without that help the reserve opens after five minutes");
        alone.s = 6470;
        alone.until(7690);
    }

    static void journey() {
        for (boolean spares : new boolean[] {false, true}) {
            Rig r = new Rig();
            TrainSim sim = r.sim;
            r.run(210);
            sim.installBattery();
            sim.pourCanister();
            sim.pourCanister();
            check(sim.start(), "ch1 starts");
            r.run(120);
            sim.setThrottle(1);
            r.until(400);
            check(sim.fuel() >= 0.58, "ch2 begins near 60 %: " + f(sim.fuel()));
            r.barrier = 820;
            r.until(819.5);
            sim.setThrottle(0);
            r.run(60);
            sim.breakPart(TrainSim.FUSE);
            r.run(240);
            sim.repair(TrainSim.FUSE, false);
            r.run(60);
            r.barrier = Double.MAX_VALUE;
            sim.setThrottle(1);
            r.until(1350);
            double beforeLeak = sim.fuel();
            check(beforeLeak > 0.3, "ch3 leak begins with fuel in hand: " + f(beforeLeak));
            sim.breakPart(TrainSim.FUEL_LINE);
            r.until(1700);
            near(sim.fuel(), 0.10, 0.06, "the leak has nearly emptied the tank at the station");
            sim.setFuel(0.10);
            sim.forceStop();
            r.run(400);
            near(r.v, 0, 0.001, "stands at the fuel station");
            sim.repair(TrainSim.FUEL_LINE, false);
            for (int i = 0; i < 3; i++) {
                sim.pourCanister();
            }
            check(sim.start(), "ch3 restarts");
            r.until(2380);
            r.barrier = 2400;
            r.until(2399.5);
            sim.setThrottle(0);
            r.run(570);
            Upgrades.CORE.forEach(sim::install);
            if (spares) {
                sim.pourCanister();
                sim.pourCanister();
            }
            r.barrier = Double.MAX_VALUE;
            sim.setThrottle(1);
            r.until(3450);
            sim.overheat();
            r.until(3640);
            r.barrier = 3660;
            r.until(3659.5);
            sim.setThrottle(0);
            r.run(60);
            sim.repair(TrainSim.MANIFOLD, false);
            sim.pourCoolant();
            r.run(140);
            r.barrier = Double.MAX_VALUE;
            sim.setThrottle(1);
            sim.setTorqueFloor(3.5);
            r.until(4130);
            sim.setTorqueFloor(0);
            check(sim.boost(), "boost on the bridge");
            r.until(4530);
            r.barrier = 4550;
            r.until(4549.5);
            sim.setThrottle(0);
            r.run(320);
            r.barrier = Double.MAX_VALUE;
            sim.setThrottle(1);
            int boosts = 0;
            while (r.s < 6187 && r.time < 6000) {
                // The finale: a boost whenever it is ready, coolant whenever the needle is high, a grapple in phase 2.
                r.missionCap = r.s > 5150 && r.s < 5230 ? 3 : Double.MAX_VALUE;
                if (sim.temperature() > 0.85) {
                    sim.pourCoolant();
                }
                if (sim.boost()) {
                    boosts++;
                }
                r.step();
            }
            r.until(6455);
            // Chapter 8: a stop at the overlook, over the pass with the last horde behind, a siege at the gate, the last station.
            r.barrier = 6470;
            r.until(6469.5);
            sim.setThrottle(0);
            r.run(120);
            r.barrier = 7560;
            sim.setThrottle(1);
            while (r.s < 7559.5 && r.time < 6000) {
                if (sim.temperature() > 0.85) {
                    sim.pourCoolant();
                }
                sim.boost();
                r.step();
            }
            sim.setThrottle(0);
            r.run(240);
            r.barrier = 7670;
            sim.setThrottle(1);
            r.until(7669.5);
            System.out.println("  " + (spares ? "with" : "without") + " the two spare canisters: " + f(r.time / 60) + " min, " + boosts + " boosts in the finale, "
                + f(sim.fuel() * 100) + " % fuel left, hottest " + f(r.hottest) + ", unplanned failures: "
                + r.seen.stream().filter(h -> h.kind() == TrainSim.Kind.PART_BROKE).map(TrainSim.Happening::part).filter(p -> !List.of(TrainSim.FUSE, TrainSim.FUEL_LINE, TrainSim.MANIFOLD).contains(p)).collect(Collectors.toList()));
            check(sim.fuel() > 0.02, "fuel left at the end: " + f(sim.fuel()));
            check(!r.saw(TrainSim.Kind.FUEL_EMPTY), "the tank never ran dry");
            check(r.seen.stream().filter(h -> h.kind() == TrainSim.Kind.PART_BROKE).count() == 3, "only the three scripted failures");
        }
    }
}
