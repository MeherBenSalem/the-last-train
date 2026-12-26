package com.thelasttrain.missions.engine;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Choice;
import com.thelasttrain.missions.engine.Chapter.Cond;
import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Objective;
import com.thelasttrain.missions.engine.Chapter.Option;
import com.thelasttrain.missions.engine.Chapter.Progress;
import com.thelasttrain.missions.engine.Chapter.Step;
import com.thelasttrain.missions.engine.Chapter.Supply;
import com.thelasttrain.missions.engine.Chapter.Timeout;
import com.thelasttrain.missions.engine.Chapter.Trigger;
import com.thelasttrain.missions.engine.Chapter.Usable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/**
 * Plays one chapter: an explicit state machine that is polled a few times a second and knows nothing about the game.
 *
 * <p>Steps run in order; objectives, triggers and choices all listen from the first poll, so whatever the crew does early counts. Time only
 * passes while the machine is polled, which makes pausing exact.
 */
public final class MissionMachine {
    /** Conditions answered here; every other id goes to the host. */
    public static final Set<String> CONDITIONS = Set.of("all_of", "any_of", "not", "interact_done", "interact_started", "flag", "choice_is",
        "objective_done", "after");
    /** Actions carried out here; every other id goes to the host. */
    public static final Set<String> ACTIONS = Set.of("set_flag", "begin_sequence", "end_sequence");
    /** Longest time a trigger marked "calm" waits for another sequence to end. */
    static final double CALM_PATIENCE = 20;
    /** Seconds until the crew is helped past a console or crate that the map does not have. */
    static final double HELP_UNBUILT = 20;
    /** Seconds without any progress until the crew is helped past whatever stops them. */
    static final double HELP_STUCK = 360;
    /** How often that is tried before the step is skipped. */
    static final int HELP_ROUNDS = 3;
    private static final Gson GSON = new Gson();

    /** Everything that has to survive a save. Plain fields only, because it is written as JSON. */
    private static final class State {
        int chapter;
        double time;
        int step = -1;
        /** The most progress the open objectives of this step have had together. Fuel that leaks out again is no progress. */
        int reached;
        boolean finished;
        /** When things happened: "chapter", "step", and the ids of steps, objectives, triggers, choices and usables. */
        Map<String, Double> marks = new LinkedHashMap<>();
        Set<String> done = new LinkedHashSet<>();
        Set<String> fired = new LinkedHashSet<>();
        Set<String> flags = new LinkedHashSet<>();
        Set<String> used = new LinkedHashSet<>();
        Map<String, String> choices = new LinkedHashMap<>();
        /** Machines at work, by usable key, with the seconds they have run. */
        Map<String, Double> running = new LinkedHashMap<>();
        Map<String, Double> waiting = new LinkedHashMap<>();
        Map<String, Integer> timeouts = new LinkedHashMap<>();
        List<Pending> pending = new ArrayList<>();
        boolean stepForced;
        @Nullable
        String sequence;
        double sequenceEnds;
    }

    private static final class Pending {
        double due;
        @Nullable
        String sequence;
        JsonObject call;
    }

    private final Chapter chapter;
    private final MissionHost host;
    private final State s;
    private boolean changed = true;

    /** Begins the chapter. Nothing happens until the first {@link #poll}. */
    public MissionMachine(Chapter chapter, MissionHost host) {
        this(chapter, host, new State());
        s.chapter = chapter.number();
        s.marks.put("chapter", 0.0);
    }

    private MissionMachine(Chapter chapter, MissionHost host, State state) {
        this.chapter = chapter;
        this.host = host;
        this.s = state;
    }

    public String save() {
        return GSON.toJson(s);
    }

    /** Continues from {@link #save}. A chapter file edited in the meantime is tolerated: ids that no longer exist are ignored. */
    public static MissionMachine load(Chapter chapter, MissionHost host, String saved) {
        State state = GSON.fromJson(saved, State.class);
        if (state == null || state.chapter != chapter.number()) {
            throw new IllegalArgumentException("Saved state belongs to chapter " + (state == null ? "none" : state.chapter));
        }
        state.step = Math.min(state.step, chapter.steps().size() - 1);
        return new MissionMachine(chapter, host, state);
    }

    // Time

    public void poll(double seconds) {
        if (s.finished) {
            return;
        }
        if (s.step < 0 && s.time == 0) {
            run(chapter.onLoad());
        }
        s.time += seconds;
        if (s.sequence != null && s.time >= s.sequenceEnds) {
            changeSequence(null, 0);
        }
        runPending();
        runMachines(seconds);
        for (Choice c : chapter.choices()) {
            if (!s.choices.containsKey(c.id())) {
                decide(c);
            }
        }
        for (Trigger t : chapter.triggers()) {
            if (!s.fired.contains(t.id()) && test(t.when()) && calmEnough(t)) {
                s.fired.add(t.id());
                mark(t.id());
                run(t.run());
            }
        }
        if (!s.finished && s.step >= 0) {
            passAbsent();
        }
        for (Objective o : chapter.objectives().values()) {
            if (!s.done.contains(o.id()) && test(o.done())) {
                complete(o);
            }
        }
        advance();
        if (!s.finished && s.step >= 0) {
            runTimeouts(chapter.steps().get(s.step));
        }
        if (!s.finished && s.step >= 0) {
            help();
        }
    }

    /** Does the work at places this map does not have, as soon as it would be the crew's turn. Nobody notices that there was something. */
    private void passAbsent() {
        for (Supply x : chapter.supplies()) {
            if (!s.used.contains(x.at()) && !host.placed(x.at())) {
                touch(x.at());
            }
        }
        for (Objective o : begun()) {
            for (Usable u : chapter.usables()) {
                if (!s.done.contains(o.id()) && o.markers().contains(u.anchor()) && !spent(u) && !host.placed(u.anchor())
                    && (u.when() == null || test(u.when())) && (u.needs() == null || test(u.needs()))) {
                    if (o.optional()) {
                        touch(u.anchor());
                        s.used.add(u.key());
                    } else {
                        mark("started " + u.key());
                        finishUse(u);
                    }
                }
            }
        }
    }

    /** True when everything there is to do for it stands at places this map does not have. */
    private boolean absent(Objective o) {
        return o.markers().stream().anyMatch(m -> chapter.usables().stream().anyMatch(u -> u.anchor().equals(m)) || chapter.supplies().stream().anyMatch(x -> x.at().equals(m)))
            && o.markers().stream().noneMatch(host::placed);
    }

    /**
     * No crew is ever stuck for good. A required console or crate the map does not have is dealt with after seconds; anything else that has
     * stopped the crew after minutes without progress: the console does its work by itself and needed items appear in the train.
     */
    private void help() {
        Step now = chapter.steps().get(s.step);
        List<Objective> open = now.objectives().stream().map(chapter.objectives()::get).filter(o -> !o.optional() && !s.done.contains(o.id())).toList();
        int reached = open.stream().mapToInt(this::progress).sum();
        if (reached > s.reached) {
            s.reached = reached;
            mark("progress");
        }
        double waited = s.time - Math.max(s.marks.getOrDefault("progress", 0.0), s.marks.getOrDefault("step", 0.0));
        if (waited < HELP_UNBUILT) {
            return;
        }
        boolean late = waited >= HELP_STUCK;
        boolean helped = false;
        boolean needy = false;
        for (Objective o : begun()) {
            if (s.done.contains(o.id())) {
                continue;
            }
            List<Usable> ways = chapter.usables().stream().filter(u -> o.markers().contains(u.anchor()) && !spent(u)).toList();
            boolean nowhere = !ways.isEmpty() && ways.stream().noneMatch(u -> host.built(u.anchor()));
            Usable way = open.contains(o) && (late || nowhere) ? ways.stream().filter(u -> (u.when() == null || test(u.when()) || s.running.containsKey(u.key()))
                && (u.needs() == null || test(u.needs()))).findFirst().orElse(null) : null;
            if (way != null) {
                s.running.remove(way.key());
                mark("started " + way.key());
                host.solved(way.anchor());
                finishUse(way);
                helped = true;
                continue;
            }
            for (Need n : o.needs()) {
                if (!n.key() && !late || n.when() != null && !test(n.when())) {
                    continue;
                }
                needy |= n.key() && open.contains(o);
                List<Supply> crates = chapter.supplies().stream().filter(x -> x.items().containsKey(n.item())).toList();
                if (late || !crates.isEmpty() && crates.stream().noneMatch(x -> host.built(x.at()))) {
                    boolean counted = o.progress() != null && o.progress().value() != null && o.progress().goal() == n.count();
                    helped |= host.provide(n, n.count() - (counted ? progress(o) : 0));
                }
            }
        }
        if (late || helped) {
            mark("progress");
        }
        // Skipping an objective that waits for an item would also end the search for that item, so the item is provided again and again instead.
        if (late && helped && !needy && s.timeouts.merge(now.id() + "#help", 1, Integer::sum) >= HELP_ROUNDS) {
            forceStep();
        }
    }

    private void runPending() {
        List<Pending> due = s.pending.stream().filter(p -> p.due <= s.time).sorted(Comparator.comparingDouble(p -> p.due)).toList();
        for (Pending p : due) {
            if (s.pending.remove(p)) {
                Call c = ChapterParser.savedCall(p.call);
                runNow(c);
            }
        }
    }

    private void runMachines(double seconds) {
        for (Usable u : chapter.usables()) {
            Double t = s.running.get(u.key());
            if (t == null || u.guard() > 0 && host.playersNear(u.anchor(), u.guard()) == 0) {
                continue;
            }
            int before = (int) (double) t;
            t += seconds;
            if (t >= u.runs()) {
                s.running.remove(u.key());
                finishUse(u);
            } else {
                s.running.put(u.key(), t);
                changed |= before != (int) (double) t;
            }
        }
    }

    private boolean calmEnough(Trigger t) {
        if (!t.calm() || s.sequence == null) {
            return true;
        }
        return s.time - s.waiting.computeIfAbsent(t.id(), k -> s.time) >= CALM_PATIENCE;
    }

    private void decide(Choice c) {
        for (Option o : c.options()) {
            if (test(o.when())) {
                s.choices.put(c.id(), o.id());
                mark(c.id());
                host.choiceMade(c.id(), o.id());
                run(o.run());
                return;
            }
        }
    }

    private void complete(Objective o) {
        s.done.add(o.id());
        mark(o.id());
        mark("progress");
        changed = true;
        host.objectiveCompleted(o.id());
        run(o.onDone());
    }

    private boolean isComplete(Step step) {
        return s.stepForced || step.objectives().stream().allMatch(id -> s.done.contains(id) || chapter.objectives().get(id).optional())
            && (step.until() == null || test(step.until()));
    }

    private void advance() {
        while (!s.finished) {
            if (s.step >= 0) {
                Step now = chapter.steps().get(s.step);
                if (!isComplete(now)) {
                    return;
                }
                s.stepForced = false;
                run(now.onComplete());
            }
            s.step++;
            changed = true;
            if (s.step >= chapter.steps().size()) {
                s.step = chapter.steps().size() - 1;
                s.finished = true;
                changeSequence(null, 0);
                s.pending.clear();
                run(chapter.onFinish());
                host.chapterFinished();
                return;
            }
            Step next = chapter.steps().get(s.step);
            s.reached = 0;
            mark("step");
            mark(next.id());
            if (!isComplete(next)) {
                next.objectives().stream().filter(id -> !s.done.contains(id)).forEach(host::objectiveStarted);
                run(next.onStart());
            }
        }
    }

    private void runTimeouts(Step step) {
        double in = s.time - s.marks.getOrDefault("step", 0.0);
        for (int i = 0; i < step.timeouts().size(); i++) {
            Timeout t = step.timeouts().get(i);
            String key = step.id() + "#" + i;
            int n = s.timeouts.getOrDefault(key, 0);
            if (in < t.after() + n * t.repeat() || n > 0 && t.repeat() <= 0) {
                continue;
            }
            s.timeouts.put(key, n + 1);
            run(t.run());
            if (t.finish()) {
                forceStep();
                return;
            }
        }
    }

    // What the outside tells the machine

    /** A player has pressed or finished holding a usable. */
    public void use(Usable u) {
        if (!usable(u)) {
            return;
        }
        mark("started " + u.key());
        mark("progress");
        run(u.onStart());
        if (u.runs() > 0) {
            s.running.put(u.key(), 0.0);
            changed = true;
        } else {
            finishUse(u);
        }
    }

    private void finishUse(Usable u) {
        touch(u.anchor());
        s.used.add(u.key());
        mark(u.key());
        run(u.onDone());
    }

    /** Marks an anchor as used, for things that are not in the list of usables, such as opening a crate. */
    public void touch(String anchor) {
        if (s.used.add(anchor)) {
            mark(anchor);
            mark("progress");
        }
    }

    private boolean spent(Usable u) {
        return s.used.contains(u.follows() ? u.key() : u.anchor());
    }

    /** False once it, or an alternative at the same anchor, has been used, and before its condition holds. */
    public boolean usable(Usable u) {
        return !s.finished && !spent(u) && s.running.keySet().stream().noneMatch(k -> k.equals(u.anchor()) || k.startsWith(u.anchor() + "#"))
            && (u.when() == null || test(u.when()));
    }

    /** True while the machine works by itself, or waits for somebody to come back to it. */
    public boolean running(Usable u) {
        return s.running.containsKey(u.key());
    }

    public void completeObjective(String id) {
        Objective o = chapter.objectives().get(id);
        if (o == null) {
            throw new IllegalArgumentException("Chapter " + chapter.number() + " has no objective " + id);
        }
        if (!s.done.contains(id)) {
            complete(o);
        }
    }

    /** Ends the current step whatever its conditions say. */
    public void forceStep() {
        if (s.finished || s.step < 0) {
            return;
        }
        for (String id : chapter.steps().get(s.step).objectives()) {
            Objective o = chapter.objectives().get(id);
            if (!o.optional() && !s.done.contains(id)) {
                complete(o);
            }
        }
        s.stepForced = true;
        advance();
    }

    // Actions and conditions

    /** Carries out one action as if it stood in the chapter file. */
    public void perform(Call call) {
        run(List.of(call));
    }

    private void run(List<Call> calls) {
        for (Call c : calls) {
            if (c.delay() > 0) {
                Pending p = new Pending();
                p.due = s.time + c.delay();
                p.sequence = s.sequence;
                p.call = c.params();
                s.pending.add(p);
            } else {
                runNow(c);
            }
        }
    }

    private void runNow(Call c) {
        if (c.onlyIf() != null && !test(c.onlyIf())) {
            return;
        }
        JsonObject p = c.params();
        switch (c.id()) {
            case "set_flag" -> {
                if (s.flags.add(string(p, "flag"))) {
                    mark(string(p, "flag"));
                }
            }
            case "begin_sequence" -> changeSequence(string(p, "id"), p.has("max_s") ? p.get("max_s").getAsDouble() : 120);
            case "end_sequence" -> {
                if (!p.has("id") || string(p, "id").equals(s.sequence)) {
                    changeSequence(null, 0);
                }
            }
            default -> host.action(c);
        }
    }

    /** Only one big sequence runs at a time. Starting another closes the first: its waves that have not spawned yet are dropped. */
    private void changeSequence(@Nullable String to, double limit) {
        String from = s.sequence;
        if (from != null && !from.equals(to)) {
            s.pending.removeIf(p -> from.equals(p.sequence) && "spawn_wave".equals(string(p.call, "action")));
        }
        s.sequence = to;
        s.sequenceEnds = s.time + limit;
        if (from == null ? to != null : !from.equals(to)) {
            host.sequenceChanged(from, to);
        }
    }

    public boolean test(Cond c) {
        JsonObject p = c.params();
        return switch (c.id()) {
            case "all_of" -> c.children().stream().allMatch(this::test);
            case "any_of" -> c.children().stream().anyMatch(this::test);
            case "not" -> !test(c.children().getFirst());
            case "interact_done", "interact_started", "flag", "choice_is", "objective_done", "after" -> ask(c.id(), p);
            default -> host.condition(c.id(), p);
        };
    }

    /** The conditions the machine answers from its own state. */
    public boolean ask(String id, JsonObject p) {
        return switch (id) {
            case "interact_done" -> s.used.contains(key(p));
            case "interact_started" -> s.used.contains(key(p)) || s.marks.containsKey("started " + key(p));
            case "flag" -> s.flags.contains(string(p, "flag"));
            case "choice_is" -> string(p, "option").equals(s.choices.get(string(p, "choice")));
            case "objective_done" -> s.done.contains(string(p, "id"));
            case "after" -> {
                Double since = s.marks.get(p.has("since") ? string(p, "since") : "chapter");
                yield since != null && s.time - since >= p.get("seconds").getAsDouble();
            }
            default -> false;
        };
    }

    private static String key(JsonObject p) {
        return p.has("id") ? string(p, "anchor") + "#" + string(p, "id") : string(p, "anchor");
    }

    private static String string(JsonObject p, String key) {
        return p.has(key) ? p.get(key).getAsString() : "";
    }

    private void mark(String what) {
        s.marks.put(what, s.time);
    }

    // What the machine tells the outside

    public Chapter chapter() {
        return chapter;
    }

    public String step() {
        return s.step < 0 ? "" : chapter.steps().get(s.step).id();
    }

    public double time() {
        return s.time;
    }

    public boolean finished() {
        return s.finished;
    }

    @Nullable
    public String sequence() {
        return s.sequence;
    }

    public Map<String, String> choices() {
        return Map.copyOf(s.choices);
    }

    public boolean isDone(String objective) {
        return s.done.contains(objective);
    }

    /** Objectives of the current step that are on screen, open ones first. */
    public List<Objective> shown() {
        return begun().stream().filter(o -> !absent(o)).toList();
    }

    private List<Objective> begun() {
        if (s.step < 0 || s.finished) {
            return List.of();
        }
        Step now = chapter.steps().get(s.step);
        return Stream.concat(now.objectives().stream(), now.also().stream()).map(chapter.objectives()::get)
            .filter(o -> s.done.contains(o.id()) || o.show() == null || test(o.show()))
            .sorted(Comparator.comparing((Objective o) -> s.done.contains(o.id()))).toList();
    }

    public int progress(Objective o) {
        Progress p = o.progress();
        if (p == null) {
            return 0;
        }
        if (s.done.contains(o.id())) {
            return p.goal();
        }
        double share;
        if (p.value() != null) {
            share = (host.trainValue(p.value()) - p.from()) / (p.to() - p.from());
        } else if (p.running() != null) {
            share = s.running.getOrDefault(p.running(), 0.0) / p.goal();
        } else {
            share = (double) p.count().stream().filter(this::test).count() / p.goal();
        }
        return (int) Math.max(0, Math.min(p.goal(), Math.floor(share * p.goal() + 1.0E-3)));
    }

    /** True once after anything the HUD shows may have changed. */
    public boolean takeChanged() {
        boolean c = changed;
        changed = false;
        return c;
    }
}
