package com.thelasttrain.missions.engine;

import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Objective;
import com.thelasttrain.missions.engine.Chapter.Supply;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Sees to it that whatever an open objective needs lies at the place the crew is sent to for it. The first time an objective is shown, what is
 * missing there is added at once. What the crew loses or uses up later comes back after a few seconds, ordinary supplies after the
 * director's patience, so that running short still matters.
 */
public final class NeedTracker {
    public interface World {
        /** How many the players carry, or have within reach on the ground. */
        int carried(String item);

        /** How many lie in the crate where the crew can get them. */
        int at(String crate, String item);

        /** Somebody disconnected recently and may be back with the item in a moment. */
        boolean someoneJustLeft();

        /** @param first the objective has only just begun, so nobody has lost anything */
        void restock(Need need, int count, boolean first);
    }

    private final double itemPatience;
    private final double leaverPatience;
    private final double supplyPatience;
    private final Map<String, Double> missingFor = new HashMap<>();
    private final Set<String> begun = new HashSet<>();

    public NeedTracker(double itemPatience, double leaverPatience, double supplyPatience) {
        this.itemPatience = itemPatience;
        this.leaverPatience = leaverPatience;
        this.supplyPatience = supplyPatience;
    }

    public void update(double seconds, MissionMachine machine, World world) {
        Set<String> stillMissing = new HashSet<>();
        for (Objective o : machine.shown()) {
            for (Need n : o.needs()) {
                if (!active(machine, o, n)) {
                    continue;
                }
                String key = machine.chapter().number() + " " + o.id() + " " + n.item();
                boolean first = begun.add(key);
                int missing = wanted(machine, o, n) - world.carried(n.item()) - places(machine, o, n).stream().mapToInt(p -> world.at(p, n.item())).sum();
                if (missing <= 0) {
                    continue;
                }
                double t = missingFor.merge(key, seconds, Double::sum);
                if (first || t >= (n.key() ? world.someoneJustLeft() ? leaverPatience : itemPatience : supplyPatience)) {
                    world.restock(n, missing, first);
                } else {
                    stillMissing.add(key);
                }
            }
        }
        missingFor.keySet().retainAll(stillMissing);
    }

    public static boolean active(MissionMachine machine, Objective o, Need n) {
        return !machine.isDone(o.id()) && (n.when() == null || machine.test(n.when()));
    }

    /** How many the crew has to have in its hands now: what has gone into the train already no longer counts. */
    public static int wanted(MissionMachine machine, Objective o, Need n) {
        boolean counted = o.progress() != null && o.progress().value() != null && o.progress().goal() == n.count();
        return n.count() - (counted ? machine.progress(o) : 0);
    }

    /** The crates the crew is sent to for it: the source, and those the objective marks. */
    private static Set<String> places(MissionMachine machine, Objective o, Need n) {
        Set<String> out = new HashSet<>();
        out.add(n.source());
        machine.chapter().supplies().stream().map(Supply::at).filter(o.markers()::contains).forEach(out::add);
        return out;
    }
}
