package com.thelasttrain.narrative;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

/** The radio script, read from the jar on both sides. */
public final class RadioLines {
    private static final Map<String, RadioLine> ALL = load();
    private static final Map<String, Integer> TICKS = new ConcurrentHashMap<>();

    private RadioLines() {}

    private static Map<String, RadioLine> load() {
        try (InputStream in = RadioLines.class.getResourceAsStream("/lasttrain/narrative/radio_lines.json")) {
            if (in == null) {
                throw new IllegalStateException("lasttrain/narrative/radio_lines.json is missing from the jar");
            }
            Map<String, RadioLine> out = new LinkedHashMap<>();
            for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                RadioLine line = new RadioLine(o.get("id").getAsString(), o.get("speaker").getAsString(), o.get("text").getAsString(),
                    o.get("mood").getAsString(), o.get("degradation").getAsFloat());
                if (out.put(line.id(), line) != null) {
                    throw new IllegalStateException("Radio line defined twice: " + line.id());
                }
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Collection<RadioLine> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    /** Accepts "ch1_wake", "radio.ch1_wake" and "radio.vo.ch1_wake". Null when there is no such line. */
    @Nullable
    public static RadioLine find(String id) {
        String key = id.startsWith("radio.vo.") ? id.substring(9) : id.startsWith("radio.") ? id.substring(6) : id;
        return ALL.get(key);
    }

    /** How long a line takes, from its recording, or estimated from the words while it has none. */
    public static int ticks(RadioLine line) {
        return TICKS.computeIfAbsent(line.id(), id -> {
            double recorded = recordedSeconds(id);
            double words = line.text().split("\\s+").length;
            return (int) Math.ceil((recorded > 0 ? recorded : 1.2 + words / 2.45) * 20);
        });
    }

    /** Length of an Ogg Vorbis file: the sample count in its last page divided by the rate in its first. */
    private static double recordedSeconds(String id) {
        try (InputStream in = RadioLines.class.getResourceAsStream("/assets/lasttrain/sounds/radio/vo/" + id + ".ogg")) {
            if (in == null) {
                return 0;
            }
            byte[] b = in.readAllBytes();
            for (int i = b.length - 27; i > 58; i--) {
                if (b[i] == 'O' && b[i + 1] == 'g' && b[i + 2] == 'g' && b[i + 3] == 'S') {
                    int rate = (int) little(b, 40, 4);
                    return rate <= 0 ? 0 : (double) little(b, i + 6, 8) / rate;
                }
            }
        } catch (IOException e) {
            // The estimate from the text is good enough.
        }
        return 0;
    }

    private static long little(byte[] b, int at, int n) {
        long v = 0;
        for (int i = n - 1; i >= 0; i--) {
            v = v << 8 | b[at + i] & 0xFF;
        }
        return v;
    }
}
