package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.core.LTSounds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

class SoundIdsTest {
    private static final JsonObject SOUNDS = Project.json(Project.ASSETS.resolve("sounds.json")).getAsJsonObject();
    private static final Pattern CALL =
        Pattern.compile("LTSounds\\s*\\.\\s*(?:get|exists|play|playOnTrain)\\s*\\((?:[^;\"]*?)\"([^\"]+)\"(\\s*\\+)?");

    @Test
    void everyEntryIsRegisteredAndItsFilesAreOggVorbis() throws IOException {
        Map<String, String> bad = new TreeMap<>();
        for (String id : SOUNDS.keySet()) {
            if (!LTSounds.exists(id) || !BuiltInRegistries.SOUND_EVENT.containsKey(com.thelasttrain.LastTrain.id(id))) {
                bad.put(id, "not registered");
            }
            for (JsonElement s : SOUNDS.getAsJsonObject(id).getAsJsonArray("sounds")) {
                String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
                if (!name.startsWith("lasttrain:")) {
                    bad.put(id, "uses a sound that is not ours: " + name);
                    continue;
                }
                Path f = Project.ASSETS.resolve("sounds/" + name.substring(10) + ".ogg");
                if (!Files.exists(f)) {
                    bad.put(id, "file missing: " + name);
                    continue;
                }
                byte[] head = new byte[64];
                try (var in = Files.newInputStream(f)) {
                    int n = in.readNBytes(head, 0, 64);
                    String h = new String(head, 0, n, java.nio.charset.StandardCharsets.ISO_8859_1);
                    if (!h.startsWith("OggS") || !h.contains("vorbis")) {
                        bad.put(id, "not Ogg Vorbis: " + name);
                    }
                }
            }
        }
        assertEquals(Map.of(), bad);
    }

    @Test
    void everySoundNamedInACallExists() {
        Map<String, String> missing = new TreeMap<>();
        for (Path f : Project.files(Project.JAVA, ".java")) {
            Matcher m = CALL.matcher(Project.code(f));
            while (m.find()) {
                String id = m.group(1);
                boolean prefix = m.group(2) != null; // "weapon." + name
                if (prefix ? SOUNDS.keySet().stream().noneMatch(k -> k.startsWith(id)) : !SOUNDS.has(id)) {
                    missing.put(id, Project.name(f));
                }
            }
        }
        assertEquals(Map.of(), missing);
    }

    /**
     * Sound ids also travel through constants, records and data files. Any string that looks like one of ours ("train.horn_blast") must be a
     * real id, unless it is an anchor, a file or a key of something else listed in not-sounds.txt.
     */
    @Test
    void everyStringThatLooksLikeASoundIsOne() {
        Set<String> groups = SOUNDS.keySet().stream().map(k -> k.substring(0, k.indexOf('.'))).collect(Collectors.toSet());
        Set<String> known = new TreeSet<>(Project.read(Project.ROOT.resolve("src/test/resources/not-sounds.txt")).lines()
            .map(l -> l.replaceAll("#.*", "").trim()).filter(l -> !l.isEmpty()).toList());
        known.addAll(Project.radioLines());
        Map<String, String> all = Project.javaStrings();
        for (Path f : Project.files(Project.RESOURCES, ".json")) {
            String n = Project.name(f);
            if (!n.endsWith("sounds.json") && !n.contains("/assets/lasttrain/") && !n.contains("/audio/")) {
                Set<String> s = new TreeSet<>();
                Project.strings(Project.json(f), s);
                s.forEach(v -> all.putIfAbsent(v, n));
            }
        }
        Map<String, String> wrong = new TreeMap<>();
        all.forEach((v, where) -> {
            int dot = v.indexOf('.');
            if (dot > 0 && v.matches("[a-z0-9_]+(\\.[a-z0-9_]+)+") && groups.contains(v.substring(0, dot)) && !SOUNDS.has(v)
                && !v.contains("lasttrain") && !v.contains("minecraft") && !com.thelasttrain.core.Anchors.exists(v) && !known.contains(v)
                && !v.matches(".*\\.(json|png|ogg|txt|csv|vsh|fsh)")) {
                wrong.put(v, where);
            }
        });
        assertEquals(Map.of(), wrong);
    }

    @Test
    void everySubtitleHasText() {
        Set<String> missing = new TreeSet<>();
        JsonObject lang = Lang.merged();
        for (String id : SOUNDS.keySet()) {
            JsonObject o = SOUNDS.getAsJsonObject(id);
            if (!o.has("subtitle") || !lang.has(o.get("subtitle").getAsString())) {
                missing.add(id);
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void everyRadioLineIsRecorded() {
        Set<String> lines = Project.radioLines();
        assertTrue(lines.size() > 50, "only " + lines.size() + " radio lines in the script");
        assertEquals(Set.of(), lines.stream().filter(l -> !SOUNDS.has(Project.radioSound(l))).collect(Collectors.toSet()));
    }

    @Test
    void theDesignDocumentsSoundsExist() {
        String assets = Project.read(Project.ROOT.resolve("docs/ASSETS.md"));
        String section = assets.substring(assets.indexOf("## 7."));
        Set<String> missing = new TreeSet<>();
        int n = 0;
        for (String line : section.split("\n")) {
            if (line.startsWith("| `")) {
                Matcher m = Pattern.compile("`([a-z_]+\\.[a-z0-9_]+)`").matcher(line.substring(0, line.indexOf('|', 2)));
                while (m.find()) {
                    n++;
                    if (!SOUNDS.has(m.group(1)) && !Project.radioLines().contains(m.group(1))) {
                        missing.add(m.group(1));
                    }
                }
            }
        }
        assertTrue(n > 60, "only " + n + " ids found in ASSETS.md; has its format changed?");
        assertEquals(Set.of(), missing);
    }
}
