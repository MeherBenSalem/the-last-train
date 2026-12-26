package com.thelasttrain.testing.crew;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.testing.nav.PathFinder;
import com.thelasttrain.testing.nav.WorldSpace;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Whether players can walk to everything they need: {@code python tools/play_test.py reach --world <save>}. A server without clients puts
 * the train at every stop, walks outwards from the third carriage in all directions, and reports each place of the chapters' missions that no
 * path comes close to. Doors count as open. Gates count as they stand in the save, so a place behind a gate that a mission opens is listed
 * too; its line says how close the crew gets. Also checks that creatures do not appear inside walls. Results: reach.json beside the server.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class ReachScan {
    private static final boolean ON = TestMode.SCENARIO.equals("reach");
    /** The hand of a player; the game itself allows a little more. */
    private static final double REACH = 2.6;
    private static final int AROUND = 150;
    /** Half-block steps. Enough for all floors and ground within {@link #AROUND} of a stop. */
    private static final int LIMIT = Integer.getInteger("lasttrain.reach_limit", 500_000);
    private static final double START_CHAPTER_1 = 90; // depot.train_start

    private record Stop(int chapter, String name, double s, List<Place> places) {}

    private static final class Place {
        final String name;
        final AABB box;
        boolean found;
        double closest = Double.MAX_VALUE;
        Vec3 from = Vec3.ZERO;

        Place(Anchors.Anchor a) {
            name = a.name();
            box = a.box() != null ? a.box() : AABB.ofSize(a.pos(), 0.6, 0.6, 0.6);
        }
    }

    private static List<Stop> stops;
    private static int next;
    private static int wait = 20;
    private static int problems;
    private static final JsonArray REPORT = new JsonArray();

    private ReachScan() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) throws IOException {
        if (!ON || wait-- > 0) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        if (stops == null) {
            stops = stops();
            spawns(level);
        }
        if (next < stops.size()) {
            Stop stop = stops.get(next);
            Train t = TrainManager.get(level).train();
            if (t == null) {
                t = TrainManager.get(level).create("main", stop.s);
            }
            if (Math.abs(t.s() - stop.s) > 0.01) {
                t.relocate(stop.s);
                wait = 2;
                return;
            }
            scan(level, t, stop);
            next++;
            return;
        }
        Files.writeString(Path.of("reach.json"), new GsonBuilder().setPrettyPrinting().create().toJson(REPORT));
        LastTrain.LOG.info(problems == 0 ? "SCENARIO finished" : "SCENARIO failed with {} problems", problems);
        wait = Integer.MAX_VALUE;
        event.getServer().halt(false);
    }

    private static Chapter chapter(int n) {
        try (InputStream in = ReachScan.class.getResourceAsStream(String.format(Locale.ROOT, "/data/lasttrain/lasttrain/chapters/ch%02d.json", n))) {
            return in == null ? null : ChapterParser.parse("chapter " + n, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException | ChapterParser.BadChapter | RuntimeException e) {
            LastTrain.LOG.error("Chapter {}", n, e);
            return null;
        }
    }

    private static List<Stop> stops() {
        List<Stop> all = new ArrayList<>();
        for (int n = 1; n <= 8; n++) {
            if (n == 8 && ReachScan.class.getResource("/data/lasttrain/lasttrain/chapters/ch08.json") == null) {
                break;
            }
            Chapter c = chapter(n);
            if (c == null) {
                problem("chapter " + n + " cannot be read, so its places are not checked", new JsonObject());
                continue;
            }
            TreeSet<String> names = new TreeSet<>();
            c.usables().forEach(u -> names.add(u.anchor()));
            c.supplies().forEach(s -> names.add(s.at()));
            names.removeIf(a -> !Anchors.exists(a)); // parts of the train
            if (n == 7 && Anchors.exists("sunrise.overlook_view")) {
                names.add("sunrise.overlook_view");
            }
            List<Stop> here = new ArrayList<>();
            if (n == 1) {
                here.add(new Stop(1, "depot.train_start", START_CHAPTER_1, new ArrayList<>()));
            }
            for (Anchors.Anchor a : Anchors.all()) {
                if (a.name().endsWith("_stop") && (chapterOf(a.s()) == n || n == 8 && chapterOf(a.s()) == 7)) { // chapter 8 begins where chapter 7 ends
                    here.add(new Stop(n, a.name(), a.s(), new ArrayList<>()));
                }
            }
            for (String name : names) {
                Anchors.Anchor a = Anchors.get(name);
                int chapter = n;
                here.stream().min(Comparator.comparingDouble(s -> Math.abs(a.s() - s.s + 33))).ifPresentOrElse(s -> s.places.add(new Place(a)),
                    () -> problem("chapter " + chapter + " has no stop, so " + name + " is not checked", new JsonObject()));
            }
            if (n == 8) {
                here.removeIf(s -> s.places.isEmpty() && chapterOf(s.s) == 7);
            }
            all.addAll(here);
        }
        return all;
    }

    /** From the distances in docs/ANCHORS.md. */
    private static int chapterOf(double s) {
        double[] end = {410, 1170, 2200, 2800, 4400, 4600, 6500};
        for (int i = 0; i < end.length; i++) {
            if (s < end[i]) {
                return i + 1;
            }
        }
        return end.length + 1;
    }

    private static void scan(ServerLevel level, Train t, Stop stop) {
        long began = System.nanoTime();
        Vec3 middle = t.pose(1).toWorld(0, 1.25, 0);
        if (!built(level, middle)) {
            JsonObject o = new JsonObject();
            o.addProperty("stop", stop.name);
            o.addProperty("not_built", true);
            problem(String.format(Locale.ROOT, "there is no map around %s, so its %d places were not checked", stop.name, stop.places.size()), o);
            return;
        }
        for (int x = -AROUND; x <= AROUND; x += 16) {
            for (int z = -AROUND; z <= AROUND; z += 16) {
                level.getChunk(BlockPos.containing(middle.x + x, 0, middle.z + z));
            }
        }
        List<Place> open = new ArrayList<>(stop.places);
        PathFinder walk = new PathFinder(new WorldSpace(level, t, (c, part) -> true), t.pose(2).toWorld(0, 1.25, 0), new PathFinder.Goal() {
            @Override
            public boolean reached(Vec3 feet) {
                Vec3 eye = feet.add(0, PathFinder.EYE, 0);
                for (int i = open.size() - 1; i >= 0; i--) {
                    Place p = open.get(i);
                    double d = Math.sqrt(p.box.distanceToSqr(eye));
                    if (d < p.closest) {
                        p.closest = d;
                        p.from = feet;
                    }
                    if (d <= REACH) {
                        p.found = true;
                        open.remove(i);
                    }
                }
                return open.isEmpty();
            }

            @Override
            public double estimate(Vec3 feet) {
                return feet.subtract(middle).horizontalDistance() > AROUND - 10 ? 1.0E6 : 0; // that far away comes last
            }
        }, LIMIT);
        while (!walk.advance(10_000)) {}
        boolean cut = walk.expanded() >= LIMIT;
        for (Place p : stop.places) {
            JsonObject o = new JsonObject();
            o.addProperty("chapter", stop.chapter);
            o.addProperty("stop", stop.name);
            o.addProperty("place", p.name);
            o.addProperty("reached", p.found);
            if (!p.found) {
                o.addProperty("closest", Math.round(p.closest * 10) / 10.0);
                problem(String.format(Locale.ROOT, "%s cannot be reached from the train at %s; the closest standing spot is %.1f blocks from it, at %.1f %.1f %.1f%s",
                    p.name, stop.name, p.closest, p.from.x, p.from.y, p.from.z, cut ? " (the search was cut short, so this is not certain)" : ""), o);
            } else {
                REPORT.add(o);
            }
        }
        LastTrain.LOG.info("SCENARIO checked {}: {} of {} places reached, {} steps in {} ms", stop.name, stop.places.stream().filter(p -> p.found).count(), stop.places.size(), walk.expanded(), (System.nanoTime() - began) / 1_000_000);
    }

    /** Whether anything solid stands or lies in the 60 blocks around, apart from the train. */
    private static boolean built(ServerLevel level, Vec3 middle) {
        int solid = 0;
        for (int x = -60; x <= 60; x += 6) {
            for (int z = -60; z <= 60; z += 6) {
                level.getChunk((int) (middle.x + x) >> 4, (int) (middle.z + z) >> 4);
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) middle.x + x, (int) middle.z + z);
                solid += top > level.getMinBuildHeight() ? 1 : 0;
            }
        }
        return solid > 100; // of 441 columns
    }

    /** Creatures must appear on a floor and not in a wall. A step in any direction is allowed for; in a box, any place will do. */
    private static void spawns(ServerLevel level) {
        for (Anchors.Anchor a : Anchors.all()) {
            if (!a.name().contains("spawn_")) {
                continue;
            }
            if (!built(level, a.pos())) {
                continue; // reported with its stop
            }
            WorldSpace space = new WorldSpace(level, null, (c, part) -> true);
            AABB area = a.box() != null ? a.box() : new AABB(a.pos(), a.pos()).inflate(1, 0, 1);
            int free = 0;
            int standing = 0;
            int tried = 0;
            for (double x = area.minX; x <= area.maxX; x += 0.5) {
                for (double z = area.minZ; z <= area.maxZ; z += 0.5) {
                    AABB body = new AABB(x - 0.3, area.minY + 0.6, z - 0.3, x + 0.3, area.minY + 2.4, z + 0.3);
                    tried++;
                    if (space.free(body)) {
                        free++;
                        standing += space.drop(body, 2.1) >= 0 ? 1 : 0;
                    }
                }
            }
            if (standing == 0) {
                JsonObject o = new JsonObject();
                o.addProperty("place", a.name());
                o.addProperty("reached", false);
                problem(String.format(Locale.ROOT, "%s at %.1f %.1f %.1f: %s", a.name(), a.pos().x, a.pos().y, a.pos().z, free == 0
                    ? "every spot there is inside something solid" : free + " of " + tried + " spots are free, but none has a floor within 1.5 blocks below"), o);
            }
        }
    }

    private static void problem(String what, JsonObject o) {
        problems++;
        o.addProperty("problem", what);
        REPORT.add(o);
        LastTrain.LOG.error("SCENARIO problem: {}", what);
    }
}
