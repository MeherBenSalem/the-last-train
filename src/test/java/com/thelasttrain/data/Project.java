package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** The project's source files, for tests that compare code, data and documents. */
final class Project {
    static final Path ROOT = root();
    static final Path RESOURCES = ROOT.resolve("src/main/resources");
    static final Path ASSETS = RESOURCES.resolve("assets/lasttrain");
    static final Path DATA = RESOURCES.resolve("data/lasttrain/lasttrain");
    static final Path JAVA = ROOT.resolve("src/main/java");
    private static final Pattern STRING = Pattern.compile("\"((?:[^\"\\\\\n]|\\\\.)*)\"");
    private static final Pattern COMMENT = Pattern.compile("(?s)/\\*.*?\\*/|(?m)^\\s*//.*$|(?m)(?<=[;{},)])\\s*//.*$");

    private Project() {}

    private static Path root() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("docs/ANCHORS.md"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("run the tests from inside the project");
        }
        return p;
    }

    static String read(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static JsonElement json(Path p) {
        return JsonParser.parseString(read(p));
    }

    /** Ids of radio lines as chapters write them, "radio.ch1_wake". Such a line is played as the sound "radio.vo.ch1_wake". */
    static Set<String> radioLines() {
        Set<String> out = new java.util.TreeSet<>();
        Path script = RESOURCES.resolve("lasttrain/narrative/radio_lines.json");
        if (Files.exists(script)) {
            json(script).getAsJsonArray().forEach(l -> out.add("radio." + l.getAsJsonObject().get("id").getAsString()));
        }
        return out;
    }

    static String radioSound(String line) {
        return "radio.vo." + line.substring("radio.".length());
    }

    /** Java source without comments. */
    static String code(Path p) {
        return COMMENT.matcher(read(p)).replaceAll("");
    }

    static List<Path> files(Path dir, String suffix) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(f -> f.toString().endsWith(suffix) && Files.isRegularFile(f)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String name(Path p) {
        return ROOT.relativize(p).toString().replace('\\', '/');
    }

    /** Every string literal in the mod's Java code with the first file that uses it. Tests' own code is left out. */
    static Map<String, String> javaStrings() {
        Map<String, String> out = new TreeMap<>();
        for (Path f : files(JAVA, ".java")) {
            if (!name(f).contains("/testing/")) {
                Matcher m = STRING.matcher(code(f));
                while (m.find()) {
                    out.putIfAbsent(m.group(1), name(f));
                }
            }
        }
        return out;
    }

    /** Every string value in a JSON tree. */
    static void strings(JsonElement e, Set<String> out) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            out.add(e.getAsString());
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> strings(x, out));
        } else if (e.isJsonObject()) {
            e.getAsJsonObject().asMap().values().forEach(x -> strings(x, out));
        }
    }

    /**
     * For content other teams still have to deliver: skipped while the game is being built, a failure for a release.
     * Set LASTTRAIN_COMPLETE=1 to check a release.
     */
    static void delivered(boolean present, String what) {
        if (!present && "1".equals(System.getenv("LASTTRAIN_COMPLETE"))) {
            fail("missing: " + what);
        }
        assumeTrue(present, "not delivered yet: " + what);
    }
}
