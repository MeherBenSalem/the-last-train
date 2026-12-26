package com.thelasttrain.creatures.boss;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;

/** Reads {@code data/lasttrain/lasttrain/bosses/<id>.json} into records. Part of the mod, so both sides always hold the same numbers. */
public final class BossData {
    private static final Gson GSON = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

    private BossData() {}

    public static <T extends Record> T load(String id, Class<T> type) {
        String path = "/data/" + LastTrain.MOD_ID + "/lasttrain/bosses/" + id + ".json";
        try (InputStream in = BossData.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            check(json, type, path);
            return GSON.fromJson(json, type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A number left out would silently become 0. */
    private static void check(JsonObject json, Class<?> type, String where) {
        for (RecordComponent c : type.getRecordComponents()) {
            String key = c.getName().replaceAll("([A-Z])", "_$1").toLowerCase();
            JsonElement e = json.get(key);
            if (e == null) {
                throw new IllegalStateException(where + ": " + key + " is missing");
            }
            if (c.getType().isRecord()) {
                check(e.getAsJsonObject(), c.getType(), where + " " + key);
            }
        }
    }
}
