package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.train.TrainView;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every name a chapter file uses must exist in the running mod: actions, conditions, places, parts, items, sounds, effects and texts. */
class ChapterFilesTest {
    private static final Set<String> MUSIC = Set.of("exploration", "suspense", "combat", "chase", "boss", "ending");
    private static final Set<String> MOBS = Set.of("infected", "runner", "crawler", "stalker");
    private static final Set<String> PLACE_KEYS = Set.of("anchor", "zone_anchor", "anchor_or_part", "at", "spawn", "source", "zone", "retreat",
        "lane_anchors", "markers");
    private static final Set<String> TEXT_KEYS = Set.of("title", "subtitle", "prompt", "refusal", "text", "subtitle_key", "speaker_key");
    private static final Set<String> ITEM_MAPS = Set.of("items", "each", "once", "locker");
    /** Living creatures of all waves together; more than this endangers 20 ticks a second. */
    private static final int HIGHEST_CAP = 16;

    /** Ids the teams promised each other. One of these that nobody registered yet is late; any other is a mistake. */
    private static final String CONTRACT = Project.read(Project.ROOT.resolve("docs/reference/missions-contract.md"));

    private final List<String> problems = new ArrayList<>();
    private final Set<String> awaited = new TreeSet<>();
    private final Set<String> usables = new HashSet<>();
    private Chapter chapter;

    private static Path file(int n) {
        return Project.DATA.resolve(String.format(Locale.ROOT, "chapters/ch%02d.json", n));
    }

    private static Set<String> effects() {
        Set<String> out = new TreeSet<>();
        Matcher m = Pattern.compile("\\| `(fx\\.[a-z_]+)`").matcher(Project.read(Project.ROOT.resolve("docs/ASSETS.md")));
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    private static final Set<String> EFFECTS = effects();

    private static boolean place(String name) {
        return name.matches("[0-3]/[a-z_]+")
            ? TrainView.defOf(name.charAt(0) - '0').raw.getAsJsonObject("parts").has(name.substring(2)) : Anchors.exists(name);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
    void everyReferenceExists(int n) throws Exception {
        Project.delivered(java.nio.file.Files.exists(file(n)), "chapter " + n);
        JsonObject json = Project.json(file(n)).getAsJsonObject();
        chapter = ChapterParser.parse("chapter " + n, json);
        assertEquals(n, chapter.number());
        chapter.usables().forEach(u -> {
            usables.add(u.key());
            usables.add(u.anchor());
        });
        walk(json, "", "");
        for (Chapter.Objective o : chapter.objectives().values()) {
            for (Chapter.Need need : o.needs()) {
                boolean stocked = need.source().matches("[0-3]/.*") || chapter.supplies().stream().anyMatch(s -> s.at().equals(need.source()));
                if (!stocked) {
                    problems.add("objective " + o.id() + ": replacements come from " + need.source() + ", which is no supply station of this chapter");
                }
            }
        }
        assertTrue(problems.isEmpty(), "chapter " + n + ":\n  " + String.join("\n  ", new TreeSet<>(problems)));
        Project.delivered(awaited.isEmpty(), "code for " + awaited);
    }

    private void unregistered(String kind, String id, String at) {
        if (CONTRACT.contains("`" + id + "`")) {
            awaited.add(id);
        } else {
            problems.add(at + ": nobody registered the " + kind + " " + id + ", and missions-contract.md does not mention it");
        }
    }

    private void walk(JsonElement e, String key, String at) {
        if (e.isJsonArray()) {
            for (int i = 0; i < e.getAsJsonArray().size(); i++) {
                walk(e.getAsJsonArray().get(i), key, at + "[" + i + "]");
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (ITEM_MAPS.contains(key)) {
                o.keySet().forEach(k -> item(k, at));
                return;
            }
            if (o.has("action")) {
                action(o, at);
            } else if (o.has("is")) {
                condition(o, at);
            }
            boolean cap = o.has("type") && o.get("type").getAsString().endsWith("speed_cap"); // its "source" is a name for the cap
            o.asMap().forEach((k, v) -> {
                if (!cap || !k.equals("source")) {
                    walk(v, k, at + "." + k);
                }
            });
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String v = e.getAsString();
            if (PLACE_KEYS.contains(key) && !place(v)) {
                problems.add(at + ": no place called " + v);
            } else if (TEXT_KEYS.contains(key) && !Lang.merged().has(v)) {
                problems.add(at + ": no text for " + v);
            } else if (key.equals("part") && !place(v) && !v.matches("[0-3]/hull")) {
                problems.add(at + ": no train part " + v);
            } else if (key.equals("item")) {
                item(v, at);
            }
        }
    }

    private void item(String id, String at) {
        if (!BuiltInRegistries.ITEM.containsKey(LastTrain.id(id.replace("lasttrain:", "")))) {
            problems.add(at + ": no item " + id);
        }
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private void action(JsonObject o, String at) {
        String id = text(o, "action");
        if (!ActionRegistry.ids().contains(id) && !MissionMachine.ACTIONS.contains(id)) {
            unregistered("action", id, at);
        }
        switch (id) {
            case "set_music" -> {
                if (!MUSIC.contains(text(o, "state"))) {
                    problems.add(at + ": music state " + text(o, "state"));
                }
            }
            case "spawn_wave" -> {
                if (!MOBS.contains(text(o, "mob"))) {
                    problems.add(at + ": creature " + text(o, "mob"));
                }
                if (!o.has("cap") || o.get("cap").getAsInt() > HIGHEST_CAP) {
                    problems.add(at + ": a wave needs a cap of at most " + HIGHEST_CAP);
                }
            }
            case "spawn_boss" -> {
                if (!Set.of("brute", "colossus").contains(text(o, "boss_id"))) {
                    problems.add(at + ": boss " + text(o, "boss_id"));
                }
            }
            case "play_radio" -> {
                String sound = o.has("sound_id") ? text(o, "sound_id") : text(o, "id");
                String line = sound == null || sound.startsWith("radio.") ? sound : "radio." + sound;
                if (line == null || !Project.radioLines().contains(line) || !LTSounds.exists(Project.radioSound(line))) {
                    problems.add(at + ": radio line " + sound);
                }
            }
            case "play_sound" -> {
                String sound = o.has("sound") ? text(o, "sound") : o.has("sound_id") ? text(o, "sound_id") : text(o, "id");
                if (sound == null || !LTSounds.exists(sound)) {
                    problems.add(at + ": sound " + sound);
                }
            }
            case "play_fx" -> {
                String fx = o.has("fx_id") ? text(o, "fx_id") : text(o, "id");
                if (!EFFECTS.contains(fx)) {
                    problems.add(at + ": effect " + fx);
                }
            }
            default -> {}
        }
    }

    private void condition(JsonObject o, String at) {
        String id = text(o, "is");
        if (!ConditionRegistry.ids().contains(id) && !MissionMachine.CONDITIONS.contains(id)) {
            unregistered("condition", id, at);
        }
        switch (id) {
            case "interact_done", "interact_started" -> {
                String key = text(o, "id") == null ? text(o, "anchor") : text(o, "anchor") + "#" + text(o, "id");
                boolean station = chapter.supplies().stream().anyMatch(s -> s.at().equals(text(o, "anchor")));
                if (!usables.contains(key) && !station) {
                    problems.add(at + ": waits for " + key + ", which nobody can use in this chapter");
                }
            }
            case "objective_done" -> {
                String ob = text(o, "id") == null ? text(o, "objective") : text(o, "id");
                if (!chapter.objectives().containsKey(ob)) {
                    problems.add(at + ": unknown objective " + ob);
                }
            }
            case "choice_is" -> {
                String c = text(o, "choice") == null ? text(o, "id") : text(o, "choice");
                boolean here = chapter.choices().stream().anyMatch(x -> x.id().equals(c) && x.options().stream().anyMatch(p -> p.id().equals(text(o, "option"))));
                if (!here && chapter.choices().stream().anyMatch(x -> x.id().equals(c))) {
                    problems.add(at + ": choice " + c + " has no option " + text(o, "option"));
                }
            }
            default -> {}
        }
    }

    /** Retakes start in the middle of the story. Each must begin where the chapter before it ended, and the line must only go forward. */
    @Test
    void chaptersFollowEachOtherAlongTheLine() throws Exception {
        double last = 0;
        for (int n = 1; n <= 8; n++) {
            Project.delivered(java.nio.file.Files.exists(file(n)), "chapter " + n);
            Chapter c = ChapterParser.parse("chapter " + n, Project.json(file(n)));
            assertTrue(c.retake().s() > last, "chapter " + n + " starts at s=" + c.retake().s() + ", not after s=" + last);
            last = c.retake().s();
        }
    }

    /** A flag somebody waits for must be set somewhere, in this chapter or another. */
    @Test
    void everyFlagIsSetSomewhere() {
        Set<String> set = new TreeSet<>();
        Map<String, String> read = new TreeMap<>();
        for (int n = 1; n <= 8; n++) {
            Project.delivered(java.nio.file.Files.exists(file(n)), "chapter " + n);
            flags(Project.json(file(n)), set, read, "chapter " + n);
        }
        read.keySet().removeAll(set);
        read.keySet().removeIf(f -> Project.javaStrings().containsKey(f)); // set from code
        assertEquals(Map.of(), read);
    }

    private static void flags(JsonElement e, Set<String> set, Map<String, String> read, String where) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> flags(x, set, read, where));
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            String f = text(o, "flag") == null ? text(o, "id") : text(o, "flag");
            if ("set_flag".equals(text(o, "action"))) {
                set.add(f);
            } else if ("flag".equals(text(o, "is"))) {
                read.put(f, where);
            }
            o.asMap().values().forEach(x -> flags(x, set, read, where));
        }
    }
}
