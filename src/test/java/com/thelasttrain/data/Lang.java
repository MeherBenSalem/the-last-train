package com.thelasttrain.data;

import com.google.gson.JsonObject;
import java.nio.file.Path;

/** All teams' language files together, as the build merges them. */
final class Lang {
    private Lang() {}

    static JsonObject merged() {
        JsonObject out = new JsonObject();
        for (Path f : Project.files(Project.ROOT.resolve("src/main/lang"), ".json")) {
            Project.json(f).getAsJsonObject().asMap().forEach(out::add);
        }
        return out;
    }
}
