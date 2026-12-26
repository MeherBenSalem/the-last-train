package com.thelasttrain.environment;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.rendering.fx.FxCatalog;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of the effect tests, enabled with -Dlasttrain.scenario=fx_effects, fx_zones, fx_train, fx_collapse, fx_comfort or fx_perf and one client
 * with the role "gallery". It builds small stand-ins for the map, plays effects, and tells the client by chat line where to look and when to
 * take a picture.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class FxScenario {
    private static final String NAME = System.getProperty("lasttrain.scenario", "");
    private static final boolean ON = NAME.startsWith("fx_");
    private static final String ONLY = System.getProperty("lasttrain.fx.only", "");
    private static final int GROUND = 62;

    private interface Act {
        void run() throws Exception;
    }

    private record Step(int at, Act act) {}

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static int plan;
    private static int clock = -1;
    private static ServerLevel level;
    private static ServerPlayer player;
    private static int problems;
    private static long started;
    /** Longest and summed length of the server ticks since {@link #measure}, without the test's own work. */
    private static double worst;
    private static double sum;
    private static int ticks;
    /** Ticks until a new train gets battery, fuel and a running engine; trainsys resets it once when it first sees it. */
    private static int power = -1;

    private FxScenario() {}

    private static void then(int wait, Act act) {
        plan += wait;
        STEPS.add(new Step(plan, act));
    }

    private static void say(String format, Object... args) {
        player.sendSystemMessage(Component.literal("fxg " + String.format(Locale.ROOT, format, args)));
    }

    private static void check(boolean good, String what) {
        LastTrain.LOG.info("SCENARIO {}: {}", good ? "ok" : "problem", what);
        problems += good ? 0 : 1;
    }

    private static boolean wanted(String name) {
        return ONLY.isEmpty() || List.of(ONLY.split(";")).contains(name);
    }

    private static void measure() {
        worst = sum = 0;
        ticks = 0;
    }

    private static String measured() {
        return String.format(Locale.ROOT, "server ticks %.1f ms on average, %.1f ms at most", sum / Math.max(1, ticks), worst);
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre event) {
        started = System.nanoTime();
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) throws Exception {
        if (!ON) {
            return;
        }
        double took = (System.nanoTime() - started) / 1.0E6;
        worst = Math.max(worst, took);
        sum += took;
        ticks++;
        if (power >= 0 && power-- == 0) {
            TrainSim sim = TrainSystems.get(event.getServer().overworld()).sim();
            sim.startAtOnce();
            sim.setFuel(1);
            sim.setHeadlights(true);
        }
        if (clock < 0) {
            List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
            if (players.isEmpty() || players.getFirst().tickCount < 30) {
                return;
            }
            player = players.getFirst();
            level = event.getServer().overworld();
            player.setGameMode(GameType.SPECTATOR);
            switch (NAME) {
                case "fx_effects" -> effects();
                case "fx_zones" -> zones();
                case "fx_train" -> train();
                case "fx_collapse" -> {
                    collapse(ONLY);
                    glance();
                }
                case "fx_today" -> today();
                case "fx_comfort" -> comfort();
                case "fx_perf" -> perf();
                default -> throw new IllegalArgumentException("Unknown scenario " + NAME);
            }
            then(20, () -> LastTrain.LOG.info(problems == 0 ? "SCENARIO finished" : "SCENARIO failed with {} problems", problems));
        }
        clock++;
        try {
            while (!STEPS.isEmpty() && STEPS.peek().at <= clock) {
                STEPS.poll().act.run();
            }
        } catch (Exception e) {
            LastTrain.LOG.error("SCENARIO failed", e);
            STEPS.clear();
        }
    }

    // ------------------------------------------------------------------ stand-ins for the map

    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    private static void set(double x, double y, double z, BlockState s) {
        AT.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        level.setBlock(AT, s, 2 | 16);
    }

    private static void put(double s, double side, double y, BlockState b) {
        Vec3 p = RailRoute.get("main").pointAt(s, side, 0);
        set(p.x, y, p.z, b);
    }

    /** An embankment with a few houses, trees and lamps around one stop. */
    private static void site(double s0, boolean town) {
        RailRoute route = RailRoute.get("main");
        RandomSource r = RandomSource.create((long) s0);
        for (double s = Math.max(0, s0 - 84); s < Math.min(route.length(), s0 + 60); s += 0.5) {
            double top = Math.floor(route.position(s).y);
            for (double side = -26; side <= 26; side += 0.5) {
                double fall = Math.max(0, Math.abs(side) - 4.5) * 0.62;
                int y = (int) Math.max(GROUND, Math.floor(top - 2 - fall));
                boolean bed = Math.abs(side) < 3.2;
                for (int k = 0; k < 3 && y - k > GROUND; k++) {
                    put(s, side, y - k, (bed ? Blocks.GRAVEL : k == 0 ? Math.abs(side) > 8 ? Blocks.GRASS_BLOCK : Blocks.COARSE_DIRT : Blocks.DIRT).defaultBlockState());
                }
                if (bed) {
                    put(s, side, y + 1, Blocks.COBBLESTONE_SLAB.defaultBlockState());
                }
            }
        }
        if (town) {
            house(s0 - 46, 19, 13, 17, r);
            house(s0 - 14, -20, 15, 12, r);
            house(s0 + 26, 21, 12, 21, r);
            house(s0 + 34, -22, 13, 15, r);
        }
        for (int i = 0; i < 16; i++) {
            double s = s0 - 70 + r.nextInt(120);
            double side = (r.nextBoolean() ? 1 : -1) * (town ? 38 + r.nextInt(16) : 13 + r.nextInt(34));
            if (Math.abs(side) > 22 || s < s0 - 60 || s > s0 - 30 && s < s0 - 4) { // not in front of a camera
                tree(s, side, 7 + r.nextInt(7));
            }
        }
        for (double s = s0 - 60; s < s0 + 50; s += 26) {
            double side = 7;
            Vec3 p = route.pointAt(s, side, 0);
            double base = Math.floor(route.position(s).y) - 4;
            for (int y = 0; y < 8; y++) {
                set(p.x, base + y, p.z, Blocks.IRON_BARS.defaultBlockState());
            }
            set(p.x, base + 8, p.z, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        }
    }

    private static void house(double s, double side, int length, int height, RandomSource r) {
        for (double a = 0; a < length; a += 0.5) {
            for (double b = 0; b < 9; b += 0.5) {
                boolean wall = a < 1 || a >= length - 1 || b < 1 || b >= 8;
                double q = side + (side > 0 ? b : -b);
                for (int y = 0; y < height; y++) {
                    boolean floor = y % 5 == 4;
                    if (!wall && !floor || y > height - 4 && r.nextInt(4) == 0) {
                        continue;
                    }
                    boolean window = wall && y % 5 > 0 && y % 5 < 4 && ((int) a) % 4 > 1;
                    BlockState m = window ? r.nextInt(3) == 0 ? Blocks.AIR.defaultBlockState() : Blocks.GRAY_STAINED_GLASS.defaultBlockState()
                        : (r.nextInt(4) == 0 ? Blocks.CRACKED_STONE_BRICKS : floor ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState();
                    put(s + a, q, GROUND + 1 + y, m);
                }
            }
        }
    }

    private static void tree(double s, double side, int h) {
        Vec3 p = RailRoute.get("main").pointAt(s, side, 0);
        for (int y = 2; y < h + 2; y++) {
            int w = (h + 3 - y) / 3;
            for (int x = -w; x <= w; x++) {
                for (int z = -w; z <= w; z++) {
                    if (Math.abs(x) + Math.abs(z) <= w + (y & 1)) {
                        set(p.x + x, GROUND + 1 + y, p.z + z, Blocks.SPRUCE_LEAVES.defaultBlockState());
                    }
                }
            }
        }
        for (int y = 0; y < h; y++) {
            set(p.x, GROUND + 1 + y, p.z, Blocks.SPRUCE_LOG.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ helpers for steps

    private static Vec3 track(double s, double side, double dy) {
        return RailRoute.get("main").pointAt(s, side, dy);
    }

    private static void look(Vec3 from, Vec3 at) {
        say("cam -1 %.3f %.3f %.3f %.3f %.3f %.3f", from.x, from.y, from.z, at.x, at.y, at.z);
    }

    private static void goTo(Vec3 p) {
        player.connection.teleport(p.x, p.y, p.z, 0, 0);
    }

    private static Train newTrain(double s) {
        Train t = TrainManager.get(level).create(Environment.MAIN_ROUTE, s);
        power = 4;
        return t;
    }

    private static CompoundTag tag(String snbt) throws Exception {
        return snbt.isEmpty() ? new CompoundTag() : TagParser.parseTag(snbt);
    }

    // ------------------------------------------------------------------ every effect

    private static void effects() {
        double s0 = 2400;
        then(1, () -> {
            goTo(track(s0, 12, 6));
            site(s0, true);
            newTrain(s0 - 5);
        });
        then(60, () -> say("preset %s", System.getProperty("lasttrain.fx.preset", "CINEMATIC")));
        // On the slope beside the train; the camera looks across the spot towards the carriages.
        Vec3 spot = track(s0 - 14, 9.5, -2.2);
        Vec3 near = track(s0 - 12.2, 13.0, -0.6);
        Vec3 mid = track(s0 - 9, 17.5, 1.2);
        Vec3 far = track(s0 + 26, 40, 9);
        String[][] list = {
            {"exhaust_smoke", "mid", "", "20,55"},
            {"steam_vent", "near", "", "12,34"},
            {"engine_sparks", "near", "", "2,7,14"},
            {"electrical_arc", "near", "{to_x:1.2d,to_y:0.9d,to_z:0.4d,duration:24}", "4,9"},
            {"dust_cloud", "mid", "", "4,22"},
            {"falling_debris", "mid", "{block:\"minecraft:cracked_stone_bricks\"}", "7,20"},
            {"toxic_fog", "mid", "{duration:90}", "50,85"},
            {"rain_impact", "near", "", "2,5"},
            {"bullet_impact", "near", "{kind:\"metal\"}", "2,5"},
            {"bullet_impact", "near", "{kind:\"stone\"}", "2,6"},
            {"bullet_impact", "near", "{kind:\"wood\"}", "3"},
            {"bullet_impact", "near", "{kind:\"glass\"}", "3"},
            {"bullet_impact", "near", "{kind:\"flesh\"}", "2,8"},
            {"infection_spores", "near", "", "40"},
            {"fire_embers", "near", "{duration:50}", "40"},
            {"booster_flames", "mid", "", "6,14"},
            {"ground_shockwave", "mid", "", "4,14"},
            {"weld_install", "near", "", "8,19,30"},
            {"flare_smoke", "mid", "{duration:70}", "30,60"},
            {"explosion_distant", "far", "", "2,8,20,48"},
            {"muzzle_flash", "near", "{kind:\"rifle\"}", "1,2"},
            {"muzzle_flash", "near", "{kind:\"shotgun\"}", "1"},
            {"muzzle_flash", "near", "{kind:\"turret\"}", "1"},
            {"colossus_vein_pulse", "mid", "", "6,16"},
            {"lightning", "far", "", "2,6"},
            {"fire", "mid", "{duration:70,radius:1.2f}", "30,60"},
            {"screen_flash", "mid", "", "2"},
            {"camera_shake", "mid", "", "3,6"},
        };
        for (String[] e : list) {
            if (!wanted(e[0])) {
                continue;
            }
            Vec3 cam = e[1].equals("near") ? near : e[1].equals("mid") ? mid : far;
            Vec3 at = switch (e[0]) {
                case "explosion_distant", "lightning" -> track(s0 - 30, 28, 0).with(net.minecraft.core.Direction.Axis.Y, GROUND + 1);
                case "exhaust_smoke", "booster_flames", "muzzle_flash", "weld_install", "engine_sparks", "electrical_arc", "steam_vent", "infection_spores" -> spot.add(0, 1.0, 0);
                case "falling_debris" -> spot.add(0, 5, 0);
                case "colossus_vein_pulse" -> spot.add(0, 2, 0);
                default -> spot.add(0, 0.05, 0);
            };
            Vec3 along = RailRoute.get("main").tangent(s0 - 14);
            Vec3 dir = switch (e[0]) {
                case "steam_vent", "booster_flames", "muzzle_flash", "engine_sparks" -> along.scale(-1).add(0, 0.12, 0).normalize();
                case "weld_install" -> near.subtract(spot).normalize();
                default -> new Vec3(0, 1, 0);
            };
            then(6, () -> look(cam, e[0].equals("falling_debris") ? spot.add(0, 1.6, 0) : e[1].equals("far") ? at.add(0, 5, 0) : at.add(0, e[1].equals("near") ? 0.15 : 0.9, 0)));
            then(4, () -> Fx.play(level, "fx." + e[0], FxTarget.world(at, dir), tag(e[2])));
            int done = 0;
            String kind = e[2].contains("kind") ? "_" + e[2].replaceAll(".*kind:\"(\\w+)\".*", "$1") : "";
            for (String n : e[3].split(",")) {
                int when = Integer.parseInt(n);
                then(when - done, () -> say("shot %s%s_%02d", e[0], kind, when));
                done = when;
            }
            then(e[1].equals("far") ? 30 : 8, () -> say("clear"));
        }
        check(FxCatalog.ids().stream().allMatch(id -> List.of(list).stream().anyMatch(e -> id.equals("fx." + e[0]))), "the list covers every id in FxCatalog");
    }

    // ------------------------------------------------------------------ the nine atmospheres

    private static void zones() {
        Object[][] list = {
            {"depot", 200.0, true}, {"city", 640.0, true}, {"forest", 1500.0, false}, {"military", 2400.0, true}, {"valley", 2885.0, false},
            {"toxic", 3200.0, false}, {"refinery", 3800.0, true}, {"evac", 4540.0, true}, {"canyon", 5000.0, false}, {"tunnel", 6040.0, false},
            {"sunrise", 6430.0, false}};
        Object[][] use = java.util.Arrays.stream(list).filter(z -> wanted((String) z[0])).toArray(Object[][]::new);
        then(1, () -> say("preset %s", System.getProperty("lasttrain.fx.preset", "CINEMATIC")));
        for (int i = 0; i < use.length; i++) {
            String name = (String) use[i][0];
            double s0 = (double) use[i][1];
            boolean town = (boolean) use[i][2];
            then(1, () -> goTo(track(s0, 0, 9)));
            then(4, () -> {
                site(s0, town);
                if (name.equals("tunnel")) {
                    tunnel(s0);
                }
                Train t = TrainManager.get(level).train();
                if (t == null) {
                    newTrain(s0);
                } else {
                    t.relocate(s0);
                }
                look(track(s0 + 19, name.equals("tunnel") ? 2.6 : 9.5, name.equals("tunnel") ? 3 : 3.6), track(s0 - 8, 0, name.equals("tunnel") ? 2.5 : 4));
            });
            then(110, () -> {
                Train t = TrainManager.get(level).train();
                LastTrain.LOG.info("SCENARIO info: {}, train at {} of {}, lamps {}", name, Math.round(t.s()), Math.round(s0), t.value("0/headlights", 0));
                say("shot %s_1", name);
            });
            then(4, () -> look(track(s0 - 52, name.equals("tunnel") ? 3.6 : -9.5, name.equals("tunnel") ? 3 : 7.2), track(s0 + 12, 0, name.equals("tunnel") ? 3 : 6)));
            then(6, () -> say("shot %s_2", name));
            if (name.equals("valley") || name.equals("refinery")) { // wait for a strike and catch it
                then(1, () -> say("strike %s_3", name));
                then(420, () -> say("strike -"));
            }
        }
    }

    private static void tunnel(double s0) {
        for (double s = s0 - 84; s < s0 + 60; s += 0.5) {
            double y0 = Math.floor(RailRoute.get("main").position(s).y);
            for (double a = 0; a < 6; a += 0.5) {
                put(s, 6, y0 - 2 + a * 1.7, Blocks.DEEPSLATE_TILES.defaultBlockState());
                put(s, -6, y0 - 2 + a * 1.7, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
            for (int y = -2; y < 9; y++) {
                put(s, 6, y0 + y, Blocks.DEEPSLATE_TILES.defaultBlockState());
                put(s, -6, y0 + y, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
            for (double side = -6; side <= 6; side += 0.5) {
                put(s, side, y0 + 9, (Mth.floor(s) % 8 == 0 ? Blocks.REDSTONE_BLOCK : Blocks.DEEPSLATE_TILES).defaultBlockState());
            }
        }
    }

    // ------------------------------------------------------------------ the running train

    private static TrainSim sim() {
        return TrainSystems.get(level).sim();
    }

    private static Train theTrain() {
        return TrainManager.get(level).train();
    }

    /** What the client should be drawing, so that a picture without smoke can be told from a train without an engine. */
    private static void shot(String name) {
        Train t = theTrain();
        LastTrain.LOG.info("SCENARIO info: {}: s {}, {} m/s, rpm {}, heat {}, headlights {}, boost {}, brake {}", name, Math.round(t.s()),
            (float) t.speedMetresPerSecond(), t.value("rpm", 0), t.value("temperature", 0), t.value("0/headlights", 0), t.value("0/boost", 0), t.value("0/ebrake", 0));
        say("shot %s", name);
    }

    private static void train() {
        then(1, () -> {
            goTo(track(2290, 0, 9));
            site(2400, true);
            site(2290, true);
            newTrain(2262);
            say("preset %s", System.getProperty("lasttrain.fx.preset", "CINEMATIC"));
        });
        then(40, () -> {
            theTrain().setThrottle(1);
            sim().grantBoost(9);
            sim().boost();
            say("cam 0 9 5.5 13 -1 4 -2");
        });
        then(40, () -> shot("exhaust"));
        then(3, () -> say("cam 0 -3.5 3.2 30 0.4 2.2 0"));
        then(6, () -> shot("headlights"));
        then(3, () -> say("cam 0 14 3.6 2 1 2.2 22"));
        then(6, () -> shot("headlights_side"));
        then(3, () -> say("cam 1 4.2 0.9 -4.5 1.1 0.1 3"));
        then(50, () -> shot("wheel_dust"));
        then(3, () -> say("cam 3 2.8 3.4 -19 0 1.2 -4"));
        then(6, () -> shot("tail_dust"));
        then(3, () -> {
            check(TrainSystems.get(level).install("1/mount_booster", null), "the booster can be installed");
            say("cam 1 6 6.5 -11 0 4.9 -5");
        });
        then(12, () -> shot("booster_1"));
        then(3, () -> say("cam 2 0.6 6.9 -4 0 5.6 40"));
        then(6, () -> shot("booster_2"));
        then(3, () -> {
            theTrain().setThrottle(0);
            theTrain().setEmergencyBrake(true);
            say("cam 0 5.2 1.0 -9.5 1.1 0.3 2");
        });
        then(8, () -> shot("brake_1"));
        then(9, () -> shot("brake_2"));
        then(60, () -> {
            theTrain().setEmergencyBrake(false);
            sim().overheat();
            sim().breakPart(TrainSim.FUEL_LINE);
            say("cam 0 7.5 5.5 -10 0 3.5 0");
        });
        then(30, () -> shot("overheat"));
        then(3, () -> say("cam 1 0.2 2.9 6.6 0.2 2.3 -4"));
        then(26, () -> shot("faults_1"));
        then(3, () -> sim().breakPart(TrainSim.FUSE));
        then(11, () -> shot("faults_2"));
        then(3, () -> {
            Environment.get(level).setLook(level, Look.empty().read(com.google.gson.JsonParser.parseString(
                "{\"rain\":1,\"thunder\":0,\"cloud\":1,\"wind\":0.6}").getAsJsonObject()), "", 10);
            TrainSystems.get(level).repairAll();
            sim().setTemperature(0.3);
            say("cam 0 0.9 2.9 5.2 0.4 2.6 12");
        });
        then(34, () -> shot("rain_cab"));
        then(3, () -> say("cam 2 0 2.9 -5 0 2.4 6"));
        then(14, () -> shot("rain_inside"));
        then(3, () -> say("cam 2 5.5 7 -3 0 4.6 4"));
        then(12, () -> shot("rain_roof"));
        then(3, () -> {
            theTrain().setThrottle(1);
            sim().boost();
            say("cam 3 2.6 4.9 8.5 0.6 4.6 20");
        });
        then(70, () -> shot("rain_moving"));
        // Scenery machines and lamps, placed by hand because the map does not exist yet.
        then(3, () -> {
            theTrain().setThrottle(0);
            theTrain().setBrake(1);
            Environment.get(level).setLook(level, Look.empty(), "", 1);
            say("scenery 2300");
            look(track(2311, 24, 6), track(2291, 9, 1.5));
        });
        then(40, () -> shot("scenery_1"));
        then(3, () -> look(track(2283, 22, 5), track(2290, 9, 2.5)));
        then(17, () -> shot("scenery_2"));
        then(3, () -> look(track(2302, 24, 5), track(2305, 8, 1.5)));
        then(17, () -> shot("scenery_3"));
    }

    // ------------------------------------------------------------------ comfort settings and commands

    /** Fires everything that shakes, flashes and distorts with the settings at full and at zero, and tries the debug commands. */
    private static void comfort() {
        double s0 = 2400;
        then(1, () -> {
            goTo(track(s0 - 9, 17.5, 1.2));
            site(s0, false);
            newTrain(s0 - 5);
            say("preset CINEMATIC");
            look(track(s0 - 9, 17.5, 1.2), track(s0 - 14, 9.5, -1.2));
        });
        then(60, () -> say("free"));
        for (String on : new String[] {"on", "off"}) {
            then(4, () -> {
                say("clear");
                say("settings %s", on.equals("on") ? "1" : "0");
            });
            then(4, () -> say("watch start"));
            then(2, () -> {
                FxTarget at = FxTarget.world(track(s0 - 14, 9.5, -2), new Vec3(0, 1, 0));
                Fx.play(level, "fx.camera_shake", at, tag("{strength:1f}"));
                Fx.play(level, "fx.screen_flash", at);
                Fx.play(level, "fx.ground_shockwave", at);
                Fx.play(level, "fx.lightning", FxTarget.world(track(s0 + 30, 40, 0)));
                Fx.play(level, "fx.fire", at, tag("{duration:20}"));
            });
            then(20, () -> say("watch %s %s", on.equals("on") ? "full" : "zero", on));
        }
        then(4, () -> say("settings 1"));
        then(4, () -> {
            command("fx \"fx.dust_cloud\"", 2, true);
            command("fx dust_cloud {scale:2.0f}", 2, true);
            command("fx nonsense", 2, false);
            command("fx \"fx.dust_cloud\"", 0, false);
            command("scenery refinery false", 2, true);
            check(Boolean.FALSE.equals(Environment.get(level).state().scenery.get("refinery")), "the scenery group is switched off");
            command("collapse \"valley.rockfall_zone\" nonsense", 2, false);
            command("collapse \"depot.train_start\" boulders", 2, false);
            command("collapse \"valley.rockslide_blocker\" clear_blocker", 2, true);
            check(Environment.get(level).collapses.busy(), "the collapse is running");
            command("collapse \"valley.rockslide_blocker\" restore", 2, null);
            command("weather ash_storm", 2, true);
        });
        then(80, () -> {
            float ash = Environment.get(level).state().look(s0, level.getGameTime(), 0).get(Look.Key.ASH);
            check(ash > 1.4F, "the weather command brings the ash storm, ash " + ash);
            command("weather auto", 2, true);
        });
        then(80, () -> {
            float ash = Environment.get(level).state().look(s0, level.getGameTime(), 0).get(Look.Key.ASH);
            check(ash < 0.05F, "'auto' returns to the plan, ash " + ash);
        });
    }

    /** Runs a debug command with the given rights; {@code works} null accepts any result as long as it runs. */
    private static void command(String line, int rights, Boolean works) {
        String all = "lasttrain debug " + line;
        int result;
        try {
            result = level.getServer().getCommands().getDispatcher().execute(all, player.createCommandSourceStack().withPermission(rights).withSuppressedOutput());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            result = -1;
        }
        check(works == null ? result >= 0 : works == result > 0, "/" + all + " with rights " + rights + " gave " + result);
    }

    // ------------------------------------------------------------------ collapses

    private static int count(String zone, Long2ObjectOpenHashMap<BlockState> now) {
        Anchors.Anchor a = Anchors.get(zone);
        AABB b = a.box();
        int n = 0;
        now.clear();
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(b.minX), Mth.floor(b.minY), Mth.floor(b.minZ), Mth.floor(b.maxX), Mth.floor(b.maxY), Mth.floor(b.maxZ))) {
            BlockState s = level.getBlockState(p);
            now.put(p.asLong(), s);
            n += s.isAir() ? 0 : 1;
        }
        return n;
    }

    /** Which blocks differ between two counts, by kind. */
    private static Map<String, Integer> differences(Long2ObjectOpenHashMap<BlockState> a, Long2ObjectOpenHashMap<BlockState> b) {
        Map<String, Integer> out = new TreeMap<>();
        a.long2ObjectEntrySet().forEach(e -> {
            BlockState other = b.get(e.getLongKey());
            if (other != e.getValue()) {
                out.merge(e.getValue().getBlock() + " became " + (other == null ? null : other.getBlock()), 1, Integer::sum);
            }
        });
        return out;
    }

    private static final int[] BEFORE = new int[8];
    private static final Long2ObjectOpenHashMap<BlockState> INTACT = new Long2ObjectOpenHashMap<>();
    private static final Long2ObjectOpenHashMap<BlockState> LATER = new Long2ObjectOpenHashMap<>();
    private static CompoundTag saved;

    private static void collapse(String only) {
        Object[][] list = {
            {"valley.bridge_zone", "span", 2, 4222.0}, {"city.debris_drop_zone", "facade", 0, 635.0}, {"valley.rockfall_zone", "boulders", 0, 3980.0},
            {"evac.tremor_debris_zone", "tremor", 0, 4540.0}, {"canyon.viaduct_collapse_zone", "arches", 2, 5655.0}, {"tunnel.collapse_zone", "ribs", 2, 6060.0},
            {"valley.rockslide_blocker", "clear_blocker", 0, 3680.0}};
        then(1, () -> say("preset %s", System.getProperty("lasttrain.fx.preset", "CINEMATIC")));
        int k = 0;
        for (Object[] c : list) {
            String zone = (String) c[0];
            String pattern = (String) c[1];
            int index = (int) c[2];
            double s0 = (double) c[3];
            int slot = k++;
            if (!only.isEmpty() && !List.of(only.split(";")).contains(pattern)) {
                continue;
            }
            then(1, () -> goTo(track(s0, 0, 12)));
            then(4, () -> {
                structure(pattern, Anchors.get(zone).track());
                Train t = TrainManager.get(level).train();
                double behind = s0 - 200;
                if (t == null) {
                    newTrain(Math.max(80, pattern.equals("span") || pattern.equals("arches") || pattern.equals("ribs") ? 6400 : behind));
                } else {
                    t.relocate(Math.max(80, pattern.equals("span") || pattern.equals("arches") || pattern.equals("ribs") ? 6400 : behind));
                }
                switch (pattern) {
                    case "span" -> look(track(s0 - 26, 30, -3), track(s0 + 4, 0, -5));
                    case "boulders" -> look(track(s0 - 30, 1, 17), track(s0 + 8, -3, 7));
                    case "tremor" -> look(track(s0 - 26, 4, 5), track(s0 + 8, -7, 7));
                    case "arches" -> look(track(s0 - 44, 1, 8), track(s0 + 4, -3, 13));
                    case "clear_blocker" -> look(track(s0 - 22, 9, 6), track(s0, 0, 3));
                    case "ribs" -> look(track(s0 - 22, 1, 3.4), track(s0 + 8, 0, 4));
                    case "facade" -> look(track(s0 - 15, 13, 9), track(s0 + 2, -7, 20));
                    default -> look(track(s0 - 30, 17, 9), track(s0 + 6, 0, 6));
                }
            });
            then(100, () -> {
                BEFORE[slot] = count(zone, INTACT);
                saved = Environment.CHECKPOINT.save(level);
                say("shot %s_0", pattern);
            });
            then(3, () -> {
                measure();
                Environment.get(level).collapses.start(level, zone, pattern, index, 0);
            });
            int done = 0;
            for (int n : new int[] {12, 22, 34, 60, 95}) {
                then(n - done, () -> say("shot %s_%02d", pattern, n));
                done = n;
            }
            then(40, () -> {
                String time = measured();
                int now = count(zone, LATER);
                check(now < BEFORE[slot], pattern + " removed " + (BEFORE[slot] - now) + " of " + BEFORE[slot] + " blocks, " + time);
                if (pattern.equals("span")) {
                    check(!Environment.get(level).state().gaps.isEmpty(), "the fallen span is reported as a gap: " + Environment.get(level).state().gaps);
                }
                Environment.CHECKPOINT.load(level, saved, 1);
            });
            then(6, () -> {
                int now = count(zone, LATER);
                Map<String, Integer> wrong = differences(INTACT, LATER);
                check(wrong.isEmpty(), pattern + " restored " + now + " of " + BEFORE[slot] + " blocks" + (wrong.isEmpty() ? ", every one the same as before" : ", different: " + wrong));
                check(Environment.get(level).state().gaps.isEmpty(), "no gap is left after restoring");
            });
        }
    }

    /** Everything changed for release 2: nights without a torch, chapter 8, the train in snow, headlights on the battery, two collapses. */
    private static void today() {
        then(1, () -> say("preset %s", System.getProperty("lasttrain.fx.preset", "CINEMATIC")));
        Object[][] nights = {{"forest", 1500.0}, {"evac", 4540.0}, {"canyon", 5000.0}, {"tunnel", 6040.0}};
        for (Object[] n : nights) {
            String name = (String) n[0];
            double s0 = (double) n[1];
            boolean tunnel = name.equals("tunnel");
            then(1, () -> goTo(track(s0, 0, 9)));
            then(4, () -> {
                site(s0, false);
                if (tunnel) {
                    tunnel(s0);
                }
                // Eye level, away from every lamp; the middle of the picture is the ground 12 blocks ahead.
                Vec3 eye = tunnel ? track(s0 - 20, 2.5, 1.4) : track(s0 - 30, 31, 0).with(net.minecraft.core.Direction.Axis.Y, GROUND + 2.62);
                Vec3 at = tunnel ? track(s0 - 8, 2.5, -0.5) : track(s0 - 30, 43, 0).with(net.minecraft.core.Direction.Axis.Y, GROUND + 1);
                look(eye, at);
            });
            then(80, () -> say("shot night_%s", name));
        }
        // The train in snow. The weather is set by hand, so that this part does not need the new line.
        then(3, () -> {
            goTo(track(2290, 0, 9));
            site(2400, true);
            site(2290, true);
            newTrain(2262);
            Environment.setWeather(new com.thelasttrain.core.MissionContext(level, 0, "test"),
                com.google.gson.JsonParser.parseString("{\"weather\":\"snow\",\"seconds\":1,\"hold\":true}").getAsJsonObject());
            say("cam 0 9 5.5 13 -1 4 -2");
        });
        then(45, () -> {
            theTrain().setThrottle(1);
            sim().grantBoost(9);
            sim().boost();
        });
        then(45, () -> shot("exhaust"));
        then(3, () -> say("cam 0 -6 2.6 22 0.4 1.4 4"));
        then(60, () -> shot("snow_bow"));
        then(3, () -> say("cam 0 14 3.6 2 1 2.2 22"));
        then(8, () -> shot("headlights_side"));
        then(3, () -> say("cam 3 4.5 4.2 -21 0 1.2 -2"));
        then(8, () -> shot("snow_tail"));
        then(3, () -> {
            theTrain().setThrottle(0);
            theTrain().setEmergencyBrake(true);
            say("cam 0 5.2 1.0 -9.5 1.1 0.3 2");
        });
        then(8, () -> shot("brake"));
        then(50, () -> {
            sim().stop();
            say("cam 0 14 3.6 2 1 2.2 22");
        });
        then(40, () -> {
            float l = theTrain().value("0/headlight_level", -1);
            check(l > 0.15F && l < 0.4F, "the headlights run on the battery, level " + l);
            say("shot headlights_weak");
        });
        double end = RailRoute.get("main").length();
        then(3, () -> {
            Environment.get(level).setLook(level, Look.empty(), "", 1);
            LastTrain.LOG.info("SCENARIO info: the line is {} long", end);
        });
        if (end > 7600) {
            for (Object[] n : new Object[][] {{"morning", 6530.0}, {"pass", 6780.0}, {"lake", 7090.0}, {"haven", 7560.0}}) {
                String name = (String) n[0];
                double s0 = (double) n[1];
                then(1, () -> goTo(track(s0, 0, 9)));
                then(4, () -> {
                    site(s0, name.equals("haven"));
                    theTrain().relocate(s0);
                    if (name.equals("haven")) {
                        say("haven %.1f", s0);
                    }
                    look(track(s0 + 26, 9.5, 3.6), track(s0 - 8, 0, 4));
                });
                then(80, () -> shot("ch8_" + name + "_1"));
                then(3, () -> look(track(s0 - 58, -9.5, 8), track(s0 + 12, name.equals("haven") ? 12 : 0, 6)));
                then(8, () -> shot("ch8_" + name + "_2"));
            }
            then(3, () -> Environment.get(level).setScenery("haven_lighthouse", true));
            for (int i = 1; i <= 4; i++) {
                int k = i;
                then(24, () -> shot("lighthouse_" + k));
            }
        }
        collapse("clear_blocker;boulders");
    }

    /** The running, braking train and the sunrise, in a few seconds. */
    private static void glance() {
        then(1, () -> {
            goTo(track(2290, 0, 9));
            site(2290, true);
            theTrain().relocate(2262);
            say("cam 0 9 5.5 13 -1 4 -2");
        });
        then(60, () -> {
            sim().setFuel(1);
            theTrain().setThrottle(1);
            sim().grantBoost(9);
            sim().boost();
        });
        then(60, () -> shot("exhaust"));
        then(3, () -> say("cam 0 14 3.6 2 1 2.2 22"));
        then(6, () -> shot("headlights_side"));
        then(3, () -> {
            theTrain().setThrottle(0);
            theTrain().setEmergencyBrake(true);
            say("cam 0 5.2 1.0 -9.5 1.1 0.3 2");
        });
        then(8, () -> shot("brake"));
        then(3, () -> {
            goTo(track(6430, 0, 9));
            site(6430, false);
            theTrain().relocate(6430);
            look(track(6378, -9.5, 7.2), track(6442, 0, 6));
        });
        then(100, () -> shot("sunrise"));
    }

    /** Something to bring down, within the bounds of the real zone. */
    private static void structure(String pattern, AABB t) {
        RandomSource r = RandomSource.create(5);
        double from = pattern.equals("ribs") ? 6010 : t.minX;
        double to = pattern.equals("ribs") ? 6110 : t.maxX;
        for (double s = from - 4; s < to + 4; s += 0.5) {
            double y0 = Math.floor(RailRoute.get("main").position(s).y);
            int is = Mth.floor(s);
            for (double side = -14; side <= 14; side += 0.5) {
                double a = Math.abs(side);
                boolean bed = a <= 4.5;
                switch (pattern) {
                    case "span" -> {
                        if (bed || a <= 6 && is % 6 == 0) {
                            put(s, side, y0 - 1, (a <= 3 ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState());
                            put(s, side, y0 - 2, Blocks.STONE_BRICKS.defaultBlockState());
                        }
                        if (a >= 5 && a <= 6) {
                            put(s, side, y0 - 3 - Math.abs(is % 10 - 5), Blocks.DARK_OAK_PLANKS.defaultBlockState());
                            put(s, side, y0 - 9, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                        }
                    }
                    case "ribs" -> {
                        if (a <= 6) {
                            put(s, side, y0 - 1, Blocks.ANDESITE.defaultBlockState());
                            for (int y = 9; y < 13; y++) {
                                put(s, side, y0 + y, (r.nextInt(3) == 0 ? Blocks.TUFF : Blocks.STONE).defaultBlockState());
                            }
                            if (a >= 5.5) {
                                for (int y = 0; y < 9; y++) {
                                    put(s, side, y0 + y, Blocks.STONE.defaultBlockState());
                                }
                            }
                        }
                    }
                    default -> {
                        if (a <= 14) {
                            // Blocks that stay where they are: loose gravel over the open ground would fall by itself.
                            put(s, side, y0 - 1, (bed ? Blocks.ANDESITE : Blocks.COARSE_DIRT).defaultBlockState());
                        }
                        if (pattern.equals("facade") && side >= -14 && side <= -8) {
                            for (int y = 0; y < 36; y++) {
                                boolean window = side >= -8.5 && y % 4 > 1 && is % 4 > 1;
                                if (side >= -8.5 || y % 4 == 0) {
                                    put(s, side, y0 + y, (window ? Blocks.LIGHT_GRAY_STAINED_GLASS : r.nextInt(5) == 0 ? Blocks.ANDESITE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState());
                                }
                            }
                        } else if (pattern.equals("arches") && a >= 7 && is % 14 < 4) {
                            for (int y = 0; y < 18; y++) {
                                put(s, side, y0 + y, Blocks.BRICKS.defaultBlockState());
                            }
                        } else if (pattern.equals("arches") && a >= 7) {
                            for (int y = 15; y < 19; y++) {
                                put(s, side, y0 + y, Blocks.BRICKS.defaultBlockState());
                            }
                        } else if (pattern.equals("boulders") && a >= 7) {
                            for (int y = 0; y < 5 + (a - 7) * 2.4; y++) {
                                put(s, side, y0 + y, (r.nextInt(4) == 0 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState());
                            }
                        } else if (pattern.equals("clear_blocker") && a <= 4.5 && Math.abs(s - 3680) < 4) {
                            for (int y = 0; y < 7 - Math.abs(s - 3680) * 0.7 - a * 0.5; y++) {
                                put(s, side, y0 + y, (r.nextInt(3) == 0 ? Blocks.COBBLESTONE : r.nextInt(3) == 0 ? Blocks.TUFF : Blocks.STONE).defaultBlockState());
                            }
                        } else if (pattern.equals("tremor") && a >= 9 && a <= 11) {
                            for (int y = 0; y < 15; y++) {
                                put(s, side, y0 + y, (y % 5 == 4 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ everything at once

    private static void perf() {
        double s0 = 3800;
        then(1, () -> {
            goTo(track(s0, 0, 9));
            site(s0, true);
            newTrain(s0 - 4);
        });
        then(8, () -> {
            TrainSystems.get(level).install("1/mount_booster", null);
            sim().breakPart(TrainSim.MANIFOLD);
            theTrain().setThrottle(1); // the engine works against the brakes
            theTrain().setBrake(1);
            say("scenery %.1f", s0);
            look(track(s0 + 20, 13, 5), track(s0 - 12, 0, 3));
        });
        then(90, () -> say("warmup"));
        for (String preset : new String[] {"OFF", "PERFORMANCE", "CINEMATIC", "ULTRA"}) {
            then(2, () -> {
                say("clear");
                say("preset %s", preset);
            });
            // Fill the pool, then measure while everything repeats.
            for (int i = 0; i < 9; i++) {
                int round = i;
                then(i == 0 ? 6 : 20, () -> {
                    if (!sim().boosting()) {
                        sim().setTemperature(0.8);
                        sim().grantBoost(1);
                        sim().boost();
                    }
                    if (!preset.equals("OFF")) {
                        everything(s0, round);
                    }
                    if (round == 3) {
                        say("perf start %s", preset);
                    }
                });
            }
            then(18, () -> {
                say("perf stop %s", preset);
                say("shot perf_%s", preset);
            });
        }
        then(10, () -> say("perf report"));
    }

    private static void everything(double s0, int round) throws Exception {
        List<String> ids = new ArrayList<>(FxCatalog.ids());
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id.equals("fx.screen_flash") || id.equals("fx.camera_shake") || (id.equals("fx.fire") || id.equals("fx.flare_smoke")) && round > 0) {
                continue;
            }
            Vec3 at = track(s0 + 8 - i * 2.2, 5.5 + i % 3 * 2.2, 0.4);
            Fx.play(level, id, FxTarget.world(at, new Vec3(0, 1, 0)), tag(id.equals("fx.fire") ? "{duration:260}" : id.equals("fx.electrical_arc") ? "{duration:20,to_y:2d}" : ""));
        }
    }
}
