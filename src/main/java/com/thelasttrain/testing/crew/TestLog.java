package com.thelasttrain.testing.crew;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** One JSON object per line in crew.jsonl of the working folder. The harness and the report read it. A restarted server appends. */
public final class TestLog {
    private static PrintWriter out;
    private static final long START = System.nanoTime();

    private TestLog() {}

    /** @param pairs name, value, name, value... Values may be numbers, booleans, JSON or anything with a readable toString */
    public static synchronized void event(String ev, Object... pairs) {
        JsonObject o = new JsonObject();
        o.addProperty("ms", System.currentTimeMillis());
        o.addProperty("t", Math.round((System.nanoTime() - START) / 1.0E7) / 100.0);
        o.addProperty("ev", ev);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            o.add((String) pairs[i], json(pairs[i + 1]));
        }
        try {
            if (out == null) {
                out = new PrintWriter(Files.newBufferedWriter(Path.of("crew.jsonl"), StandardOpenOption.CREATE, StandardOpenOption.APPEND), true);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        out.println(o);
        if (!ev.equals("trace")) {
            LastTrain.LOG.info("CREW {}", o);
        }
    }

    private static JsonElement json(Object v) {
        return switch (v) {
            case null -> com.google.gson.JsonNull.INSTANCE;
            case JsonElement e -> e;
            case Double d -> new JsonPrimitive(Math.round(d * 1000) / 1000.0);
            case Float f -> new JsonPrimitive(Math.round(f * 1000) / 1000.0);
            case Number n -> new JsonPrimitive(n);
            case Boolean b -> new JsonPrimitive(b);
            default -> new JsonPrimitive(v.toString());
        };
    }
}
