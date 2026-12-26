package com.thelasttrain.cinematics;

import com.thelasttrain.LastTrain;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of the check of the recording camera, enabled with -Dlasttrain.scenario=ui_recorder: permission, creatures, supplies, slow
 * motion, dropping out, and the way back into the adventure. {@code RecorderCheckClient} plays the operator.
 *
 * <pre>python tools/play_test.py ui_recorder --roles ui_camera,ui_player</pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class RecorderCheck {
    public static final String SIGNAL = "lasttrain-recorder:";
    /** With the scenario ui_all the pictures of the interface follow in the same game. */
    private static final boolean ALL = "ui_all".equals(System.getProperty("lasttrain.scenario"));
    private static final boolean ON = ALL || "ui_recorder".equals(System.getProperty("lasttrain.scenario"));
    private static final String[] STEPS = {"denied", "on", "mobs", "slow", "normal", "relog", "train", "path", "views", "shot", "off", "aboard", "aboard_on", "aboard_off", "end"};
    private static final int[] LENGTH = {40, 30, 220, 32, 15, 0, 110, 110, 70, 460, 40, 30, 50, 40, 5};

    private static int clock = -1;
    private static int step = -1;
    private static int age;
    private static int failures;
    private static Vec3 home;
    private static Vec3 pack;
    private static String belongings;
    private static final List<Mob> MOBS = new ArrayList<>();
    private static final Set<String> HUNTED_CAMERA = new HashSet<>();
    private static final Set<Mob> HUNTED_PLAYER = new HashSet<>();
    private static int closeTicks;
    private static double closest;
    private static long slowSince;
    private static boolean gone;
    private static float rateWhenGone;
    private static double drift;
    private static double travelled;
    private static Vec3 localFirst;
    private static Vec3 worldFirst;

    private RecorderCheck() {}

    /** Whether nothing of this check is left to do. */
    public static boolean over() {
        return !ON || step >= STEPS.length;
    }

    private static void check(String name, boolean ok, String detail) {
        LastTrain.LOG.info("RECORDER {} {}: {}", ok ? "PASS" : "FAIL", name, detail);
        failures += ok ? 0 : 1;
    }

    /** Everything a player carries and how they are, as one comparable text. */
    private static String belongings(ServerPlayer p) {
        CompoundTag tag = new CompoundTag();
        tag.put("inventory", p.getInventory().save(new ListTag()));
        return String.format(Locale.ROOT, "health %.2f, food %d, saturation %.2f, experience %d, %s", p.getHealth(), p.getFoodData().getFoodLevel(),
            p.getFoodData().getSaturationLevel(), p.totalExperience, tag);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void tick(ServerTickEvent.Post event) {
        if (!ON || step >= STEPS.length) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        ServerPlayer camera = server.getPlayerList().getPlayerByName("Bot1");
        ServerPlayer player = server.getPlayerList().getPlayerByName("Bot2");
        if (clock < 0 && (camera == null || player == null || camera.tickCount < 60 || player.tickCount < 60 || !drawing(camera))) {
            return;
        }
        if (clock++ < 0) {
            prepare(server, level, camera, player);
        }
        if (player == null || camera == null && !(step >= 0 && STEPS[step].equals("relog"))) {
            LastTrain.LOG.error("SCENARIO failed: a client left");
            step = STEPS.length;
            return;
        }
        player.setHealth(20);
        if (step < 0) {
            if (clock == 20) {
                next(server, camera, player);
            }
            return;
        }
        age++;
        during(server, level, camera, player);
        boolean over = STEPS[step].equals("relog") ? camera != null && gone && camera.tickCount > 40 && drawing(camera) || age > 1800 : age >= LENGTH[step];
        if (over) {
            after(server, level, camera, player);
            next(server, camera, player);
        }
    }

    /** The client waves once it draws the world; with a shader pack that can take half a minute. */
    private static boolean drawing(ServerPlayer camera) {
        return camera.swinging || camera.tickCount > 1200;
    }

    private static void prepare(MinecraftServer server, ServerLevel level, ServerPlayer camera, ServerPlayer player) {
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.setDayTime(18000);
        Train train = TrainManager.get(level).create("proto", 80);
        train.setValue("0/headlights", 1);
        home = ground(level, train.pose(1).toWorld(10, 0, 0));
        pack = ground(level, train.pose(1).toWorld(40, 0, 0));
        for (ServerPlayer p : List.of(camera, player)) {
            p.setGameMode(GameType.SURVIVAL);
        }
        camera.teleportTo(level, home.x, home.y, home.z, 0, 0);
        camera.getInventory().setItem(0, new ItemStack(Items.BREAD, 7));
        camera.getInventory().setItem(3, new ItemStack(BuiltInRegistries.ITEM.get(LastTrain.id("ammo_rifle")), 5));
        camera.setHealth(13);
        camera.getFoodData().setFoodLevel(15);
        camera.getFoodData().setSaturation(0);
        server.getPlayerList().deop(camera.getGameProfile());
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        level.getChunk(p);
        return new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()), at.z);
    }

    private static void next(MinecraftServer server, ServerPlayer camera, ServerPlayer player) {
        step++;
        age = 0;
        if (step == STEPS.length) {
            LastTrain.LOG.info("{} {}", ALL ? "RECORDER" : "SCENARIO", failures == 0 ? "finished: every server check of the recording camera passed" : "failed: " + failures + " checks");
            return;
        }
        ServerLevel level = server.overworld();
        Train train = TrainManager.get(level).train();
        String name = STEPS[step];
        String more = "";
        switch (name) {
            case "on" -> {
                server.getPlayerList().op(camera.getGameProfile());
                belongings = belongings(camera);
            }
            case "mobs" -> {
                spawn(level);
                Vec3 at = ground(level, pack.add(11, 0, 0));
                player.teleportTo(level, at.x, at.y, at.z, 90, 0);
                closest = 1000;
                more = String.format(Locale.ROOT, " %.2f %.2f %.2f", pack.x, pack.y, pack.z);
            }
            case "train" -> {
                train.setEngine(new Train.Engine() {
                    @Override
                    public double acceleration(Train t) {
                        return 0.02;
                    }

                    @Override
                    public double topSpeed(Train t) {
                        return 0.55;
                    }
                });
                train.setThrottle(1);
                localFirst = null;
                drift = 0;
            }
            case "aboard" -> TrainPhysics.place(camera, 2, new Vec3(0.4, 1.3, 3), train.pose(2).yaw + 30, 10);
            default -> {
            }
        }
        LastTrain.LOG.info("recorder step {}", name);
        for (ServerPlayer p : List.of(camera, player)) {
            p.sendSystemMessage(Component.literal(SIGNAL + name + more));
        }
    }

    /** Ordinary hunters, and one of each creature of the adventure that is registered by now. */
    private static void spawn(ServerLevel level) {
        List<EntityType<?>> types = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            types.add(EntityType.ZOMBIE);
        }
        types.addAll(List.of(EntityType.HUSK, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER, EntityType.VINDICATOR, EntityType.WITCH));
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(LastTrain.MOD_ID)) {
                types.add(t);
            }
        }
        for (int i = 0; i < types.size(); i++) {
            double a = i * 2 * Math.PI / types.size();
            BlockPos at = BlockPos.containing(ground(level, pack.add(Math.cos(a) * 3, 0, Math.sin(a) * 3)));
            Entity e = null;
            try {
                e = types.get(i).spawn(level, at, MobSpawnType.COMMAND);
            } catch (RuntimeException x) {
                LastTrain.LOG.warn("{} cannot be spawned alone", BuiltInRegistries.ENTITY_TYPE.getKey(types.get(i)), x);
            }
            if (e instanceof Mob m) {
                m.setPersistenceRequired();
                MOBS.add(m);
            } else if (e != null) {
                e.discard();
            }
        }
        LastTrain.LOG.info("recorder creatures: {}", MOBS.stream().map(m -> BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString()).toList());
    }

    private static void during(MinecraftServer server, ServerLevel level, ServerPlayer camera, ServerPlayer player) {
        switch (STEPS[step]) {
            case "mobs" -> {
                boolean close = false;
                for (Mob m : MOBS) {
                    if (m.getTarget() == camera || m.getLastHurtByMob() == camera) {
                        HUNTED_CAMERA.add(m.getType().toShortString());
                    }
                    if (m.getTarget() == player) {
                        HUNTED_PLAYER.add(m);
                    }
                    double d = m.distanceTo(camera);
                    closest = Math.min(closest, d);
                    close |= m.isAlive() && d < 3;
                }
                closeTicks += close ? 1 : 0;
            }
            case "slow" -> {
                if (age == 12) {
                    slowSince = System.nanoTime();
                }
            }
            case "relog" -> {
                if (camera == null && !gone) {
                    gone = true;
                    rateWhenGone = server.tickRateManager().tickrate();
                }
            }
            case "train" -> {
                if (age > 40) {
                    var pose = TrainManager.get(level).train().pose(2);
                    Vec3 local = pose.toLocal(camera.position());
                    if (localFirst == null) {
                        localFirst = local;
                        worldFirst = camera.position();
                    }
                    drift = Math.max(drift, local.distanceTo(localFirst));
                    travelled = camera.position().distanceTo(worldFirst);
                }
            }
            default -> {
            }
        }
    }

    private static void after(MinecraftServer server, ServerLevel level, ServerPlayer camera, ServerPlayer player) {
        float rate = server.tickRateManager().tickrate();
        switch (STEPS[step]) {
            case "denied" -> check("permission", !RecordingMode.isOperator(camera) && camera.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && rate == 20
                && camera.position().distanceTo(home) < 2, String.format(Locale.ROOT, "without permission the command and forged messages did nothing: camera %s, mode %s, "
                + "%s ticks a second, %.2f blocks from its place", RecordingMode.isOperator(camera), camera.gameMode.getGameModeForPlayer().getName(), rate,
                camera.position().distanceTo(home)));
            case "on" -> check("start", RecordingMode.isOperator(camera) && camera.isSpectator(), "camera " + RecordingMode.isOperator(camera) + ", mode "
                + camera.gameMode.getGameModeForPlayer().getName());
            case "mobs" -> {
                check("no aggression", HUNTED_CAMERA.isEmpty() && HUNTED_PLAYER.size() >= 5 && closeTicks > 100, String.format(Locale.ROOT,
                    "%d creatures: %d went for the survival player, none may go for the camera: %s; camera within 3 blocks for %d ticks, closest %.2f blocks",
                    MOBS.size(), HUNTED_PLAYER.size(), HUNTED_CAMERA, closeTicks, closest));
                MOBS.forEach(Entity::discard);
                String now = belongings(camera);
                check("no supplies used", now.equals(belongings), now.equals(belongings) ? now : "before " + belongings + " after " + now);
            }
            case "slow" -> {
                double seconds = (System.nanoTime() - slowSince) / 1.0E9;
                double measured = (age - 12) / seconds;
                check("slow motion", rate == 5 && Math.abs(measured - 5) < 0.6, String.format(Locale.ROOT, "set to %s, measured %.2f ticks a second", rate, measured));
            }
            case "normal" -> check("normal speed", rate == 20 && !SlowMotion.active(), rate + " ticks a second");
            case "relog" -> {
                check("slow motion ends with the connection", gone && rateWhenGone == 20, "left " + gone + ", " + rateWhenGone + " ticks a second in the tick after");
                check("still a camera after joining again", camera != null && RecordingMode.isOperator(camera) && camera.isSpectator(),
                    camera == null ? "did not come back" : "camera " + RecordingMode.isOperator(camera) + ", mode " + camera.gameMode.getGameModeForPlayer().getName());
            }
            case "train" -> check("travels with the train", drift < 1.2 && travelled > 15, String.format(Locale.ROOT,
                "%.1f blocks along the line, never more than %.2f from its place beside the carriage (reports arrive every 50 ms)", travelled, drift));
            case "off" -> {
                String now = belongings(camera);
                check("back in the adventure", !RecordingMode.isOperator(camera) && camera.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                    && camera.position().distanceTo(home) < 1, String.format(Locale.ROOT, "mode %s, %.2f blocks from where it began",
                    camera.gameMode.getGameModeForPlayer().getName(), camera.position().distanceTo(home)));
                check("nothing lost in between", now.equals(belongings), now.equals(belongings) ? "same items, health and food" : "before " + belongings + " after " + now);
            }
            case "aboard_off" -> {
                int carriage = TrainPhysics.ride(camera).carriage;
                Vec3 l = carriage < 0 ? Vec3.ZERO : TrainPhysics.localPosition(camera);
                check("back aboard the moving train", !RecordingMode.isOperator(camera) && carriage == 2 && l.distanceTo(new Vec3(0.4, l.y, 3)) < 0.6, String.format(
                    Locale.ROOT, "carriage %d at %.2f %.2f %.2f, train at %.1f km/h", carriage, l.x, l.y, l.z, TrainManager.get(level).train().speed() * 72));
            }
            default -> {
            }
        }
    }
}
