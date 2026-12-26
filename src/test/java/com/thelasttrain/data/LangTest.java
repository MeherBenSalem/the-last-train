package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

class LangTest {
    private static final Pattern KEY = Pattern.compile("(?:translatable|prompt|refuse|hint)\\(\\s*\"([a-z0-9_.]*lasttrain[a-z0-9_.]*)\"(\\s*\\+)?");

    @Test
    void everyTranslationKeyInCodeHasText() {
        JsonObject lang = Lang.merged();
        Map<String, String> missing = new TreeMap<>();
        for (Path f : Project.files(Project.JAVA, ".java")) {
            Matcher m = KEY.matcher(Project.code(f));
            while (m.find()) {
                String k = m.group(1);
                if (m.group(2) != null ? lang.keySet().stream().noneMatch(x -> x.startsWith(k)) : !lang.has(k)) {
                    missing.put(k, Project.name(f));
                }
            }
        }
        assertEquals(Map.of(), missing);
    }

    @Test
    void everyItemBlockAndEntityHasAName() {
        JsonObject lang = Lang.merged();
        Map<String, String> missing = new TreeMap<>();
        BuiltInRegistries.ITEM.entrySet().forEach(e -> check(lang, missing, e.getKey().location(), e.getValue().getDescriptionId()));
        BuiltInRegistries.BLOCK.entrySet().forEach(e -> check(lang, missing, e.getKey().location(), e.getValue().getDescriptionId()));
        BuiltInRegistries.ENTITY_TYPE.entrySet().forEach(e -> {
            if (!e.getKey().location().getPath().equals("carriage")) { // never shown by name
                check(lang, missing, e.getKey().location(), e.getValue().getDescriptionId());
            }
        });
        assertEquals(Map.of(), missing);
    }

    private static void check(JsonObject lang, Map<String, String> missing, net.minecraft.resources.ResourceLocation id, String key) {
        if (id.getNamespace().equals("lasttrain") && !lang.has(key)) {
            missing.put(id.getPath(), key);
        }
    }

    @Test
    void noTextIsAPlaceholder() {
        Map<String, String> bad = new TreeMap<>();
        Lang.merged().asMap().forEach((k, v) -> {
            String t = v.getAsString();
            if (t.isBlank() || t.matches("(?i).*\\b(todo|tbd|lorem|placeholder|fixme)\\b.*")) {
                bad.put(k, t);
            }
        });
        assertEquals(Map.of(), bad);
    }
}
