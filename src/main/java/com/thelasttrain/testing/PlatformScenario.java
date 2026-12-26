package com.thelasttrain.testing;

import com.thelasttrain.LastTrain;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of the four-client platform test, enabled with -Dlasttrain.scenario=platform. Waits for four players, runs the train over
 * the test line and records every player's carriage-space position each tick.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class PlatformScenario {
    private static final boolean ON = "platform".equals(System.getProperty("lasttrain.scenario"));
    private static final int PLAYERS = Integer.getInteger("lasttrain.players", 4);
    private static final Vec3[] START = {new Vec3(-1.7, 1.3, 5), new Vec3(0, 1.3, 3), new Vec3(0, 1.3, 0), new Vec3(-1.6, 1.3, -5.2)};
    private static int clock = -1;
    private static PrintWriter log;
    private static Husk victim;

    private PlatformScenario() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) throws IOException {
        if (!ON) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < PLAYERS || players.stream().anyMatch(p -> p.tickCount < 60)) {
                return;
            }
            clock = 0;
            Path out = Path.of("platform_server.csv");
            Files.deleteIfExists(out);
            log = new PrintWriter(Files.newBufferedWriter(out));
            log.println("tick,s,speed,mspt,player,carriage,x,y,z");
        }
        clock++;
        TrainManager manager = TrainManager.get(level);
        if (clock == 1) {
            Train t = manager.create("proto", 80);
            for (int c = 0; c < t.carriages(); c++) {
                for (String part : t.def(c).dynamic.keySet()) {
                    if (part.startsWith("door_front") || part.startsWith("door_rear") || part.equals("rear_gate") || part.equals("door_cab") || part.equals("hatch")) {
                        t.setOpen(c, part, true);
                    }
                }
            }
            t.setEngine(new Train.Engine() {
                @Override
                public double acceleration(Train train) {
                    return 0.006;
                }

                @Override
                public double topSpeed(Train train) {
                    return 16.0 / 20.0;
                }
            });
        }
        Train t = manager.train();
        if (clock == 5) {
            for (ServerPlayer p : players) {
                int i = Math.floorMod(p.getScoreboardName().charAt(p.getScoreboardName().length() - 1) - '1', 4);
                p.setGameMode(GameType.SURVIVAL);
                TrainPhysics.place(p, i, START[i], t.pose(i).yaw, 0);
            }
        }
        if (clock == 20) {
            // A creature standing in the cab: it must ride along, look steady to everyone, and take hits from the player beside it.
            victim = EntityType.HUSK.create(level);
            victim.setNoAi(true);
            victim.setPersistenceRequired();
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200); // must outlive the run
            victim.setHealth(200);
            Vec3 w = t.pose(0).toWorld(-0.2, 1.3, 5);
            victim.moveTo(w.x, w.y, w.z, 0, 0);
            level.addFreshEntity(victim);
        }
        if (clock > 40 && victim != null && clock % 20 == 0) {
            Vec3 l = TrainPhysics.localPosition(victim);
            if (!victim.isAlive() || l == null || TrainPhysics.ride(victim).carriage != 0 || l.distanceTo(new Vec3(-0.2, 1.25, 5)) > 0.1) {
                LastTrain.LOG.error("SCENARIO problem: the creature did not stay put: alive {}, at {}", victim.isAlive(), l);
            }
        }
        if (clock == 819) {
            LastTrain.LOG.info("SCENARIO creature health {} of {}", victim.getHealth(), victim.getMaxHealth());
        }
        if (clock == 40) {
            t.setThrottle(1);
            LastTrain.LOG.info("SCENARIO departing");
        }
        if (clock == 560) {
            t.setThrottle(0);
            t.setEmergencyBrake(true);
        }
        if (clock == 630) {
            t.setEmergencyBrake(false);
            t.setThrottle(1);
        }
        if (clock > 10) {
            for (ServerPlayer p : players) {
                Vec3 l = TrainPhysics.localPosition(p);
                int c = TrainPhysics.ride(p).carriage;
                log.printf(Locale.ROOT, "%d,%.3f,%.4f,%.2f,%s,%d,%.4f,%.4f,%.4f%n", clock, t.s(), t.speed() * 20,
                    server.getAverageTickTimeNanos() / 1.0E6, p.getScoreboardName(), c, l == null ? 0 : l.x, l == null ? 0 : l.y, l == null ? 0 : l.z);
            }
        }
        if (clock == 820) {
            log.close();
            LastTrain.LOG.info("SCENARIO finished");
            server.halt(false);
        }
    }
}
