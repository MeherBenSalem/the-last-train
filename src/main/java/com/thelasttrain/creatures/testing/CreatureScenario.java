package com.thelasttrain.creatures.testing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.creatures.Creature;
import com.thelasttrain.creatures.Order;
import com.thelasttrain.creatures.Population;
import com.thelasttrain.creatures.Spawning;
import com.thelasttrain.creatures.Stalker;
import com.thelasttrain.creatures.train.Parts;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of the creature tests on the test line, enabled with -Dlasttrain.scenario=creatures_chase, creatures_climb, creatures_crowd or
 * creatures_stalker. creatures_map3 to creatures_map6 send the waves of that chapter's file on the real map (--world run/map/world).
 * The first client (role "stand") is the prey; the second (role "gallery") carries the camera.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class CreatureScenario {
    private static final String NAME = System.getProperty("lasttrain.scenario", "");
    private static final boolean ON = NAME.startsWith("creatures_");

    /** What has been seen of one creature. */
    private static final class Trace {
        final Set<Integer> carriages = new LinkedHashSet<>();
        final Set<Creature.Hold> holds = new LinkedHashSet<>();
        int carriage = -1;
        Creature.Hold hold = Creature.Hold.UPRIGHT;
        int hits;
        String mind = "";
        /** Where it was, in carriage space, when it first came aboard. */
        Vec3 entered;
        int bornAt = clock;
        int reachedAt = -1;
        double nearest = Double.MAX_VALUE;
    }

    /** One part of a test: it runs until {@code until} is true or the time is up, and then judges. */
    private record Stage(String name, int most, Runnable start, Runnable each, BooleanSupplier until, Runnable judge) {}

    private static final ArrayDeque<Stage> STAGES = new ArrayDeque<>();
    private static final Map<Integer, Trace> TRACES = new HashMap<>();
    private static final Map<String, Integer> DAMAGED = new LinkedHashMap<>();
    private static ServerLevel level;
    private static ServerPlayer prey;
    private static ServerPlayer camera;
    private static Train train;
    private static double top = 7.0 / 20;
    private static Stage stage;
    private static int age;
    private static int clock = -1;
    private static int problems;
    private static Creature star;
    private static Creature ghost;
    private static final List<Creature> fast = new ArrayList<>();
    private static Vec3 angle = new Vec3(5, 1.5, 3);
    private static int shots;

    private static long tickStart;
    private static long entityStart;
    private static long entityTime;
    private static List<Double> ticks = new ArrayList<>();
    private static List<Double> own = new ArrayList<>();

    private CreatureScenario() {}

    // ------------------------------------------------------------------ frame

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre event) {
        tickStart = System.nanoTime();
        entityTime = 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void beforeEntity(EntityTickEvent.Pre event) {
        if (ON && event.getEntity() instanceof Creature && !event.getEntity().level().isClientSide) {
            entityStart = System.nanoTime();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void afterEntity(EntityTickEvent.Post event) {
        if (ON && event.getEntity() instanceof Creature && !event.getEntity().level().isClientSide) {
            entityTime += System.nanoTime() - entityStart;
        }
    }

    @SubscribeEvent
    static void onDamaged(LastTrainEvent.TrainDamaged event) {
        if (ON) {
            DAMAGED.merge(event.part, 1, Integer::sum);
        }
    }

    @SubscribeEvent
    static void onHurt(LivingDamageEvent.Post event) {
        if (ON && event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() instanceof Creature c) {
            trace(c).hits++;
            log("%s hits %s for %.1f, carriage %d", c, p.getScoreboardName(), event.getNewDamage(), c.carriage());
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        ticks.add((System.nanoTime() - tickStart) / 1.0E6);
        own.add(entityTime / 1.0E6);
        if (clock < 0) {
            List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
            if (players.size() < 2 || players.stream().anyMatch(p -> p.tickCount < 40)) {
                return;
            }
            level = event.getServer().overworld();
            for (ServerPlayer p : players) {
                if (p.getScoreboardName().equals("Bot1")) {
                    prey = p;
                } else {
                    camera = p;
                }
            }
            setUp();
        }
        clock++;
        try {
            watch();
            run(event);
        } catch (RuntimeException e) {
            LastTrain.LOG.error("SCENARIO failed", e);
            STAGES.clear();
            stage = null;
            event.getServer().halt(false);
        }
    }

    private static void run(ServerTickEvent.Post event) {
        if (stage == null || stage.until.getAsBoolean() || age > stage.most) {
            if (stage != null) {
                log("%s ends after %d ticks", stage.name, age);
                stage.judge.run();
            }
            stage = STAGES.poll();
            age = 0;
            if (stage == null) {
                LastTrain.LOG.info(problems == 0 ? "SCENARIO finished" : "SCENARIO failed with {} problems", problems);
                event.getServer().halt(false);
                return;
            }
            log("%s begins", stage.name);
            stage.start.run();
        }
        age++;
        stage.each.run();
        film();
    }

    private static void log(String format, Object... args) {
        LastTrain.LOG.info("CREA {} {}", clock, String.format(Locale.ROOT, format, args));
    }

    private static void check(boolean good, String what) {
        LastTrain.LOG.info("SCENARIO {}: {}", good ? "ok" : "problem", what);
        problems += good ? 0 : 1;
    }

    private static Trace trace(Creature c) {
        return TRACES.computeIfAbsent(c.getId(), i -> new Trace());
    }

    private static void watch() {
        for (Creature c : Population.get(level).creatures()) {
            Trace t = trace(c);
            int carriage = c.carriage();
            Vec3 l = c.trainSpace();
            String mind = c instanceof Stalker s ? s.mind().toString() : "";
            if (carriage != t.carriage || c.hold() != t.hold || !mind.equals(t.mind)) {
                log("%s %s %d->%d, %s->%s%s at %s, train %.2f b/s", c.species(), "#" + c.getId(), t.carriage, carriage, t.hold, c.hold(),
                    mind.isEmpty() ? "" : ", " + t.mind + "->" + mind, l == null ? "ground" : text(l), train.speed() * 20);
                t.carriage = carriage;
                t.hold = c.hold();
                t.mind = mind;
            }
            if (carriage >= 0) {
                t.carriages.add(carriage);
                t.entered = t.entered == null ? l : t.entered;
            }
            double d = c.distanceTo(prey);
            t.nearest = Math.min(t.nearest, d);
            if (t.reachedAt < 0 && (d < 3.5 || carriage >= 0)) {
                t.reachedAt = clock;
            }
            t.holds.add(c.hold());
            if (clock % 20 == 0 && (Population.get(level).creatures().size() < 5 || c == star)) {
                log("  %s#%d %s at %s, loop %s, %.1f from the prey, train %.1f b/s", c.species(), c.getId(), carriage >= 0 ? "carriage " + carriage : "ground",
                    l == null ? trackText(c.position()) : text(l), c.loop(), c.distanceTo(prey), train.speed() * 20);
            }
        }
    }

    private static String text(Vec3 v) {
        return String.format(Locale.ROOT, "(%.2f %.2f %.2f)", v.x, v.y, v.z);
    }

    private static String trackText(Vec3 p) {
        double s = train.route().nearest(p, train.s() - 30, 120);
        Vec3 r = train.route().position(s);
        return String.format(Locale.ROOT, "s%+.1f from the nose, %.1f aside, %.1f up", s - train.s(), Math.hypot(p.x - r.x, p.z - r.z), p.y - r.y);
    }

    // ------------------------------------------------------------------ camera

    private static void film() {
        if (star == null || star.isRemoved()) {
            return;
        }
        Vec3 l = star.trainSpace();
        int c = star.carriage();
        if (l != null && c >= 0) {
            boolean inside = Math.abs(l.x) < 2.4 && l.y < 4.4 && star.hold() == Creature.Hold.UPRIGHT;
            Vec3 to = l.add(0, star.getBbHeight() * 0.55, 0);
            double side = l.x >= 0 ? 1 : -1;
            Vec3 from = inside ? new Vec3(0, 2.9, l.z > 3 ? l.z - 4 : l.z + 4) : to.add(side * 4.5, 1.2, 2.6);
            camera(c, from, to);
        } else {
            Vec3 to = star.position().add(0, star.getBbHeight() * 0.55, 0);
            Vec3 along = train.route().tangent(train.route().nearest(to, train.s() - 30, 120));
            Vec3 left = new Vec3(along.z, 0, -along.x);
            camera(-1, to.add(along.scale(angle.x)).add(0, angle.y, 0).add(left.scale(angle.z)), to);
        }
    }

    private static int cameraMoved;

    private static void camera(int carriage, Vec3 from, Vec3 to) {
        // The server takes no long jumps from a client, and would go on sending it the surroundings of its old place.
        Vec3 at = carriage >= 0 ? train.pose(carriage).toWorld(from) : from;
        if (camera.position().distanceTo(at) > 7 && clock - cameraMoved > 10) {
            cameraMoved = clock;
            camera.teleportTo(level, at.x, at.y - camera.getEyeHeight(), at.z, camera.getYRot(), camera.getXRot());
        }
        say("cam %d %.3f %.3f %.3f %.3f %.3f %.3f", carriage, from.x, from.y, from.z, to.x, to.y, to.z);
    }

    private static void say(String format, Object... args) {
        camera.sendSystemMessage(Component.literal("fxg " + String.format(Locale.ROOT, format, args)));
    }

    private static void shot(String name) {
        say("shot %02d_%s", ++shots, name);
    }

    // ------------------------------------------------------------------ setting

    private static void setUp() {
        clock = 0;
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, level.getServer());
        level.setDayTime(NAME.equals("creatures_stalker") ? 18000 : 1000);
        camera.setGameMode(GameType.SPECTATOR);
        prey.setGameMode(GameType.SURVIVAL);
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        prey.setHealth(1000);
        if (NAME.startsWith("creatures_map")) {
            map(NAME.charAt(NAME.length() - 1) - '0');
            return;
        }
        train("proto", 80);
        switch (NAME) {
            case "creatures_chase" -> chase();
            case "creatures_climb" -> climb();
            case "creatures_crowd" -> crowd();
            case "creatures_stalker" -> stalker();
            default -> throw new IllegalArgumentException("Unknown scenario " + NAME);
        }
    }

    private static void train(String route, double s) {
        train = TrainManager.get(level).create(route, s);
        train.setEngine(ENGINE);
    }

    private static final Train.Engine ENGINE = new Train.Engine() {
        @Override
        public double acceleration(Train t) {
            return 0.008;
        }

        @Override
        public double topSpeed(Train t) {
            return top;
        }
    };

    /** On the real line the train systems hold the levers of a cold engine. The test takes them back every tick. */
    private static void drive() {
        train.setEngine(ENGINE);
        train.setThrottle(1);
        train.setBrake(0);
        train.setEmergencyBrake(false);
        for (String source : com.thelasttrain.mechanical.sim.TrainSim.CAP_SOURCES) {
            train.clearSpeedCap(source);
        }
    }

    // ------------------------------------------------------------------ the real map

    private record Sent(String key, double from) {}

    private static final List<JsonObject> COMING = new ArrayList<>();
    private static final List<Integer> COMING_AT = new ArrayList<>();
    private static final Set<String> SENT = new LinkedHashSet<>();

    private static void map(int chapter) {
        level.setDayTime(14000);
        switch (chapter) {
            case 3 -> {
                onMap("tanker, on foot", 3, 1720, 0, "forest.tanker_pump", 900, new Sent("forest.tanker_pump", 0));
                onMap("tanker, aboard", 3, 1720, 0, null, 900, new Sent("forest.tanker_pump", 0));
            }
            case 4 -> {
                onMap("lab, below", 4, 2400, 0, "military.generator_switch", 900, new Sent("containment", 0));
                onMap("lab, aboard", 4, 2400, 0, null, 1100, new Sent("containment", 0));
            }
            case 5 -> {
                onMap("gantries", 5, 3110, 10, null, 1000, new Sent("gantry_a", 3150), new Sent("gantry_b", 3395));
                onMap("horde", 5, 3692, 10, null, 900, new Sent("horde", 3700), new Sent("horde_2", 3790), new Sent("horde_3", 3880), new Sent("horde_4", 3990));
                onMap("winch", 5, 3660, 0, "valley.crane_winch_panel", 900, new Sent("valley.crane_winch_panel", 0));
            }
            case 6 -> {
                onMap("first system", 6, 4550, 0, "evac.switch_console", 700, new Sent("system_1", 0));
                onMap("second system", 6, 4550, 0, null, 800, new Sent("system_2", 0));
                onMap("third system", 6, 4550, 0, "evac.blastdoor_booth", 700, new Sent("awakening", 0));
            }
            default -> throw new IllegalArgumentException("No map test for chapter " + chapter);
        }
    }

    /**
     * One situation of a chapter: the train at s with this speed, the prey at an anchor or aboard, and the waves of the file's entries with
     * these ids or anchors, each sent when the train has passed its place.
     */
    private static void onMap(String name, int chapter, double s, double speed, String where, int most, Sent... waves) {
        stage(name + ": getting there", 140, () -> {
            clear();
            train("main", s);
            top = 0;
            angle = new Vec3(6, 3, 5);
            placePrey(where);
            Vec3 over = prey.position().add(3, 6, 3);
            camera(-1, over, prey.position());
        }, () -> {
            if (age == 60 || age == 100) {
                placePrey(where); // the ground is there now
            }
        }, () -> false, () -> {});
        stage(name, most, () -> {
            TRACES.clear();
            DAMAGED.clear();
            COMING.clear();
            COMING_AT.clear();
            SENT.clear();
            Population.get(level).setChapter(chapter);
            depart(Math.max(speed, 0.001));
            if (speed == 0) {
                train.setThrottle(0);
            }
        }, () -> {
            if (speed > 0) {
                drive();
            }
            for (Sent w : waves) {
                if (train.s() >= w.from && SENT.add(w.key)) {
                    for (JsonObject p : waves(chapter, w.key)) {
                        COMING.add(p);
                        COMING_AT.add(clock + (p.has("delay_s") ? (int) (p.get("delay_s").getAsDouble() * 20) : 0));
                    }
                }
            }
            for (int i = COMING.size() - 1; i >= 0; i--) {
                if (clock >= COMING_AT.get(i)) {
                    log("sends %s", COMING.get(i));
                    Spawning.wave(level, COMING.get(i), chapter);
                    COMING.remove(i);
                    COMING_AT.remove(i);
                }
            }
            if (age % 40 == 0) {
                star = Population.get(level).creatures().stream().filter(c -> c.isAlive() && !(c instanceof Stalker)).min(Comparator.comparingDouble(c -> c.distanceTo(prey))).orElse(star);
            }
            if (age % 100 == 0) {
                log("  train at s %.0f, %.1f b/s", train.s(), train.speed() * 20);
                for (Creature c : Population.get(level).creatures()) {
                    log("  %s#%d %s %s, %.1f from the prey", c.species(), c.getId(), c.carriage() >= 0 ? "carriage " + c.carriage() : "ground", trackText(c.position()), c.distanceTo(prey));
                }
                shot(name.replaceAll("[^a-z]+", "_"));
            }
        }, () -> false, () -> {
            int came = 0;
            int hits = 0;
            List<Integer> took = new ArrayList<>();
            for (Trace t : TRACES.values()) {
                hits += t.hits;
                if (t.reachedAt >= 0) {
                    came++;
                    took.add(t.reachedAt - t.bornAt);
                }
            }
            Collections.sort(took);
            int blows = DAMAGED.values().stream().mapToInt(i -> i).sum();
            log("RESULT %s: %d creatures, %d reached the train or the player, ticks needed %s, %d hits on the player, %d blows on the train %s",
                name, TRACES.size(), came, took, hits, blows, DAMAGED);
            check(came * 3 >= TRACES.size() * 2 && came > 1, name + ": " + came + " of " + TRACES.size() + " reached the train or the player");
            check(hits + blows >= 8, name + ": " + hits + " hits and " + blows + " blows on the train");
            clear();
        });
    }

    private static void placePrey(String where) {
        if (where == null) {
            TrainPhysics.place(prey, 1, new Vec3(0, 1.3, 2), train.pose(1).yaw + 180, 0);
            return;
        }
        Vec3 at = Anchors.get(where).pos();
        Vec3 ground = null;
        for (int i = 0; i < 40 && ground == null; i++) {
            ground = Spawning.stand(level, at.add(i % 5 * 0.7 * (i % 2 == 0 ? 1 : -1), 0, i / 5 * 0.6 * (i % 3 == 0 ? 1 : -1)));
        }
        Vec3 to = ground == null ? at : ground;
        prey.teleportTo(level, to.x, to.y, to.z, 0, 0);
    }

    /** The spawn_wave actions inside the chapter file's entry with this id or anchor. */
    private static List<JsonObject> waves(int chapter, String key) {
        var file = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(LastTrain.MOD_ID, "lasttrain/chapters/ch0" + chapter + ".json");
        try (Reader r = level.getServer().getResourceManager().getResourceOrThrow(file).openAsReader()) {
            List<JsonObject> out = new ArrayList<>();
            find(JsonParser.parseReader(r), key, false, out);
            if (out.isEmpty()) {
                throw new IllegalStateException("No waves at " + key + " in " + file);
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void find(JsonElement e, String key, boolean inside, List<JsonObject> out) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> find(x, key, inside, out));
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            boolean here = inside || is(o, "id", key) || is(o, "anchor", key) && !o.has("action");
            if (here && is(o, "action", "spawn_wave")) {
                out.add(o);
            }
            o.entrySet().forEach(x -> find(x.getValue(), key, here, out));
        }
    }

    private static boolean is(JsonObject o, String name, String value) {
        return o.has(name) && o.get(name).isJsonPrimitive() && o.get(name).getAsString().equals(value);
    }

    private static void stage(String name, int most, Runnable start, Runnable each, BooleanSupplier until, Runnable judge) {
        STAGES.add(new Stage(name, most, start, each, until, judge));
    }

    private static void wait(String name, int most) {
        stage(name, most, () -> {}, () -> {}, () -> false, () -> {});
    }

    private static void innerDoors(boolean open) {
        for (int c = 0; c < train.carriages(); c++) {
            for (String p : train.def(c).dynamic.keySet()) {
                if (p.startsWith("door_front") || p.startsWith("door_rear") || p.equals("rear_gate") || p.equals("door_cab")) {
                    train.setOpen(c, p, open);
                }
            }
        }
    }

    private static void depart(double speed) {
        top = speed / 20;
        train.setEmergencyBrake(false);
        train.clearSpeedCap("test");
        if (train.speed() > top) {
            train.setSpeedCap("test", speed);
        }
        train.setThrottle(1);
    }

    /** Puts a creature on the ground at a distance ahead (+) or behind (-) of the train's nose. */
    private static Creature beside(String mob, double ahead, double side, Order order) {
        RailRoute r = train.route();
        Vec3 at = Spawning.stand(level, r.pointAt(train.s() + ahead, side, 0));
        Creature c = Spawning.one(level, mob, at, 0, order, "test");
        log("%s#%d placed %s", mob, c.getId(), trackText(at));
        return c;
    }

    private static void clear() {
        Population.get(level).clear("");
        star = null;
    }

    private static double[] stats(List<Double> list) {
        List<Double> s = new ArrayList<>(list);
        Collections.sort(s);
        return new double[] {s.stream().mapToDouble(d -> d).average().orElse(0), s.get(s.size() / 2), s.get(s.size() * 95 / 100), s.getLast()};
    }

    // ------------------------------------------------------------------ chase

    private static void chase() {
        stage("departure", 80, () -> {
            innerDoors(true);
            TrainPhysics.place(prey, 1, new Vec3(0, 1.3, 2), train.pose(1).yaw + 180, 0);
            depart(7);
        }, () -> {}, () -> false, () -> {});
        stage("runner from behind", 480, () -> star = beside("runner", -82, 4, Order.PLAYER), () -> {
            if (age == 30) {
                shot("runner_chasing");
            }
            pictures();
        }, () -> trace(star).hits > 1, () -> {
            Trace t = trace(star);
            log("runner went through carriages %s with holds %s", t.carriages, t.holds);
            check(t.carriages.contains(3) && t.carriages.contains(2) && t.carriages.contains(1), "the runner boarded the moving train and went through carriages " + t.carriages);
            check(t.hits > 0, "the runner attacked the player aboard: " + t.hits + " hits");
            check(train.speed() * 20 > 6.5, "the train was moving at " + train.speed() * 20 + " b/s");
            shot("runner_attacks");
        });
        stage("runner dies aboard", 40, () -> star.hurt(level.damageSources().playerAttack(prey), 100), () -> {
            if (age == 30) {
                shot("runner_dead_aboard");
            }
        }, () -> false, () -> {
            check(star.carriage() == trace(star).carriage && star.carriage() >= 0, "the body stays aboard, carriage " + star.carriage());
            clear();
        });
        stage("infected at the door", 400, () -> {
            depart(4);
            star = beside("infected/hazmat", 6, 7, Order.parse("2/door_left"));
            beside("infected/depot_worker", 2, 9, Order.parse("2/door_left"));
            beside("infected/civilian", -2, 6, Order.PLAYER);
        }, CreatureScenario::pictures, () -> Population.get(level).creatures().stream().anyMatch(c -> trace(c).hits > 0) && Parts.open(train, "2/door_left"), () -> {
            log("blows on the train: %s", DAMAGED);
            check(DAMAGED.getOrDefault("2/door_left", 0) > 1, "they beat on the ordered door: " + DAMAGED);
            check(Parts.open(train, "2/door_left"), "the door gave way");
            check(Population.get(level).creatures().stream().anyMatch(c -> trace(c).hits > 0), "one of them got in and attacked");
            shot("infected_inside");
            clear();
        });
        stage("crawler", 400, () -> star = beside("crawler", 4, -6, new Order(Order.Kind.TRAIN, "")), CreatureScenario::pictures, () -> trace(star).hits > 0, () -> {
            check(!trace(star).carriages.isEmpty(), "the crawler got aboard: carriages " + trace(star).carriages + ", holds " + trace(star).holds);
            check(trace(star).hits > 0, "the crawler attacked");
            clear();
        });
        stage("boarding at full speed", 700, () -> {
            depart(10);
            fast.clear();
            fast.add(beside("infected/civilian", 40, 12, new Order(Order.Kind.TRAIN, "")));
            fast.add(beside("runner", 50, -12, new Order(Order.Kind.TRAIN, "")));
            fast.add(beside("crawler", 60, 12, new Order(Order.Kind.TRAIN, "")));
            star = fast.getFirst();
        }, () -> {
            star = fast.stream().filter(c -> trace(c).carriages.isEmpty()).findFirst().orElse(star);
            pictures();
        }, () -> fast.stream().allMatch(c -> trace(c).hits > 0), () -> {
            for (Creature c : fast) {
                check(!trace(c).carriages.isEmpty(), c.species() + " boarded at " + Math.round(train.speed() * 20) + " b/s: carriages " + trace(c).carriages + ", hits " + trace(c).hits);
            }
            clear();
        });
        stage("drop and glimpse", 700, () -> {
            depart(6);
            RailRoute r = train.route();
            Vec3 above = r.pointAt(train.s() + 30, 0, 9);
            for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(above.add(-2, -1, -2)), BlockPos.containing(above.add(2, -1, 2)))) {
                level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
            }
            Vec3 at = Spawning.stand(level, above);
            star = Spawning.one(level, "runner", at, 0, new Order(Order.Kind.ROOF, ""), "drop");
            ghost = beside("stalker", 45, 14, new Order(Order.Kind.GLIMPSE, ""));
        }, () -> {
            if (age == 40 || age == 90) {
                Creature runner = star;
                star = ghost;
                film();
                shot("stalker_glimpse");
                star = runner;
            }
            pictures();
        }, () -> ghost.isRemoved() && trace(star).hits > 0, () -> {
            Trace t = trace(star);
            check(t.entered != null && t.entered.y > 4 && !t.holds.contains(Creature.Hold.LEFT_HULL) && !t.holds.contains(Creature.Hold.RIGHT_HULL),
                "the runner dropped onto the roof from above: came aboard at " + (t.entered == null ? "never" : text(t.entered)) + ", carriages " + t.carriages + ", holds " + t.holds);
            check(ghost.isRemoved(), "the glimpsed Stalker went away when the train had passed");
        });
        stage("hanging on", 260, () -> {
            innerDoors(false);
            depart(6);
            Population.get(level).setChapter(8);
            star = beside("runner", 4, -6, Order.PLAYER);
        }, CreatureScenario::pictures, () -> star.hold() == Creature.Hold.RIGHT_HULL && star.hold() == trace(star).hold, () ->
            check(star.hold() == Creature.Hold.RIGHT_HULL, "a runner clings to the closed side"));
        stage("shot off the train", 50, () -> star.hurt(level.damageSources().playerAttack(prey), 100), () -> {
            if (age == 7) {
                shot("runner_falls");
            }
        }, () -> false, () -> {
            check(star.isDeadOrDying() && star.carriage() < 0, "the dead runner left the train: " + trackText(star.position()));
            clear();
        });
        stage("the limit", 260, () -> {
            innerDoors(true);
            depart(5);
            String[] mobs = {"infected", "runner", "crawler", "infected"};
            int placed = 0;
            for (int i = 0; i < 40; i++) {
                Vec3 at = Spawning.stand(level, train.route().pointAt(train.s() - 10 - i * 1.6, (i % 2 == 0 ? 1 : -1) * (6 + i % 5), 0));
                placed += Spawning.one(level, mobs[i % 4], at, 0, Order.PLAYER, "crowd") != null ? 1 : 0;
            }
            check(placed == 24 && Population.get(level).room() == 0, "of 40 creatures asked for, " + placed + " exist");
            star = Population.get(level).creatures().iterator().next();
        }, () -> {
            if (age == 20) {
                ticks.clear();
                own.clear();
            }
            if (age % 60 == 40) {
                star = Population.get(level).creatures().stream().filter(c -> c.carriage() >= 0 && c.hold() == Creature.Hold.UPRIGHT).findFirst().orElse(star);
            }
            if (age % 60 == 55) {
                shot("crowd_in_winter");
            }
        }, () -> false, () -> {
            report("with 24 creatures");
            long aboard = Population.get(level).creatures().stream().filter(c -> c.carriage() >= 0).count();
            check(aboard >= 10, aboard + " of " + Population.get(level).alive() + " are aboard");
            clear();
            Population.get(level).setChapter(3);
        });
        stage("clearing", 30, () -> {
            train.setEmergencyBrake(true);
            level.setDayTime(18000);
            grove();
        }, () -> {}, () -> false, () -> {});
        stage("stalker comes", 900, () -> {
            health = prey.getHealth();
            star = Spawning.one(level, "stalker", clearing.add(30, 0, 5), 0, new Order(Order.Kind.LUNGE, ""), "stalker");
            angle = new Vec3(5, 1, 3);
        }, () -> {
            Stalker.Mind m = it().mind();
            if (m != Stalker.Mind.HIDDEN && age % 4 == 0) {
                lookAt(it().position(), 130);
            }
            warned += m == Stalker.Mind.WARN ? 1 : 0;
            if (m == Stalker.Mind.CHARGE && charged++ == 6 || m == Stalker.Mind.WARN && warned == 20) {
                shot("stalker_" + m);
            }
            pictures();
        }, () -> trace(star).hits > 0, () -> {
            check(warned >= 40, "the Stalker gave " + warned + " ticks of warning");
            check(trace(star).hits > 0, "it struck the lone player for " + (health - prey.getHealth()));
        });
        wait("last pictures", 5);
    }

    private static final Set<String> SEEN = new LinkedHashSet<>();

    /** A picture the first time the star is in each kind of situation. */
    private static void pictures() {
        if (star == null || star.isRemoved()) {
            return;
        }
        String now = star.species() + "_" + star.hold().toString().toLowerCase(Locale.ROOT) + (star.carriage() >= 0 ? "_aboard_" : "_ground_") + star.loop();
        if (SEEN.add(now)) {
            pending = now;
            pendingIn = 5;
        }
        if (pending != null && --pendingIn == 0) {
            shot(pending);
            pending = null;
        }
    }

    private static String pending;
    private static int pendingIn;

    // ------------------------------------------------------------------ climb

    private static void climb() {
        stage("departure", 60, () -> {
            innerDoors(false);
            TrainPhysics.place(prey, 2, new Vec3(0, 1.3, 0), train.pose(2).yaw + 90, 0);
            depart(6);
        }, () -> {}, () -> false, () -> {});
        stage("crawler up the side", 600, () -> star = beside("crawler", 10, 6, Order.PLAYER), CreatureScenario::pictures, () -> trace(star).hits > 0, () -> {
            Trace t = trace(star);
            check(t.holds.contains(Creature.Hold.LEFT_HULL) || t.holds.contains(Creature.Hold.RIGHT_HULL), "the crawler clung to the side: " + t.holds);
            check(t.hits > 0, "the crawler got in with every door closed and attacked; blows " + DAMAGED);
            clear();
        });
        stage("infected at a window", 600, () -> {
            depart(4);
            star = beside("infected/civilian", 4, 6, Order.parse(window(1)));
        }, CreatureScenario::pictures, () -> trace(star).carriages.contains(2) && star.hold() == Creature.Hold.UPRIGHT && star.carriage() >= 0, () -> {
            check(Parts.open(train, window(1)), "the window broke: " + DAMAGED);
            check(trace(star).holds.contains(Creature.Hold.DIVING), "it dived through: " + trace(star).holds);
            clear();
        });
        stage("hanging on", 300, () -> {
            depart(6);
            star = beside("runner", 4, -6, Order.PLAYER);
        }, CreatureScenario::pictures, () -> star.hold() == Creature.Hold.RIGHT_HULL, () -> check(star.hold() == Creature.Hold.RIGHT_HULL, "a runner clings to the closed side"));
        stage("shot off the train", 60, () -> star.hurt(level.damageSources().playerAttack(prey), 100), () -> {
            if (age == 8) {
                shot("runner_falls");
            }
            if (age == 45) {
                shot("runner_lies");
            }
        }, () -> false, () -> {
            check(star.isDeadOrDying() && star.carriage() < 0, "the dead runner left the train");
            check(star.isRemoved() || star.onGround(), "and lies on the ground: " + trackText(star.position()));
            clear();
        });
        stage("hanging on again", 300, () -> star = beside("infected/hazmat", 2, -6, Order.PLAYER), CreatureScenario::pictures, () -> star.hold() == Creature.Hold.RIGHT_HULL && age > 40,
            () -> {});
        stage("shaken off", 200, () -> train.setEmergencyBrake(true), () -> {}, () -> trace(star).holds.contains(Creature.Hold.TUMBLING) && star.hold() == Creature.Hold.UPRIGHT, () -> {
            check(trace(star).holds.contains(Creature.Hold.TUMBLING), "emergency braking threw it off");
            check(star.isAlive() && star.hold() == Creature.Hold.UPRIGHT, "it got up again with " + star.getHealth() + " health");
        });
        wait("last pictures", 5);
    }

    private static String window(int index) {
        List<String> all = new ArrayList<>();
        for (String p : train.def(2).dynamic.keySet()) {
            if (p.startsWith("window")) {
                all.add(p);
            }
        }
        Collections.sort(all);
        return "2/" + all.get(index);
    }

    // ------------------------------------------------------------------ crowd

    private static void crowd() {
        stage("departure", 100, () -> {
            innerDoors(true);
            TrainPhysics.place(prey, 2, new Vec3(0, 1.3, 0), train.pose(2).yaw + 180, 0);
            depart(5);
        }, () -> {}, () -> false, () -> {});
        stage("nobody there", 200, () -> {
            ticks.clear();
            own.clear();
        }, () -> {}, () -> false, () -> report("without creatures"));
        stage("fourteen", 700, () -> {
            String[] mobs = {"infected", "infected", "infected", "infected", "infected", "infected", "runner", "runner", "runner", "runner", "crawler", "crawler", "crawler", "crawler"};
            for (int i = 0; i < mobs.length; i++) {
                beside(mobs[i], -20 - i * 4, i % 2 == 0 ? 6 + i % 5 : -6 - i % 5, Order.PLAYER);
            }
            star = Population.get(level).creatures().iterator().next();
        }, () -> {
            if (age == 40) {
                ticks.clear();
                own.clear();
            }
            if (age % 100 == 60) {
                star = Population.get(level).creatures().stream().filter(c -> c.carriage() >= 0).findFirst().orElse(star);
            }
            if (age % 100 == 99) {
                shot("crowd");
            }
            if (age % 100 == 0) {
                long aboard = Population.get(level).creatures().stream().filter(c -> c.carriage() >= 0).count();
                log("alive %d, aboard %d", Population.get(level).alive(), aboard);
            }
        }, () -> false, () -> {
            double ownMean = report("with fourteen creatures");
            long aboard = Population.get(level).creatures().stream().filter(c -> c.carriage() >= 0).count();
            check(Population.get(level).alive() == 14, "all fourteen are still there: " + Population.get(level).alive());
            check(aboard >= 10, aboard + " of them are aboard");
            check(ownMean < 5, "they cost " + ownMean + " ms per tick");
        });
        wait("last pictures", 5);
    }

    private static double report(String what) {
        double[] t = stats(ticks);
        double[] o = stats(own);
        LastTrain.LOG.info("SCENARIO tick times {}: whole tick mean {} median {} p95 {} max {} ms; creatures alone mean {} median {} p95 {} max {} ms, {} ticks", what,
            f(t[0]), f(t[1]), f(t[2]), f(t[3]), f(o[0]), f(o[1]), f(o[2]), f(o[3]), ticks.size());
        return o[0];
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------ stalker

    private static Vec3 clearing;
    private static float health;

    private static Stalker it() {
        return (Stalker) star;
    }

    private static void lookAt(Vec3 at, double off) {
        Vec3 d = at.subtract(prey.getEyePosition());
        prey.connection.teleport(prey.getX(), prey.getY(), prey.getZ(), (float) (Math.toDegrees(Math.atan2(-d.x, d.z)) + off), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    /** Trees around an open place, with the prey in the middle. */
    private static void grove() {
        clearing = Spawning.stand(level, train.route().pointAt(train.s() - 20, 40, 0));
        for (int i = 0; i < 70; i++) {
            double a = i * 2.4;
            double r = 13 + i * 0.32;
            BlockPos b = BlockPos.containing(clearing.x + Math.cos(a) * r, clearing.y, clearing.z + Math.sin(a) * r);
            for (int y = 0; y < 7; y++) {
                level.setBlockAndUpdate(b.above(y), Blocks.SPRUCE_LOG.defaultBlockState());
            }
        }
        prey.teleportTo(level, clearing.x, clearing.y, clearing.z, 0, 0);
    }

    private static void stalker() {
        stage("clearing", 40, () -> {
            grove();
        }, () -> {}, () -> false, () -> {});
        stage("it watches", 900, () -> {
            star = Spawning.one(level, "stalker", clearing.add(30, 0, 5), 0, Order.parse("hunt"), "test");
            angle = new Vec3(6, 1.5, 3);
        }, () -> {
            if (it().mind() == Stalker.Mind.WATCH) {
                lookAt(it().position(), 100); // never look towards it
            }
        }, () -> it().mind() == Stalker.Mind.WATCH && it().veil(1) >= 0 && ++held > 50, () -> {
            double d = star.distanceTo(prey);
            check(it().mind() == Stalker.Mind.WATCH && d > 15 && d < 32, "it watches from " + d);
            shot("stalker_watches");
        });
        stage("looked at", 200, () -> {}, () -> lookAt(star.getEyePosition(), 0), () -> it().mind() == Stalker.Mind.HIDDEN,
            () -> check(it().mind() == Stalker.Mind.HIDDEN, "it slipped away when looked at, after " + age + " ticks"));
        stage("back turned", 1200, () -> health = prey.getHealth(), () -> {
            if (it().mind() != Stalker.Mind.HIDDEN) {
                lookAt(it().position(), 130);
            }
            if (it().mind() == Stalker.Mind.WARN) {
                warned++;
            }
            if (it().mind() == Stalker.Mind.CHARGE && charged++ == 6) {
                shot("stalker_charges");
            }
            pictures();
        }, () -> trace(star).hits > 0, () -> {
            check(warned >= 40, "it gave " + warned + " ticks of warning before the charge");
            check(trace(star).hits > 0 && charged > 0, "it struck the lone player for " + (health - prey.getHealth()));
        });
        stage("flashlight", 1200, () -> {
            ItemStack light = new ItemStack(CombatItems.FLASHLIGHT.get());
            light.set(CombatItems.LIT, true);
            prey.setItemInHand(InteractionHand.MAIN_HAND, light);
            held = 0;
        }, () -> {
            Stalker.Mind m = it().mind();
            if (m == Stalker.Mind.WATCH || m == Stalker.Mind.CREEP) {
                lookAt(it().position(), 130);
            } else if (m == Stalker.Mind.WARN) {
                held = 1;
                lookAt(it().getEyePosition(), 0);
                if (star.loop().equals("idle_watch") && warnedShot++ == 5) {
                    shot("stalker_in_the_beam");
                }
            }
        }, () -> held == 1 && (it().mind() == Stalker.Mind.WITHDRAW || it().mind() == Stalker.Mind.CHARGE), () ->
            check(held == 1 && it().mind() == Stalker.Mind.WITHDRAW, "the flashlight drove it off: " + it().mind()));
        wait("last pictures", 5);
    }

    private static int held;
    private static int warned;
    private static int charged;
    private static int warnedShot;
}
