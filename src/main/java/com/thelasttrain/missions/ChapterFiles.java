package com.thelasttrain.missions;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterCheck;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.missions.engine.KnownNames;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * The chapter files in use. {@code /reload} reads them again: a file with mistakes is refused with an explanation, and the version read before
 * it stays in use, so that an edit during filming can never break a running adventure.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class ChapterFiles extends SimpleJsonResourceReloadListener {
    public static final int COUNT = 8;
    private static final Map<Integer, Chapter> CHAPTERS = new TreeMap<>();
    private static List<String> errors = List.of();
    private static List<String> missing = List.of();
    private static boolean started;

    private ChapterFiles() {
        super(new Gson(), "lasttrain/chapters");
    }

    @SubscribeEvent
    static void listen(AddReloadListenerEvent event) {
        started = false;
        event.addListener(new ChapterFiles());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
        List<String> bad = new ArrayList<>();
        found.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            try {
                Chapter c = ChapterParser.parse(e.getKey().getPath() + ".json", e.getValue());
                // A place the map does not have is no reason to refuse the adventure: the crew is helped past it.
                Map<Boolean, List<String>> errorsByKind = ChapterCheck.check(c, known()).errors().stream().collect(Collectors.partitioningBy(x -> x.contains(": no map anchor ")));
                if (!errorsByKind.get(true).isEmpty()) {
                    LastTrain.LOG.warn("The map does not have these places:\n  {}", String.join("\n  ", errorsByKind.get(true)));
                }
                List<String> mistakes = errorsByKind.get(false);
                if (mistakes.isEmpty()) {
                    CHAPTERS.put(c.number(), c);
                } else {
                    bad.addAll(mistakes);
                }
            } catch (ChapterParser.BadChapter x) {
                bad.addAll(x.getMessage().lines().toList());
            } catch (RuntimeException x) {
                LastTrain.LOG.error("Could not read chapter file {}", e.getKey(), x);
                bad.add(e.getKey().getPath() + ".json: " + x);
            }
        });
        for (int n = 1; n <= COUNT; n++) {
            if (!CHAPTERS.containsKey(n)) {
                bad.add("chapter " + n + " is missing");
            }
        }
        errors = List.copyOf(bad);
        if (!errors.isEmpty()) {
            LastTrain.LOG.error("Mistakes in the chapter files; the versions read before stay in use:\n  {}", String.join("\n  ", errors));
        }
        report();
    }

    /** Modules may register actions until the server has started, so what nobody provides is only listed from then on. */
    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        started = true;
        report();
    }

    private static void report() {
        Map<String, Set<String>> all = new TreeMap<>();
        CHAPTERS.values().forEach(c -> ChapterCheck.check(c, known()).missing().forEach((k, v) -> all.merge(k, new HashSet<>(v), (a, b) -> {
            a.addAll(b);
            return a;
        })));
        missing = ChapterCheck.describe(all);
        if (started && !missing.isEmpty()) {
            LastTrain.LOG.warn("The chapters ask for {} thing(s) that no module provides. They are skipped:\n  {}", missing.size(), String.join("\n  ", missing));
        }
    }

    private static ChapterCheck.Known known() {
        Set<String> items = BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.getNamespace().equals(LastTrain.MOD_ID)).map(ResourceLocation::getPath)
            .collect(Collectors.toSet());
        Set<String> anchors = Anchors.all().stream().map(Anchors.Anchor::name).collect(Collectors.toSet());
        return new ChapterCheck.Known(ActionRegistry.ids(), ConditionRegistry.ids(), anchors, KnownNames.parts(), KnownNames.radio(), LTSounds.ids(), items, texts());
    }

    /** English texts, the ones every other language falls back on. Null, so unchecked, if they cannot be read. */
    @Nullable
    private static Set<String> texts() {
        try (InputStream in = ChapterFiles.class.getResourceAsStream("/assets/lasttrain/lang/en_us.json")) {
            return in == null ? null : new HashSet<>(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet());
        } catch (IOException e) {
            LastTrain.LOG.warn("Could not read the language file; texts in chapters are not checked", e);
            return null;
        }
    }

    @Nullable
    public static Chapter get(int number) {
        return CHAPTERS.get(number);
    }

    public static boolean complete() {
        return CHAPTERS.size() >= COUNT;
    }

    public static Map<Integer, Chapter> all() {
        return Map.copyOf(CHAPTERS);
    }

    /** Mistakes found when the files were last read. */
    public static List<String> errors() {
        return errors;
    }

    /** Things the chapters use that no module provides. */
    public static List<String> missing() {
        return missing;
    }

    /** Parameters as they stand in a chapter file, for running a single action by command. */
    static JsonObject object(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
