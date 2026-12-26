package com.thelasttrain.testing.crew;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.testing.nav.WorldSpace;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Runs a session with automated clients: waits for them, starts the chapters through the public commands, writes down everything that
 * happens and ends the session. It never helps the crew unless a bot asks, and every such help is written down as "placed".
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class CrewServer {
    static final boolean ON = TestMode.SCENARIO.equals("crew");
    private static final int PLAYERS = Integer.getInteger("lasttrain.players", 4);
    /** The server was killed on purpose and started again: the adventure must continue by itself. */
    private static final boolean RESUMED = Boolean.getBoolean("lasttrain.resumed");

    private static int clock = -1;
    private static int lastProgress;
    private static double lastS = Double.NaN;
    private static int lastChapter;
    private static int finishIn;
    /** The session file may leave chapters out. */
    private static int jumpTo;
    private static int askIn;
    private static int stopIn = -1;
    private static boolean ended;
    /** The chapter that is being played, since when, and its objectives that are still open. */
    private static int closed;
    private static int chapter;
    private static int chapterSince;
    private static final Set<String> OPEN = new LinkedHashSet<>();
    private static final List<String> STUCK = new ArrayList<>();

    private CrewServer() {}

    /** Number of an automated player: Bot3 is 3. */
    static int number(ServerPlayer p) {
        String n = p.getScoreboardName();
        return Character.isDigit(n.charAt(n.length() - 1)) ? n.charAt(n.length() - 1) - '0' : 0;
    }

    @Nullable
    static ServerPlayer bot(MinecraftServer server, int n) {
        return server.getPlayerList().getPlayers().stream().filter(p -> number(p) == n).findFirst().orElse(null);
    }

    static void progress() {
        lastProgress = clock;
    }

    static int clock() {
        return clock;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (stopIn > 0 && --stopIn == 0) {
            server.halt(false);
        }
        if (ended) {
            return;
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < PLAYERS || players.stream().anyMatch(p -> p.tickCount < 60)) {
                return;
            }
            clock = 0;
            begin(server);
        }
        clock++;
        ServerLevel level = server.overworld();
        if (finishIn > 0 && --finishIn == 0) {
            finish(server, null);
            return;
        }
        if (jumpTo > 0) {
            int next = jumpTo;
            jumpTo = 0;
            go(server, next);
        }
        if (askIn > 0 && --askIn == 0) {
            status(server);
        }
        if (YardCourse.running()) {
            YardCourse.tick(level);
        }
        Chaos.tick(level);
        CreatureWatch.waves(level);
        Train t = TrainManager.get(level).train();
        if (t != null && (Double.isNaN(lastS) || Math.abs(t.s() - lastS) > 15)) {
            lastS = t.s();
            progress();
        }
        if (clock % 20 == 0) {
            trace(players, t);
            CreatureWatch.look(level, players, t, clock % 80 == 0);
        }
        int stall = TestMode.number("stall_s", 180) * 20;
        int most = TestMode.number("chapter_limit_s", 0) * 20;
        if (clock % 20 == 0 && new java.io.File("skip").delete()) { // laid beside the server by whoever watches the session
            stuck(server, t, "skipped by hand");
        } else if (clock - lastProgress > stall) {
            stuck(server, t, "no progress for " + stall / 20 + " s");
        } else if (most > 0 && chapter > 0 && clock - chapterSince > most) {
            stuck(server, t, "not finished after " + most / 20 + " s");
        } else if (clock > TestMode.number("limit_s", 5400) * 20) {
            finish(server, "time limit reached");
        }
    }

    private static void begin(MinecraftServer server) {
        float rate = TestMode.number("rate", 20);
        if (rate != 20) {
            server.tickRateManager().setTickRate(rate);
        }
        TestLog.event("begin", "resumed", RESUMED, "players", PLAYERS, "rate", rate, "config", TestMode.config().has("name") ? TestMode.config().get("name") : null);
        if (TestMode.text("course", "").equals("yard")) {
            YardCourse.begin(server.overworld());
            return;
        }
        List<Integer> chapters = chapters();
        lastChapter = chapters.getLast();
        int next = Integer.getInteger("lasttrain.next", 0); // after a crash
        if (next > 0) {
            go(server, next);
        }
        if (RESUMED) {
            return;
        }
        String command = TestMode.text("start", chapters.getFirst() == 1 ? "lasttrain start" : "lasttrain chapter " + chapters.getFirst());
        TestLog.event("command", "text", command);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** Ends the session, or goes on with the next chapter when the session file says "skip_stuck", so that one run shows every fault. */
    private static void stuck(MinecraftServer server, @Nullable Train t, String why) {
        if (!TestMode.flag("skip_stuck") || chapter == 0) {
            finish(server, why);
            return;
        }
        String what = "chapter " + chapter + ": " + why + ", open: " + OPEN + (t == null ? "" : String.format(Locale.ROOT, ", train at %.1f", t.s()));
        STUCK.add(what);
        TestLog.event("stuck", "chapter", chapter, "why", why, "open", OPEN.toString(), "s", t == null ? null : (Object) t.s());
        LastTrain.LOG.error("CREW STUCK in {}", what);
        if (chapter >= lastChapter) {
            finish(server, null);
        } else {
            go(server, chapter + 1);
        }
    }

    private static void go(MinecraftServer server, int next) {
        String command = "lasttrain chapter " + next;
        TestLog.event("command", "text", command);
        progress();
        chapter = next; // also when the command fails, so that the session comes to an end
        chapterSince = clock;
        OPEN.clear();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** What an administrator reads, and for how many players the adventure is set. */
    private static void status(MinecraftServer server) {
        List<String> said = new ArrayList<>();
        net.minecraft.commands.CommandSource ear = new net.minecraft.commands.CommandSource() {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component text) {
                said.add(text.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSource(ear), "lasttrain status");
        TestLog.event("status", "crew", com.thelasttrain.core.CrewSize.of(server.overworld()), "here", server.getPlayerCount(), "text", String.join(" | ", said));
    }

    private static List<Integer> chapters() {
        List<Integer> out = new ArrayList<>();
        JsonArray a = TestMode.config().has("chapters") ? TestMode.config().getAsJsonArray("chapters") : new JsonArray();
        for (JsonElement e : a) {
            out.add(e.getAsInt());
        }
        return out.isEmpty() ? List.of(1, 2, 3, 4, 5, 6, 7, 8) : out;
    }

    /** Ends the session; {@code problem} is null when everything asked for was reached. */
    static void finish(MinecraftServer server, @Nullable String problem) {
        if (ended) {
            return;
        }
        ended = true;
        CreatureWatch.close(closed);
        String open = Chaos.unresolved();
        if (!STUCK.isEmpty()) {
            problem = (problem == null ? "" : problem + "; ") + "stuck " + STUCK.size() + " time(s): " + String.join("; ", STUCK);
        }
        String all = problem == null ? open : open == null ? problem : problem + "; " + open;
        TestLog.event("end", "ok", all == null, "problem", all, "seconds", clock / 20.0);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            JsonObject o = new JsonObject();
            o.addProperty("end", true);
            TestLink.order(p, o);
        }
        LastTrain.LOG.info(all == null ? "SCENARIO finished" : "SCENARIO failed: " + all);
        stopIn = 60;
    }

    private static void trace(List<ServerPlayer> players, @Nullable Train t) {
        JsonArray list = new JsonArray();
        for (ServerPlayer p : players) {
            Vec3 l = TrainPhysics.localPosition(p);
            JsonObject o = new JsonObject();
            o.addProperty("n", number(p));
            o.addProperty("c", TrainPhysics.ride(p).carriage);
            Vec3 at = l == null ? p.position() : l;
            o.addProperty("at", String.format(Locale.ROOT, "%.1f %.1f %.1f", at.x, at.y, at.z));
            o.addProperty("hp", Math.round(p.getHealth() * 10) / 10.0);
            o.addProperty("hand", p.getMainHandItem().isEmpty() ? "" : p.getMainHandItem().getItem().toString());
            list.add(o);
        }
        watch(t);
        TestLog.event("trace", "s", t == null ? null : (Object) t.s(), "v", t == null ? null : (Object) t.speedMetresPerSecond(), "players", list);
    }

    private static final java.util.Map<String, Float> WATCHED = new java.util.HashMap<>();

    /** Writes down every change of the train values the session file names under "watch". */
    private static void watch(@Nullable Train t) {
        if (t == null || !TestMode.config().has("watch")) {
            return;
        }
        for (JsonElement e : TestMode.config().getAsJsonArray("watch")) {
            float now = t.value(e.getAsString(), 0);
            Float before = WATCHED.put(e.getAsString(), now);
            if (before == null || Math.abs(before - now) > 0.01F) {
                TestLog.event("value", "name", e.getAsString(), "before", before, "now", now, "s", t.s());
            }
        }
    }

    // What the bots say

    static void report(ServerPlayer player, JsonObject o) {
        if (!ON) {
            return;
        }
        if (o.has("place")) {
            place(player, o.getAsJsonObject("place"), o.has("why") ? o.get("why").getAsString() : "no reason given");
        } else {
            TestLog.event("bot", "n", number(player), "say", o);
        }
    }

    private static void place(ServerPlayer player, JsonObject where, String why) {
        boolean allowed = !TestMode.config().has("allow_place") || TestMode.flag("allow_place");
        TestLog.event("placed", "n", number(player), "where", where, "why", why, "allowed", allowed);
        if (allowed) {
            put(player, where);
        }
    }

    /** @param where {"anchor": name} or {"carriage", "x", "y", "z"} or {"x", "y", "z"}, the last with "spot": true for free floor close to it */
    static void put(ServerPlayer player, JsonObject where) {
        Train t = TrainManager.get(player.serverLevel()).train();
        if (where.has("anchor")) {
            Anchors.Anchor a = Anchors.get(where.get("anchor").getAsString());
            Vec3 at = standingSpot(player.serverLevel(), t, a.box() == null ? a.pos() : a.box().getBottomCenter());
            player.teleportTo(at.x, at.y, at.z);
            return;
        }
        Vec3 at = new Vec3(where.get("x").getAsDouble(), where.get("y").getAsDouble(), where.get("z").getAsDouble());
        if (where.has("carriage") && t != null) {
            int c = where.get("carriage").getAsInt();
            TrainPhysics.place(player, c, at, t.pose(c).yaw, 0);
        } else {
            at = where.has("spot") ? standingSpot(player.serverLevel(), t, at) : at;
            player.teleportTo(at.x, at.y, at.z);
        }
    }

    /** A free spot with a floor close to {@code p}. */
    static Vec3 standingSpot(ServerLevel level, @Nullable Train t, Vec3 p) {
        WorldSpace space = new WorldSpace(level, t, (c, n) -> false);
        Vec3 best = p;
        double bestD = Double.MAX_VALUE;
        for (double dx = -2.5; dx <= 2.5; dx += 0.5) {
            for (double dz = -2.5; dz <= 2.5; dz += 0.5) {
                for (double dy = 1.5; dy >= -2; dy -= 0.5) {
                    double x = Math.floor(p.x * 2) / 2 + dx;
                    double z = Math.floor(p.z * 2) / 2 + dz;
                    AABB body = new AABB(x - 0.3, p.y + dy, z - 0.3, x + 0.3, p.y + dy + 1.8, z + 0.3);
                    if (!space.free(body)) {
                        continue;
                    }
                    double fall = space.drop(body, 1);
                    double d = dx * dx + dz * dz + dy * dy;
                    if (fall >= 0 && d < bestD) {
                        bestD = d;
                        best = new Vec3(x, p.y + dy - fall, z);
                    }
                }
            }
        }
        return best;
    }

    // What the game says

    @SubscribeEvent
    static void on(LastTrainEvent.ChapterStarted e) {
        CreatureWatch.close(closed);
        closed = e.chapter;
        chapter = e.chapter;
        chapterSince = clock;
        OPEN.clear();
        note("chapter_started", true, "chapter", e.chapter);
        askIn = 100;
    }

    @SubscribeEvent
    static void on(LastTrainEvent.ChapterCompleted e) {
        note("chapter_completed", true, "chapter", e.chapter);
        List<Integer> chapters = chapters();
        int i = chapters.indexOf(e.chapter);
        if (ON && e.chapter == lastChapter) {
            finishIn = 300; // the final statistics are part of the adventure
        } else if (ON && i >= 0 && chapters.get(i + 1) != e.chapter + 1) {
            jumpTo = chapters.get(i + 1);
        }
    }

    @SubscribeEvent
    static void on(LastTrainEvent.ObjectiveStarted e) {
        note("objective_started", true, "id", e.objective);
        OPEN.add(e.objective);
        Chaos.objective(e.objective, false);
    }

    @SubscribeEvent
    static void on(LastTrainEvent.ObjectiveCompleted e) {
        note("objective_completed", true, "id", e.objective);
        OPEN.remove(e.objective);
        Chaos.objective(e.objective, true);
    }

    @SubscribeEvent
    static void on(LastTrainEvent.TrainDamaged e) {
        note("train_damaged", false, "part", e.part, "amount", e.amount, "cause", e.cause);
    }

    @SubscribeEvent
    static void on(LastTrainEvent.UpgradeInstalled e) {
        note("upgrade", true, "mount", e.mount, "n", e.player == null ? 0 : number(e.player));
    }

    @SubscribeEvent
    static void on(LastTrainEvent.PlayerDowned e) {
        note("downed", false, "n", number(e.player));
    }

    @SubscribeEvent
    static void on(LastTrainEvent.PlayerRevived e) {
        note("revived", false, "n", number(e.player), "by", e.rescuer == null ? 0 : number(e.rescuer));
    }

    @SubscribeEvent
    static void on(LastTrainEvent.TeamWiped e) {
        note("wiped", false);
    }

    private static void note(String what, boolean progress, Object... pairs) {
        if (ON) {
            TestLog.event(what, pairs);
            if (progress) {
                progress();
            }
        }
    }

    @SubscribeEvent
    static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer p) {
            TestLog.event("joined", "n", number(p));
        }
    }

    @SubscribeEvent
    static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer p) {
            TestLog.event("left", "n", number(p));
        }
    }
}
