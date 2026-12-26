package com.thelasttrain.missions.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Choice;
import com.thelasttrain.missions.engine.Chapter.Cond;
import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Objective;
import com.thelasttrain.missions.engine.Chapter.Option;
import com.thelasttrain.missions.engine.Chapter.Step;
import com.thelasttrain.missions.engine.Chapter.Supply;
import com.thelasttrain.missions.engine.Chapter.Timeout;
import com.thelasttrain.missions.engine.Chapter.Trigger;
import com.thelasttrain.missions.engine.Chapter.Usable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;

/**
 * Finds references in a chapter that lead nowhere. {@link Report#errors} are mistakes in the file itself. {@link Report#missing} lists what
 * the file asks for and no module provides, such as an action whose team has not delivered yet; the chapter plays on without it.
 */
public final class ChapterCheck {
    /** Names that exist outside the chapter. A null set is not checked. */
    public record Known(@Nullable Set<String> actions, @Nullable Set<String> conditions, @Nullable Set<String> anchors, @Nullable Set<String> parts,
                        @Nullable Set<String> radio, @Nullable Set<String> sounds, @Nullable Set<String> items, @Nullable Set<String> texts) {}

    /** @param missing "action spawn_wave" to the places that use it */
    public record Report(List<String> errors, Map<String, Set<String>> missing) {}

    private static final Set<String> ANCHOR_KEYS = Set.of("anchor", "zone_anchor", "zone", "lane_anchors", "retreat");
    private static final Set<String> TEXT_KEYS = Set.of("text", "prompt", "refusal", "title", "subtitle");

    private final Chapter c;
    private final Known known;
    private final String file;
    private final List<String> errors = new ArrayList<>();
    private final Map<String, Set<String>> missing = new TreeMap<>();
    private final Set<String> flags = new HashSet<>();
    private final Set<String> sequences = new HashSet<>();
    private final Set<String> usable = new HashSet<>();
    private final Set<String> marks = new HashSet<>(Set.of("chapter", "step"));

    private ChapterCheck(Chapter c, Known known) {
        this.c = c;
        this.known = known;
        this.file = "chapter " + c.number();
    }

    public static Report check(Chapter chapter, Known known) {
        ChapterCheck x = new ChapterCheck(chapter, known);
        x.collect();
        x.check();
        return new Report(List.copyOf(x.errors), x.missing);
    }

    /** Every action in the file, wherever it stands. */
    public static List<Call> calls(Chapter chapter) {
        List<Call> out = new ArrayList<>();
        new ChapterCheck(chapter, new Known(null, null, null, null, null, null, null, null)).eachCall((at, call) -> out.add(call));
        return out;
    }

    private void collect() {
        eachCall((at, call) -> {
            if (call.id().equals("set_flag") && call.params().has("flag")) {
                flags.add(call.params().get("flag").getAsString());
            }
            if (call.id().equals("begin_sequence") && call.params().has("id")) {
                sequences.add(call.params().get("id").getAsString());
            }
        });
        for (Usable u : c.usables()) {
            usable.add(u.key());
            usable.add(u.anchor());
        }
        c.supplies().forEach(s -> usable.add(s.at()));
        marks.addAll(flags);
        marks.addAll(usable);
        marks.addAll(c.objectives().keySet());
        c.steps().forEach(s -> marks.add(s.id()));
        c.triggers().forEach(t -> marks.add(t.id()));
        c.choices().forEach(x -> marks.add(x.id()));
    }

    private void check() {
        text("title", c.title());
        text("subtitle", c.subtitle());
        for (Objective o : c.objectives().values()) {
            text("objective " + o.id(), o.text());
            o.markers().forEach(m -> place("objective " + o.id() + " marker", m));
            for (Need n : o.needs()) {
                item("objective " + o.id(), n.item());
                place("objective " + o.id() + " need", n.source());
                if (!n.source().equals("2/supply_locker") && c.supplies().stream().noneMatch(s -> s.at().equals(n.source()))) {
                    errors.add(file + ", objective " + o.id() + ": " + n.source() + " is not a supply of this chapter and cannot hand out " + n.item());
                }
            }
            if (c.steps().stream().noneMatch(s -> s.objectives().contains(o.id()) || s.also().contains(o.id()))) {
                errors.add(file + ": objective " + o.id() + " appears in no step");
            }
        }
        for (Usable u : c.usables()) {
            anchor("usable", u.anchor());
            text("usable " + u.key(), u.prompt());
            if (!u.refusal().isEmpty()) {
                text("usable " + u.key(), u.refusal());
            }
            Set<String> items = new HashSet<>(u.takes().keySet());
            if (!u.tool().isEmpty()) {
                items.add(u.tool());
            }
            for (String i : items) {
                item("usable " + u.key(), i);
                if (c.objectives().values().stream().flatMap(o -> o.needs().stream()).noneMatch(n -> n.item().equals(i))) {
                    errors.add(file + ", usable " + u.key() + ": needs " + i + ", but no objective lists it under \"needs\", so a lost one would never come back");
                }
            }
        }
        for (Supply s : c.supplies()) {
            place("supply", s.at());
            s.items().keySet().forEach(i -> item("supply " + s.at(), i));
            text("supply " + s.at(), "supplies.lasttrain." + s.at().replace('/', '.'));
            if (!s.refusal().isEmpty()) {
                text("supply " + s.at(), s.refusal());
            }
        }
        for (Choice x : c.choices()) {
            text("choice " + x.id(), "choice.lasttrain." + x.id());
            x.options().forEach(o -> text("choice " + x.id(), "choice.lasttrain." + x.id() + "." + o.id()));
        }
        if (c.retake().spawn() != null) {
            anchor("retake", c.retake().spawn());
        }
        for (Map<String, Integer> m : List.of(c.retake().each(), c.retake().once(), c.retake().locker())) {
            m.keySet().forEach(i -> item("retake", i));
        }
        eachCall(this::call);
        eachCond(this::condition);
    }

    private void call(String at, Call call) {
        if (known.actions != null && !known.actions.contains(call.id()) && !MissionMachine.ACTIONS.contains(call.id())) {
            missing("action " + call.id(), at);
        }
        JsonObject p = call.params();
        if (call.id().equals("end_sequence") && p.has("id") && !sequences.contains(p.get("id").getAsString())) {
            errors.add(file + ", " + at + ": no begin_sequence for \"" + p.get("id").getAsString() + "\"");
        }
        if (call.id().equals("play_radio") && known.radio != null) {
            String line = p.has("sound_id") ? p.get("sound_id").getAsString() : "";
            if (!known.radio.contains(line.startsWith("radio.") ? line.substring(6) : line)) {
                errors.add(file + ", " + at + ": no radio line \"" + line + "\"");
            }
        }
        if (call.id().equals("play_sound") && known.sounds != null && !known.sounds.contains(p.has("sound") ? p.get("sound").getAsString() : "")) {
            errors.add(file + ", " + at + ": no sound " + p.get("sound"));
        }
        names(at, p);
    }

    /** Checks parameters by their usual names, whichever action or condition they belong to. */
    private void names(String at, JsonObject p) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            String key = e.getKey();
            JsonElement v = e.getValue();
            if (ANCHOR_KEYS.contains(key)) {
                if (v.isJsonArray()) {
                    v.getAsJsonArray().forEach(a -> anchor(at, a.getAsString()));
                } else {
                    anchor(at, v.getAsString());
                }
            } else if (key.equals("part")) {
                part(at, v.getAsString());
            } else if (key.equals("anchor_or_part")) {
                place(at, v.getAsString());
            } else if (key.equals("items") && v.isJsonObject()) {
                v.getAsJsonObject().keySet().forEach(i -> item(at, i));
            } else if (TEXT_KEYS.contains(key) && v.isJsonPrimitive()) {
                text(at, v.getAsString());
            }
        }
    }

    private void condition(String at, Cond cond) {
        if (known.conditions != null && !known.conditions.contains(cond.id()) && !MissionMachine.CONDITIONS.contains(cond.id())) {
            missing("condition " + cond.id(), at);
        }
        JsonObject p = cond.params();
        switch (cond.id()) {
            case "interact_done", "interact_started" -> {
                String key = value(p, "anchor") + (p.has("id") ? "#" + value(p, "id") : "");
                if (!usable.contains(key)) {
                    errors.add(file + ", " + at + ": nothing can be used at \"" + key + "\"");
                }
            }
            case "flag" -> refer(at, "flag is never set", flags, value(p, "flag"));
            case "objective_done" -> refer(at, "unknown objective", c.objectives().keySet(), value(p, "id"));
            case "after" -> {
                if (p.has("since")) {
                    refer(at, "nothing marks the time of", marks, value(p, "since"));
                }
                if (!p.has("seconds")) {
                    errors.add(file + ", " + at + ": \"seconds\" is missing");
                }
            }
            case "choice_is" -> {
                Choice x = c.choices().stream().filter(y -> y.id().equals(value(p, "choice"))).findFirst().orElse(null);
                if (x == null || x.options().stream().noneMatch(o -> o.id().equals(value(p, "option")))) {
                    errors.add(file + ", " + at + ": no choice " + value(p, "choice") + " with option " + value(p, "option"));
                }
            }
            default -> {}
        }
        if (!Set.of("all_of", "any_of", "not").contains(cond.id())) {
            names(at, p);
        }
    }

    private void refer(String at, String complaint, Set<String> all, String name) {
        if (!all.contains(name)) {
            errors.add(file + ", " + at + ": " + complaint + " \"" + name + "\"");
        }
    }

    private static String value(JsonObject p, String key) {
        return p.has(key) ? p.get(key).getAsString() : "";
    }

    private void place(String at, String name) {
        if (name.indexOf('/') == 1) {
            part(at, name);
        } else {
            anchor(at, name);
        }
    }

    private void anchor(String at, String name) {
        if (known.anchors != null && !known.anchors.contains(name)) {
            errors.add(file + ", " + at + ": no map anchor \"" + name + "\"");
        }
    }

    private void part(String at, String name) {
        if (known.parts != null && !known.parts.contains(name)) {
            errors.add(file + ", " + at + ": no train part \"" + name + "\"");
        }
    }

    private void item(String at, String name) {
        if (known.items != null && !known.items.contains(name)) {
            missing("item " + name, at);
        }
    }

    private void text(String at, String key) {
        if (known.texts != null && !known.texts.contains(key)) {
            errors.add(file + ", " + at + ": no text for \"" + key + "\"");
        }
    }

    private void missing(String what, String at) {
        missing.computeIfAbsent(what, k -> new TreeSet<>()).add(file + " " + at);
    }

    // Walking the file

    private void eachCall(BiConsumer<String, Call> to) {
        calls("retake", c.retake().train(), to);
        calls("on_load", c.onLoad(), to);
        calls("on_finish", c.onFinish(), to);
        for (Usable u : c.usables()) {
            calls("usable " + u.key(), u.onStart(), to);
            calls("usable " + u.key(), u.onDone(), to);
        }
        c.objectives().values().forEach(o -> calls("objective " + o.id(), o.onDone(), to));
        for (Step s : c.steps()) {
            calls("step " + s.id(), s.onStart(), to);
            calls("step " + s.id(), s.onComplete(), to);
            for (Timeout t : s.timeouts()) {
                calls("step " + s.id() + " timeout", t.run(), to);
            }
        }
        for (Trigger t : c.triggers()) {
            calls("trigger " + t.id(), t.run(), to);
        }
        for (Choice x : c.choices()) {
            for (Option o : x.options()) {
                calls("choice " + x.id() + "." + o.id(), o.run(), to);
            }
        }
    }

    private static void calls(String at, List<Call> list, BiConsumer<String, Call> to) {
        list.forEach(call -> to.accept(at, call));
    }

    private void eachCond(BiConsumer<String, Cond> to) {
        for (Usable u : c.usables()) {
            conds("usable " + u.key(), u.when(), to);
            conds("usable " + u.key(), u.needs(), to);
        }
        c.supplies().forEach(s -> conds("supply " + s.at(), s.open(), to));
        for (Objective o : c.objectives().values()) {
            conds("objective " + o.id(), o.done(), to);
            conds("objective " + o.id(), o.show(), to);
            if (o.progress() != null) {
                o.progress().count().forEach(x -> conds("objective " + o.id() + " progress", x, to));
                if (o.progress().running() != null && !usable.contains(o.progress().running())) {
                    errors.add(file + ", objective " + o.id() + ": nothing can be used at \"" + o.progress().running() + "\"");
                }
            }
            o.needs().forEach(n -> conds("objective " + o.id() + " need", n.when(), to));
        }
        c.steps().forEach(s -> conds("step " + s.id(), s.until(), to));
        c.triggers().forEach(t -> conds("trigger " + t.id(), t.when(), to));
        c.choices().forEach(x -> x.options().forEach(o -> conds("choice " + x.id() + "." + o.id(), o.when(), to)));
        eachCall((at, call) -> conds(at, call.onlyIf(), to));
    }

    private static void conds(String at, @Nullable Cond cond, BiConsumer<String, Cond> to) {
        if (cond != null) {
            to.accept(at, cond);
            cond.children().forEach(x -> conds(at, x, to));
        }
    }

    /** One readable line for each missing thing. */
    public static List<String> describe(Map<String, Set<String>> missing) {
        List<String> out = new ArrayList<>();
        missing.forEach((what, where) -> {
            List<String> some = new ArrayList<>(new LinkedHashSet<>(where));
            out.add(what + ": used " + some.size() + " time(s), first in " + some.getFirst());
        });
        return out;
    }
}
