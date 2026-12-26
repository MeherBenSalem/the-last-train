package com.thelasttrain.ui;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.RecorderCheck;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.missions.net.CardPayload;
import com.thelasttrain.missions.net.HintPayload;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.missions.net.StatsPayload;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.narrative.RadioPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server half of the layout check, enabled with -Dlasttrain.scenario=ui_hud. It puts the first player through every state of the HUD, with
 * the packets the other modules send, while {@code HudShowcaseClient} takes the pictures.
 *
 * <pre>python tools/play_test.py ui_hud --roles ui_main,ui_mate</pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class HudShowcase {
    /** The client reads scene changes from system messages with this prefix. */
    public static final String SIGNAL = "lasttrain-showcase:";
    /** Chapter eight: its card, the Morse message, a note and the statistics, with a single client. */
    private static final boolean STORY = "ui_story".equals(System.getProperty("lasttrain.scenario"));
    private static final boolean ON = STORY || Set.of("ui_hud", "ui_all").contains(System.getProperty("lasttrain.scenario", ""));
    private static final Map<String, Float> VALUES = new HashMap<>();
    private static final List<Scene> SCENES = STORY ? List.of(
        new Scene("cab", 80, HudShowcase::cab),
        new Scene("chapter", 90, x -> x.send(new CardPayload(CardPayload.Kind.CHAPTER, 8, Component.literal("Chapter VIII — The Last Station"),
            Component.literal("Somebody is still sending"), 90))),
        new Scene("note", 90, HudShowcase::note),
        new Scene("morse", 550, HudShowcase::morse),
        new Scene("stats", 130, HudShowcase::stats)) : List.of(
        new Scene("ground", 70, HudShowcase::ground),
        new Scene("prompt", 60, HudShowcase::prompt),
        new Scene("done", 35, HudShowcase::done),
        new Scene("cab", 80, HudShowcase::cab),
        new Scene("settings", 40, x -> {}),
        new Scene("chapter", 80, HudShowcase::chapter),
        new Scene("busy", 90, HudShowcase::busy),
        new Scene("hidden", 40, x -> {}),
        new Scene("downed", 60, HudShowcase::downed),
        new Scene("revive", 45, x -> {}),
        new Scene("blackout", 60, HudShowcase::blackout),
        new Scene("stats", 130, HudShowcase::stats));

    private record Scene(String name, int ticks, java.util.function.Consumer<Stage> setup) {}

    private record Stage(ServerLevel level, Train train, ServerPlayer main, ServerPlayer mate) {
        void send(CustomPacketPayload p) {
            PacketDistributor.sendToPlayer(main, p);
        }
    }

    private static int clock = -1;
    private static int scene;
    private static int next;
    private static ServerBossEvent boss;
    private static final String DOOR = "1/door_left/fault";

    private HudShowcase() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void tick(ServerTickEvent.Post event) {
        if (!ON || !RecorderCheck.over()) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        ServerPlayer main = event.getServer().getPlayerList().getPlayerByName("Bot1");
        ServerPlayer mate = STORY ? main : event.getServer().getPlayerList().getPlayerByName("Bot2");
        // The first client waves once it draws the world; with a shader pack that can take half a minute.
        if (clock < 0 && (main == null || mate == null || players.stream().anyMatch(p -> p.tickCount < 60) || !main.swinging && main.tickCount < 1800)) {
            return;
        }
        TrainManager manager = TrainManager.get(level);
        clock++;
        if (clock == 0) {
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, event.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, event.getServer());
            level.setDayTime(1000);
            manager.create("proto", 80);
            next = 20;
            for (ServerPlayer p : players) {
                p.setGameMode(GameType.SURVIVAL);
            }
            String[] kit = {"assault_rifle", "shotgun", "flashlight", "handheld_radio", "medical_kit", "emergency_flare", "ammo_rifle"};
            for (int i = 0; i < kit.length; i++) {
                main.getInventory().setItem(i, new ItemStack(BuiltInRegistries.ITEM.get(LastTrain.id(kit[i])), kit[i].startsWith("ammo") ? 4 : 1));
            }
            main.inventoryMenu.broadcastChanges();
            return;
        }
        if (main == null || mate == null) {
            LastTrain.LOG.error("SCENARIO failed: a client left");
            return;
        }
        VALUES.forEach(manager.train()::setValue);
        if (STORY) { // more people than there are
            List<CrewPayload.Member> crew = new ArrayList<>();
            // Five play, and in the picture with the note six.
            for (int i = 2; i <= (scene == 3 ? 6 : 5); i++) {
                crew.add(new CrewPayload.Member(new java.util.UUID(0, i), "Teammate" + i, 0.3F * i - 0.2F, false, -1, main.position().add(60, 0, i)));
            }
            PacketDistributor.sendToPlayer(main, new CrewPayload(crew));
        }
        if (clock != next) {
            return;
        }
        if (scene == SCENES.size()) {
            LastTrain.LOG.info("SCENARIO finished");
            next = -1;
            return;
        }
        Scene s = SCENES.get(scene++);
        next = clock + s.ticks;
        s.setup.accept(new Stage(level, manager.train(), main, mate));
        for (ServerPlayer p : List.of(main, mate)) {
            p.sendSystemMessage(Component.literal(SIGNAL + s.name));
        }
        LastTrain.LOG.info("showcase scene {}", s.name);
    }

    private static ObjectivesPayload.Entry entry(String id, String text, boolean done, boolean optional, int progress, int goal, String... markers) {
        return new ObjectivesPayload.Entry(id, Component.literal(text), done, optional, progress, goal, List.of(markers));
    }

    private static ObjectivesPayload objectives(ObjectivesPayload.Entry... entries) {
        return new ObjectivesPayload(true, false, 1, Component.literal("Chapter I — The Cold Start"), List.of(entries));
    }

    private static final ObjectivesPayload.Entry FUEL = entry("fuel", "Carry fuel drums to the locomotive", false, false, 2, 4, "0/fuel_port");
    private static final ObjectivesPayload.Entry FUSE = entry("fuse", "Replace the blown fuse in the engineering car", false, false, 0, 0, "1/fuse_box");
    private static final ObjectivesPayload.Entry CRATES = entry("crates", "Search the yard for medical supplies", false, true, 1, 3);

    /** Beside the train at noon, the brightest background there is. */
    private static void ground(Stage x) {
        x.level.setDayTime(6000);
        Vec3 at = x.train.pose(1).toWorld(9, 0, -4);
        double y = x.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        x.main.teleportTo(x.level, at.x, y, at.z, x.train.pose(1).yaw + 70, -4);
        Vec3 beside = x.train.pose(1).toWorld(6.5, 0, 0);
        x.mate.teleportTo(x.level, beside.x, y, beside.z, 0, 0);
        x.mate.setHealth(8);
        x.main.setHealth(13);
        x.send(objectives(FUEL, FUSE, CRATES));
        x.main.sendSystemMessage(Component.literal("<Bot2> The fuel cage is behind the water tower, I can see two drums from here"));
        x.send(new HintPayload(Component.literal("A spare fuse is back in the yard crates"), 80));
    }

    /** Using something at night with a teammate down behind it. */
    private static void prompt(Stage x) {
        x.level.setDayTime(18000);
        VALUES.put("1/fuse_box/fault", 1F);
        VALUES.put("0/ignition", 1F);
        VALUES.put("power", 0F);
        VALUES.put("fuel", 0.62F);
        VALUES.put("battery", 0.8F);
        VALUES.put("brake_condition", 0.9F);
        VALUES.put("temperature", 0.4F);
        Interactions.register(Interactable.part("1/fuse_box").prompt(() -> Component.literal("Replace the fuse")).hold(200).marker(true));
        look(x, 1, new Vec3(0.4, 1.3, 3.1), new Vec3(2.05, 2.6, 3.2));
        TrainPhysics.place(x.mate, 1, new Vec3(0, 1.3, -4), x.train.pose(1).yaw, 0);
        Downed.down(x.mate);
    }

    private static void look(Stage x, int carriage, Vec3 from, Vec3 at) {
        Vec3 d = x.train.pose(carriage).dirToWorld(at.subtract(from.add(0, x.main.getEyeHeight(), 0)));
        TrainPhysics.place(x.main, carriage, from, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    private static void done(Stage x) {
        Downed.standUp(x.mate);
        VALUES.put("1/fuse_box/fault", 0F);
        VALUES.put("power", 1F);
        x.send(objectives(FUEL, entry("fuse", "Replace the blown fuse in the engineering car", true, false, 0, 0), CRATES));
    }

    private static void cab(Stage x) {
        x.level.setDayTime(13500);
        x.train.setEngine(new Train.Engine() {
            @Override
            public double acceleration(Train train) {
                return 0.012;
            }

            @Override
            public double topSpeed(Train train) {
                return 11.5 / 20.0;
            }
        });
        x.train.setThrottle(0.75);
        VALUES.put("0/throttle", 0.75F);
        VALUES.put("rpm", 0.7F);
        VALUES.put("temperature", 0.87F);
        VALUES.put("fuel", 0.17F);
        VALUES.put("0/headlights", 1F);
        VALUES.put("0/hull", 0.71F);
        VALUES.put("1/hull", 0.93F);
        VALUES.put("2/hull", 0.48F);
        VALUES.put("3/hull", 0.22F);
        VALUES.put("0/mount_booster", 1F);
        VALUES.put("1/mount_booster", 1F);
        VALUES.put("boost_ready", 0.6F);
        look(x, 0, new Vec3(1.1, 1.3, 5.2), new Vec3(0.9, 2.7, 9));
        if (STORY) { // the fullest top row there is, for the picture of the small window
            VALUES.put(DOOR, 1F);
            boss = new ServerBossEvent(Component.translatable("entity.lasttrain.colossus"), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
            boss.addPlayer(x.main);
            x.send(objectives(entry("speed", "Kill the Brute, or leave it behind: override the blast gate, left of the train", false, false, 0, 0, "0/throttle")));
        } else {
            x.send(objectives(entry("speed", "Bring the train up to speed", false, false, 0, 0, "0/throttle")));
        }
        say(x, false);
    }

    /** The longest or the shortest line there is. */
    private static void say(Stage x, boolean longest) {
        RadioLines.all().stream().min(java.util.Comparator.comparingInt(l -> longest ? -l.text().length() : Math.abs(l.text().length() - 90)))
            .ifPresent(l -> x.send(new RadioPayload(l.id(), RadioLines.ticks(l))));
    }

    private static void chapter(Stage x) {
        x.level.setDayTime(23200);
        x.send(new CardPayload(CardPayload.Kind.CHAPTER, 3, Component.literal("Chapter III — Descent into the Black Tunnel"),
            Component.literal("The only way through is down"), 100));
    }

    /** Everything at once: boss, long subtitle, several warnings, several objectives, a hurt crew. */
    private static void busy(Stage x) {
        x.level.setDayTime(6000);
        VALUES.put("1/cooling_manifold/fault", 1F);
        VALUES.put("1/fuel_line/fault", 1F);
        VALUES.put("3/rear_gate/fault", 1F);
        VALUES.put("temperature", 1F);
        boss = new ServerBossEvent(Component.literal("The Tunnel Stalker"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        boss.setProgress(0.64F);
        boss.addPlayer(x.main);
        x.main.setHealth(5);
        x.mate.setHealth(4);
        look(x, 3, new Vec3(0, 1.3, 1), new Vec3(0, 2.8, -9));
        TrainPhysics.place(x.mate, 3, new Vec3(-0.8, 1.3, -3.4), x.train.pose(3).yaw, 0);
        x.send(objectives(entry("gate", "Hold the rear gate until the tunnel widens", false, false, 45, 60, "3/rear_gate"),
            entry("cool", "Restore cooling before the engine seizes", false, false, 0, 0, "1/cooling_manifold"),
            entry("line", "Seal the leaking fuel line", false, false, 0, 0, "1/fuel_line"), CRATES));
        say(x, true);
        x.send(new HintPayload(Component.literal("It fears the light. Keep a flashlight on it."), 90));
    }

    private static void downed(Stage x) {
        boss.removeAllPlayers();
        VALUES.replaceAll((k, v) -> k.endsWith("fault") ? 0F : v);
        VALUES.put("temperature", 0.5F);
        x.send(objectives(entry("gate", "Hold the rear gate until the tunnel widens", false, false, 51, 60, "3/rear_gate")));
        Downed.down(x.main);
        Vec3 near = new Vec3(0, 1.3, -0.6);
        TrainPhysics.place(x.mate, 3, near, x.train.pose(3).yaw, 45);
    }

    /** Through the actions of the chapter files. */
    private static void act(Stage x, String action, String params) {
        ActionRegistry.run(action, new MissionContext(x.level, 8, "showcase"), JsonParser.parseString(params).getAsJsonObject());
    }

    private static void note(Stage x) {
        boss.removeAllPlayers();
        VALUES.put(DOOR, 0F);
        VALUES.put("1/fuel_line/fault", 1F);
        look(x, 3, new Vec3(0, 1.3, 1), new Vec3(0, 2.8, -9));
        act(x, "story_note", """
            {"title": "Chalk on the carriage door", "text": "We took the first train at dawn. If you read this, Marta, the second pistol is under the bench. Follow the line east."}""");
    }

    private static void morse(Stage x) {
        VALUES.put("1/fuel_line/fault", 0F);
        x.level.setDayTime(23600);
        Vec3 at = x.train.pose(1).toWorld(14, 0, 0);
        double y = x.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        x.main.teleportTo(x.level, at.x, y, at.z, x.train.pose(1).yaw + 80, -6);
        act(x, "morse", """
            {"text": "HAVEN POINT. WE ARE 212. HARBOUR LIGHT DEAD. GATE SHUT. THEY COME AT NIGHT. IF ANYONE HAS A TRAIN - COME."}""");
    }

    private static void blackout(Stage x) {
        x.send(new CardPayload(CardPayload.Kind.BLACKOUT, 3, Component.literal("The crew was lost"),
            Component.literal("Returning to the maintenance siding"), 60));
    }

    private static void stats(Stage x) {
        Downed.standUp(x.main);
        x.level.setDayTime(23400);
        List<StatsPayload.Crew> crew = new ArrayList<>();
        crew.add(new StatsPayload.Crew(x.main.getUUID(), x.main.getScoreboardName(), 61, 2, 3, 9, 4, 1840));
        crew.add(new StatsPayload.Crew(x.mate.getUUID(), x.mate.getScoreboardName(), 48, 0, 5, 14, 3, 2215));
        crew.add(new StatsPayload.Crew(java.util.UUID.randomUUID(), "SixteenCharNames", 122, 4, 1, 2, 1, 1322));
        crew.add(new StatsPayload.Crew(java.util.UUID.randomUUID(), "WWWWWWWWWWWWWWWW", 37, 1, 2, 11, 3, 1967));
        if (STORY) {
            crew.add(new StatsPayload.Crew(java.util.UUID.randomUUID(), "FifthPlayer", 54, 3, 6, 7, 2, 2044));
        }
        x.send(new StatsPayload(5274, STORY ? List.of(312, 340, 430, 455, 402, 280, 355, 390) : List.of(812, 640, 930, 755, 702, 880, 555), 8420, 13.1F, 2, List.of(0.71F, 0.93F, 0.48F, 0.22F),
            List.of("0/mount_plow", "0/mount_engine", "1/mount_cooling", "1/mount_booster", "2/mount_armor", "2/mount_windows", "3/mount_turret"),
            STORY ? java.util.stream.Stream.of("ch1_medbay.straight_out", "ch2_power.override", "ch3_fuel.canisters", "ch4_brute.run", "ch5_slide.charge",
                "ch6_boot.overcharge", "ch7_viaduct.volley", "ch8_light.fire").map(s -> new StatsPayload.Choice(s.charAt(2) - '0',
                Component.translatable("choice.lasttrain." + s.split("\\.")[0]), Component.translatable("choice.lasttrain." + s))).toList() : List.of(new StatsPayload.Choice(2, Component.literal("The survivors at Quarry Halt"), Component.literal("Taken aboard")),
                new StatsPayload.Choice(5, Component.literal("The gorge bridge"), Component.literal("Crossed at full speed")),
                new StatsPayload.Choice(6, Component.literal("The hospital car's medicine"), Component.literal("Left for the next crew")),
                new StatsPayload.Choice(7, Component.literal("The last canister of fuel"), Component.literal("Final speed"))), crew));
    }
}
