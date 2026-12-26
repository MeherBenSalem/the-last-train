package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.train.TrainView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

/** The automated crew's plan (tools/qa/crew/plan.json) against the chapters, so that a changed chapter is noticed before a long session fails. */
class CrewPlanTest {
    private final Map<String, String> wrong = new TreeMap<>();

    private static final Set<String> DOES = Set.of("use", "take", "carry", "go", "drive", "fight", "wait", "guard", "shoot");

    @Test
    void thePlanFitsTheChapters() throws Exception {
        JsonObject plan = Project.json(Project.ROOT.resolve("tools/qa/crew/plan.json")).getAsJsonObject();
        Set<String> objectives = new TreeSet<>();
        for (int n = 1; n <= 8; n++) {
            Path f = Project.DATA.resolve(String.format(Locale.ROOT, "chapters/ch%02d.json", n));
            Project.delivered(Files.exists(f), "chapter " + n);
            Chapter c = ChapterParser.parse("chapter " + n, Project.json(f));
            objectives.addAll(c.objectives().keySet());
            for (String id : c.objectives().keySet()) {
                if (!plan.has(id)) {
                    wrong.put(id, "has no plan");
                    continue;
                }
                for (JsonElement a : plan.getAsJsonArray(id)) {
                    if (a.getAsJsonObject().has("after")) {
                        for (JsonElement o : a.getAsJsonObject().getAsJsonArray("after")) {
                            if (!c.objectives().containsKey(o.getAsString()) || o.getAsString().equals(id)) {
                                wrong.put(id, "waits for " + o);
                            }
                        }
                    }
                    for (JsonElement s : a.getAsJsonObject().getAsJsonArray("steps")) {
                        step(c, id, s.getAsJsonObject());
                    }
                }
            }
        }
        for (String name : new String[] {"chaos_depot", "chaos_forest", "chaos_boss"}) {
            for (JsonElement e : Project.json(Project.ROOT.resolve("tools/qa/crew/" + name + ".json")).getAsJsonObject().getAsJsonArray("chaos")) {
                mishap(objectives, e.getAsJsonObject());
            }
        }
        plan.keySet().stream().filter(k -> !objectives.contains(k)).forEach(k -> wrong.put(k, "is no objective any more"));
        assertEquals(Map.of(), wrong);
    }

    private void mishap(Set<String> objectives, JsonObject rule) {
        String name = rule.get("name").getAsString();
        for (String part : new String[] {"when", "expect"}) {
            JsonObject o = rule.getAsJsonObject(part);
            if (o.has("objective") && !objectives.contains(o.get("objective").getAsString())) {
                wrong.put(name, "no objective " + o.get("objective"));
            }
        }
        JsonObject what = rule.getAsJsonObject("do");
        if (what.has("at") && !Anchors.exists(what.get("at").getAsString())) {
            wrong.put(name, "no place " + what.get("at"));
        }
        if (what.has("lose_items") && !BuiltInRegistries.ITEM.containsKey(LastTrain.id(what.get("lose_items").getAsString()))) {
            wrong.put(name, "no item " + what.get("lose_items"));
        }
    }

    private void step(Chapter c, String objective, JsonObject s) {
        if (s.has("item") && !BuiltInRegistries.ITEM.containsKey(LastTrain.id(s.get("item").getAsString()))) {
            wrong.put(objective, "no item " + s.get("item"));
        }
        if (!DOES.contains(s.get("do").getAsString())) {
            wrong.put(objective, "bots cannot do " + s.get("do"));
        }
        for (String key : new String[] {"id", "from", "to", "anchor"}) {
            if (!s.has(key) || s.getAsJsonPrimitive(key).isNumber()) {
                continue;
            }
            String v = s.get(key).getAsString();
            if (v.matches("[0-3]/[^|]*")) {
                JsonObject def = TrainView.defOf(v.charAt(0) - '0').raw;
                String part = v.substring(2);
                boolean mount = def.has("mounts") && def.getAsJsonObject("mounts").has(part);
                if (!def.getAsJsonObject("parts").has(part) && !mount) {
                    wrong.put(objective, "no train part " + v);
                }
            } else if (key.equals("id")) {
                if (c.usables().stream().noneMatch(u -> u.key().equals(v))) {
                    wrong.put(objective, v + " cannot be used in this chapter");
                }
            } else if (key.equals("from")) {
                String item = s.get("item").getAsString();
                for (String one : v.split("\\|")) { // the first one that has it
                    if (!one.matches("[0-3]/.*") && c.supplies().stream().noneMatch(x -> x.at().equals(one) && x.items().containsKey(item))) {
                        wrong.put(objective, one + " does not hold " + item + " in this chapter");
                    }
                }
            } else if (!Anchors.exists(v)) {
                wrong.put(objective, "no place " + v);
            }
        }
    }
}
