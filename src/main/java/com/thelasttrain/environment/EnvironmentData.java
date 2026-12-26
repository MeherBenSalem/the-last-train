package com.thelasttrain.environment;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.annotation.Nullable;

/** Reads the tuning files of the environment and effect systems from the jar; both sides use the same numbers. */
public final class EnvironmentData {
    private static final String ROOT = "/data/lasttrain/lasttrain/environment/";

    private EnvironmentData() {}

    public static JsonObject load(String name) {
        JsonObject o = find(ROOT + name + ".json");
        if (o == null) {
            throw new IllegalStateException("Missing environment data: " + name);
        }
        return o;
    }

    @Nullable
    public static JsonObject find(String path) {
        try (InputStream in = EnvironmentData.class.getResourceAsStream(path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
