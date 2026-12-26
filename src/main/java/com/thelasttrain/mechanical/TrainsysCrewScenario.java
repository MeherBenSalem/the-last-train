package com.thelasttrain.mechanical;

import static com.thelasttrain.mechanical.ScenarioKit.asks;
import static com.thelasttrain.mechanical.ScenarioKit.bot;
import static com.thelasttrain.mechanical.ScenarioKit.check;
import static com.thelasttrain.mechanical.ScenarioKit.hold;
import static com.thelasttrain.mechanical.ScenarioKit.level;
import static com.thelasttrain.mechanical.ScenarioKit.mission;
import static com.thelasttrain.mechanical.ScenarioKit.player;
import static com.thelasttrain.mechanical.ScenarioKit.sim;
import static com.thelasttrain.mechanical.ScenarioKit.stand;
import static com.thelasttrain.mechanical.ScenarioKit.standAt;
import static com.thelasttrain.mechanical.ScenarioKit.status;
import static com.thelasttrain.mechanical.ScenarioKit.systems;
import static com.thelasttrain.mechanical.ScenarioKit.train;
import static com.thelasttrain.mechanical.ScenarioKit.use;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.mechanical.ScenarioKit.Lane;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A short start-up check; four players on one machine; and then the same world after a restart:
 * <pre>
 * python tools/play_test.py trainsys_start --roles crew
 * python tools/play_test.py trainsys_line --roles crew,crew --latency 120 --timeout 700 --world run/test/trainsys_start/server/world
 * python tools/play_test.py trainsys_crew --roles crew,crew,crew,crew --latency 120
 * python tools/play_test.py trainsys_restart --roles crew --latency 120 --world run/test/trainsys_crew/server/world
 * </pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class TrainsysCrewScenario {
    private static final String NAME = System.getProperty("lasttrain.scenario", "");
    private static final boolean CREW = NAME.equals("trainsys_crew");
    private static final boolean RESTART = NAME.equals("trainsys_restart");
    private static final boolean START = NAME.equals("trainsys_start");
    private static final boolean LINE = NAME.equals("trainsys_line");
    private static final String A = "Bot1";
    private static final String B = "Bot2";
    private static final String C = "Bot3";
    private static final String D = "Bot4";

    private static final List<Lane> LANES = new ArrayList<>();
    private static final List<String> INSTALLED = new ArrayList<>();
    private static int clock = -1;
    private static boolean over;
    private static int kitsWelded;
    private static int boiledAt;
    private static int brokenAt;
    private static double slowest;
    private static float coolingShown;
    private static boolean steppedBack;
    private static Vec3 spot;
    private static boolean pairDone;
    private static boolean leaverDone;
    private static CompoundTag expected;

    private TrainsysCrewScenario() {}

    @SubscribeEvent
    static void installed(LastTrainEvent.UpgradeInstalled event) {
        INSTALLED.add(event.mount);
        if (event.player != null) {
            kitsWelded++;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!CREW && !RESTART && !START && !LINE || over) {
            return;
        }
        MinecraftServer server = event.getServer();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (LINE) {
            watchEmpty(players.isEmpty());
            watchRiders(players);
        }
        if (clock < 0) {
            if (players.size() < (CREW ? 4 : LINE ? 2 : 1) || players.stream().anyMatch(p -> p.tickCount < 40)) {
                return;
            }
            clock = 0;
            if (CREW) {
                crew(server, players);
            } else if (LINE) {
                line(players);
            } else if (START) {
                startUp(server, players.getFirst());
            } else {
                restarted(players.getFirst());
            }
        }
        clock++;
        float cooling = train.value(Upgrades.COOLING);
        steppedBack |= pairWelding() && cooling < coolingShown;
        coolingShown = cooling;
        boolean busy = false;
        for (Lane lane : LANES) {
            busy |= lane.tick();
        }
        if (!busy) {
            over = true;
            server.halt(false);
        }
    }

    /** Only now, because play_test.py stops the server soon after this line and the next run needs the saved world. */
    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        if (over) {
            LastTrain.LOG.info("SCENARIO {} after {} ticks, {} failures", ScenarioKit.failures == 0 ? "finished" : "failed", clock, ScenarioKit.failures);
        }
    }

    private static Lane lane(String name) {
        Lane l = new Lane(name);
        LANES.add(l);
        return l;
    }

    private static Lane await(Lane l, String what, BooleanSupplier until) {
        return l.step("", () -> {}, until, 5000);
    }

    private static Item wrench() {
        return BuiltInRegistries.ITEM.get(LastTrain.id("heavy_wrench"));
    }

    private static boolean pairWelding() {
        return welders > 0;
    }

    private static int welders;

    // ------------------------------------------------------------------ one player, half a minute

    /** From a dead train to a moving one, all by hand. */
    private static void startUp(MinecraftServer server, ServerPlayer p) {
        ScenarioKit.use(server.overworld(), TrainManager.get(server.overworld()).create("main", 90));
        systems.newTrain();
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(true);
        stand(A, 0, 0.4, 1.3, 5.3);
        Lane l = lane("driver").pause(12);
        use(l, A, "battery fitted", "0/battery_slot", TrainItems.HEAVY_BATTERY, () -> sim.hasBattery(), 80);
        use(l, A, "canister poured", "0/fuel_port", TrainItems.FUEL_CANISTER, () -> sim.fuel() > 0.3, 70);
        use(l, A, "engine started", "0/ignition", null, () -> sim.running(), 40)
            .step("full headlights", () -> {}, () -> train.value("0/headlight_level") == 1, 20);
        use(l, A, "engine stopped", "0/ignition", null, () -> !sim.running(), 40)
            .step("headlights on the weak reserve", () -> {}, () -> train.value("0/headlights") == 1 && train.value("0/headlight_level") > 0.2 && train.value("0/headlight_level") <= 0.35, 40);
        use(l, A, "engine started again", "0/ignition", null, () -> sim.running(), 40);
        use(l, A, "throttle", "0/throttle", null, () -> sim.throttle() == 0.25, 2);
        use(l, A, "brake pulled", "0/brake", null, () -> sim.brake() == 1, 2);
        use(l, A, "brake released", "0/brake", null, () -> sim.brake() == 0, 2)
            .step("the train moves", () -> {}, () -> train.speedMetresPerSecond() > 1, 200); // a quarter of 0.55 m/s2 takes 7 s
        use(l, A, "door opened", "2/door_left", null, () -> train.isOpen(2, "door_left"), 2);
        use(l, A, "door closed", "2/door_left", null, () -> !train.isOpen(2, "door_left"), 2);
        l.run(() -> check(train.speedMetresPerSecond() > 1, "still moving", status()));
    }

    // ------------------------------------------------------------------ two players: an empty server, the wrench, the new end of the line

    private static int empty;
    private static double emptyAt;
    private static double drift;

    /** The world of this run was saved by another server while the train was moving. */
    private static void savedMoving(MinecraftServer server) throws IOException {
        CompoundTag saved = NbtIo.readCompressed(server.getWorldPath(LevelResource.ROOT).resolve("data/lasttrain_train.dat"), NbtAccounter.unlimitedHeap())
            .getCompound("data").getCompound("train");
        Train t = TrainManager.get(server.overworld()).train();
        ScenarioKit.use(server.overworld(), t);
        check(saved.getDouble("speed") > 0, "the train was saved while moving", saved.getDouble("speed") * 20 + " m/s at s " + saved.getDouble("s"));
        CompoundTag now = t.save();
        for (String key : List.of("s", "throttle", "brake", "open", "caps", "values")) {
            check(saved.get(key).equals(now.get(key)), "a new server has the same " + key, key.equals("values") ? now.getCompound(key).size() + " values" : now.get(key));
        }
        check(sim.hasBattery() && sim.running(), "and the same machine", status());
        emptyAt = saved.getDouble("s");
        empty = 1;
    }

    /** Measures how far the train gets while nobody is on the server. */
    private static void watchEmpty(boolean nobody) {
        if (nobody) {
            if (empty++ == 0) {
                emptyAt = train.s();
            }
            drift = train.s() - emptyAt;
        } else if (empty > 0) {
            check(empty > 40 && drift < 1, "the train stood still while nobody was on the server", empty + " ticks, moved " + drift + " blocks");
            empty = 0;
        }
    }

    private static int lost;
    private static double fastest;

    /** Counts the ticks in which a player who has settled in is not on the train. */
    private static void watchRiders(List<ServerPlayer> players) {
        fastest = Math.max(fastest, train.speedMetresPerSecond());
        for (ServerPlayer p : players) {
            if (p.tickCount > 40 && TrainPhysics.ride(p).carriage < 0) {
                lost++;
            }
        }
    }

    /** As the chapters do it; by position as long as the anchor is not in the exported map. */
    private static void holdAt(String anchor, double s) {
        if (Anchors.exists(anchor)) {
            check(Anchors.get(anchor).s() == s, anchor + " is where the plan puts it", Anchors.get(anchor).s());
            action("hold_train", "{\"anchor\":\"" + anchor + "\"}");
        } else {
            LastTrain.LOG.info("SCENARIO note: {} is not exported yet, held at {}", anchor, s);
            train.setBarrier(anchor, s);
        }
    }

    private static void release(String anchor) {
        action("release_train", "{\"anchor\":\"" + anchor + "\"}");
    }

    /** Chapter 8 for the machine: from the overlook over the pass to the last station, with a wrecked engine and two lost connections on the way. */
    private static void line(List<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
        }
        check(BuiltInRegistries.ITEM.containsKey(LastTrain.id("heavy_wrench")), "the wrench of the combat team exists", wrench());
        check(train.route().length() > 7699, "the line is long enough", train.route().length());
        Lane watch = lane("engine");
        Lane a = lane("driver");
        Lane b = lane("mate");
        boolean[] hot = {false};
        boolean[] free = {false};

        // The end of chapter 7 with an almost empty tank, then the start of ch08.json.
        a.run(() -> {
            mission("{\"type\":\"install\",\"part\":\"engine\"}");
            mission("{\"type\":\"install\",\"part\":\"booster\"}");
            mission("{\"type\":\"set_controls\",\"throttle\":1}");
            mission("{\"type\":\"set_speed_cap\",\"value\":6,\"source\":\"sunrise\"}");
            holdAt("sunrise.final_stop", 6470);
            holdAt("haven.stop", 7560);
            holdAt("haven.final_stop", 7670);
            train.relocate(6440);
            stand(A, 0, 0.4, 1.3, 5.3);
            stand(B, 1, 1.25, 1.3, 1);
        }).pause(20).run(() -> lost = 0)
            .step("held at the overlook", () -> {}, () -> train.s() > 6469.9 && train.speedMetresPerSecond() == 0, 500).run(() -> mission("{\"type\":\"set_fuel\",\"value\":0.05}"));
        use(a, A, "engine switched off at the overlook", "0/ignition", null, () -> !sim.running(), 40);
        use(a, A, "ignition with 5 % fuel", "0/ignition", null, () -> a.since >= 32, 30).run(() -> {
            check(!sim.running(), "only coughs", status());
            release("sunrise.final_stop");
            mission("{\"type\":\"clear_speed_cap\",\"source\":\"sunrise\"}");
            mission("{\"type\":\"refuel\",\"value\":0.3}");
        });
        use(a, A, "engine started for chapter 8", "0/ignition", null, () -> sim.running(), 40)
            .step("beyond the old end of the line at full speed", () -> {}, () -> train.s() > 6530 && train.speedMetresPerSecond() > 9.5, 500);

        // Both lose their connection on the moving train.
        int[] seat = new int[2];
        a.run(() -> {
            seat[0] = TrainPhysics.ride(player(A)).carriage;
            seat[1] = TrainPhysics.ride(player(B)).carriage;
            bot(A, "leave 60");
            bot(B, "leave 60");
        }).step("both players are gone", () -> {}, () -> player(A) == null && player(B) == null, 100)
            .step("both are back", () -> {}, () -> player(A) != null && player(B) != null && player(A).tickCount > 40 && player(B).tickCount > 40, 2400)
            .run(() -> check(TrainPhysics.ride(player(A)).carriage == seat[0] && TrainPhysics.ride(player(B)).carriage == seat[1], "in the same carriages", seat[0] + " and " + seat[1]))
            .step("the train drives on with them", () -> {}, () -> train.speedMetresPerSecond() > 9.5, 400)
            .run(() -> hot[0] = true);

        await(watch, "", () -> hot[0]);
        overheat(watch);
        await(b, "", () -> boiledAt > 0);
        b.run(() -> mission("{\"type\":\"damage_part\",\"part\":\"1/window_l1\"}")).pause(4).run(() -> check(train.isOpen(1, "window_l1"), "a window breaks", sim.faults()));
        use(b, B, "window boarded up with the wrench", "1/window_l1", wrench(), () -> asks("1/window_l1", "repaired") && !train.isOpen(1, "window_l1"), 90);
        weld(b, B, Upgrades.ARMOR);
        weld(b, B, Upgrades.ROOF_CAGE);
        b.run(() -> free[0] = true);
        await(a, "", () -> brokenAt > 0);
        a.run(() -> check(train.speedMetresPerSecond() < 6.1, "a broken engine is slow", status()));
        use(a, A, "engine panel repaired with the wrench", TrainSim.ENGINE, wrench(), () -> asks(TrainSim.ENGINE, "repaired") && train.value("0/engine_panel/fault") == 0, 110)
            .run(() -> check(player(A).getMainHandItem().is(wrench()), "the wrench is not used up", player(A).getMainHandItem()));
        use(a, A, "coolant", "0/coolant_port", TrainItems.COOLANT_CANISTER, () -> !sim.overheated(), 70)
            .step("full speed again", () -> {}, () -> train.speedMetresPerSecond() > 9.5, 300);
        await(a, "", () -> free[0]);

        // The two stops of chapter 8 and the buffer.
        a.step("stops by itself in front of the gate", () -> {}, () -> train.s() > 7559.9 && train.speedMetresPerSecond() == 0, 2600)
            .run(() -> check(train.s() <= 7560 && sim.fuel() > 0.05, "at 7560, with fuel left", train.s() + ", " + status())).pause(20)
            .run(() -> {
                release("haven.stop");
                mission("{\"type\":\"set_speed_cap\",\"value\":5,\"source\":\"haven\"}");
                fastest = 0;
            })
            .step("rolls into the last station", () -> {}, () -> train.s() > 7669.9 && train.speedMetresPerSecond() == 0, 900)
            .run(() -> check(train.s() <= 7670 && fastest < 5.05, "at 7670, never faster than 5 m/s", train.s() + ", fastest " + fastest))
            .run(() -> check(lost == 0 && TrainPhysics.ride(player(A)).carriage >= 0 && TrainPhysics.ride(player(B)).carriage >= 0, "nobody fell off on the whole line", lost + " ticks"))
            .run(() -> release("haven.final_stop"))
            .step("without that hold it stops before the end of the track", () -> {}, () -> train.s() > train.route().length() - 5 && train.speedMetresPerSecond() == 0, 500)
            .run(() -> LastTrain.LOG.info("SCENARIO note: the line is {} blocks long, the train stands at {}", train.route().length(), train.s()));
    }

    private static void action(String name, String json) {
        ActionRegistry.run(name, new MissionContext(level, 1, "test"), JsonParser.parseString(json).getAsJsonObject());
    }

    // ------------------------------------------------------------------ four players

    private static void crew(MinecraftServer server, List<ServerPlayer> players) {
        ScenarioKit.use(server.overworld(), TrainManager.get(server.overworld()).create("main", 90));
        systems.newTrain();
        for (ServerPlayer p : players) {
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
        }
        int i = 0;
        for (String who : List.of(A, B, C, D)) {
            stand(who, i++, 1.25, 1.3, 1);
        }
        check(BuiltInRegistries.ITEM.containsKey(LastTrain.id("heavy_wrench")), "the wrench of the combat team exists", wrench());
        Lane a = lane("driver");
        Lane b = lane("second");
        Lane c = lane("leaver");
        Lane d = lane("fourth");
        Lane watch = lane("engine");

        overheat(watch);

        // Eight kits by hand; the ninth, the cooling unit, by two players at once.
        await(a, "", () -> boiledAt > 0);
        weld(a, A, Upgrades.FLOODLIGHTS);
        weld(a, A, Upgrades.PLOW);
        weld(b, B, Upgrades.ARMOR);
        weld(b, B, Upgrades.WINDOWS);
        weld(d, D, Upgrades.STORAGE);
        weld(d, D, Upgrades.FUEL_TANK);
        weld(c, C, Upgrades.ROOF_CAGE);
        leaveWhileWelding(c);
        boolean[] free = {false};
        d.run(() -> free[0] = true);
        await(b, "", () -> free[0]);
        together(b);

        await(a, "", () -> brokenAt > 0);
        use(a, A, "engine panel repaired with the wrench", TrainSim.ENGINE, wrench(), () -> asks(TrainSim.ENGINE, "repaired"), 110)
            .run(() -> check(player(A).getMainHandItem().is(wrench()), "the wrench is not used up", player(A).getMainHandItem()));
        use(a, A, "coolant", "0/coolant_port", TrainItems.COOLANT_CANISTER, () -> !sim.overheated(), 70);
        await(a, "", () -> pairDone && leaverDone);
        torqueFloor(a);
        reserve(a);
        leaveBehind(a);
    }

    /** Boosting a hot engine boils it; driving on regardless breaks it after half a minute. */
    private static void overheat(Lane watch) {
        watch.pause(10).run(() -> {
            mission("{\"type\":\"install\",\"part\":\"0/battery_slot\"}");
            mission("{\"type\":\"install\",\"part\":\"engine\"}");
            mission("{\"type\":\"install\",\"part\":\"booster\"}");
            mission("{\"type\":\"set_fuel\",\"value\":0.9}");
            mission("{\"type\":\"ignition\",\"value\":1}");
            mission("{\"type\":\"set_controls\",\"throttle\":1}");
        }).pause(30).run(() -> mission("{\"type\":\"set_heat\",\"value\":0.95}"));
        use(watch, A, "boost at 95 % heat", "0/boost", null, () -> sim.boosting(), 3)
            .step("one boost too many boils the engine", () -> {}, () -> sim.overheated(), 200)
            .run(() -> {
                boiledAt = clock;
                check(!sim.boosting(), "and cuts the boost", status());
            })
            .step("ignored, the boiling engine breaks", () -> {}, () -> sim.isBroken(TrainSim.ENGINE), 680)
            .run(() -> {
                brokenAt = clock;
                check(brokenAt - boiledAt >= 595 && brokenAt - boiledAt <= 615, "after 30 s", (brokenAt - boiledAt) + " ticks");
                check(train.value("0/engine_panel/fault") == 1, "the crew sees it", train.value("0/engine_panel/fault"));
            });
    }

    private static void weld(Lane l, String who, String mount) {
        use(l, who, Upgrades.name(mount) + " welded on by hand", mount, TrainItems.UPGRADE_KITS.get(mount), () -> sim.hasUpgrade(mount), 140)
            .run(() -> check(player(who).getMainHandItem().isEmpty() && train.value(mount) == 1, Upgrades.name(mount) + " kit used up", train.value(mount)));
    }

    private static void leaveWhileWelding(Lane l) {
        String mount = Upgrades.TURRET;
        l.run(() -> {
            hold(C, TrainItems.UPGRADE_KITS.get(mount));
            standAt(C, mount);
        }).pause(12).step("half of the turret welded", () -> bot(C, "use " + mount + " 140"), () -> train.value(mount) > 0.45, 90)
            .run(() -> {
                spot = TrainPhysics.localPosition(player(C));
                bot(C, "leave 30");
            })
            .step("the welder leaves", () -> {}, () -> player(C) == null, 60)
            .step("the unfinished weld falls off", () -> {}, () -> train.value(mount) == 0, 60)
            .run(() -> check(asks(mount, "missing") && !INSTALLED.contains(mount), "nothing was installed", INSTALLED))
            .step("the welder is back", () -> {}, () -> player(C) != null && player(C).tickCount > 40, 600)
            .run(() -> {
                Vec3 l1 = TrainPhysics.localPosition(player(C));
                check(TrainPhysics.ride(player(C)).carriage == 3 && l1 != null && l1.distanceTo(spot) < 0.6, "in the same place on the moving train", spot + " and " + l1);
                check(player(C).getMainHandItem().is(TrainItems.UPGRADE_KITS.get(mount).get()), "with the kit still in hand", player(C).getMainHandItem());
            })
            .step("and finishes the turret", () -> bot(C, "use " + mount + " 140"), () -> sim.hasUpgrade(mount), 170).run(() -> bot(C, "stop"))
            .run(() -> {
                check(Collections.frequency(INSTALLED, mount) == 1, "installed once", INSTALLED);
                leaverDone = true;
            });
    }

    /** Both players start on the same tick. */
    private static Lane pair(Lane l, String part, ItemLike with, String second, int ticks) {
        return l.run(() -> {
            for (String who : List.of(B, second)) {
                hold(who, with);
                standAt(who, part);
            }
            Vec3 at = TrainPhysics.localPosition(player(second));
            stand(second, TrainPhysics.ride(player(second)).carriage, at.x, at.y, at.z - 0.7);
        }).pause(12).run(() -> {
            bot(B, "use " + part + " " + ticks);
            bot(second, "use " + part + " " + ticks);
        });
    }

    private static Lane let(Lane l, String second) {
        return l.run(() -> {
            bot(B, "stop");
            bot(second, "stop");
        }).pause(4);
    }

    private static int left(ItemLike item) {
        return (player(B).getMainHandItem().is(item.asItem()) ? 1 : 0) + (player(D).getMainHandItem().is(item.asItem()) ? 1 : 0);
    }

    private static void together(Lane l) {
        ItemLike kit = TrainItems.UPGRADE_KITS.get(Upgrades.COOLING);
        pair(l, Upgrades.COOLING, kit, D, 140).run(() -> welders = 2)
            .step("cooling welded on by two at once", () -> {}, () -> sim.hasUpgrade(Upgrades.COOLING), 160).pause(10)
            .run(() -> {
                welders = 0;
                check(Collections.frequency(INSTALLED, Upgrades.COOLING) == 1 && left(kit) == 1, "installed once, one kit left", INSTALLED + ", kits " + left(kit));
                check(!steppedBack, "progress never jumped back", coolingShown);
            });
        let(l, D);
        pair(l, "2/door_left", null, D, 3).step("two open the same door at once", () -> {}, () -> train.isOpen(2, "door_left"), 20).pause(16)
            .run(() -> check(train.isOpen(2, "door_left"), "and it stays open", train.isOpen(2, "door_left")));
        let(l, D);
        pair(l, "2/door_left", null, D, 3).step("two close it at once", () -> {}, () -> !train.isOpen(2, "door_left"), 20).pause(16)
            .run(() -> check(!train.isOpen(2, "door_left"), "and it stays closed", train.isOpen(2, "door_left")));
        let(l, D);
        double[] before = {0};
        l.run(() -> {
            mission("{\"type\":\"set_fuel\",\"value\":0.3}");
            before[0] = sim.fuel();
        });
        pair(l, "0/fuel_port", TrainItems.FUEL_CANISTER, D, 70).step("two pour fuel at once", () -> {}, () -> left(TrainItems.FUEL_CANISTER) == 0, 90)
            .run(() -> check(Math.abs(sim.fuel() - before[0] - 60 / sim.capacity()) < 0.03, "two canisters used, two in the tank", before[0] + " to " + sim.fuel()));
        let(l, D);
        l.run(() -> mission("{\"type\":\"damage_part\",\"part\":\"1/window_l1\"}")).pause(4)
            .run(() -> check(train.isOpen(1, "window_l1"), "a window breaks", sim.faults()));
        use(l, B, "window boarded up with the wrench", "1/window_l1", wrench(), () -> asks("1/window_l1", "repaired") && !train.isOpen(1, "window_l1"), 90)
            .run(() -> pairDone = true);
    }

    private static void torqueFloor(Lane l) {
        l.run(() -> mission("{\"type\":\"torque_floor\",\"value\":3.5}"));
        use(l, A, "brake pulled against the torque floor", "0/brake", null, () -> sim.brake() == 1, 3);
        use(l, A, "engine switched off by hand", "0/ignition", null, () -> !sim.running(), 40)
            .run(() -> slowest = 99)
            .step("", () -> {}, () -> {
                slowest = Math.min(slowest, train.speedMetresPerSecond());
                return l.since >= 120;
            }, 130)
            .run(() -> check(slowest >= 3.4 && train.speedMetresPerSecond() < 4, "neither gets the train below 3.5 m/s", "slowest " + slowest + ", " + status()))
            .step("without the floor it stops", () -> mission("{\"type\":\"torque_floor\",\"value\":0}"), () -> train.speedMetresPerSecond() == 0, 120);
    }

    private static void reserve(Lane l) {
        l.run(() -> {
            sim.tuning().fuel.reserveAfter = 10; // five minutes in the shipped game
            mission("{\"type\":\"set_fuel\",\"value\":0}");
        });
        use(l, A, "ignition with an empty tank", "0/ignition", null, () -> l.since >= 32, 30).run(() -> check(!sim.running(), "only coughs", status()))
            .step("the reserve opens", () -> {}, () -> sim.fuel() > 0.17, 220);
        use(l, A, "brake released", "0/brake", null, () -> sim.brake() == 0, 3);
        pair(l, "0/ignition", null, A, 34).step("two turn the key at once", () -> {}, () -> sim.running(), 50).pause(16)
            .run(() -> check(sim.running(), "and the engine keeps running", status()));
        let(l, A);
    }

    /** A train with a bit of everything, for the restart. */
    private static void leaveBehind(Lane l) {
        use(l, B, "rear gate opened", "3/rear_gate", null, () -> train.isOpen(3, "rear_gate"), 3);
        use(l, D, "side door opened", "1/door_left", null, () -> train.isOpen(1, "door_left"), 3);
        l.run(() -> {
            hold(A, TrainItems.SPARE_FUSE);
            standAt(A, TrainSim.FUSE);
            mission("{\"type\":\"set_fuel\",\"value\":0.47}");
            mission("{\"type\":\"blow_fuse\"}");
            mission("{\"type\":\"damage_part\",\"part\":\"3/window_r1\"}");
            mission("{\"type\":\"damage_part\",\"part\":\"2/hull\",\"value\":0.6}");
            mission("{\"type\":\"set_controls\",\"throttle\":1}");
        }).step("moving with a blown fuse", () -> {}, () -> train.speedMetresPerSecond() > 3.4, 200)
            .run(() -> check(kitsWelded == 9, "nine kits welded on by hand", INSTALLED));
    }

    // ------------------------------------------------------------------ the restart

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("trainsys_expected.nbt");
    }

    /** The last moment before the world is saved. */
    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) throws IOException {
        if (!CREW || train == null) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.put("train", train.save());
        tag.putString("machine", sim.save().toString());
        ServerPlayer p = player(A);
        Vec3 l = p == null ? null : TrainPhysics.localPosition(p);
        if (l != null) {
            tag.putInt("carriage", TrainPhysics.ride(p).carriage);
            tag.putDouble("x", l.x);
            tag.putDouble("z", l.z);
        }
        NbtIo.writeCompressed(tag, file(event.getServer()));
        LastTrain.LOG.info("SCENARIO saved at s {} with {}", train.s(), status());
    }

    /** Before the first tick of the new server. */
    @SubscribeEvent
    static void started(ServerStartedEvent event) throws IOException {
        if (LINE) {
            savedMoving(event.getServer());
        }
        if (!RESTART) {
            return;
        }
        expected = NbtIo.readCompressed(file(event.getServer()), NbtAccounter.unlimitedHeap());
        Train t = TrainManager.get(event.getServer().overworld()).train();
        check(t != null, "the train is there", t);
        ScenarioKit.use(event.getServer().overworld(), t);
        CompoundTag then = expected.getCompound("train");
        CompoundTag now = t.save();
        for (String key : then.getAllKeys()) {
            check(then.get(key).equals(now.get(key)), "after the restart the same " + key, key.equals("values") ? now.getCompound(key).size() + " values" : now.get(key));
        }
        check(JsonParser.parseString(expected.getString("machine")).equals(sim.save()), "after the restart the same machine", status());
    }

    private static void restarted(ServerPlayer p) {
        double was = expected.getCompound("train").getDouble("s");
        double fuel = JsonParser.parseString(expected.getString("machine")).getAsJsonObject().get("litres").getAsDouble();
        LastTrain.LOG.info("SCENARIO note: the train drove {} blocks between the start of the server and the first player's 40th tick", train.s() - was);
        check(fuel - sim.litres() < 0.4, "no fuel was burnt while nobody was there", fuel + " to " + sim.litres());
        Vec3 l = TrainPhysics.localPosition(p);
        check(l != null && TrainPhysics.ride(p).carriage == expected.getInt("carriage") && Math.hypot(l.x - expected.getDouble("x"), l.z - expected.getDouble("z")) < 0.6,
            "the player is where they were", l);
        check(p.getMainHandItem().is(TrainItems.SPARE_FUSE.get()), "with the fuse in hand", p.getMainHandItem());
        Lane lane = lane("driver");
        lane.step("fuse replaced after the restart", () -> bot(A, "use 1/fuse_box 90"), () -> asks(TrainSim.FUSE, "repaired"), 110).run(() -> bot(A, "stop"))
            .step("and the train speeds up", () -> {}, () -> train.speedMetresPerSecond() > 4.5, 80);
        use(lane, A, "rear gate closed", "3/rear_gate", null, () -> !train.isOpen(3, "rear_gate"), 3);
        lane.run(() -> check(asks("3/window_r1", "broken") && Math.abs(train.value("2/hull") - sim.hull(2)) < 0.01, "the other damage is still there", sim.faults()));
    }
}
