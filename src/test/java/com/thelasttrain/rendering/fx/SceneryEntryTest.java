package com.thelasttrain.rendering.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.environment.EnvironmentData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The scenery files of the mod: a value of the wrong type once stopped the game of every player who came near it. */
class SceneryEntryTest {
    private static final String MAP = "/lasttrain/route/scenery.json";

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    /** Building an entry reads every value that tick and render use. */
    private static void problems(JsonObject file, String name, List<String> out) {
        int i = 0;
        for (JsonElement e : file.getAsJsonArray("items")) {
            try {
                new SceneryEntry(e.getAsJsonObject(), true);
            } catch (RuntimeException x) {
                out.add(name + ", item " + i + ": " + x + " in " + e);
            }
            i++;
        }
        assertTrue(i > 0, name + " is empty");
    }

    @Test
    void everyEntryOfTheRealFilesCanBeUsed() {
        List<String> bad = new ArrayList<>();
        problems(EnvironmentData.find(MAP), "route/scenery.json", bad);
        problems(EnvironmentData.load("scenery"), "environment/scenery.json", bad);
        for (Map.Entry<String, JsonElement> e : EnvironmentData.load("scenery_blocks").getAsJsonObject("blocks").entrySet()) {
            try {
                new SceneryEntry(e.getValue().getAsJsonObject(), false);
            } catch (RuntimeException x) {
                bad.add("environment/scenery_blocks.json, " + e.getKey() + ": " + x);
            }
        }
        assertEquals("", String.join("\n", bad));
    }

    @Test
    void trueAndFalseCountAsOneAndZero() {
        assertTrue(new SceneryEntry(json("{\"kind\":\"fire\",\"pos\":[1,2,3],\"smoke\":true}"), true).smoke);
        assertFalse(new SceneryEntry(json("{\"kind\":\"fire\",\"pos\":[1,2,3],\"smoke\":false}"), true).smoke);
        assertFalse(new SceneryEntry(json("{\"kind\":\"fire\",\"pos\":[1,2,3],\"smoke\":0}"), true).smoke);
        assertFalse(new SceneryEntry(json("{\"kind\":\"lighthouse\",\"anchor\":\"a\",\"on\":false}"), true).on);
    }

    @Test
    void badEntriesAreLeftOutAndTheOthersStay() {
        List<SceneryEntry> read = SceneryEntry.read(json("""
            {"items": [
              {"kind": "fire", "pos": [1, 2, 3], "radius": "wide"},
              {"kind": "fire", "pos": [1, 2]},
              {"kind": "fire"},
              {"kind": "bonfire", "pos": [1, 2, 3]},
              {"kind": "lamp", "pos": [1, 2, 3], "color": "red"},
              {"kind": "lamp", "pos": [1, 2, 3], "power": [1]},
              {"kind": "explosion", "pos": [1, 2, 3], "every": 0},
              {"kind": "machine", "pos": [1, 2, 3], "type": "mill"},
              7,
              {"kind": "fire", "pos": [4, 5, 6], "radius": 2}
            ]}"""), "test");
        assertEquals(1, read.size());
        assertEquals(4, read.getFirst().pos[0]);
        assertEquals(0, SceneryEntry.read(json("{}"), "test").size());
    }
}
