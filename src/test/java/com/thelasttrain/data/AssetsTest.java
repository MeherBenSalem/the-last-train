package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Models, textures and animations: whatever is referred to must be there, and the creatures must have what docs/ASSETS.md section 2 promises. */
class AssetsTest {
    /** The mod's resources and the pack trainsys adds to them. */
    private static final List<Path> PACKS = List.of(Project.ASSETS, Project.ASSETS.resolve("trainsys/pack/assets/lasttrain"));
    private static final Pattern ROW = Pattern.compile("(?m)^\\| `(\\w+)` \\| (`[^|]+`) \\| ([^|]*`[^|]+) \\|$");
    private static final Pattern NAME = Pattern.compile("`(\\w+)`");

    private static boolean has(String file) {
        return PACKS.stream().anyMatch(p -> Files.exists(p.resolve(file)));
    }

    private static List<Path> files(String folder) {
        List<Path> out = new ArrayList<>();
        PACKS.forEach(p -> out.addAll(Project.files(p.resolve(folder), ".json")));
        return out;
    }

    /** "lasttrain:block/x" to "block/x"; null for other namespaces, which are not ours to check. */
    private static String ours(String id) {
        return id.startsWith("lasttrain:") ? id.substring("lasttrain:".length()) : null;
    }

    private static void models(JsonElement e, Set<String> out) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> models(x, out));
        } else if (e.isJsonObject()) {
            e.getAsJsonObject().asMap().forEach((k, v) -> {
                if (k.equals("model") && v.isJsonPrimitive()) {
                    out.add(v.getAsString());
                } else {
                    models(v, out);
                }
            });
        }
    }

    @Test
    void whatBlocksAndModelsReferToExists() {
        Map<String, String> missing = new TreeMap<>();
        for (Path f : files("blockstates")) {
            Set<String> used = new HashSet<>();
            models(Project.json(f), used);
            used.stream().map(AssetsTest::ours).filter(m -> m != null && !has("models/" + m + ".json")).forEach(m -> missing.put("model " + m, Project.name(f)));
        }
        for (Path f : files("models")) {
            JsonObject o = Project.json(f).getAsJsonObject();
            Set<String> used = new HashSet<>();
            models(o, used);
            if (o.has("parent")) {
                used.add(o.get("parent").getAsString());
            }
            used.stream().map(AssetsTest::ours).filter(m -> m != null && !has("models/" + m + ".json")).forEach(m -> missing.put("model " + m, Project.name(f)));
            if (o.has("textures")) {
                o.getAsJsonObject("textures").asMap().values().stream().filter(JsonElement::isJsonPrimitive).map(t -> ours(t.getAsString()))
                    .filter(t -> t != null && !has("textures/" + t + ".png")).forEach(t -> missing.put("texture " + t, Project.name(f)));
            }
        }
        assertEquals(Map.of(), missing, "missing file, and one that refers to it");
    }

    @Test
    void everyItemAndBlockHasAModel() {
        Set<String> missing = new TreeSet<>();
        BuiltInRegistries.ITEM.keySet().stream().filter(i -> i.getNamespace().equals(LastTrain.MOD_ID)).filter(i -> !has("models/item/" + i.getPath() + ".json"))
            .forEach(i -> missing.add("item " + i.getPath()));
        BuiltInRegistries.BLOCK.keySet().stream().filter(i -> i.getNamespace().equals(LastTrain.MOD_ID)).filter(i -> !has("blockstates/" + i.getPath() + ".json"))
            .forEach(i -> missing.add("block " + i.getPath()));
        Project.delivered(missing.isEmpty(), "models of " + missing);
    }

    static Stream<String> creatures() {
        return ROW.matcher(Project.read(Project.ROOT.resolve("docs/ASSETS.md"))).results().map(r -> r.group(1));
    }

    @ParameterizedTest
    @MethodSource("creatures")
    void creaturesHaveThePromisedAnimationsAndBones(String id) {
        Matcher row = ROW.matcher(Project.read(Project.ROOT.resolve("docs/ASSETS.md")));
        while (row.find() && !row.group(1).equals(id)) {}
        Path animations = Project.ASSETS.resolve("animations/entity/" + id + ".animation.json");
        List<Path> models = Project.files(Project.ASSETS.resolve("geo/entity"), ".geo.json").stream()
            .filter(f -> f.getFileName().toString().matches(id + "(_\\w+)?\\.geo\\.json")).toList(); // one for each skin
        Project.delivered(Files.exists(animations) && !models.isEmpty(), id);
        Set<String> clips = Project.json(animations).getAsJsonObject().getAsJsonObject("animations").keySet();
        Set<String> missing = new TreeSet<>();
        NAME.matcher(row.group(2)).results().map(r -> r.group(1)).filter(n -> !clips.contains(n)).forEach(n -> missing.add("animation " + n));
        for (Path model : models) {
            Set<String> bones = new HashSet<>();
            Project.json(model).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")
                .forEach(b -> bones.add(b.getAsJsonObject().get("name").getAsString()));
            NAME.matcher(row.group(3)).results().map(r -> r.group(1)).filter(n -> !bones.contains(n)).forEach(n -> missing.add("bone " + n + " in " + model.getFileName()));
        }
        assertEquals(Set.of(), missing);
    }
}
