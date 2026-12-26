package com.thelasttrain.mechanical;

import static com.thelasttrain.mechanical.ScenarioKit.asks;
import static com.thelasttrain.mechanical.ScenarioKit.bot;
import static com.thelasttrain.mechanical.ScenarioKit.check;
import static com.thelasttrain.mechanical.ScenarioKit.failures;
import static com.thelasttrain.mechanical.ScenarioKit.hold;
import static com.thelasttrain.mechanical.ScenarioKit.level;
import static com.thelasttrain.mechanical.ScenarioKit.mission;
import static com.thelasttrain.mechanical.ScenarioKit.player;
import static com.thelasttrain.mechanical.ScenarioKit.sim;
import static com.thelasttrain.mechanical.ScenarioKit.speed;
import static com.thelasttrain.mechanical.ScenarioKit.stand;
import static com.thelasttrain.mechanical.ScenarioKit.standAt;
import static com.thelasttrain.mechanical.ScenarioKit.status;
import static com.thelasttrain.mechanical.ScenarioKit.systems;
import static com.thelasttrain.mechanical.ScenarioKit.train;
import static com.thelasttrain.mechanical.ScenarioKit.use;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.mechanical.ScenarioKit.Lane;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * In-game test of the machine, enabled with -Dlasttrain.scenario=trainsys. Two real clients work the controls with their use key: the first runs
 * the train, the second photographs the carried items and helps to weld. {@code python tools/play_test.py trainsys --roles driver,photo}
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class TrainsysScenario {
    private static final boolean ON = "trainsys".equals(System.getProperty("lasttrain.scenario"));

    private static final Lane DRIVE = new Lane("driver");
    private static final Lane PHOTO = new Lane("photo");
    private static final List<String> INSTALLED = new ArrayList<>();
    private static final List<Husk> CROWD = new ArrayList<>();
    private static int clock = -1;
    private static final String driver = "Bot1";
    private static final String photo = "Bot2";
    private static double mark;
    private static double top;
    private static CompoundTag saved;
    private static boolean pouring;

    private TrainsysScenario() {}

    @SubscribeEvent
    static void installed(LastTrainEvent.UpgradeInstalled event) {
        if (ON) {
            INSTALLED.add(event.mount);
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < 2 || players.stream().anyMatch(p -> p.tickCount < 60)) {
                return;
            }
            clock = 0;
            setUp(event.getServer().overworld(), players);
        }
        clock++;
        if (pouring) {
            WorkPose.working(player(photo), WorkPose.POUR);
        }
        top = Math.max(top, train.speedMetresPerSecond());
        boolean a = DRIVE.tick();
        boolean b = PHOTO.tick();
        if (!a && !b) {
            LastTrain.LOG.info("SCENARIO {} after {} ticks, {} failures", failures == 0 ? "finished" : "failed", clock, failures);
            event.getServer().halt(false);
        }
    }

    // ------------------------------------------------------------------ the test

    private static void setUp(ServerLevel world, List<ServerPlayer> players) {
        world.setDayTime(6000);
        ScenarioKit.use(world, TrainManager.get(world).create("main", 90));
        systems.newTrain();
        for (ServerPlayer p : players) {
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
        }
        stand(driver, 0, 0.4, 1.3, 5.3);
        stand(photo, 2, 0, 1.3, 1);
        driving();
        photographing();
    }

    private static void driving() {
        Lane d = DRIVE.pause(12);
        d.run(() -> check(TrainManager.get(level).train() == train && systems.active(), "the machine is bound to the train", status()));
        d.step("ignition without a battery", () -> bot(driver, "use 0/ignition 30"), () -> d.since >= 32, 60)
            .run(() -> check(!sim.running() && !sim.hasBattery(), "refuses to start without a battery", status()));
        use(d, driver, "battery fitted", "0/battery_slot", TrainItems.HEAVY_BATTERY, () -> sim.hasBattery(), 80)
            .run(() -> check(player(driver).getMainHandItem().isEmpty() && asks("0/battery_slot", "installed"), "the battery is used up", player(driver).getMainHandItem()));
        use(d, driver, "ignition without fuel", "0/ignition", null, () -> d.since >= 32, 30)
            .run(() -> check(!sim.running(), "coughs without fuel", status()))
            .run(() -> mark = player(driver).getAttributeValue(Attributes.MOVEMENT_SPEED));
        d.run(() -> {
            hold(driver, TrainItems.FUEL_CANISTER);
            standAt(driver, "0/fuel_port");
        }).pause(8).run(() -> {
            double loaded = player(driver).getAttributeValue(Attributes.MOVEMENT_SPEED);
            check(loaded < mark * 0.75, "a canister slows its bearer", mark + " to " + loaded);
        }).step("first canister poured", () -> bot(driver, "use 0/fuel_port 60"), () -> sim.fuel() > 0.3, 80).run(() -> bot(driver, "stop")).pause(3);
        use(d, driver, "second canister poured", "0/fuel_port", TrainItems.FUEL_CANISTER, () -> asks("0/fuel_port", "fueled"), 60);
        use(d, driver, "engine starts", "0/ignition", null, () -> sim.running() && asks("0/ignition", "on"), 40);
        use(d, driver, "throttle by clicks", "0/throttle", null, () -> sim.throttle() == 0.25, 2)
            .run(() -> bot(driver, "scroll 0/throttle 6"))
            .step("throttle by scrolling", () -> top = 0, () -> sim.throttle() == 1 && train.value("0/throttle") == 1, 40).run(() -> bot(driver, "stop"));
        use(d, driver, "horn", "0/horn", null, () -> train.value("0/horn") == 1, 2);
        d.run(() -> check(train.value("0/headlights") == 1, "the headlights came on with the engine", train.value("0/headlights")));
        use(d, driver, "headlights off", "0/headlights", null, () -> train.value("0/headlights") == 0, 2);
        use(d, driver, "headlights on", "0/headlights", null, () -> train.value("0/headlights") == 1, 2);
        use(d, driver, "boost button without a booster", "0/boost", null, () -> d.since > 6, 2)
            .run(() -> check(!sim.boosting(), "does nothing without a booster", sim.boostProblem()));
        // While the train gathers speed: can every control be reached and picked out with the crosshair?
        survey(d, driver, controls());
        d.step("7 m/s with the damaged engine", () -> {}, speed(6.97, 7.01), 160).run(() -> check(top <= 7.01, "and no more", top));

        use(d, driver, "engine upgrade welded on", Upgrades.ENGINE, TrainItems.UPGRADE_KITS.get(Upgrades.ENGINE), () -> sim.hasUpgrade(Upgrades.ENGINE), 125)
            .step("booster welded on by the other player", () -> {}, () -> sim.hasUpgrade(Upgrades.BOOSTER), 160)
            .run(() -> check(INSTALLED.containsAll(List.of(Upgrades.ENGINE, Upgrades.BOOSTER)) && train.value(Upgrades.ENGINE) == 1 && train.value(Upgrades.BOOSTER) == 1
                && player(driver).getMainHandItem().isEmpty(), "events, values and used kits", INSTALLED))
            .step("10 m/s with the engine upgrade", () -> top = 0, speed(9.97, 10.01), 200).run(() -> check(top <= 10.01, "and no more", top));
        use(d, driver, "boost", "0/boost", null, () -> sim.boosting() && train.value("0/boost") > 0, 2)
            .step("13 m/s on boost", () -> {
                top = 0;
                mark = sim.temperature();
            }, speed(12.95, 13.01), 80);

        // Damage and repairs that do not slow the train, while the boost lasts.
        d.run(() -> {
            NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "2/door_left", 1, "test"));
            for (int i = 0; i < 20; i++) {
                NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "3/hull", 0.1F, "test"));
            }
        }).pause(2).run(() -> check(train.value("3/hull") == 0.15F && asks("2/door_left", "broken") && train.isOpen(2, "door_left"), "hull stops at its floor, the door hangs open",
            train.value("3/hull")));
        use(d, driver, "door repaired", "2/door_left", TrainItems.REPAIR_KIT, () -> asks("2/door_left", "repaired") && !train.isOpen(2, "door_left"), 70)
            .run(() -> check(player(driver).getMainHandItem().isEmpty(), "the kit is used up", player(driver).getMainHandItem()));
        d.step("boost ends", () -> {}, () -> !sim.boosting(), 260)
            .run(() -> check(sim.temperature() > mark + 0.1 && top <= 13.01 && sim.boostProblem() == TrainSim.BoostProblem.RECHARGING, "the boost heated the engine and recharges",
                String.format(Locale.ROOT, "%.2f to %.2f, top %.2f", mark, sim.temperature(), top)));

        d.run(TrainsysScenario::checkpoint).pause(2).run(() -> {
            CompoundTag again = participant().save(level);
            check(Math.abs(train.value("fuel") - sim.fuel()) < 0.01 && again.getString("machine").contains("mount_engine") && !sim.isBroken(TrainSim.FUSE)
                && !sim.hasUpgrade(Upgrades.ARMOR) && train.value(Upgrades.ARMOR) == 0 && train.value("1/fuse_box/fault") == 0, "a checkpoint undoes everything since", status());
        });

        d.run(() -> mission("{\"type\":\"blow_fuse\"}"));
        d.run(() -> {
            hold(driver, TrainItems.SPARE_FUSE);
            standAt(driver, TrainSim.FUSE);
        }).step("3.5 m/s with a blown fuse", () -> {}, speed(3.45, 3.52), 200)
            .run(() -> check(train.value("power") == 0 && train.value("1/fuse_box/fault") == 1 && train.value("0/headlights") == 1, "no power, but the headlights hang on the battery", status()))
            .step("fuse replaced", () -> bot(driver, "use 1/fuse_box 70"), () -> asks(TrainSim.FUSE, "repaired") && train.value("power") == 1, 90).run(() -> bot(driver, "stop"));
        d.run(() -> {
            mission("{\"type\":\"leak_fuel\"}");
            mark = sim.fuel();
        });
        use(d, driver, "fuel line sealed", TrainSim.FUEL_LINE, TrainItems.REPAIR_KIT, () -> asks(TrainSim.FUEL_LINE, "repaired"), 90)
            .run(() -> check(sim.fuel() < mark - 0.008, "the leak cost fuel", mark + " to " + sim.fuel()));
        d.run(() -> mission("{\"type\":\"overheat\"}"));
        use(d, driver, "manifold repaired", TrainSim.MANIFOLD, TrainItems.REPAIR_KIT, () -> asks(TrainSim.MANIFOLD, "repaired"), 90)
            .run(() -> check(train.speedMetresPerSecond() <= 5.05, "5 m/s while overheated", status()));
        use(d, driver, "coolant poured", "0/coolant_port", TrainItems.COOLANT_CANISTER, () -> asks("0/coolant_port", "cool"), 50);
        use(d, driver, "rear gate opens", "3/rear_gate", null, () -> train.isOpen(3, "rear_gate"), 2);
        use(d, driver, "brake lever", "0/brake", null, () -> sim.brake() == 1, 2)
            .step("brakes to a stop at full throttle", () -> {}, () -> train.speedMetresPerSecond() == 0, 200);
        use(d, driver, "brake released", "0/brake", null, () -> sim.brake() == 0, 2)
            .step("moves off again", () -> {}, () -> train.speedMetresPerSecond() > 3, 120)
            .step("a crowd on the track is rammed", () -> {
                mark = sim.hull(0);
                for (int i = 0; i < 5; i++) {
                    Husk h = EntityType.HUSK.create(level);
                    Vec3 at = train.pose(0).toWorld(i * 0.7 - 1.4, 0.4, 14);
                    h.setNoAi(true);
                    h.setNoGravity(true);
                    h.moveTo(at.x, at.y, at.z, 0, 0);
                    level.addFreshEntity(h);
                    CROWD.add(h);
                }
            }, () -> CROWD.stream().allMatch(h -> h.getHealth() < h.getMaxHealth()), 60)
            .run(() -> check(sim.hull(0) < mark && sim.hull(0) > mark - 0.15, "which costs the bare nose a little", mark + " to " + sim.hull(0)));
        use(d, driver, "emergency brake", "0/ebrake", null, () -> sim.emergencyBrake() && train.emergencyBrake(), 2)
            .step("stops at once", () -> {}, () -> train.speedMetresPerSecond() == 0, 40).run(() -> check(sim.throttle() == 0, "and the throttle is shut", status()));
        use(d, driver, "emergency brake released", "0/ebrake", null, () -> !sim.emergencyBrake(), 2);
        d.run(() -> {
            mission("{\"type\":\"install\",\"part\":\"all\"}");
            mission("{\"type\":\"set_heat\",\"value\":0.9}");
            check(Upgrades.ALL.stream().allMatch(m -> asks(m, "installed")) && asks("0/coolant_port", "hot"), "mission events", status());
            for (int i = 0; i < 30; i++) {
                NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "2/window_l1", 1, "crawler"));
            }
            NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "1/window_l1", 1, "crawler"));
            NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "1/window_l1", 1, "crawler"));
            mark = sim.hull(2);
            NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, "2/hull", 0.2F, "ram"));
        }).pause(2).run(() -> check(!train.isOpen(2, "window_l1") && train.isOpen(1, "window_l1") && train.value("1/window_l1/fault") == 1, "bars hold, plain glass breaks", sim.faults()))
            .run(() -> check(mark - sim.hull(2) > 0.05 && mark - sim.hull(2) < 0.08, "armour takes two thirds of a blow", mark - sim.hull(2)))
            .pause(10);
    }

    private static CheckpointParticipant participant() {
        return CheckpointParticipant.ALL.stream().filter(p -> p.id().equals("mechanical")).findFirst().orElseThrow();
    }

    private static void checkpoint() {
        saved = participant().save(level);
        sim.setFuel(0.2);
        systems.install(Upgrades.ARMOR, null);
        sim.breakPart(TrainSim.FUSE);
        participant().load(level, saved, participant().version());
        check(participant().save(level).equals(saved), "a checkpoint restores the same state", saved.getString("machine").length() + " characters");
    }

    private static List<String> controls() {
        return List.of("0/throttle", "0/brake", "0/ebrake", "0/ignition", "0/boost", "0/horn", "0/headlights", "0/fuel_port", "0/coolant_port", TrainSim.FUSE);
    }

    private static List<String> doorsAndMounts() {
        List<String> out = new ArrayList<>();
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            for (String name : TrainView.defOf(c).dynamic.keySet()) {
                if (TrainSim.isDoor(c + "/" + name) && Interactions.exists(c + "/" + name)) {
                    out.add(c + "/" + name);
                }
            }
        }
        out.addAll(Upgrades.ALL);
        return out;
    }

    /** Has the client look at each part and log whether the crosshair picks it: "BOT focus". */
    private static void survey(Lane lane, String p, List<String> parts) {
        for (String part : parts) {
            lane.run(() -> standAt(p, part)).pause(4).run(() -> bot(p, "focus " + part)).pause(3);
        }
    }

    /** Every item in the hand and from outside, then somebody pouring and somebody welding. */
    private static void photographing() {
        Lane p = PHOTO.pause(10);
        Map<String, ItemLike> items = new java.util.LinkedHashMap<>();
        items.put("fuel_canister", TrainItems.FUEL_CANISTER);
        items.put("coolant_canister", TrainItems.COOLANT_CANISTER);
        items.put("heavy_battery", TrainItems.HEAVY_BATTERY);
        items.put("repair_kit", TrainItems.REPAIR_KIT);
        items.put("spare_fuse", TrainItems.SPARE_FUSE);
        TrainItems.UPGRADE_KITS.forEach((mount, item) -> items.put("kit_" + Upgrades.name(mount), item));
        items.forEach((name, item) -> p.run(() -> hold(photo, item)).pause(9).run(() -> bot(photo, "shot " + name + "_first 0")).pause(4)
            .run(() -> bot(photo, "shot " + name + "_third 2")).pause(4));
        p.run(() -> {
            hold(photo, TrainItems.FUEL_CANISTER);
            pouring = true;
        }).pause(16).run(() -> bot(photo, "shot pour_first 0")).pause(5).run(() -> bot(photo, "shot pour_third 2")).pause(5).run(() -> pouring = false);
        survey(p, photo, doorsAndMounts());
        p.step("", () -> {}, () -> asks(Upgrades.BOOSTER, "missing") && sim.throttle() == 1, 1200);
        p.run(() -> {
            hold(photo, TrainItems.UPGRADE_KITS.get(Upgrades.BOOSTER));
            standAt(photo, Upgrades.BOOSTER);
        }).pause(8).run(() -> bot(photo, "use " + Upgrades.BOOSTER + " 125")).pause(50).run(() -> bot(photo, "shot weld_third 2 " + Upgrades.BOOSTER))
            .step("booster welded on", () -> {}, () -> sim.hasUpgrade(Upgrades.BOOSTER) && player(photo).getMainHandItem().isEmpty(), 90).run(() -> bot(photo, "stop"));
        p.step("", () -> {}, () -> sim.isBroken("2/door_left"), 1200);
        p.run(() -> {
            hold(photo, null);
            stand(photo, 2, 0.2, 1.3, 2.6);
        }).pause(30).run(() -> bot(photo, "shot door_repair 0 2/door_left")).pause(20).run(() -> bot(photo, "shot door_repair_b 0 2/door_left"));
        p.run(() -> {
            hold(photo, TrainItems.REPAIR_KIT);
            stand(photo, 3, 0, 1.3, 3);
        }).pause(8).step("a repair kit patches the hull", () -> bot(photo, "item"), () -> sim.hull(3) > 0.39 && player(photo).getMainHandItem().isEmpty(), 110).run(() -> bot(photo, "stop"));
        p.step("", () -> {}, () -> sim.isBroken(TrainSim.MANIFOLD), 1200);
        p.run(() -> stand(photo, 1, 1.1, 1.3, -0.4)).pause(40).run(() -> bot(photo, "shot manifold_repair 0 1/cooling_manifold"));
    }
}
