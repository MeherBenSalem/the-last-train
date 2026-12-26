package com.thelasttrain.director;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.thelasttrain.LastTrain;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.ChapterParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** {@code data/lasttrain/lasttrain/director/director.json}: the director's numbers and the unscripted encounters it may choose from. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class DirectorFile extends SimpleJsonResourceReloadListener {
    /**
     * @param stragglerDistance blocks behind the moving train after which a player counts as left behind
     * @param strandedDistance the same while the train stands, when players may explore
     * @param stragglerSeconds how long that must last
     * @param itemSeconds a lost mission item returns after this time
     * @param leaverSeconds the same when somebody has just disconnected and may bring it back
     * @param calmSeconds quiet time before an unscripted fight
     * @param fightsPerChapter and {@code moodsPerChapter}: most encounters of each kind in one chapter
     * @param moodGapSeconds time between two moods
     */
    public record Tuning(double stragglerDistance, double strandedDistance, double stragglerSeconds, double itemSeconds, double leaverSeconds,
                         double calmSeconds, int fightsPerChapter, int moodsPerChapter, double moodGapSeconds) {}

    /** Emergency supplies: when nobody has any of {@code any}, the locker gets {@code give}. */
    public record Basic(List<String> any, Map<String, Integer> give, boolean whenHurt) {}

    /** @param fight false for a mood: something heard or seen that hurts nobody */
    public record Encounter(String id, int chapter, double from, double to, boolean fight, double weight, List<Call> run) {}

    private static final Gson GSON = new Gson();
    private static Tuning tuning = new Tuning(80, 140, 15, 10, 20, 40, 1, 3, 35);
    private static List<Basic> basics = List.of();
    private static List<Encounter> encounters = List.of();

    private DirectorFile() {
        super(GSON, "lasttrain/director");
    }

    @SubscribeEvent
    static void listen(AddReloadListenerEvent event) {
        event.addListener(new DirectorFile());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
        JsonElement file = found.get(LastTrain.id("director"));
        try {
            if (file == null) {
                throw new JsonParseException("the file is missing");
            }
            JsonObject o = file.getAsJsonObject();
            Tuning t = GSON.fromJson(o.get("tuning"), Tuning.class);
            List<Basic> b = new ArrayList<>();
            o.getAsJsonArray("basics").forEach(e -> b.add(GSON.fromJson(e, Basic.class)));
            List<Encounter> all = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("encounters")) {
                JsonObject x = e.getAsJsonObject();
                String id = x.get("id").getAsString();
                all.add(new Encounter(id, x.get("chapter").getAsInt(), x.get("from_s").getAsDouble(), x.get("to_s").getAsDouble(),
                    x.get("kind").getAsString().equals("fight"), x.has("weight") ? x.get("weight").getAsDouble() : 1,
                    ChapterParser.actions("director.json, encounter " + id, x, "do")));
            }
            if (t == null || t.stragglerSeconds <= 0 || t.itemSeconds <= 0) {
                throw new JsonParseException("\"tuning\" is incomplete");
            }
            tuning = t;
            basics = List.copyOf(b);
            encounters = List.copyOf(all);
        } catch (ChapterParser.BadChapter | RuntimeException e) {
            LastTrain.LOG.error("director.json is refused, the values before it stay in use: {}", e.getMessage());
        }
    }

    public static Tuning tuning() {
        return tuning;
    }

    static List<Basic> basics() {
        return basics;
    }

    static List<Encounter> encounters() {
        return encounters;
    }
}
