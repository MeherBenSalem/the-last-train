package com.thelasttrain.creatures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.core.Anchors;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Every spawn_wave the chapters contain must be one that this module understands. */
class SpawnWaveTest {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static void waves(JsonElement e, Consumer<JsonObject> found) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("action") && o.get("action").isJsonPrimitive() && o.get("action").getAsString().equals("spawn_wave")) {
                found.accept(o);
            }
            o.entrySet().forEach(x -> waves(x.getValue(), found));
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> waves(x, found));
        }
    }

    @Test
    void theChaptersOnlyUseWavesThatExist() throws IOException {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("docs/ANCHORS.md"))) {
            root = root.getParent();
        }
        List<String> wrong = new ArrayList<>();
        int[] count = {0};
        try (Stream<Path> files = Files.list(root.resolve("src/main/resources/data/lasttrain/lasttrain/chapters"))) {
            for (Path f : files.sorted().toList()) {
                waves(JsonParser.parseString(Files.readString(f)), p -> {
                    count[0]++;
                    try {
                        Spawning.Wave w = Spawning.read(p);
                        Anchors.get(w.anchor());
                        for (String r : w.order().retreat()) {
                            Anchors.get(r);
                        }
                        if (!w.order().zone().isEmpty()) {
                            Anchors.get(w.order().zone());
                        }
                        for (String mob : w.mobs().keySet()) {
                            String[] parts = mob.split("/");
                            if (!CreaturesModule.TYPES.containsKey(parts[0]) || parts.length > 1 && !Infected.LOOKS.contains(parts[1])) {
                                throw new IllegalArgumentException("Unknown creature: " + mob);
                            }
                        }
                    } catch (RuntimeException e) {
                        wrong.add(f.getFileName() + " " + p + ": " + e.getMessage());
                    }
                });
            }
        }
        System.out.println(count[0] + " waves in the chapters");
        assertEquals(List.of(), wrong);
        assertTrue(count[0] > 20, "found only " + count[0] + " waves");
    }

    @Test
    void parametersAreRead() {
        Spawning.Wave w = Spawning.read(json("{'anchor':'a','mob':'infected','variant':'hazmat','count':4,'cap':9,'target':'train','behaviour':'chase','tag':'yard','interval_s':1}"));
        assertEquals(4, w.mobs().get("infected/hazmat"));
        assertEquals(9, w.cap());
        assertEquals(Order.Kind.TRAIN, w.order().kind());
        assertEquals("yard", w.tag());
        assertEquals(20, w.interval());
        assertEquals("runner", Spawning.read(json("{'anchor':'a','mob':'runner'}")).tag());
        assertEquals("infected", Spawning.read(json("{'anchor':'a','mob':{'infected/civilian':2,'crawler':1}}")).tag());
        assertEquals("2/door_left", Spawning.read(json("{'anchor':'a','mob':'infected','target':'2/door_left'}")).order().part());
        assertThrows(IllegalArgumentException.class, () -> Spawning.read(json("{'anchor':'a','mob':'infected','target':'2/no_such_door'}")));
        assertThrows(IllegalArgumentException.class, () -> Spawning.read(json("{'anchor':'a','mob':'infected','behaviour':'dance'}")));
    }
}
