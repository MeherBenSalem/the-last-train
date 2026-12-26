package com.thelasttrain.creatures;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

/**
 * How hard one creature is, as factors on the numbers of its species. The first fight has to be fair for somebody who has never played;
 * later chapters are not that kind. The values of each chapter are in creatures/difficulty.json.
 *
 * @param pause factor on the time between two blows; smaller is harder
 * @param bash factor on the damage to doors and windows
 * @param attackers how many may strike the same player at once
 * @param frost covered in frost, for the winter chapter
 */
public record Grade(double health, double damage, double pause, double bash, int attackers, boolean frost) {
    static final Grade PLAIN = new Grade(1, 1, 1, 1, 2, false);

    /** The grade of a chapter. Chapters beyond the last known one are as hard as that one. */
    static Grade of(int chapter) {
        Tuning.Values v = Tuning.of("difficulty");
        String c = "_" + Mth.clamp(chapter, 1, 8);
        return new Grade(v.get("health" + c), v.get("damage" + c), v.get("pause" + c), v.get("bash" + c), v.count("attackers" + c), v.count("frost" + c) > 0);
    }

    /** What a spawn_wave action changes: "health" and "damage" as factors, "pace" as attacks per time, all on top of the chapter. */
    Grade with(JsonObject p) {
        return new Grade(health * GsonHelper.getAsDouble(p, "health", 1), damage * GsonHelper.getAsDouble(p, "damage", 1),
            pause / Math.max(0.1, GsonHelper.getAsDouble(p, "pace", 1)), bash, GsonHelper.getAsInt(p, "attackers", attackers), frost);
    }
}
