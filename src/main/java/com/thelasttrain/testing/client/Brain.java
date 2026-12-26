package com.thelasttrain.testing.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.testing.crew.TestMode;
import com.thelasttrain.testing.nav.PathFinder;
import com.thelasttrain.testing.nav.TrainSpace;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Decides what one automated player does: help a teammate who is down, fight what is close, dress its wounds, do its share of the open objectives, or take
 * its place on the train. What "its share" is comes from the plan in the session file, and without one from the objective's markers:
 *
 * <pre>
 * "plan": { "ch1_battery": [ {"who": [2], "steps": [ {"do": "carry", "item": "heavy_battery", "from": "a", "to": "0/battery_slot"} ]} ] }
 * steps: guard anchor radius seconds | shoot carriage,x,y,z|turret seconds | use id [item] | take item from [count] | carry item from to | go anchor|carriage,x,y,z [radius] | drive to [stop, speed, together] | fight [radius] | wait seconds
 * a part with "urgent": true goes before fighting and helping
 * a part with "after": ["ch1_brace"] waits while one of these objectives is open, but no longer than "limit_s" (90); "after_s": 300 joins that late
 * take: "visit": true opens the container even when the item is in the pocket already
 * use: "optional": true when somebody may have done it already
 * any step: "unless": a train value that makes it unnecessary once it reaches 1
 * </pre>
 */
final class Brain {
    /** Where each player rides when there is nothing to do: driver, engineer, defender, scout. */
    private static final double[][] HOME = {{0, 1.2, 3.5}, {1, 0, 2}, {3, 0, 2}, {2, 0, 2}, {2, 0, -4}};
    private static final int ME = TestMode.BOT;
    private static final int CLOSE = 5;

    private final LocalPlayer p;
    private final Body body = new Body();
    /** Steps finished, by "objective/assignment". */
    private final Map<String, Integer> done = new HashMap<>();
    private final Map<String, Integer> rests = new HashMap<>();
    private final Map<String, Integer> failures = new HashMap<>();
    private int clock;
    @Nullable
    private Job job;
    private String key = "";
    private int holdFor;
    private int abandonFor;
    @Nullable
    private String useNow;
    private int settle = 40;
    private boolean wasDown;
    private String said = "";
    private int homeAgain;
    private final Set<String> seen = new HashSet<>();
    /** When each objective was first open, on this player's clock. */
    private final Map<String, Integer> opened = new HashMap<>();
    @Nullable
    private ObjectivesPayload current;
    @Nullable
    private String pictureOf;
    private int pictureIn = 40;

    Brain(LocalPlayer p, @Nullable Brain before) {
        this.p = p;
        if (before != null) { // the same person after joining again or after a respawn
            clock = before.clock;
            done.putAll(before.done);
            failures.putAll(before.failures);
            seen.addAll(before.seen);
            opened.putAll(before.opened);
        }
    }

    LocalPlayer player() {
        return p;
    }

    void order(JsonObject o) {
        if (o.has("hold")) {
            holdFor = o.get("hold").getAsInt();
        }
        if (o.has("abandon")) {
            abandonFor = o.get("abandon").getAsInt() * 20;
        }
        if (o.has("use")) {
            useNow = o.get("use").getAsString();
        }
    }

    void tick(Input in) {
        clock++;
        if (settle > 0) {
            settle--;
            return;
        }
        if (holdFor > 0) {
            holdFor--;
            body.stop();
            body.release();
            return;
        }
        if (Downed.isDown(p)) {
            if (!wasDown) {
                wasDown = true;
                drop();
                body.stop();
                CrewBot.say("down", "waiting for help");
            }
            return;
        }
        if (wasDown) {
            wasDown = false;
            CrewBot.say("up", "on its feet again");
        }
        if (p.isSpectator()) {
            return;
        }
        choose();
        if (com.thelasttrain.combat.client.TurretView.manning() && !(job instanceof Job.Shoot)) {
            in.shiftKeyDown = clock % 10 < 5; // whatever comes next begins with leaving the gun
            if (++atTheGun == 100) {
                CrewBot.say("no effect", "sneaking for 100 ticks does not leave the mounted gun");
            }
            return;
        }
        if (atTheGun > 0) {
            CrewBot.say("left the gun", "by sneaking, after " + atTheGun + " ticks, now at " + Body.where(p));
            atTheGun = 0;
        }
        if (job == null) {
            body.stop();
            return;
        }
        Job.State state = job.tick(p, body, in);
        body.tick(p, in);
        if (state != Job.State.BUSY) {
            finished(state);
        }
    }

    // ------------------------------------------------------------------ choosing

    private void drop() {
        if (job != null) {
            job.interrupted();
            body.release();
        }
        job = null;
        key = "";
    }

    private void take(String newKey, java.util.function.Supplier<Job> next) {
        if (newKey.equals(key) && job != null) {
            return;
        }
        drop();
        body.stop();
        key = newKey;
        job = next.get();
        String text = job.toString();
        if (!text.equals(said)) {
            said = text;
            CrewBot.say("job", text);
        }
    }

    private void choose() {
        if (useNow != null) {
            String id = useNow;
            take("order", () -> new Job.Use(id, null));
            return;
        }
        if (abandonFor > 0) {
            abandonFor--;
            take("abandon", this::leaveTrain);
            return;
        }
        ObjectivesPayload now = MissionClient.objectives();
        current = now;
        if (now != null) {
            now.entries().stream().filter(e -> !e.done()).forEach(e -> opened.putIfAbsent(e.id(), clock));
        }
        if (now != null && now.active() && !now.paused()) { // what decides whether everybody gets away comes before the fight, as it would for people
            for (ObjectivesPayload.Entry e : now.entries()) {
                if (!e.done() && urgent(e) && share(e)) {
                    return;
                }
            }
        }
        String friend = friendToHelp();
        if (friend != null) {
            if (!friend.equals(helped)) {
                helped = friend;
                helps = 0;
            }
            take("help " + friend, () -> new Job.Use("downed/" + friend, helps == 0 ? 2.6 : helps == 1 ? 1.8 : 1.3));
            return;
        }
        boolean atTheLevers = (job instanceof Job.Drive || job instanceof Job.Shoot) && Body.trainMoves();
        if (key.equals("defend") && job != null || Fight.nearest(p, atTheLevers ? 3 : ME == 3 ? 12 : CLOSE) != null) {
            take("defend", () -> new Fight(ME == 3 ? 14 : CLOSE + 2));
            return;
        }
        if (key.equals("heal") && job != null || Job.Heal.needed(p) && rests.getOrDefault("heal", 0) <= clock) {
            take("heal", Job.Heal::new);
            return;
        }
        pictures(now);
        if (now != null && now.active() && !now.paused()) {
            for (ObjectivesPayload.Entry e : now.entries()) {
                if (!e.done() && share(e)) {
                    return;
                }
            }
        }
        if (homeAgain > 0) {
            homeAgain--;
            drop();
            return;
        }
        double[] h = HOME[ME - 1];
        if (ClientTrain.get() != null) {
            take("home", () -> new Job.Go(Target.spot("its place", (int) h[0], new Vec3(h[1], 1.25, h[2]), 1.2)));
        } else {
            drop();
        }
    }

    /** One picture two seconds after each new objective, for the report and the gallery. */
    private void pictures(@Nullable ObjectivesPayload now) {
        if (now != null) {
            now.entries().stream().filter(e -> !e.done() && seen.add(e.id())).forEach(e -> pictureOf = e.id());
        }
        if (pictureOf == null) {
            pictureIn = 40;
        } else if (--pictureIn == 0) {
            CrewBot.picture(pictureOf);
            pictureOf = null;
        }
    }

    /** Takes up this player's part of an objective. False when it has none, or is resting after a failure. */
    private boolean share(ObjectivesPayload.Entry e) {
        List<JsonObject> parts = assignments(e);
        for (int i = 0; i < parts.size(); i++) {
            String k = e.id() + "/" + i;
            if (rests.getOrDefault(k, 0) > clock || early(e, parts.get(i))) {
                continue;
            }
            JsonArray steps = parts.get(i).getAsJsonArray("steps");
            int n = done.getOrDefault(k, 0);
            while (n < steps.size() && unnecessary(steps.get(n).getAsJsonObject())) {
                n++;
            }
            done.put(k, n);
            if (n >= steps.size()) {
                // Everything was done, yet the objective is open. Give the game a moment, then go through it again.
                done.put(k, 0);
                rests.put(k, clock + 300);
                CrewBot.say("again", e.id() + " is still open after its steps");
                continue;
            }
            JsonObject step = steps.get(n).getAsJsonObject();
            take(k + "/" + n, () -> job(step));
            return true;
        }
        return false;
    }

    /** Whether this player's part of the objective is marked "urgent" in the plan. */
    private boolean urgent(ObjectivesPayload.Entry e) {
        return assignments(e).stream().anyMatch(a -> a.has("urgent") && a.get("urgent").getAsBoolean() && !(boarding(a) && Body.aboard(p)) && !early(e, a));
    }

    /** Whether a part of the plan waits for something else that is still open, or for its time. */
    private boolean early(ObjectivesPayload.Entry e, JsonObject part) {
        int open = clock - opened.getOrDefault(e.id(), clock);
        if (open < number(part, "after_s", 0) * 20) {
            return true;
        }
        if (part.has("after") && current != null && open < number(part, "limit_s", 90) * 20) {
            JsonArray others = part.getAsJsonArray("after");
            return current.entries().stream().anyMatch(o -> !o.done() && others.contains(new com.google.gson.JsonPrimitive(o.id())));
        }
        return false;
    }

    /** "Everybody aboard" is done once the player is aboard; after that helping and fighting come first again. */
    private static boolean boarding(JsonObject part) {
        for (JsonElement s : part.getAsJsonArray("steps")) {
            if (!s.getAsJsonObject().get("do").getAsString().equals("go") || !s.getAsJsonObject().has("carriage")) {
                return false;
            }
        }
        return true;
    }

    private static boolean unnecessary(JsonObject step) {
        ClientTrain t = ClientTrain.get();
        return step.has("unless") && t != null && t.value(step.get("unless").getAsString()) >= 1;
    }

    private static List<JsonObject> assignments(ObjectivesPayload.Entry e) {
        List<JsonObject> mine = new ArrayList<>();
        JsonObject plan = TestMode.config().has("plan") ? TestMode.config().getAsJsonObject("plan") : new JsonObject();
        if (plan.has(e.id())) {
            for (JsonElement a : plan.getAsJsonArray(e.id())) {
                JsonObject o = a.getAsJsonObject();
                if (!o.has("who") || o.getAsJsonArray("who").contains(new com.google.gson.JsonPrimitive(ME))) {
                    mine.add(o);
                }
            }
            return mine;
        }
        // No plan: the markers are shared out among everyone but the driver.
        for (int i = 0; i < e.markers().size(); i++) {
            if (ME != 1 && i % 3 == ME - 2) {
                JsonObject step = new JsonObject();
                step.addProperty("do", "marker");
                step.addProperty("id", e.markers().get(i));
                JsonArray steps = new JsonArray();
                steps.add(step);
                JsonObject o = new JsonObject();
                o.add("steps", steps);
                mine.add(o);
            }
        }
        return mine;
    }

    private int atTheGun;
    private String helped = "";
    private int helps;

    private static Job job(JsonObject s) {
        String what = s.get("do").getAsString();
        String item = s.has("item") ? s.get("item").getAsString() : null;
        return switch (what) {
            case "use" -> {
                Job.Use use = new Job.Use(s.get("id").getAsString(), item);
                use.optional = s.has("optional") && s.get("optional").getAsBoolean();
                yield use;
            }
            case "marker" -> Job.find(s.get("id").getAsString()) != null || s.get("id").getAsString().contains("/")
                ? new Job.Use(s.get("id").getAsString(), null) : Job.Go.anchor(s.get("id").getAsString(), 2.5);
            case "take" -> {
                Job.Take take = new Job.Take(item, s.get("from").getAsString(), (int) number(s, "count", 1));
                take.visit = s.has("visit") && s.get("visit").getAsBoolean();
                yield take;
            }
            case "guard" -> new Job.Guard(s.get("anchor").getAsString(), number(s, "radius", 5), (int) (number(s, "seconds", 30) * 20));
            case "shoot" -> new Job.Shoot(Target.spot("carriage " + (int) number(s, "carriage", 3), (int) number(s, "carriage", 3),
                new Vec3(number(s, "x", 0), number(s, "y", 1.25), number(s, "z", 0)), 1.2), s.has("turret") && s.get("turret").getAsBoolean(),
                (int) (number(s, "seconds", 60) * 20));
            case "carry" -> new Job.Carry(item, s.get("from").getAsString(), s.get("to").getAsString());
            case "go" -> s.has("anchor") ? Job.Go.anchor(s.get("anchor").getAsString(), number(s, "radius", 2.5))
                : new Job.Go(Target.spot("a place in carriage " + s.get("carriage").getAsInt(), s.get("carriage").getAsInt(),
                    new Vec3(number(s, "x", 0), number(s, "y", 1.25), number(s, "z", 0)), number(s, "radius", 1.2)));
            case "drive" -> Job.Drive.of(s);
            case "fight" -> new Fight(number(s, "radius", 40));
            case "wait" -> new Job.Wait((int) (number(s, "seconds", 5) * 20));
            default -> throw new IllegalArgumentException("The crew plan has an unknown step: " + s);
        };
    }

    private static double number(JsonObject o, String key, double fallback) {
        return o.has(key) ? o.get(key).getAsDouble() : fallback;
    }

    private Job leaveTrain() {
        ClientTrain t = ClientTrain.get();
        Vec3 l = Body.aboard(p) ? TrainPhysics.localPosition(p) : Vec3.ZERO;
        int c = Math.max(0, TrainPhysics.ride(p).carriage);
        Vec3 out = t == null ? p.position() : t.pose(c).toWorld(l.x >= 0 ? 9 : -9, 0, l.z);
        return new Job.Go(Target.spot("a place beside the line", -1, out, 4));
    }

    /** Name of a teammate who is down and for whom this player is the closest helper. */
    @Nullable
    private String friendToHelp() {
        List<AbstractClientPlayer> all = p.clientLevel.players();
        for (AbstractClientPlayer hurt : all) {
            if (hurt == p || !Downed.isDown(hurt) || Job.find("downed/" + hurt.getScoreboardName()) == null) {
                continue;
            }
            boolean moving = Body.trainMoves();
            AbstractClientPlayer helper = all.stream()
                .filter(o -> o != hurt && !Downed.isDown(o) && !o.isSpectator() && (!moving || Body.aboard(o) == Body.aboard(hurt)))
                .min(Comparator.<AbstractClientPlayer>comparingDouble(o -> o.distanceToSqr(hurt) + (moving && o.getScoreboardName().endsWith("1") ? 1.0E6 : 0))
                    .thenComparing(AbstractClientPlayer::getScoreboardName)).orElse(null);
            boolean already = key.equals("help " + hurt.getScoreboardName());
            if (already || helper == p) {
                return hurt.getScoreboardName();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ outcomes

    private void finished(Job.State state) {
        String k = key;
        Job was = job;
        drop();
        body.stop();
        int slash = k.lastIndexOf('/');
        if (state == Job.State.DONE) {
            failures.remove(k);
            if (k.startsWith("help ")) {
                if (++helps % 3 == 2) { // the help had been given, and yet the friend is still down
                    CrewBot.say("no effect", "held " + was + " to the end " + helps + " times, but it did nothing; standing at " + Body.where(p));
                }
            } else if (k.equals("order")) {
                useNow = null;
            } else if (k.equals("home")) {
                homeAgain = 60;
            } else if (slash > 0) {
                done.merge(k.substring(0, slash), 1, Integer::sum);
            }
            return;
        }
        int n = failures.merge(k, 1, Integer::sum);
        CrewBot.say("failed", was + ": " + was.note);
        CrewBot.picture("failed_" + was);
        if (k.equals("order")) {
            useNow = null;
            return;
        }
        if (k.equals("heal")) {
            rests.put(k, clock + 200);
            return;
        }
        Target t = was.wanted();
        boolean way = was.note.startsWith("no way") || was.note.startsWith("stuck") || was.note.startsWith("cannot get") || was.note.startsWith("no footing");
        if (n <= 3 && t != null && way) { // being put somewhere else helps with nothing but the way
            place(t, was + ": " + was.note);
            settle = 30;
        } else if (slash > 0) {
            if (was.note.startsWith("lost the")) {
                done.remove(k.substring(0, slash)); // begin again with fetching one
            }
            rests.put(k.substring(0, slash), clock + (was.note.startsWith("lost the") ? 20 : 200));
        } else {
            homeAgain = 200;
        }
    }

    /** Asks the test server for help. It writes every such request down, so a pass never hides a place nobody can walk to. */
    private void place(Target t, String why) {
        JsonObject where = new JsonObject();
        Vec3 at = t.box().getBottomCenter();
        if (t.carriage() >= 0) {
            where.addProperty("carriage", t.carriage());
            Vec3 spot = spotAboard(t);
            at = spot == null ? new Vec3(0, 1.25, at.z) : spot;
        } else {
            where.addProperty("spot", true);
        }
        where.addProperty("x", at.x);
        where.addProperty("y", at.y);
        where.addProperty("z", at.z);
        JsonObject o = new JsonObject();
        o.add("place", where);
        o.addProperty("why", why);
        CrewBot.say(o);
    }

    @Nullable
    private static Vec3 spotAboard(Target t) {
        ClientTrain train = ClientTrain.get();
        if (train == null) {
            return null;
        }
        TrainSpace space = new TrainSpace(train::isOpen);
        PathFinder.Goal goal = t.inTrain(space);
        Vec3 c = t.box().getCenter();
        Vec3 best = null;
        for (double x = -1.5; x <= 1.5; x += 0.25) {
            for (double dz = -3; dz <= 3; dz += 0.25) {
                Vec3 f = TrainSpace.toTrain(t.carriage(), new Vec3(x, 1.25, c.z + dz));
                AABB b = new AABB(f.x - 0.3, f.y, f.z - 0.3, f.x + 0.3, f.y + 1.8, f.z + 0.3);
                if (space.free(b) && space.drop(b, 0.1) >= 0 && goal.reached(f)
                    && (best == null || f.distanceToSqr(TrainSpace.toTrain(t.carriage(), c)) < best.distanceToSqr(TrainSpace.toTrain(t.carriage(), c)))) {
                    best = f;
                }
            }
        }
        return best == null ? null : best.add(0, 0, TrainSpace.PITCH * t.carriage());
    }
}
