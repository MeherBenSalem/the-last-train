package com.thelasttrain.missions.engine;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Supply;
import com.thelasttrain.missions.engine.Chapter.Usable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.stream.IntStream;
import javax.annotation.Nullable;

/**
 * Plays chapter files without the game, to prove that nothing in them can stop a crew. A simple model of the train and of four players takes
 * random jobs in random order: rushed crews skip everything they can, idle ones let every reminder run out, careless ones lose what they pick
 * up. Runs are repeatable from their seed.
 *
 * <p>Run it on a folder of chapter files with {@link #main}, or in the game with {@code /lasttrain debug simulate}.
 */
public final class ChapterSimulator {
    public enum Style { NORMAL, RUSHED, THOROUGH, IDLE, CARELESS }

    /** Places of a map that is not finished: nobody can reach any of them, and the game notices it only when {@code noticed}. */
    private record Holes(Set<String> places, boolean noticed) {}

    /** @param problem null when the chapter was finished */
    public record Run(int chapter, Style style, long seed, double seconds, @Nullable String problem) {}

    /** @param unused parts of the files that no run has reached */
    public record Outcome(List<Run> runs, List<Double> adventures, Set<String> unused) {
        public List<Run> failures() {
            return runs.stream().filter(r -> r.problem() != null).toList();
        }
    }

    private static final double STEP = 0.25;
    private static final double LIMIT = 3 * 3600;
    private static final double WALK = 4.0;
    /** Where the train stands at the last buffer, in metres along the route. */
    private static final double END_OF_LINE = 7691;
    private static final List<String> CORE_MOUNTS = List.of("0/mount_engine", "3/mount_turret", "1/mount_booster", "0/mount_plow", "2/mount_armor");
    private static final Map<String, String> KITS = Map.ofEntries(Map.entry("engine", "0/mount_engine"), Map.entry("turret", "3/mount_turret"),
        Map.entry("booster", "1/mount_booster"), Map.entry("plow", "0/mount_plow"), Map.entry("armor", "2/mount_armor"), Map.entry("cooling", "1/mount_cooling"),
        Map.entry("windows", "2/mount_windows"), Map.entry("roofcage", "3/mount_roofcage"), Map.entry("floodlights", "0/mount_floodlights"),
        Map.entry("fueltank", "1/mount_fueltank"), Map.entry("storage", "2/mount_storage"));

    private ChapterSimulator() {}

    /** Each seed gives one run of every chapter on its own and one of the whole adventure, in every style, with and without mortal bosses. */
    public static Outcome simulate(Map<Integer, Chapter> chapters, int seeds) {
        Set<String> used = new ConcurrentSkipListSet<>();
        List<Integer> order = chapters.keySet().stream().sorted().toList();
        Style[] styles = Style.values();
        List<List<Run>> all = IntStream.range(0, seeds * styles.length * 2).parallel().mapToObj(i -> {
            Style style = styles[i % styles.length];
            boolean mortal = i / styles.length % 2 == 0;
            List<Run> runs = new ArrayList<>();
            for (int n : order) {
                World w = new World(style, 1000L * i + n, mortal);
                w.retake(chapters.get(n));
                runs.add(w.play(chapters.get(n), used));
            }
            World w = new World(style, 1000L * i + 99, mortal);
            w.retake(chapters.get(order.getFirst()));
            for (int n : order) {
                Run r = w.play(chapters.get(n), used);
                runs.add(new Run(-n, r.style(), r.seed(), r.seconds(), r.problem()));
                if (r.problem() != null) {
                    break;
                }
            }
            return runs;
        }).toList();
        List<Double> adventures = all.stream().filter(l -> l.getFirst().style() == Style.NORMAL)
            .map(l -> l.stream().filter(r -> r.chapter() < 0).mapToDouble(Run::seconds).sum()).sorted().toList();
        Set<String> unused = new TreeSet<>();
        chapters.values().forEach(c -> unused.addAll(everything(c)));
        unused.removeAll(used);
        return new Outcome(all.stream().flatMap(List::stream).toList(), adventures, unused);
    }

    /** Five players through the whole adventure, with the supplies for five. */
    public static Outcome simulateFive(Map<Integer, Chapter> chapters, int seeds) {
        Style[] styles = Style.values();
        List<Integer> order = chapters.keySet().stream().sorted().toList();
        List<List<Run>> all = IntStream.range(0, seeds * styles.length).parallel().mapToObj(i -> {
            World w = new World(styles[i % styles.length], 5000L * i + 5, i / styles.length % 2 == 0, 5);
            w.retake(chapters.get(order.getFirst()));
            List<Run> runs = new ArrayList<>();
            for (int n : order) {
                Run r = w.play(chapters.get(n), new HashSet<>());
                runs.add(r);
                if (r.problem() != null) {
                    break;
                }
            }
            return runs;
        }).toList();
        return new Outcome(all.stream().flatMap(List::stream).toList(), List.of(), Set.of());
    }

    /** Crews that have used up or lost everything before each chapter and never look anywhere but at the places the objectives mark. */
    public static Outcome simulateBare(Map<Integer, Chapter> chapters, int seeds) {
        Style[] styles = {Style.NORMAL, Style.RUSHED, Style.CARELESS};
        List<Integer> order = chapters.keySet().stream().sorted().toList();
        List<Run> all = IntStream.range(0, seeds * styles.length * order.size()).parallel().mapToObj(i -> {
            Chapter c = chapters.get(order.get(i % order.size()));
            World w = new World(styles[i / order.size() % styles.length], 3000L * i + 3, i / order.size() / styles.length % 2 == 0);
            w.bare = true;
            w.retake(c);
            return w.play(c, new HashSet<>());
        }).toList();
        return new Outcome(all, List.of(), Set.of());
    }

    /** The same crews on maps where every console and crate is missing, or a random half of them, whether or not the game can tell. */
    public static Outcome simulateHoles(Map<Integer, Chapter> chapters, int seeds) {
        List<Integer> order = chapters.keySet().stream().sorted().toList();
        Style[] styles = {Style.NORMAL, Style.RUSHED, Style.CARELESS};
        List<List<Run>> all = IntStream.range(0, seeds * styles.length * 4).parallel().mapToObj(i -> {
            Random random = new Random(i);
            Set<String> places = new HashSet<>();
            chapters.values().forEach(c -> {
                c.usables().forEach(u -> places.add(u.anchor()));
                c.supplies().forEach(s -> places.add(s.at()));
            });
            if (i % 4 >= 2) {
                new TreeSet<>(places).stream().filter(p -> random.nextBoolean()).forEach(places::remove);
            }
            World w = new World(styles[i / 4 % styles.length], 7000L * i + 7, i / 12 % 2 == 0);
            w.holes = new Holes(places, i % 2 == 0);
            w.retake(chapters.get(order.getFirst()));
            List<Run> runs = new ArrayList<>();
            for (int n : order) {
                Run r = w.play(chapters.get(n), new HashSet<>());
                runs.add(r);
                if (r.problem() != null) {
                    break;
                }
            }
            return runs;
        }).toList();
        return new Outcome(all.stream().flatMap(List::stream).toList(), List.of(), Set.of());
    }

    private static Set<String> everything(Chapter c) {
        Set<String> out = new TreeSet<>();
        String at = "chapter " + c.number() + ": ";
        c.triggers().forEach(t -> out.add(at + "trigger " + t.id()));
        c.usables().forEach(u -> out.add(at + "usable " + u.key()));
        c.choices().forEach(x -> x.options().forEach(o -> out.add(at + "choice " + x.id() + " = " + o.id())));
        c.objectives().keySet().forEach(o -> out.add(at + "objective " + o));
        c.steps().forEach(s -> IntStream.range(0, s.timeouts().size()).forEach(i -> out.add(at + "time-out " + s.id() + "#" + i)));
        return out;
    }

    private static final class Player {
        double s;
        double side;
        boolean aboard;
        double busyUntil;
        @Nullable
        Runnable then;
        double behind;
    }

    private record Job(String name, double s, double side, boolean onTrain, double seconds, double weight, Runnable done) {}

    private static final class World implements MissionHost, NeedTracker.World {
        final Style style;
        final long seed;
        final boolean mortalBosses;
        final Random random;
        final List<Player> players = new ArrayList<>();
        final Map<String, Double> barriers = new HashMap<>();
        final Map<String, Double> opening = new HashMap<>();
        final Map<String, Integer> carried = new HashMap<>();
        final Map<String, Map<String, Integer>> crates = new LinkedHashMap<>();
        final Set<String> looted = new HashSet<>();
        final Set<String> faults = new HashSet<>();
        final Set<String> repaired = new HashSet<>();
        final Set<String> installed = new HashSet<>();
        final Set<String> bosses = new HashSet<>();
        final Set<String> dead = new HashSet<>();
        final Set<String> taken = new HashSet<>();
        double clock;
        double s;
        double v;
        double fuel;
        double boost;
        double grappled;
        double nobodyDrivesUntil;
        final Set<String> grapples = new HashSet<>();
        boolean engine;
        boolean driving;
        boolean inSpawnRoom;
        boolean atOverlook;
        boolean atQuay;
        final Map<String, Double> caps = new HashMap<>();
        boolean finished;
        Holes holes = new Holes(Set.of(), true);
        /** Every chapter begins with empty pockets and an empty supply locker, and the crew goes only where the markers send it. */
        boolean bare;
        /** The first time the engine had to help a crew out, which must never happen on a complete map. */
        @Nullable
        String rescue;
        MissionMachine machine;

        World(Style style, long seed, boolean mortalBosses) {
            this(style, seed, mortalBosses, 4);
        }

        World(Style style, long seed, boolean mortalBosses, int crew) {
            this.style = style;
            this.seed = seed;
            this.mortalBosses = mortalBosses;
            this.random = new Random(seed);
            for (int i = 0; i < crew; i++) {
                players.add(new Player());
            }
        }

        void retake(Chapter c) {
            s = c.retake().s();
            c.retake().train().forEach(this::action);
            v = c.retake().speed();
            driving = v > 0;
            inSpawnRoom = c.retake().spawn() != null;
            for (Player p : players) {
                p.aboard = !inSpawnRoom;
                p.s = s;
                p.side = inSpawnRoom ? 18 : 0;
            }
            c.retake().each().forEach((i, n) -> carried.merge(i, n * players.size(), Integer::sum));
            c.retake().once().forEach((i, n) -> carried.merge(i, forCrew(n), Integer::sum));
            crates.put("2/supply_locker", new HashMap<>());
            c.retake().locker().forEach((i, n) -> crates.get("2/supply_locker").put(i, forCrew(n)));
        }

        /** The same rule as {@link com.thelasttrain.core.CrewSize#scale}. */
        private int forCrew(int n) {
            return n <= 1 || players.size() <= 4 ? n : (int) Math.round(n * 1.25);
        }

        Run play(Chapter c, Set<String> used) {
            repaired.clear();
            looted.clear();
            crates.keySet().removeIf(k -> !k.equals("2/supply_locker"));
            for (Supply x : c.supplies()) {
                crates.computeIfAbsent(x.at(), k -> new HashMap<>());
                x.items().forEach((i, n) -> crates.get(placed(x.at()) ? x.at() : "2/supply_locker").merge(i, forCrew(n), Integer::sum));
            }
            if (bare) {
                carried.clear();
                crates.get("2/supply_locker").clear();
            }
            finished = false;
            rescue = null;
            machine = new MissionMachine(c, this);
            NeedTracker needs = new NeedTracker(10, 20, 75);
            double begun = clock;
            double nextNeeds = clock;
            int chapter = c.number();
            try {
                while (!finished) {
                    clock += STEP;
                    move();
                    act(c);
                    machine.poll(STEP);
                    if (clock >= nextNeeds) {
                        nextNeeds = clock + 1;
                        needs.update(1, machine, this);
                    }
                    if (random.nextInt(400) == 0) {
                        machine = MissionMachine.load(c, this, machine.save());
                    }
                    if (clock - begun > LIMIT) {
                        note(c, used);
                        return new Run(chapter, style, seed, clock - begun, "stuck in step \"" + machine.step() + "\" at s=" + Math.round(s) + ", fuel "
                            + Math.round(fuel * 100) + "%, engine " + (engine ? "on" : "off") + ", barriers " + barriers + ", faults " + faults + ", carrying " + carried);
                    }
                }
            } catch (RuntimeException e) {
                return new Run(chapter, style, seed, clock - begun, "threw " + e + " at " + e.getStackTrace()[0]);
            }
            note(c, used);
            return new Run(chapter, style, seed, clock - begun, bare ? rescue : null);
        }

        private void note(Chapter c, Set<String> used) {
            String at = "chapter " + c.number() + ": ";
            JsonObject state = JsonParser.parseString(machine.save()).getAsJsonObject();
            state.getAsJsonArray("fired").forEach(e -> used.add(at + "trigger " + e.getAsString()));
            state.getAsJsonArray("used").forEach(e -> used.add(at + "usable " + e.getAsString()));
            state.getAsJsonArray("done").forEach(e -> used.add(at + "objective " + e.getAsString()));
            state.getAsJsonObject("choices").entrySet().forEach(e -> used.add(at + "choice " + e.getKey() + " = " + e.getValue().getAsString()));
            state.getAsJsonObject("timeouts").keySet().forEach(e -> used.add(at + "time-out " + e));
        }

        // The train

        private void move() {
            opening.entrySet().removeIf(e -> {
                if (e.getValue() <= clock) {
                    barriers.remove(e.getKey());
                    return true;
                }
                return false;
            });
            if (faults.contains("1/fuel_line")) {
                fuel = Math.max(Math.min(fuel, 0.1), fuel - 0.0045 * STEP);
            }
            boost = Math.max(0, boost - STEP / 12);
            if (bosses.contains("colossus")) {
                for (int at : new int[] {5150, 5920}) {
                    if (s >= at && grapples.add("" + at)) {
                        grappled = clock + 10 + random.nextInt(at == 5150 ? 35 : 25);
                        faults.add("0/engine_panel");
                    }
                }
            }
            double top = boost > 0 ? 13 : installed.contains("0/mount_engine") ? 10 : 7;
            top = Math.min(top, caps.values().stream().mapToDouble(x -> x).min().orElse(99));
            top = faults.contains("1/fuse_box") ? Math.min(top, 3.5) : top;
            top = faults.contains("1/fuel_line") ? Math.min(top, 4) : top;
            top = faults.contains("1/cooling_manifold") ? Math.min(top, 5) : top;
            top = clock < grappled ? Math.min(top, 3) : top;
            if (style == Style.IDLE && driving && random.nextInt(600) == 0) {
                // Somebody leaves the throttle and nobody notices for a while.
                driving = false;
                nobodyDrivesUntil = clock + 60 + random.nextInt(240);
            }
            if (!engine || !driving) {
                top = 0;
            }
            v = v < top ? Math.min(top, v + 0.6 * STEP) : Math.max(top, v - 1.5 * STEP);
            double limit = barriers.values().stream().filter(b -> b >= s - 0.05).mapToDouble(b -> b).min().orElse(END_OF_LINE);
            v = Math.min(v, Math.sqrt(Math.max(0, 3.4 * (limit - s))));
            if (limit - s < 0.05) {
                v = 0;
            }
            s = Math.min(limit, s + v * STEP);
            if (v > 0) {
                fuel = Math.max(0.12, fuel - 0.0006 * STEP);
            }
            if (v == 0 && limit - s < 0.05) {
                driving = false;
            }
        }

        // The crew

        private void act(Chapter c) {
            for (Player p : players) {
                if (p.aboard) {
                    p.s = s - 30;
                    p.side = 0;
                } else if (s - 67 - p.s > 80) {
                    p.behind += STEP;
                    if (p.behind > 15) {
                        p.aboard = true;
                        p.busyUntil = clock + 2;
                        p.then = null;
                    }
                } else {
                    p.behind = 0;
                }
                if (p.busyUntil > clock) {
                    continue;
                }
                if (p.then != null) {
                    Runnable r = p.then;
                    p.then = null;
                    r.run();
                }
                if (style == Style.IDLE && random.nextInt(3) > 0) {
                    p.busyUntil = clock + 20 + random.nextInt(280);
                    continue;
                }
                List<Job> jobs = jobs(c, p);
                double total = jobs.stream().mapToDouble(Job::weight).sum();
                double pick = random.nextDouble() * total;
                for (Job j : jobs) {
                    pick -= j.weight;
                    if (pick <= 0) {
                        take(p, j);
                        break;
                    }
                }
                if (p.busyUntil <= clock) {
                    p.busyUntil = clock + 1 + random.nextInt(4);
                }
            }
        }

        private void take(Player p, Job j) {
            double way = j.onTrain && p.aboard ? 4 : Math.hypot(j.s - p.s, j.side - p.side) / WALK;
            p.aboard = j.onTrain;
            p.s = j.s;
            p.side = j.side;
            // Looking around, fighting and talking take longer than the walk itself.
            p.busyUntil = clock + (way + j.seconds) * (style == Style.RUSHED ? 1 : 1.3 + random.nextDouble());
            taken.add(j.name);
            p.then = () -> {
                taken.remove(j.name);
                j.done.run();
            };
        }

        private List<Job> jobs(Chapter c, Player p) {
            List<Job> out = new ArrayList<>();
            boolean halted = v < 0.3;
            // Half of the rushed crews never look at anything they do not need.
            double optional = bare ? 0 : style == Style.RUSHED ? seed / 1000 % 2 == 0 ? 0 : 0.05 : style == Style.THOROUGH ? 4 : 1;
            if (halted) {
                for (Usable u : c.usables()) {
                    Anchors.Anchor a = Anchors.get(u.anchor());
                    if (near(a) && marked(u.anchor()) && machine.usable(u) && (u.needs() == null || machine.test(u.needs())) && equipped(u)) {
                        add(out, "use " + u.key(), a, u.hold() + 1, needed(c, u) ? 2 : optional, () -> {
                            if (equipped(u) && machine.usable(u)) {
                                u.takes().forEach((i, n) -> carried.merge(i, -n, Integer::sum));
                                machine.use(u);
                            }
                        });
                    }
                    if (u.guard() > 0 && near(a) && machine.running(u) && playersNear(u.anchor(), u.guard()) == 0) {
                        add(out, "guard " + u.key(), a, 8 + random.nextInt(30), 6, () -> {});
                    }
                }
                for (Supply x : c.supplies()) {
                    Anchors.Anchor a = Anchors.get(x.at());
                    if (near(a) && marked(x.at()) && !crates.get(x.at()).isEmpty() && (x.open() == null || machine.test(x.open()))) {
                        boolean key = holdsKey(crates.get(x.at()));
                        add(out, "loot " + x.at(), a, 5, key ? 2 : optional, () -> {
                            machine.touch(x.at());
                            loot(crates.get(x.at()));
                        });
                    }
                }
                if (inSpawnRoom) {
                    out.add(new Job("leave room", 88, 4, false, 6, 1, () -> inSpawnRoom = false));
                }
                if (s > END_OF_LINE - 60 && !atQuay) {
                    out.add(new Job("quay", 7682, -16, false, 3, 1, () -> atQuay = true));
                }
                if (c.number() == 7 && s > 6440 && !atOverlook) {
                    out.add(new Job("overlook", 6485, 14, false, 3, 1, () -> atOverlook = true));
                }
                for (String b : bosses) {
                    if (mortalBosses && b.equals("brute") && style != Style.RUSHED) {
                        out.add(new Job("fight " + b, 2390, -20, false, 40 + random.nextInt(60), 1.5, () -> {
                            bosses.remove(b);
                            dead.add(b);
                        }));
                    }
                }
            }
            onTrain(out, !crates.get("2/supply_locker").isEmpty(), "locker", 5, holdsKey(crates.get("2/supply_locker")) ? 2 : optional, () -> loot(crates.get("2/supply_locker")));
            onTrain(out, !installed.contains("0/battery_slot") && has("heavy_battery"), "battery", 5, 3, () -> {
                if (use("heavy_battery")) {
                    installed.add("0/battery_slot");
                }
            });
            onTrain(out, has("fuel_canister") && fuel < 0.72, "fuel", 5, 3, () -> {
                if (use("fuel_canister")) {
                    fuel = Math.min(1, fuel + 0.3);
                }
            });
            onTrain(out, !engine && installed.contains("0/battery_slot") && fuel >= 0.12 && !workLeft(c), "ignition", 3, 2, () -> engine = fuel >= 0.12);
            for (String f : List.copyOf(faults)) {
                String tool = f.equals("1/fuse_box") ? "spare_fuse" : has("heavy_wrench") ? "heavy_wrench" : "repair_kit";
                onTrain(out, has(tool), "repair " + f, 5, style == Style.RUSHED ? 0.4 : 3, () -> {
                    if (tool.equals("heavy_wrench") || use(tool)) {
                        faults.remove(f);
                        repaired.add(f);
                    }
                });
            }
            KITS.forEach((kit, mount) -> onTrain(out, has("upgrade_kit_" + kit), "weld " + kit, 8, 2, () -> {
                if (use("upgrade_kit_" + kit)) {
                    installed.add(mount);
                }
            }));
            onTrain(out, installed.contains("1/mount_booster") && v > 4 && boost == 0, "boost", 1, 0.3, () -> boost = 1);
            if (!p.aboard) {
                out.add(new Job("board", s - 30, 0, true, 3, 0.5, () -> {}));
            }
            // A rushed crew leaves people behind; others wait until everybody is aboard.
            boolean everybody = players.stream().allMatch(x -> x.aboard || x == p);
            onTrain(out, engine && !driving && clock >= nobodyDrivesUntil && (everybody || style == Style.RUSHED) && canPass() && !workLeft(c), "drive", 2, style == Style.THOROUGH ? 0.3 : 1.5, () -> driving = true);
            return out;
        }

        /** Whether an open objective sends the crew there. Only the crew with nothing cares. */
        private boolean marked(String place) {
            return !bare || machine.shown().stream().anyMatch(o -> !o.optional() && !machine.isDone(o.id()) && (o.markers().contains(place)
                || o.needs().stream().anyMatch(n -> n.source().equals(place) && NeedTracker.active(machine, o, n) && carried(n.item()) < NeedTracker.wanted(machine, o, n))));
        }

        /** Whether the objectives mark anything to do here before the train goes on. Only the crew with nothing keeps to that. */
        private boolean workLeft(Chapter c) {
            return bare && machine.shown().stream().filter(o -> !o.optional() && !machine.isDone(o.id())).flatMap(o -> o.markers().stream())
                .anyMatch(m -> faults.contains(m) || c.usables().stream().anyMatch(u -> u.anchor().equals(m) && near(Anchors.get(m)) && machine.usable(u)));
        }

        /** Something an open objective asks for, which the markers and hints would show. */
        private boolean holdsKey(Map<String, Integer> crate) {
            return machine.shown().stream().anyMatch(o -> o.needs().stream().anyMatch(n -> crate.getOrDefault(n.item(), 0) > 0 && NeedTracker.active(machine, o, n)));
        }

        private boolean canPass() {
            return barriers.values().stream().noneMatch(b -> b >= s - 0.05 && b - s < 1);
        }

        private boolean equipped(Usable u) {
            return (u.tool().isEmpty() || has(u.tool())) && u.takes().entrySet().stream().allMatch(e -> carried.getOrDefault(e.getKey(), 0) >= e.getValue());
        }

        /** False when only an optional objective points at it, or none at all. */
        private static boolean needed(Chapter c, Usable u) {
            return c.objectives().values().stream().anyMatch(o -> !o.optional() && o.markers().contains(u.anchor()));
        }

        private boolean near(Anchors.Anchor a) {
            return !holes.places.contains(a.name()) && a.s() > s - 100 && a.s() < s + 100;
        }

        private void add(List<Job> out, String name, Anchors.Anchor a, double seconds, double weight, Runnable done) {
            if (weight > 0 && !taken.contains(name)) {
                out.add(new Job(name, a.s(), a.side(), false, seconds, weight, done));
            }
        }

        private void onTrain(List<Job> out, boolean possible, String name, double seconds, double weight, Runnable done) {
            if (possible && weight > 0 && !taken.contains(name)) {
                out.add(new Job(name, s - 30, 0, true, seconds, weight, done));
            }
        }

        private boolean has(String item) {
            return carried.getOrDefault(item, 0) > 0;
        }

        private boolean use(String item) {
            if (!has(item)) {
                return false;
            }
            carried.merge(item, -1, Integer::sum);
            return true;
        }

        private void loot(@Nullable Map<String, Integer> crate) {
            if (crate == null) {
                return; // the next chapter began while the player was on the way
            }
            crate.forEach((i, n) -> {
                for (int k = 0; k < n; k++) {
                    if (style != Style.CARELESS || random.nextInt(100) >= 45) {
                        carried.merge(i, 1, Integer::sum);
                    }
                }
            });
            crate.clear();
        }

        // What the engine asks of a world

        @Override
        public void action(Call call) {
            JsonObject p = call.params();
            switch (call.id()) {
                case "set_blocker", "hold_train" -> {
                    String a = p.get("anchor").getAsString();
                    opening.remove(a);
                    barriers.put(a, Anchors.get(a).s() - (call.id().equals("set_blocker") ? 2 : 0));
                }
                case "clear_blocker", "release_train" -> opening.put(p.get("anchor").getAsString(), clock + (p.has("instant") || call.id().equals("release_train") ? 0 : 5));
                case "give_supply" -> p.getAsJsonObject("items").entrySet().forEach(
                    e -> crates.computeIfAbsent(p.get("anchor_or_part").getAsString(), k -> new HashMap<>()).put(e.getKey(), forCrew(e.getValue().getAsInt())));
                case "spawn_boss" -> bosses.add(p.get("tag").getAsString());
                case "despawn" -> bosses.remove(p.get("tag").getAsString());
                case "train_event" -> trainEvent(p);
                default -> {}
            }
        }

        private void trainEvent(JsonObject p) {
            String part = p.has("part") ? p.get("part").getAsString() : "";
            double value = p.has("value") ? p.get("value").getAsDouble() : 0;
            switch (p.get("type").getAsString()) {
                case "new_train" -> {
                    installed.clear();
                    faults.clear();
                    engine = false;
                    fuel = 0.05;
                }
                case "install" -> installed.add(part);
                case "set_fuel" -> fuel = value;
                case "ignition" -> engine = value > 0;
                case "damage_part" -> fault(part);
                case "leak_fuel" -> fault("1/fuel_line");
                case "overheat" -> fault("1/cooling_manifold");
                case "force_stop" -> {
                    engine = false;
                    driving = false;
                    fuel = Math.min(fuel, value);
                }
                case "set_speed_cap" -> caps.put(p.has("source") ? p.get("source").getAsString() : "", value);
                case "clear_speed_cap" -> caps.remove(p.has("source") ? p.get("source").getAsString() : "");
                case "refuel" -> fuel = Math.min(1, fuel + value);
                default -> {}
            }
        }

        private void fault(String part) {
            // A spare fitted in advance prevents the fault.
            if (!repaired.contains(part) && !part.endsWith("hull")) {
                faults.add(part);
            }
        }

        @Override
        public boolean condition(String id, JsonObject p) {
            return switch (id) {
                case "train_past_s" -> s >= p.get("s").getAsDouble();
                case "train_slower_than" -> v < p.get("speed").getAsDouble();
                case "train_stopped_at" -> v <= 0.1 && Math.abs(s - Anchors.get(p.get("anchor").getAsString()).s()) <= p.get("tol").getAsDouble();
                case "train_value" -> trainValue(p.get("key").getAsString()) >= p.get("at_least").getAsDouble();
                case "players_aboard" -> players.stream().filter(x -> x.aboard).count() >= p.get("count").getAsInt();
                case "entity_dead" -> dead.contains(p.get("tag").getAsString());
                case "part_state" -> partState(p.get("part").getAsString(), p.get("state").getAsString());
                case "player_in_box" -> switch (p.get("anchor").getAsString()) {
                    case "depot.spawn_room" -> inSpawnRoom;
                    case "sunrise.overlook_view" -> atOverlook;
                    case "haven.quay_view" -> atQuay;
                    default -> !inSpawnRoom;
                };
                default -> throw new IllegalArgumentException("the simulator does not know the condition " + id);
            };
        }

        private boolean partState(String part, String state) {
            return switch (state) {
                case "installed" -> installed.contains(part);
                case "repaired" -> repaired.contains(part);
                case "working" -> !faults.contains(part);
                case "on" -> engine;
                case "fueled" -> fuel >= 0.6;
                default -> throw new IllegalArgumentException("the simulator does not know the state " + state);
            };
        }

        @Override
        public float trainValue(String key) {
            return (float) (key.equals("fuel") ? fuel : key.equals("0/boost") ? boost : 0);
        }

        @Override
        public int playersNear(String anchor, double radius) {
            Anchors.Anchor a = Anchors.get(anchor);
            return (int) players.stream().filter(x -> !x.aboard && Math.hypot(x.s - a.s(), x.side - a.side()) <= radius).count();
        }

        @Override
        public int carried(String item) {
            return carried.getOrDefault(item, 0);
        }

        @Override
        public int at(String crate, String item) {
            return crates.getOrDefault(reachable(crate) ? crate : "2/supply_locker", Map.of()).getOrDefault(item, 0);
        }

        private boolean reachable(String crate) {
            return crate.indexOf('/') == 1 || placed(crate) && Anchors.get(crate).s() >= s - 100;
        }

        @Override
        public boolean someoneJustLeft() {
            return false;
        }

        @Override
        public void restock(Need need, int count, boolean first) {
            crates.computeIfAbsent(reachable(need.source()) ? need.source() : "2/supply_locker", k -> new HashMap<>()).merge(need.item(), count, Integer::sum);
        }

        @Override
        public boolean placed(String anchor) {
            return !holes.noticed || !holes.places.contains(anchor) || anchor.hashCode() % 2 == 0;
        }

        @Override
        public boolean built(String anchor) {
            return !holes.noticed || !holes.places.contains(anchor);
        }

        @Override
        public boolean provide(Need need, int count) {
            Map<String, Integer> locker = crates.get("2/supply_locker");
            int missing = count - carried.getOrDefault(need.item(), 0) - locker.getOrDefault(need.item(), 0);
            if (missing > 0) {
                locker.merge(need.item(), missing, Integer::sum);
                solved(need.item());
            }
            return missing > 0;
        }

        @Override
        public void solved(String what) {
            if (rescue == null) {
                rescue = "had to be helped in step \"" + machine.step() + "\": " + what;
            }
        }

        @Override
        public void objectiveStarted(String objective) {}

        @Override
        public void objectiveCompleted(String objective) {}

        @Override
        public void choiceMade(String choice, String option) {}

        @Override
        public void sequenceChanged(@Nullable String from, @Nullable String to) {}

        @Override
        public void chapterFinished() {
            finished = true;
        }
    }

    /** A readable summary, ending in a line that says whether everything passed. */
    public static List<String> report(Outcome o) {
        List<String> out = new ArrayList<>();
        Map<String, List<Double>> times = new TreeMap<>();
        for (Run r : o.runs()) {
            if (r.problem() == null && r.chapter() > 0) {
                times.computeIfAbsent("chapter " + r.chapter() + " " + r.style().name().toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(r.seconds() / 60);
            }
        }
        times.forEach((k, v) -> {
            v.sort(null);
            out.add(String.format(java.util.Locale.ROOT, "%-22s %4d runs, minutes min %5.1f  median %5.1f  max %5.1f", k, v.size(), v.getFirst(), v.get(v.size() / 2), v.getLast()));
        });
        if (!o.adventures().isEmpty()) {
            List<Double> a = o.adventures();
            out.add(String.format(java.util.Locale.ROOT, "whole adventure, normal crew: median %.1f minutes in the model", a.get(a.size() / 2) / 60));
        }
        List<Run> bad = o.failures();
        bad.stream().limit(12).forEach(r -> out.add("FAILED chapter " + Math.abs(r.chapter()) + (r.chapter() < 0 ? " in a whole run" : "") + ", " + r.style() + ", seed " + r.seed() + ": " + r.problem()));
        o.unused().forEach(u -> out.add("NEVER REACHED " + u));
        out.add((bad.isEmpty() && o.unused().isEmpty() ? "PASSED" : "FAILED") + ": " + o.runs().size() + " chapter runs, " + bad.size() + " stuck, " + o.unused().size() + " parts never reached");
        return out;
    }

    /** Arguments: folder with ch01.json to ch08.json, language files folder, seeds. Exit code 1 when anything is wrong. */
    public static void main(String[] args) throws IOException {
        Map<Integer, Chapter> chapters = new TreeMap<>();
        boolean ok = true;
        try (var files = Files.list(Path.of(args[0]))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".json")).sorted().toList()) {
                try {
                    Chapter c = ChapterParser.parse(f.getFileName().toString(), JsonParser.parseString(Files.readString(f)));
                    chapters.put(c.number(), c);
                } catch (ChapterParser.BadChapter e) {
                    System.out.println(e.getMessage());
                    ok = false;
                }
            }
        }
        Set<String> texts = new HashSet<>();
        try (var files = Files.list(Path.of(args[1]))) {
            for (Path f : files.toList()) {
                texts.addAll(new Gson().fromJson(Files.readString(f), JsonObject.class).keySet());
            }
        }
        ChapterCheck.Known known = new ChapterCheck.Known(null, null, names(Anchors.all()), KnownNames.parts(), KnownNames.radio(), KnownNames.sounds(), null, texts);
        for (Chapter c : chapters.values()) {
            for (String e : ChapterCheck.check(c, known).errors()) {
                System.out.println(e);
                ok = false;
            }
        }
        if (ok) {
            Outcome o = simulate(chapters, Integer.parseInt(args[2]));
            report(o).forEach(System.out::println);
            ok = o.failures().isEmpty() && o.unused().isEmpty();
            Outcome h = simulateHoles(chapters, Math.max(1, Integer.parseInt(args[2]) / 4));
            System.out.println("on maps with missing places:");
            report(h).forEach(System.out::println);
            ok &= h.failures().isEmpty();
            Outcome five = simulateFive(chapters, Math.max(1, Integer.parseInt(args[2]) / 2));
            System.out.println("with five players:");
            report(five).forEach(System.out::println);
            ok &= five.failures().isEmpty();
            Outcome b = simulateBare(chapters, Math.max(1, Integer.parseInt(args[2]) / 2));
            System.out.println("with empty pockets and an empty locker:");
            report(b).forEach(System.out::println);
            ok &= b.failures().isEmpty();
        }
        System.exit(ok ? 0 : 1);
    }

    private static Set<String> names(Collection<Anchors.Anchor> anchors) {
        Set<String> out = new HashSet<>();
        anchors.forEach(a -> out.add(a.name()));
        return out;
    }
}
