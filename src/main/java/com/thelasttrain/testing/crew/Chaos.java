package com.thelasttrain.testing.crew;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Deliberate mishaps, listed in the session file:
 *
 * <pre>
 * "chaos": [ { "name": "battery lost", "when": {"objective": "ch1_battery", "after_s": 5}, "do": {"lose_items": "heavy_battery"},
 *              "expect": {"within_s": 90, "objective": "ch1_battery"} } ]
 * when:   objective (started; add "done": true for completed), s (train position), after_s (alone: since the session began)
 * do:     down [bots] | lose_items item | strand [bots] | abandon [bots] | disconnect [bots], for_s | kill_server | all_use id | place [bots], at | say order
 * expect: objective | aboard [bots] | standing | at least one of them, all within within_s; "settle_s" waits before looking
 * </pre>
 */
final class Chaos {
    private static final class Rule {
        final JsonObject json;
        final String name;
        int due = -1;
        int happened = -1;
        boolean judged;

        Rule(JsonObject json) {
            this.json = json;
            this.name = json.get("name").getAsString();
        }
    }

    private static List<Rule> rules;
    private static final Map<String, Integer> STARTED = new HashMap<>();
    private static final Map<String, Integer> DONE = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private Chaos() {}

    private static List<Rule> rules() {
        if (rules == null) {
            rules = new ArrayList<>();
            boolean resumed = Boolean.getBoolean("lasttrain.resumed");
            if (TestMode.config().has("chaos")) {
                for (JsonElement e : TestMode.config().getAsJsonArray("chaos")) {
                    Rule r = new Rule(e.getAsJsonObject());
                    if (resumed && r.json.getAsJsonObject("do").has("kill_server")) {
                        r.happened = 0; // that was the reason for this start; now see whether the game recovered
                    }
                    rules.add(r);
                }
            }
        }
        return rules;
    }

    static void objective(String id, boolean done) {
        (done ? DONE : STARTED).putIfAbsent(id, CrewServer.clock());
    }

    /** What was still expected when the session ended, or what failed; null when nothing. */
    @Nullable
    static String unresolved() {
        for (Rule r : rules()) {
            if (!r.judged && r.json.has("expect")) {
                FAILED.add(r.name + (r.happened < 0 ? " (never happened)" : " (not judged before the end)"));
                TestLog.event("check", "name", r.name, "ok", false, "detail", r.happened < 0 ? "never happened" : "session ended first");
                r.judged = true;
            }
        }
        return FAILED.isEmpty() ? null : "failed checks: " + String.join(", ", FAILED);
    }

    static void tick(ServerLevel level) {
        int now = CrewServer.clock();
        for (Rule r : rules()) {
            if (r.happened < 0) {
                if (r.due < 0 && begins(r.json.getAsJsonObject("when"), level)) {
                    r.due = now + seconds(r.json.getAsJsonObject("when"), "after_s", 0);
                }
                if (r.due >= 0 && now >= r.due) {
                    r.happened = now;
                    TestLog.event("chaos", "name", r.name, "do", r.json.get("do"));
                    CrewServer.progress();
                    act(level, r.json.getAsJsonObject("do"));
                }
            } else if (!r.judged && r.json.has("expect")) {
                judge(level, r, now);
            }
        }
    }

    private static int seconds(JsonObject o, String key, double fallback) {
        return (int) ((o.has(key) ? o.get(key).getAsDouble() : fallback) * 20);
    }

    private static boolean begins(JsonObject when, ServerLevel level) {
        if (when.has("objective")) {
            boolean done = when.has("done") && when.get("done").getAsBoolean();
            return (done ? DONE : STARTED).containsKey(when.get("objective").getAsString());
        }
        if (when.has("s")) {
            Train t = TrainManager.get(level).train();
            return t != null && t.s() >= when.get("s").getAsDouble();
        }
        return true;
    }

    private static List<ServerPlayer> bots(ServerLevel level, JsonElement which) {
        List<ServerPlayer> out = new ArrayList<>();
        JsonArray a = which.isJsonArray() ? which.getAsJsonArray() : new JsonArray();
        if (!which.isJsonArray()) {
            a.add(which);
        }
        for (JsonElement e : a) {
            ServerPlayer p = CrewServer.bot(level.getServer(), e.getAsInt());
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    private static void order(ServerPlayer p, String key, Object value) {
        JsonObject o = new JsonObject();
        if (value instanceof Number n) {
            o.addProperty(key, n);
        } else {
            o.addProperty(key, value.toString());
        }
        TestLink.order(p, o);
    }

    private static void act(ServerLevel level, JsonObject what) {
        Train t = TrainManager.get(level).train();
        if (what.has("down")) {
            for (ServerPlayer p : bots(level, what.get("down"))) {
                p.invulnerableTime = 0;
                p.hurt(level.damageSources().generic(), 1000);
                if (!Downed.isDown(p)) {
                    TestLog.event("check", "name", "bot " + CrewServer.number(p) + " goes down from a deadly hit", "ok", false, "detail", "still standing");
                }
            }
        }
        if (what.has("lose_items")) {
            String item = what.get("lose_items").getAsString();
            int n = 0;
            for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                    if (is(p.getInventory().getItem(i), item)) {
                        n += p.getInventory().getItem(i).getCount();
                        p.getInventory().setItem(i, ItemStack.EMPTY);
                    }
                }
            }
            List<ItemEntity> dropped = new ArrayList<>();
            level.getAllEntities().forEach(e -> {
                if (e instanceof ItemEntity i && is(i.getItem(), item)) {
                    dropped.add(i);
                }
            });
            dropped.forEach(ItemEntity::discard);
            TestLog.event("lost", "item", item, "carried", n, "lying", dropped.size());
        }
        if (what.has("strand") && t != null) {
            for (ServerPlayer p : bots(level, what.get("strand"))) {
                order(p, "hold", 40);
                Vec3 at = t.route().pointAt(Math.max(5, t.s() - 160), 9, 0);
                level.getChunk(BlockPos.containing(at));
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
                p.teleportTo(at.x, y, at.z);
            }
        }
        if (what.has("abandon")) {
            bots(level, what.get("abandon")).forEach(p -> order(p, "abandon", 40));
        }
        if (what.has("disconnect")) {
            double pause = what.has("for_s") ? what.get("for_s").getAsDouble() : 5;
            bots(level, what.get("disconnect")).forEach(p -> order(p, "disconnect", pause));
        }
        if (what.has("all_use")) {
            level.getServer().getPlayerList().getPlayers().forEach(p -> order(p, "use", what.get("all_use").getAsString()));
        }
        if (what.has("place")) {
            JsonObject where = new JsonObject();
            where.addProperty("anchor", what.get("at").getAsString());
            bots(level, what.get("place")).forEach(p -> CrewServer.put(p, where));
        }
        if (what.has("commands")) {
            for (JsonElement e : what.getAsJsonArray("commands")) {
                TestLog.event("command", "text", e.getAsString());
                level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), e.getAsString());
            }
        }
        if (what.has("kill_server")) {
            TestLog.event("kill_me"); // tools/qa/session.py ends the process without warning, as a crash would
        }
    }

    private static boolean is(ItemStack s, String item) {
        var id = BuiltInRegistries.ITEM.getKey(s.getItem());
        return !s.isEmpty() && (id.toString().equals(item) || id.getPath().equals(item));
    }

    private static void judge(ServerLevel level, Rule r, int now) {
        JsonObject want = r.json.getAsJsonObject("expect");
        int since = now - r.happened;
        if (since < seconds(want, "settle_s", 1)) {
            return;
        }
        String missing = missing(level, want, r.happened);
        if (missing == null) {
            r.judged = true;
            TestLog.event("check", "name", r.name, "ok", true, "seconds", since / 20.0);
        } else if (since > seconds(want, "within_s", 60)) {
            r.judged = true;
            FAILED.add(r.name);
            TestLog.event("check", "name", r.name, "ok", false, "detail", missing);
        }
    }

    @Nullable
    private static String missing(ServerLevel level, JsonObject want, int since) {
        if (want.has("objective")) {
            Integer done = DONE.get(want.get("objective").getAsString());
            if (done == null) {
                return "objective " + want.get("objective").getAsString() + " is not complete";
            }
        }
        if (want.has("aboard")) {
            for (JsonElement e : want.get("aboard").getAsJsonArray()) {
                ServerPlayer p = CrewServer.bot(level.getServer(), e.getAsInt());
                if (p == null || TrainPhysics.ride(p).carriage < 0) {
                    return "bot " + e.getAsInt() + (p == null ? " is not connected" : " is not on the train");
                }
            }
        }
        if (want.has("standing")) {
            for (JsonElement e : want.get("standing").getAsJsonArray()) {
                ServerPlayer p = CrewServer.bot(level.getServer(), e.getAsInt());
                if (p == null || !p.isAlive() || Downed.isDown(p) || p.isSpectator()) {
                    return "bot " + e.getAsInt() + (p == null ? " is not connected" : " is not on its feet");
                }
            }
        }
        if (want.has("near")) {
            ServerPlayer p = CrewServer.bot(level.getServer(), want.get("bot").getAsInt());
            if (p == null || p.position().distanceTo(Anchors.get(want.get("near").getAsString()).pos()) > 12) {
                return "bot " + want.get("bot").getAsInt() + " is not at " + want.get("near").getAsString();
            }
        }
        return null;
    }
}
