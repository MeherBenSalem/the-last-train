package com.thelasttrain.missions.engine;

import com.google.gson.JsonParser;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Names that chapter files may use, read from the resources in the jar. Works without a running game. */
public final class KnownNames {
    private KnownNames() {}

    /** "carriage/part" for everything in the carriage files, and the hulls. */
    public static Set<String> parts() {
        Set<String> out = new HashSet<>();
        for (int i = 0; i < TrainView.CONSIST.length; i++) {
            CarriageDef def = TrainView.defOf(i);
            for (String name : def.raw.getAsJsonObject("parts").keySet()) {
                out.add(i + "/" + name);
            }
            for (String name : def.dynamic.keySet()) {
                out.add(i + "/" + name);
            }
            out.add(i + "/hull");
        }
        return out;
    }

    public static Set<String> radio() {
        Set<String> out = new HashSet<>();
        RadioLines.all().forEach(l -> out.add(l.id()));
        return out;
    }

    public static Set<String> sounds() {
        try (InputStream in = KnownNames.class.getResourceAsStream("/assets/lasttrain/sounds.json")) {
            return in == null ? Set.of() : new HashSet<>(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
