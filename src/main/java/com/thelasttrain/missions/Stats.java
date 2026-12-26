package com.thelasttrain.missions;

import com.google.gson.Gson;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.missions.net.StatsPayload;
import com.thelasttrain.train.Train;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What the final screen shows. Going back to a checkpoint does not undo it: those minutes were played and those shots were fired. */
public final class Stats {
    private static final Gson GSON = new Gson();

    static final class Crew {
        String name = "";
        int kills;
        int downs;
        int revives;
        int repairs;
        int upgrades;
        double metresOnFoot;
    }

    record Decision(int chapter, String choice, String option) {}

    double seconds;
    Map<Integer, Double> chapterSeconds = new LinkedHashMap<>();
    double distance;
    double topSpeed;
    int restores;
    List<Decision> decisions = new ArrayList<>();
    Map<String, Crew> crew = new LinkedHashMap<>();

    String save() {
        return GSON.toJson(this);
    }

    static Stats load(String json) {
        Stats s = json.isEmpty() ? null : GSON.fromJson(json, Stats.class);
        return s == null ? new Stats() : s;
    }

    Crew of(ServerPlayer p) {
        Crew c = crew.computeIfAbsent(p.getStringUUID(), k -> new Crew());
        c.name = p.getScoreboardName();
        return c;
    }

    void decided(int chapter, String choice, String option) {
        decisions.removeIf(d -> d.choice.equals(choice));
        decisions.add(new Decision(chapter, choice, option));
    }

    StatsPayload payload(ServerLevel level, @Nullable Train train) {
        List<Integer> perChapter = new ArrayList<>();
        for (int n = 1; n <= ChapterFiles.COUNT; n++) {
            perChapter.add((int) Math.round(chapterSeconds.getOrDefault(n, 0.0)));
        }
        List<Float> hull = new ArrayList<>();
        List<String> upgrades = new ArrayList<>();
        if (train != null) {
            for (int c = 0; c < train.carriages(); c++) {
                hull.add(Math.clamp(train.value(c + "/hull", 1), 0, 1));
            }
            Upgrades.ALL.stream().filter(TrainSystems.get(level).sim()::hasUpgrade).forEach(upgrades::add);
        }
        List<StatsPayload.Choice> choices = decisions.stream().map(d -> new StatsPayload.Choice(d.chapter,
            Component.translatable("choice.lasttrain." + d.choice), Component.translatable("choice.lasttrain." + d.choice + "." + d.option))).toList();
        List<StatsPayload.Crew> people = crew.entrySet().stream().map(e -> new StatsPayload.Crew(UUID.fromString(e.getKey()), e.getValue().name,
            e.getValue().kills, e.getValue().downs, e.getValue().revives, e.getValue().repairs, e.getValue().upgrades,
            (int) e.getValue().metresOnFoot)).toList();
        return new StatsPayload((int) seconds, perChapter, (float) distance, (float) topSpeed, restores, hull, upgrades, choices, people);
    }
}
