package com.thelasttrain.missions;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterCheck;
import com.thelasttrain.persistence.Checkpoints;
import com.thelasttrain.persistence.PlayerSnapshots;
import com.thelasttrain.persistence.SafeSpots;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Test of the adventure on a real server with real clients: {@code python tools/play_test.py missions --roles stand,jump}. Off unless asked for.
 * Phase 1 leaves the server running so that the test tool kills it; phase 2 ({@code --keep-world --jvm=-Dlasttrain.phase=2}) checks what came back.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class MissionsScenario {
    private static final boolean ON = "missions".equals(System.getProperty("lasttrain.scenario"));
    private static final int PLAYERS = Integer.getInteger("lasttrain.players", 1);
    private static final int PHASE = Integer.getInteger("lasttrain.phase", 1);
    private static final Set<String> NOT_ALONE = Set.of("finish_adventure", "save_checkpoint");

    /** @param limit ticks after which waiting counts as a failure */
    private record Step(String name, Runnable begin, BooleanSupplier until, int limit) {}

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static boolean begun;
    private static boolean planned;
    private static int waited;
    private static int failed;
    private static int passed;
    private static MinecraftServer server;
    private static ServerLevel level;
    private static Missions missions;
    private static String machineBefore;
    private static double trainBefore;
    private static int restoresBefore;
    private static final BlockPos A = new BlockPos(20, 80, 40);
    private static final BlockPos B = new BlockPos(21, 80, 40);

    private MissionsScenario() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        server = event.getServer();
        Missions.assumeBuilt = true;
        level = server.overworld();
        missions = Missions.get(level);
        if (!planned) {
            planned = true;
            if (PHASE == 1) {
                first();
            } else {
                second();
            }
        }
        Step s = STEPS.peek();
        if (s == null) {
            return;
        }
        if (!begun) {
            begun = true;
            waited = 0;
            try {
                s.begin.run();
            } catch (RuntimeException e) {
                LastTrain.LOG.error("SCENARIO problem: {} threw", s.name, e);
                failed++;
            }
        }
        boolean ok = s.until.getAsBoolean();
        if (ok || ++waited > s.limit) {
            LastTrain.LOG.info("SCENARIO {} {} ({} ticks)", ok ? "ok  " : "FAIL", s.name, waited);
            passed += ok ? 1 : 0;
            failed += ok ? 0 : 1;
            STEPS.remove();
            begun = false;
        }
    }

    private static void step(String name, Runnable begin, BooleanSupplier until, int limit) {
        STEPS.add(new Step(name, begin, until, limit));
    }

    private static void check(String name, BooleanSupplier now) {
        step(name, () -> {}, now, 0);
    }

    private static void pause(int ticks) {
        long[] end = {0};
        step("wait " + ticks, () -> end[0] = server.getTickCount() + ticks, () -> server.getTickCount() >= end[0], ticks + 5);
    }

    private static void command(String text) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), text);
    }

    /** What a command answers: its result, or -1 when this source may not use it or it is misspelt. */
    private static int answer(net.minecraft.commands.CommandSourceStack source, String text) {
        try {
            return server.getCommands().getDispatcher().execute(text, source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return -1;
        }
    }

    private static void expectCommands(boolean works, String... all) {
        for (String text : all) {
            int r = answer(server.createCommandSourceStack(), "lasttrain " + text);
            tally((works ? "works: /lasttrain " : "refused: /lasttrain ") + text + (r > 0 == works ? "" : ", answered " + r), r > 0 == works);
        }
    }

    private static List<ServerPlayer> players() {
        return server.getPlayerList().getPlayers();
    }

    private static void board() {
        for (ServerPlayer p : players()) {
            p.setInvulnerable(true);
            SafeSpots.board(p, missions.train());
        }
    }

    private static boolean aboard(ServerPlayer p) {
        return TrainPhysics.ride(p).carriage >= 0;
    }

    private static int has(ServerPlayer p, String item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var s = p.getInventory().getItem(i);
            n += !s.isEmpty() && SupplyStations.name(s).equals(item) ? s.getCount() : 0;
        }
        return n;
    }

    private static void end(boolean stop) {
        step("report", () -> {
            missions.failures().forEach(f -> LastTrain.LOG.info("SCENARIO failing in a chapter: {}", f));
            ChapterFiles.missing().forEach(f -> LastTrain.LOG.info("SCENARIO not provided: {}", f));
            LastTrain.LOG.info("SCENARIO {} passed, {} failed", passed, failed);
            LastTrain.LOG.info(failed == 0 ? "SCENARIO finished" : "SCENARIO failed");
            if (stop) {
                server.halt(false);
            }
        }, () -> true, 0);
    }

    private static void first() {
        step("players join", () -> {}, () -> players().size() >= PLAYERS && players().stream().allMatch(p -> p.tickCount > 40), 1800);
        step("nothing runs in a new world", () -> {}, () -> missions.status() == Missions.Status.IDLE && missions.train() == null, 0);
        step("commands need permission", () -> {
            for (String text : new String[] {"start", "pause", "resume", "reset", "chapter 2", "checkpoint", "checkpoint list", "restore", "director",
                "director off", "debug problems", "debug skip", "debug train 200", "debug wipe", "debug radio ch1_wake", "debug simulate",
                "debug action {\"action\":\"hint\",\"text\":\"x\"}"}) {
                int r = answer(players().getFirst().createCommandSourceStack(), "lasttrain " + text);
                tally("a player may not: /lasttrain " + text, r == -1);
            }
            tally("a player may ask for the status", answer(players().getFirst().createCommandSourceStack(), "lasttrain status") == 0);
            expectCommands(false, "pause", "resume", "checkpoint", "restore", "director", "debug skip", "debug train 200", "debug wipe", "chapter 9");
        }, () -> missions.status() == Missions.Status.IDLE, 0);
        step("start", () -> {
            command("lasttrain start");
            board();
        }, () -> missions.running() && missions.chapter() == 1 && Math.abs(missions.train().s() - 90) < 0.5, 20);
        step("checkpoint cp_ch1_start is written", () -> {}, () -> Checkpoints.names(level).contains("cp_ch1_start"), 100);
        step("a player leaves", () -> {}, () -> players().size() < PLAYERS, 500);
        step("the crew goes back to the checkpoint without them", () -> {
            restoresBefore = missions.stats().restores;
            command("lasttrain restore cp_ch1_start");
        }, () -> missions.stats().restores == restoresBefore + 1, 5);
        step("the player returns with what the checkpoint had", () -> {}, () -> {
            Chapter c = ChapterFiles.get(1);
            return players().size() >= PLAYERS && players().stream().allMatch(p -> p.tickCount > 40
                && c.retake().each().entrySet().stream().allMatch(e -> has(p, e.getKey()) >= e.getValue())
                && PlayerSnapshots.distance(missions.train(), p) < 60);
        }, 600);
        step("commands of a running adventure", () -> {
            expectCommands(false, "start", "resume", "restore nothing", "checkpoint save latest", "debug objective nothing", "debug radio nothing",
                "director play nothing", "debug action {", "debug action {\"action\":\"nothing\"}");
            expectCommands(true, "status", "checkpoint", "checkpoint list", "checkpoint save named", "restore named", "director", "director off", "director on",
                "director intensity 100", "director seed 42", "director seed", "debug radio ch1_wake", "debug problems",
                "debug action {\"action\":\"hint\",\"text\":\"hint.lasttrain.brought_back\"}", "director play depot_scream");
        }, () -> missions.seed() == 42, 0);
        step("a lost battery is replaced", () -> {
            for (int i = 0; i < 9 && !missions.step().equals("salvage"); i++) { // the step that asks for it
                missions.machine().forceStep();
            }
            missions.supplies().load(new net.minecraft.nbt.CompoundTag());
            missions.supplies().rebuild();
        }, () -> missions.supplies().count("heavy_battery") >= 1, 20 * 40); // somebody has just left, so it waits for them first

        for (int n = 1; n <= ChapterFiles.COUNT; n++) {
            chapter(n);
        }

        roundTrip();
        step("a damaged checkpoint falls back on the copy before it", () -> {
            Checkpoints.save(level, "test_b", missions.chapter());
            Checkpoints.names(level);
            damage("latest.dat");
            restoresBefore = missions.stats().restores;
            command("lasttrain restore");
        }, () -> missions.stats().restores == restoresBefore + 1 && missions.train().s() < trainBefore + 30, 5);
        step("the whole crew goes down and comes back", () -> {
            restoresBefore = missions.stats().restores;
            board();
            players().forEach(Downed::down);
        }, () -> missions.stats().restores == restoresBefore + 1 && missions.playing() && players().stream().noneMatch(Downed::isDown), 400);
        step("someone falls off", () -> {
            command("lasttrain chapter 5");
            board();
            ServerPlayer p = players().getFirst();
            p.setInvulnerable(true);
            Vec3 behind = missions.train().route().position(missions.train().s() - 260);
            p.teleportTo(level, behind.x, behind.y + 1, behind.z + 12, 0, 0);
        }, () -> !aboard(players().getFirst()) && PlayerSnapshots.distance(missions.train(), players().getFirst()) > 150, 100);
        step("and is brought back after 15 s", () -> {},
            () -> waited > 200 && aboard(players().getFirst()) && PlayerSnapshots.distance(missions.train(), players().getFirst()) < 20, 20 * 20);
        step("an encounter of the director brings its creatures", () -> {
            command("lasttrain chapter 2");
            board();
            command("lasttrain debug train 820");
            // This test world has no ground at the height of the map.
            BlockPos ground = BlockPos.containing(com.thelasttrain.core.Anchors.get("city.spawn_alley_right").pos()).below();
            BlockPos.betweenClosed(ground.offset(-8, 0, -8), ground.offset(8, 0, 8)).forEach(at -> WorldJournal.set(level, at.immutable(), Blocks.STONE.defaultBlockState()));
            command("lasttrain director play city_strays");
        }, () -> missions.census().hostiles().stream().anyMatch(m -> m.getTags().contains(Census.PREFIX + "stray")), 200);
        step("creatures are taken away", () -> missions.census().despawn("stray", false),
            () -> missions.census().hostiles().stream().noneMatch(m -> m.getTags().contains(Census.PREFIX + "stray")), 20 * 30);
        step("the train runs again", () -> {
            command("lasttrain chapter 5");
            board();
        }, () -> missions.train().speedMetresPerSecond() > 1, 100);
        step("pause holds the train", () -> command("lasttrain pause"),
            () -> missions.paused() && missions.train().speedMetresPerSecond() == 0 && server.tickRateManager().isFrozen(), 300);
        step("resume lets it go", () -> command("lasttrain resume"), () -> !missions.paused() && missions.train().speedMetresPerSecond() > 1, 200);
        step("reset gives an untouched world", () -> command("lasttrain reset"), () -> missions.status() == Missions.Status.IDLE && missions.train() == null
            && WorldJournal.get(level).size() == 0 && level.getBlockState(A).isAir() && Checkpoints.names(level).isEmpty(), 5);

        step("chapter 3 takes its own checkpoint", () -> {
            command("lasttrain chapter 3");
            board();
        }, () -> Checkpoints.names(level).contains("cp_ch3_entry"), 200);
        step("things to remember and to forget, then the server is killed", () -> {
            players().forEach(p -> p.getInventory().add(new net.minecraft.world.item.ItemStack(SupplyStations.item("repair_kit"), 1)));
            WorldJournal.set(level, A, Blocks.GOLD_BLOCK.defaultBlockState());
            command("lasttrain checkpoint save before_kill");
            Checkpoints.names(level);
            WorldJournal.set(level, B, Blocks.IRON_BLOCK.defaultBlockState());
            level.save(null, false, false);
        }, () -> true, 0);
        pause(60);
        end(false);
    }

    /** Sets a chapter up, runs every action it contains once, and forces its steps until the next one begins. */
    private static void chapter(int n) {
        step("chapter " + n + " can be set up", () -> {
            command("lasttrain chapter " + n);
            board();
        }, () -> {
            Chapter c = ChapterFiles.get(n);
            Train t = missions.train();
            return missions.chapter() == n && t != null && Math.abs(t.s() - c.retake().s()) < 25 && t.value("fuel") >= 0.04
                && (c.retake().speed() == 0 || t.speedMetresPerSecond() > c.retake().speed() * 0.6);
        }, 20);
        pause(30);
        step("chapter " + n + ": every action is accepted", () -> ChapterCheck.calls(ChapterFiles.get(n)).stream()
            .filter(c -> !NOT_ALONE.contains(c.id())).forEach(missions::action), () -> true, 0);
        step("chapter " + n + " can be left", () -> {
            command("lasttrain chapter " + n);
            board();
        }, () -> {
            if (missions.playing() && missions.chapter() == n && server.getTickCount() % 6 == 0) {
                missions.machine().chapter().usables().forEach(missions.machine()::use);
                missions.machine().forceStep();
            }
            return n < ChapterFiles.COUNT ? missions.chapter() == n + 1 : missions.status() == Missions.Status.ENDED;
        }, 300);
    }

    private static void roundTrip() {
        step("chapter 4 for the checkpoint", () -> {
            command("lasttrain chapter 4");
            board();
        }, () -> missions.chapter() == 4, 5);
        pause(40);
        step("a checkpoint brings everything back", () -> {
            ServerPlayer p = players().getFirst();
            p.getInventory().add(new net.minecraft.world.item.ItemStack(SupplyStations.item("coolant_canister")));
            missions.supplies().give(SupplyStations.LOCKER, Map.of("ammo_rifle", 5), false);
            WorldJournal.set(level, A, Blocks.GOLD_BLOCK.defaultBlockState());
            int coolant = has(p, "coolant_canister");
            int rifle = missions.supplies().count("ammo_rifle");
            trainBefore = missions.train().s();
            command("lasttrain checkpoint save test_a");
            machineBefore = missions.machine().save();

            p.getInventory().clearContent();
            missions.supplies().load(new net.minecraft.nbt.CompoundTag());
            WorldJournal.set(level, A, Blocks.DIAMOND_BLOCK.defaultBlockState());
            WorldJournal.set(level, B, Blocks.IRON_BLOCK.defaultBlockState());
            missions.train().relocate(3000);
            missions.machine().forceStep();
            command("lasttrain restore test_a");

            expect("inventory", has(p, "coolant_canister") == coolant && coolant > 0);
            expect("locker", missions.supplies().count("ammo_rifle") == rifle && rifle >= 5);
            expect("changed block", level.getBlockState(A).is(Blocks.GOLD_BLOCK));
            expect("block changed later", level.getBlockState(B).isAir());
            expect("train", Math.abs(missions.train().s() - trainBefore) < 0.01);
            expect("missions", missions.machine().save().equals(machineBefore));
            expect("player aboard", aboard(p));
        }, () -> true, 0);
    }

    private static void expect(String what, boolean ok) {
        tally("restored: " + what, ok);
    }

    private static void tally(String what, boolean ok) {
        LastTrain.LOG.info("SCENARIO {} {}", ok ? "ok  " : "FAIL", what);
        passed += ok ? 1 : 0;
        failed += ok ? 0 : 1;
    }

    private static void damage(String file) {
        Path p = server.getWorldPath(LevelResource.ROOT).resolve("lasttrain/checkpoints").resolve(file);
        try {
            byte[] b = Files.readAllBytes(p);
            Files.write(p, java.util.Arrays.copyOf(b, b.length / 2));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The server was killed in phase 1. The world must be as it was at the checkpoint before. */
    private static void second() {
        check("the adventure is back in chapter 3", () -> missions.running() && missions.chapter() == 3 && missions.train() != null);
        check("the changed block is there", () -> level.getBlockState(A).is(Blocks.GOLD_BLOCK));
        check("the block changed after the checkpoint is gone", () -> level.getBlockState(B).isAir());
        step("players return", () -> {}, () -> players().size() >= PLAYERS && players().stream().allMatch(p -> p.tickCount > 60), 1800);
        check("with what they had", () -> players().stream().allMatch(p -> has(p, "repair_kit") >= 1));
        check("aboard", () -> players().stream().allMatch(p -> aboard(p) || PlayerSnapshots.distance(missions.train(), p) < 20));
        end(true);
    }
}
