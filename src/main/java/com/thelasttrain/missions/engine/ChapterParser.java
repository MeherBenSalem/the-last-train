package com.thelasttrain.missions.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Choice;
import com.thelasttrain.missions.engine.Chapter.Cond;
import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Objective;
import com.thelasttrain.missions.engine.Chapter.Option;
import com.thelasttrain.missions.engine.Chapter.Progress;
import com.thelasttrain.missions.engine.Chapter.Retake;
import com.thelasttrain.missions.engine.Chapter.Step;
import com.thelasttrain.missions.engine.Chapter.Supply;
import com.thelasttrain.missions.engine.Chapter.Timeout;
import com.thelasttrain.missions.engine.Chapter.Trigger;
import com.thelasttrain.missions.engine.Chapter.Usable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/**
 * Reads data/lasttrain/lasttrain/chapters/chNN.json. Every mistake is collected with its place in the file; a file with mistakes is refused.
 *
 * <pre>
 * { "chapter": 1, "title": "key", "subtitle": "key",
 *   "retake": { "s": 90, "speed": 0, "spawn": "anchor", "train": [actions], "each": {item: n}, "once": {}, "locker": {} },
 *   "on_load": [actions], "on_finish": [actions],
 *   "usables": [ { "anchor", "id", "side", "prompt", "hold_s", "runs_s", "guard", "when", "needs", "refusal", "on_start", "on_done" } ],
 *   "supplies": [ { "at", "items": {item: n}, "open": condition, "refusal" } ],
 *   "objectives": [ { "id", "text", "optional", "done", "show", "progress", "markers", "needs", "on_done" } ],
 *   "steps": [ { "id", "objectives": [ids], "also": [ids], "until", "on_start", "on_complete", "timeouts": [ { "after_s", "repeat_s", "finish", "do" } ] } ],
 *   "triggers": [ { "id", "when", "calm", "do" } ],
 *   "choices": [ { "id", "options": [ { "id", "when", "do" } ] } ] }
 *
 * action:    { "action": "spawn_wave", "delay_s": 12, "if": condition, ...parameters }
 * condition: { "is": "train_past_s", ...parameters }, { "all_of": [..] }, { "any_of": [..] }, { "not": condition }
 * </pre>
 *
 * Any object may carry a "comment".
 */
public final class ChapterParser {
    /** The file cannot be used. {@link #problems} says why, one line each. */
    public static final class BadChapter extends Exception {
        public final List<String> problems;

        BadChapter(String file, List<String> problems) {
            super(file + " has " + problems.size() + " problem(s):\n  " + String.join("\n  ", problems));
            this.problems = List.copyOf(problems);
        }
    }

    private final String file;
    private final List<String> problems = new ArrayList<>();

    private ChapterParser(String file) {
        this.file = file;
    }

    public static Chapter parse(String file, JsonElement json) throws BadChapter {
        ChapterParser p = new ChapterParser(file);
        Chapter c = null;
        try {
            c = p.chapter(p.object(json, "file"));
        } catch (RuntimeException e) {
            p.problem("file", "unreadable: " + e.getMessage());
        }
        if (!p.problems.isEmpty()) {
            throw new BadChapter(file, p.problems);
        }
        return c;
    }

    /** Reads a list of actions from another file, such as the director's encounters. {@code o} holds it under {@code key}. */
    public static List<Call> actions(String file, JsonObject o, String key) throws BadChapter {
        ChapterParser p = new ChapterParser(file);
        List<Call> out = p.calls(o, key, key);
        if (!p.problems.isEmpty()) {
            throw new BadChapter(file, p.problems);
        }
        return out;
    }

    /** Reads a single action, without complaints. */
    public static Call call(JsonObject json) {
        return new ChapterParser("command").call(json, "action");
    }

    /** Reads a single condition whose parameters are in {@code json}. */
    public static Cond condition(String id, JsonObject json) {
        JsonObject o = json.deepCopy();
        if (!o.has(id)) {
            o.addProperty("is", id);
        }
        return new ChapterParser("command").condition(o, "condition");
    }

    /** Reads back an action that was saved while it waited for its delay. */
    static Call savedCall(JsonObject json) {
        return new ChapterParser("saved state").call(json, "pending");
    }

    private void problem(String at, String what) {
        problems.add(at + ": " + what);
    }

    private Chapter chapter(JsonObject o) {
        keys(o, "file", "chapter", "title", "subtitle", "retake", "on_load", "on_finish", "usables", "supplies", "objectives", "steps", "triggers", "choices");
        Map<String, Objective> objectives = new LinkedHashMap<>();
        for (Objective ob : list(o, "objectives", "file", this::objective)) {
            if (objectives.put(ob.id(), ob) != null) {
                problem("objectives", "\"" + ob.id() + "\" is defined twice");
            }
        }
        List<Step> steps = list(o, "steps", "file", this::step);
        if (steps.isEmpty()) {
            problem("file", "a chapter needs at least one step");
        }
        for (Step s : steps) {
            Stream.concat(s.objectives().stream(), s.also().stream()).filter(id -> !objectives.containsKey(id))
                .forEach(id -> problem("step " + s.id(), "unknown objective \"" + id + "\""));
            if (s.until() == null && s.objectives().stream().noneMatch(id -> objectives.containsKey(id) && !objectives.get(id).optional())) {
                problem("step " + s.id(), "nothing ends it: add a required objective or \"until\"");
            }
        }
        List<Trigger> triggers = list(o, "triggers", "file", this::trigger);
        List<Choice> choices = list(o, "choices", "file", this::choice);
        List<Usable> usables = list(o, "usables", "file", this::usable);
        List<Supply> supplies = list(o, "supplies", "file", this::supply);
        unique("steps", steps.stream().map(Step::id).toList());
        unique("triggers", triggers.stream().map(Trigger::id).toList());
        unique("choices", choices.stream().map(Choice::id).toList());
        unique("usables", usables.stream().map(Usable::key).toList());
        unique("supplies", supplies.stream().map(Supply::at).toList());
        return new Chapter((int) number(o, "chapter", "file", 0, 1), text(o, "title", "file"), text(o, "subtitle", "file"),
            retake(child(o, "retake", "file")), calls(o, "on_load", "file"), calls(o, "on_finish", "file"), usables, supplies, objectives, steps, triggers,
            choices);
    }

    private void unique(String where, List<String> ids) {
        ids.stream().filter(id -> ids.indexOf(id) != ids.lastIndexOf(id)).distinct().forEach(id -> problem(where, "\"" + id + "\" is defined twice"));
    }

    private Retake retake(JsonObject o) {
        String at = "retake";
        keys(o, at, "s", "speed", "spawn", "train", "each", "once", "locker");
        return new Retake(number(o, "s", at, 0, 0), number(o, "speed", at, 0, null), optionalText(o, "spawn"), calls(o, "train", at), items(o, "each", at),
            items(o, "once", at), items(o, "locker", at));
    }

    private Objective objective(JsonObject o, String at) {
        keys(o, at, "id", "text", "optional", "done", "show", "progress", "markers", "needs", "on_done");
        String id = text(o, "id", at);
        String text = optionalText(o, "text");
        return new Objective(id, text == null ? "objective.lasttrain." + id : text, flag(o, "optional"), required(o, "done", at), optional(o, "show", at),
            progress(o, at), texts(o, "markers", at), list(o, "needs", at, this::need), calls(o, "on_done", at));
    }

    @Nullable
    private Progress progress(JsonObject owner, String at) {
        if (!owner.has("progress")) {
            return null;
        }
        at += ".progress";
        JsonObject o = object(owner.get("progress"), at);
        keys(o, at, "goal", "value", "from", "to", "count", "running");
        String value = optionalText(o, "value");
        String running = optionalText(o, "running");
        List<Cond> count = conditions(o, "count", at);
        if ((value != null ? 1 : 0) + (running != null ? 1 : 0) + (count.isEmpty() ? 0 : 1) != 1) {
            problem(at, "give exactly one of \"value\", \"count\" and \"running\"");
        }
        double from = number(o, "from", at, null, 0);
        double to = number(o, "to", at, null, 1);
        if (to <= from) {
            problem(at, "\"to\" must be above \"from\"");
        }
        return new Progress((int) number(o, "goal", at, 1, count.isEmpty() ? null : count.size()), value, from, to, count, running);
    }

    private Need need(JsonObject o, String at) {
        keys(o, at, "item", "count", "source", "key", "when");
        return new Need(text(o, "item", at), (int) number(o, "count", at, 1, 1), text(o, "source", at), flag(o, "key"), optional(o, "when", at));
    }

    private Step step(JsonObject o, String at) {
        keys(o, at, "id", "objectives", "also", "until", "on_start", "on_complete", "timeouts");
        return new Step(text(o, "id", at), texts(o, "objectives", at), texts(o, "also", at), optional(o, "until", at), calls(o, "on_start", at), calls(o, "on_complete", at),
            list(o, "timeouts", at, this::timeout));
    }

    private Timeout timeout(JsonObject o, String at) {
        keys(o, at, "after_s", "repeat_s", "finish", "do");
        return new Timeout(number(o, "after_s", at, 1, null), number(o, "repeat_s", at, 0, 0), flag(o, "finish"), calls(o, "do", at));
    }

    private Trigger trigger(JsonObject o, String at) {
        keys(o, at, "id", "when", "calm", "do");
        return new Trigger(text(o, "id", at), required(o, "when", at), flag(o, "calm"), calls(o, "do", at));
    }

    private Choice choice(JsonObject o, String at) {
        keys(o, at, "id", "options");
        List<Option> options = list(o, "options", at, (x, a) -> {
            keys(x, a, "id", "when", "do");
            return new Option(text(x, "id", a), required(x, "when", a), calls(x, "do", a));
        });
        if (options.size() < 2) {
            problem(at, "a choice needs at least two options");
        }
        return new Choice(text(o, "id", at), options);
    }

    private Usable usable(JsonObject o, String at) {
        keys(o, at, "anchor", "id", "side", "prompt", "hold_s", "runs_s", "guard", "tool", "takes", "when", "needs", "refusal", "on_start", "on_done");
        String side = optionalText(o, "side");
        if (side != null && !Set.of("left", "right").contains(side)) {
            problem(at, "\"side\" is left or right");
        }
        String id = optionalText(o, "id");
        if (o.has("needs") != o.has("refusal")) {
            problem(at, "\"needs\" and \"refusal\" belong together, so that players learn why it does not work");
        }
        String tool = optionalText(o, "tool");
        return new Usable(text(o, "anchor", at), id == null ? "" : id, side == null ? "" : side, text(o, "prompt", at), number(o, "hold_s", at, 0, 0),
            number(o, "runs_s", at, 0, 0), number(o, "guard", at, 0, 0), tool == null ? "" : tool, items(o, "takes", at), optional(o, "when", at), optional(o, "needs", at),
            o.has("refusal") ? text(o, "refusal", at) : "", calls(o, "on_start", at), calls(o, "on_done", at));
    }

    private Supply supply(JsonObject o, String at) {
        keys(o, at, "at", "items", "open", "refusal");
        if (o.has("open") != o.has("refusal")) {
            problem(at, "\"open\" and \"refusal\" belong together, so that players learn why it is locked");
        }
        return new Supply(text(o, "at", at), items(o, "items", at), optional(o, "open", at), o.has("refusal") ? text(o, "refusal", at) : "");
    }

    private List<Call> calls(JsonObject o, String key, String at) {
        return list(o, key, at, this::call);
    }

    private Call call(JsonObject o, String at) {
        return new Call(text(o, "action", at), o, number(o, "delay_s", at, 0, 0), optional(o, "if", at));
    }

    private Cond required(JsonObject o, String key, String at) {
        if (!o.has(key)) {
            problem(at, "\"" + key + "\" is missing");
            return new Cond("any_of", new JsonObject(), List.of());
        }
        return condition(object(o.get(key), at + "." + key), at + "." + key);
    }

    @Nullable
    private Cond optional(JsonObject o, String key, String at) {
        return o.has(key) ? condition(object(o.get(key), at + "." + key), at + "." + key) : null;
    }

    private Cond condition(JsonObject o, String at) {
        for (String group : new String[] {"all_of", "any_of"}) {
            if (o.has(group)) {
                keys(o, at, group);
                List<Cond> children = conditions(o, group, at);
                if (children.isEmpty()) {
                    problem(at, "\"" + group + "\" is empty");
                }
                return new Cond(group, o, children);
            }
        }
        if (o.has("not")) {
            keys(o, at, "not");
            return new Cond("not", o, List.of(condition(object(o.get("not"), at + ".not"), at + ".not")));
        }
        return new Cond(text(o, "is", at), o, List.of());
    }

    private List<Cond> conditions(JsonObject o, String key, String at) {
        return list(o, key, at, this::condition);
    }

    // Plain JSON access with readable complaints.

    private void keys(JsonObject o, String at, String... allowed) {
        for (String k : o.keySet()) {
            if (!k.equals("comment") && !List.of(allowed).contains(k)) {
                problem(at, "unknown entry \"" + k + "\"; possible: " + String.join(", ", allowed));
            }
        }
    }

    private JsonObject object(JsonElement e, String at) {
        if (e != null && e.isJsonObject()) {
            return e.getAsJsonObject();
        }
        problem(at, "expected { ... }");
        return new JsonObject();
    }

    private JsonObject child(JsonObject o, String key, String at) {
        return object(o.get(key), at + "." + key);
    }

    private <T> List<T> list(JsonObject o, String key, String at, BiFunction<JsonObject, String, T> read) {
        if (!o.has(key)) {
            return List.of();
        }
        String here = at.equals("file") ? key : at + "." + key;
        if (!o.get(key).isJsonArray()) {
            problem(here, "expected [ ... ]");
            return List.of();
        }
        List<T> out = new ArrayList<>();
        JsonArray a = o.getAsJsonArray(key);
        for (int i = 0; i < a.size(); i++) {
            String name = here + "[" + i + "]";
            JsonObject item = object(a.get(i), name);
            for (String label : new String[] {"id", "anchor", "at"}) {
                if (item.has(label) && item.get(label).isJsonPrimitive()) {
                    name = here + "[" + i + " " + item.get(label).getAsString() + "]";
                    break;
                }
            }
            out.add(read.apply(item, name));
        }
        return List.copyOf(out);
    }

    private List<String> texts(JsonObject o, String key, String at) {
        if (!o.has(key)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        if (!o.get(key).isJsonArray()) {
            problem(at + "." + key, "expected a list of names");
            return out;
        }
        for (JsonElement e : o.getAsJsonArray(key)) {
            if (e.isJsonPrimitive()) {
                out.add(e.getAsString());
            } else {
                problem(at + "." + key, "expected a list of names");
            }
        }
        return List.copyOf(out);
    }

    private Map<String, Integer> items(JsonObject o, String key, String at) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (o.has(key)) {
            object(o.get(key), at + "." + key).entrySet().forEach(e -> {
                int n = e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsInt() : 0;
                if (n < 1) {
                    problem(at + "." + key, "\"" + e.getKey() + "\" needs a count of at least 1");
                }
                out.put(e.getKey(), n);
            });
        }
        return out;
    }

    private String text(JsonObject o, String key, String at) {
        String t = optionalText(o, key);
        if (t == null || t.isBlank()) {
            problem(at, "\"" + key + "\" is missing");
            return "";
        }
        return t;
    }

    @Nullable
    private static String optionalText(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private static boolean flag(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }

    /** @param fallback null when the number must be there */
    private double number(JsonObject o, String key, String at, @Nullable Integer least, @Nullable Integer fallback) {
        if (!o.has(key)) {
            if (fallback == null) {
                problem(at, "\"" + key + "\" is missing");
                return 1;
            }
            return fallback;
        }
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            problem(at, "\"" + key + "\" must be a number");
            return 1;
        }
        double v = e.getAsDouble();
        if (least != null && v < least) {
            problem(at, "\"" + key + "\" must be at least " + least);
        }
        return v;
    }
}
