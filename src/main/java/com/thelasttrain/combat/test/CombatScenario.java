package com.thelasttrain.combat.test;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.AmmoItem;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.LightSources;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.combat.MountedTurret;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.WeaponDamage;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of this module's tests, with two real clients on the moving test line:
 * {@code play_test.py combat --roles shooter,mate --jvm -Dlasttrain.part=curve [--latency 120]}. Parts: {@code curve} (do hits register on
 * bends, and are forged ones refused), {@code range} (damage by distance, reloads and blows on firm ground), {@code downed}, {@code turret}, and
 * {@code all} for one after the other, or some of them as in {@code range+turret}. The shooter's client aims at what it draws, so every shot it fires
 * should hit.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class CombatScenario {
    private static final boolean ON = "combat".equals(System.getProperty("lasttrain.scenario"));
    static final String PART = System.getProperty("lasttrain.part", "curve");
    private static final List<String> PARTS = PART.equals("all") ? List.of("range", "turret", "curve", "downed") : List.of(PART.split("\\+"));
    /** Train value that tells the clients which of {@link #PARTS} is played. */
    public static final String NOW = "test/part";
    private static int part;

    private static final class Score {
        int shots;
        int hits;
    }

    private static int clock = -1;
    private static boolean blunt;
    private static int problems;
    private static final Map<String, Score> SCORES = new LinkedHashMap<>();
    private static Husk runner;
    private static double runnerS;
    private static int buttons;
    private static boolean buttonsOn;
    private static int wiped = -1;
    private static int revivedAt = -1;
    private static int downedAt = -1;
    private static Vec3 crawlFrom;
    private static boolean kitRound;
    private static float hottest;
    private static int stoodAt = -1;
    private static double stoodS;
    private static Vec3 stoodPlace;
    private static int turretShots;
    private static final List<Float> TURRET_YAWS = new ArrayList<>();

    private CombatScenario() {}

    private static void say(String format, Object... args) {
        LastTrain.LOG.info("SCENARIO " + String.format(Locale.ROOT, format, args));
    }

    private static void check(boolean ok, String format, Object... args) {
        if (!ok) {
            problems++;
        }
        say((ok ? "ok      " : "PROBLEM ") + format, args);
    }

    private static ServerPlayer bot(MinecraftServer server, int n) {
        return server.getPlayerList().getPlayers().stream().filter(p -> p.getScoreboardName().endsWith(Integer.toString(n))).findFirst().orElse(null);
    }

    /** What the shooter's client aims at, by where the train is. The client uses the same table. */
    public static String kind(double s) {
        return s < 118 ? "" : s < 150 ? "aboard" : s < 182 ? "mate" : s < 232 ? "beside" : s < 280 ? "runner" : s < 312 ? "" : s < 345 ? "pistol aboard"
            : s < 380 ? "shotgun mate" : s < 440 ? "pistol beside" : s < 480 ? "melee" : s < 485 ? "" : s < 500 ? "forged place" : s < 515 ? "forged rate" : "";
    }

    private static Husk husk(ServerLevel level, String name, Vec3 at) {
        Husk h = EntityType.HUSK.create(level);
        h.setNoAi(true);
        h.setPersistenceRequired();
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        h.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        h.setHealth(1000);
        h.setCustomName(Component.literal(name));
        h.moveTo(at.x, at.y, at.z, 0, 0);
        level.addFreshEntity(h);
        return h;
    }

    @SubscribeEvent
    static void noise(LastTrainEvent.Noise event) {
        if (ON && clock > 0 && event.radius > 30) {
            Train t = TrainManager.get(event.level()).train();
            if (t != null) {
                SCORES.computeIfAbsent(score(t), k -> new Score()).shots++;
            }
            turretShots++;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void hurt(LivingIncomingDamageEvent event) {
        if (ON && event.getSource() instanceof WeaponDamage w && event.getEntity().level() instanceof ServerLevel level) {
            Train t = TrainManager.get(level).train();
            if (t != null) {
                SCORES.computeIfAbsent(score(t), k -> new Score()).hits++;
                if (now().equals("range")) {
                    BLOWS.add(new Blow(event.getAmount(), w.zone, w.hits));
                }
            }
            if (event.getEntity() instanceof ServerPlayer) {
                event.setAmount(0.01F); // the mate has to last
            }
        }
    }

    @SubscribeEvent
    static void wiped(LastTrainEvent.TeamWiped event) {
        wiped = clock;
    }

    @SubscribeEvent
    static void revived(LastTrainEvent.PlayerRevived event) {
        revivedAt = clock;
    }

    @SubscribeEvent
    static void downed(LastTrainEvent.PlayerDowned event) {
        downedAt = clock;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        Attendance.check(event.getServer(), 2);
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < 2 || players.stream().anyMatch(p -> p.tickCount < 60)) {
                return;
            }
            clock = 0;
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.setDayTime(5000);
        }
        clock++;
        ServerPlayer shooter = bot(server, 1);
        ServerPlayer mate = bot(server, 2);
        if (clock == 1) {
            start(level);
            ServerSettings.setFriendlyFire(true);
        }
        Train t = TrainManager.get(level).train();
        if (clock == 1) {
            t.setValue(NOW, part);
        }
        if (clock == 40 && !now().equals("range")) {
            t.setThrottle(1);
        }
        switch (now()) {
            case "range" -> rangePart(level, shooter, mate);
            case "downed" -> downedPart(server, t, shooter, mate);
            case "turret" -> turretPart(level, t, shooter, mate);
            default -> curvePart(level, t, shooter, mate);
        }
    }

    private static void start(ServerLevel level) {
        Train t = TrainManager.get(level).create("proto", 75);
        t.setEngine(new Train.Engine() {
            @Override
            public double acceleration(Train train) {
                return 0.03;
            }

            @Override
            public double topSpeed(Train train) {
                return 16.0 / 20.0;
            }
        });
        for (int c = 0; c < t.carriages(); c++) {
            for (String part : t.def(c).dynamic.keySet()) {
                if (part.startsWith("door_front") || part.startsWith("door_rear") || part.equals("rear_gate")) {
                    t.setOpen(c, part, true);
                }
            }
        }
    }

    static String now() {
        return PARTS.get(part);
    }

    private static String score(Train t) {
        return now().equals("curve") ? kind(t.s()) : now();
    }

    /** The next part on a new train, or the end. */
    private static void next(ServerLevel level) {
        if (part + 1 >= PARTS.size()) {
            finish(level.getServer());
            return;
        }
        part++;
        clock = 0; // the next tick puts a new train on the line
        MountedTurret.dismount();
        List<Husk> old = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (e instanceof Husk h) {
                old.add(h);
            }
        });
        old.forEach(Husk::discard);
        say("---- %s", now());
    }

    private static void finish(MinecraftServer server) {
        say(problems == 0 ? "combat %s: no problems" : "combat %s: %d problems", PART, problems);
        LastTrain.LOG.info("SCENARIO finished");
        clock = Integer.MIN_VALUE / 2;
        server.halt(false);
    }

    // ------------------------------------------------------------------ damage, reloads, blows

    /** @param name what the target is called, which tells the client what to do with it: "range", "melee" or "reload" */
    private record Stage(String item, String name, double distance, int ticks, int rounds) {}

    private record Blow(float amount, String zone, int hits) {}

    private static final List<Stage> STAGES = List.of(
        new Stage("assault_rifle", "range", 10, 60, 30), new Stage("assault_rifle", "range", 45, 50, 30), new Stage("assault_rifle", "range", 76, 50, 30),
        new Stage("pistol", "range", 8, 60, 12), new Stage("pistol", "range", 34, 60, 12),
        new Stage("shotgun", "range", 5, 75, 6), new Stage("shotgun", "range", 16, 70, 6), new Stage("shotgun", "range", 50, 60, 6),
        new Stage("pistol", "kill", 12, 60, 12), new Stage("assault_rifle", "kill", 12, 60, 30), new Stage("shotgun", "kill", 6, 60, 6),
        new Stage("pistol", "reload", 9, 95, 2), new Stage("assault_rifle", "reload", 9, 110, 3), new Stage("shotgun", "reload", 9, 170, 1),
        new Stage("improvised_pipe", "melee", 2, 60, 0), new Stage("heavy_wrench", "melee", 2, 75, 0), new Stage("crowbar", "melee", 2, 60, 0),
        new Stage("crowbar", "melee", 4.6, 50, 0));
    private static final List<Blow> BLOWS = new ArrayList<>();
    private static int stage = -1;
    private static int stageAt;
    private static Husk goal;
    private static int shotsBefore;
    private static int emptyAt;
    private static int fullAt;
    private static int most;
    private static int spare;

    private static void rangePart(ServerLevel level, ServerPlayer shooter, ServerPlayer mate) {
        if (clock == 5) {
            shooter.setGameMode(GameType.SURVIVAL);
            mate.setGameMode(GameType.SURVIVAL);
            shooter.teleportTo(level, 200.5, -60, 200.5, 0, 0);
            mate.teleportTo(level, 203.5, -60, 202.5, 100, 0);
            stageAt = 60;
        }
        if (stage >= 0 && shooter.getMainHandItem().getItem() instanceof Firearm gun) {
            int loaded = gun.loaded(shooter.getMainHandItem());
            most = emptyAt > 0 ? Math.max(most, loaded) : 0;
            if (loaded == 0 && emptyAt == 0) {
                emptyAt = clock;
            }
            if (emptyAt > 0 && fullAt == 0 && loaded == gun.stats().magazine()) {
                fullAt = clock;
            }
        }
        if (clock < stageAt || clock < 60) {
            return;
        }
        if (stage >= 0) {
            judge(STAGES.get(stage), shooter);
            goal.discard();
        }
        if (++stage >= STAGES.size()) {
            next(level);
            return;
        }
        Stage s = STAGES.get(stage);
        stageAt = clock + s.ticks;
        BLOWS.clear();
        emptyAt = 0;
        fullAt = 0;
        most = 0;
        shotsBefore = SCORES.getOrDefault("range", new Score()).shots;
        goal = husk(level, s.name, new Vec3(200.5, -60, 200.5 + s.distance));
        if (s.name.equals("kill")) {
            goal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
            goal.setHealth(20);
        }
        shooter.getInventory().clearContent();
        ItemStack item = new ItemStack(CombatItems.all().stream().filter(i -> i.getId().getPath().equals(s.item)).findFirst().orElseThrow().get());
        if (item.getItem() instanceof Firearm gun) {
            item.set(CombatItems.ROUNDS, s.rounds);
            if (s.name.equals("reload")) {
                shooter.getInventory().setItem(8, new ItemStack(CombatItems.all().stream().filter(i -> i.getId().getPath().equals(gun.stats().ammo())).findFirst().orElseThrow().get(), 2));
            }
        }
        shooter.getInventory().setItem(0, item);
        spare = item.getItem() instanceof Firearm gun ? AmmoItem.count(shooter, gun.stats().ammo()) : 0;
    }

    private static void judge(Stage s, ServerPlayer shooter) {
        String what = String.format(Locale.ROOT, "%-15s %4.1f m", s.item, s.distance);
        int shots = SCORES.getOrDefault("range", new Score()).shots - shotsBefore;
        float sum = 0;
        StringBuilder list = new StringBuilder();
        boolean right = true;
        for (Blow b : BLOWS) {
            sum += b.amount;
            list.append(String.format(Locale.ROOT, " %.1f%s%s", b.amount, b.hits > 1 ? "/" + b.hits : "", b.zone.equals("head") ? "h" : ""));
            if (shooter.getMainHandItem().getItem() instanceof Firearm gun) {
                Tuning.Gun g = gun.stats();
                float low = b.hits * g.damageAt(s.distance + 1);
                float high = b.hits * g.damageAt(s.distance - 1) * (b.zone.equals("head") ? g.headshot() : 1);
                right &= b.amount >= low - 0.02F && b.amount <= high + 0.02F;
            }
        }
        float lost = goal.getMaxHealth() - goal.getHealth();
        switch (s.name) {
            case "range" -> {
                boolean outOfReach = s.distance > ((Firearm) shooter.getMainHandItem().getItem()).stats().range();
                if (outOfReach) {
                    check(shots >= 2 && BLOWS.isEmpty(), "%s: out of range, %d shots, %d hits", what, shots, BLOWS.size());
                } else {
                    check(shots >= 3 && BLOWS.size() >= shots * (s.distance > 60 ? 0.6 : 0.85), "%s: %d of %d shots hit", what, BLOWS.size(), shots);
                    check(right && !BLOWS.isEmpty(), "%s: damage as in firearms.json:%s", what, list);
                    check(lost > sum * 0.8F && lost <= sum + 0.1F, "%s: health lost %.1f of %.1f dealt (the target has 2 armour)", what, lost, sum);
                }
            }
            case "kill" -> check(!goal.isAlive(), "%s: a creature with 20 health dies, %d shots fired:%s", what, shots, list);
            case "reload" -> {
                Firearm gun = (Firearm) shooter.getMainHandItem().getItem();
                int size = gun.stats().magazine();
                int left = AmmoItem.count(shooter, gun.stats().ammo());
                int had = spare;
                check(shots == s.rounds, "%s: %d rounds gave %d shots, then it was empty", what, s.rounds, shots);
                check(most == size && left == had - size, "%s: reloaded to %d of %d, spare rounds %d to %d, full %d ticks after the last shot", what, most, size, had, left,
                    fullAt - emptyAt);
            }
            default -> {
                MeleeWeapon m = (MeleeWeapon) shooter.getMainHandItem().getItem();
                if (s.distance > m.stats().reach() + 0.5) {
                    check(BLOWS.isEmpty(), "%s: out of reach, %d blows landed", what, BLOWS.size());
                } else {
                    boolean fits = BLOWS.stream().allMatch(b -> Math.abs(b.amount - m.stats().damage()) < 0.02F || Math.abs(b.amount - m.stats().damage() * m.stats().headshot()) < 0.02F);
                    check(BLOWS.size() >= 2 && fits, "%s: %d blows, damage as in melee.json:%s", what, BLOWS.size(), list);
                    check(lost > sum * 0.8F, "%s: health lost %.1f of %.1f dealt", what, lost, sum);
                }
            }
        }
    }

    // ------------------------------------------------------------------ hits on bends

    private static void curvePart(ServerLevel level, Train t, ServerPlayer shooter, ServerPlayer mate) {
        if (clock == 5) {
            walls(level, t);
            for (ServerPlayer p : List.of(shooter, mate)) {
                p.setGameMode(GameType.SURVIVAL);
            }
            TrainPhysics.place(shooter, 2, new Vec3(0, 4.7, 4), t.pose(2).yaw, 0);
            TrainPhysics.place(mate, 2, new Vec3(0, 4.7, -5), t.pose(2).yaw, 0);
            shooter.getInventory().setItem(0, new ItemStack(CombatItems.ASSAULT_RIFLE.get()));
            shooter.getInventory().setItem(1, new ItemStack(CombatItems.PISTOL.get()));
            shooter.getInventory().setItem(2, new ItemStack(CombatItems.SHOTGUN.get()));
            shooter.getInventory().setItem(3, new ItemStack(CombatItems.IMPROVISED_PIPE.get()));
            husk(level, "aboard", t.pose(1).toWorld(0.4, 4.7, -5));
            for (double s = 190; s < 460; s += 14) {
                husk(level, "beside", onGround(t, s, (s / 14 % 2 < 1 ? 1 : -1) * 11));
            }
        }
        if (t.s() > 440 && !blunt) { // not before: it would stand in the line of fire to the next carriage
            blunt = true;
            husk(level, "melee", t.pose(2).toWorld(0.3, 4.7, 5.9));
        }
        if (t.s() > 225 && runner == null) {
            runnerS = t.s() + 24;
            runner = husk(level, "runner", onGround(t, runnerS, 7));
        }
        if (runner != null && t.s() < 290) {
            runnerS += 0.30; // runs the same way, so the train catches up with it
            Vec3 w = onGround(t, runnerS, 7 + 1.5 * Math.sin(clock * 0.12));
            runner.setPos(w.x, w.y, w.z);
        }
        if (clock % 20 == 0) { // enough rounds for each target; reloading has its own test in the gallery
            for (int i = 0; i < 3; i++) {
                ItemStack gun = shooter.getInventory().getItem(i);
                if (gun.getOrDefault(CombatItems.ROUNDS, 99) < 24) {
                    gun.set(CombatItems.ROUNDS, i == 0 ? 30 : i == 1 ? 12 : 6);
                }
            }
        }
        if (t.s() > 522) {
            SCORES.forEach((kind, s) -> {
                if (kind.isEmpty() || kind.equals("range")) {
                    return;
                }
                if (kind.startsWith("forged")) {
                    say("%-14s %d shots accepted, %d hits", kind, s.shots, s.hits);
                } else if (kind.equals("melee")) {
                    check(s.hits >= 3, "%-14s %d blows landed", kind, s.hits);
                } else if (kind.endsWith("mate") && ServerSettings.friendlyFireDamage() == 0) {
                    check(s.shots >= 2 && s.hits == 0, "%-14s %d shots, %d hurt the teammate (friendly fire is off)", kind, s.shots, s.hits);
                } else {
                    check(s.shots >= 4 && s.hits >= s.shots * 0.9, "%-14s %d of %d shots hit", kind, s.hits, s.shots);
                }
            });
            for (String k : List.of("aboard", "mate", "beside", "runner", "pistol aboard", "shotgun mate", "pistol beside", "melee")) {
                check(SCORES.containsKey(k), "%s was tried", k);
            }
            Score place = SCORES.get("forged place");
            check(place != null && place.hits == 0, "a claimed position 4 m beside the real one gives no hit");
            Score rate = SCORES.get("forged rate");
            check(rate != null && rate.shots <= 12, "60 rifle shots sent within 3 ticks: %d accepted", rate == null ? -1 : rate.shots);
            say("average tick %.2f ms", level.getServer().getAverageTickTimeNanos() / 1.0E6);
            next(level);
        }
    }

    private static Vec3 onGround(Train t, double s, double side) {
        Vec3 p = t.route().pointAt(s, side, 0);
        return new Vec3(p.x, -60, p.z);
    }

    /** Glass, walls and light, on the standing train. */
    private static void walls(ServerLevel level, Train t) {
        CarriagePose[] poses = Rays.poses(t);
        CarriagePose p = t.pose(2);
        Vec3 in = p.toWorld(0, 2.85, 2.2);
        Vec3 out = p.toWorld(6, 2.85, 2.2);
        Rays.Hit h = Rays.clip(level, t, poses, in, out, Rays.Kind.BULLET);
        check(h != null && "window_l1".equals(h.part()), "a closed window stops a bullet: %s", h == null ? "nothing" : h.part());
        check(Rays.clear(level, t, in, out, Rays.Kind.LIGHT), "light passes a closed window");
        t.setOpen(2, "window_l1", true);
        check(Rays.clear(level, t, in, out, Rays.Kind.BULLET), "a bullet passes an open window");
        t.setOpen(2, "window_l1", false);
        Rays.Hit w = Rays.clip(level, t, poses, p.toWorld(0, 2.85, 3.2), p.toWorld(6, 2.85, 3.2), Rays.Kind.BULLET);
        check(w != null && w.part() == null && w.carriage() == 2, "the wall between windows stops a bullet");
        check(!Rays.clear(level, t, p.toWorld(0, 2.85, 3.2), p.toWorld(6, 2.85, 3.2), Rays.Kind.LIGHT), "the wall stops light");
        Husk lit = husk(level, "lit", p.toWorld(0, 1.3, -4));
        ServerPlayer by = bot(level.getServer(), 1);
        TrainPhysics.place(by, 2, new Vec3(0, 1.3, 3), p.yaw + 180, 5);
        ItemStack lamp = new ItemStack(CombatItems.FLASHLIGHT.get());
        by.setItemInHand(InteractionHand.OFF_HAND, lamp);
        check(!LightSources.isLit(lit), "a flashlight that is off lights nothing");
        lamp.set(CombatItems.LIT, true);
        check(LightSources.isLit(lit), "a creature in the beam is lit");
        by.setYRot(p.yaw);
        by.setYHeadRot(p.yaw);
        check(!LightSources.isLit(lit), "a creature behind the lamp is not lit");
        by.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        lit.discard();
    }

    // ------------------------------------------------------------------ going down

    private static void downedPart(MinecraftServer server, Train t, ServerPlayer shooter, ServerPlayer mate) {
        ServerLevel level = server.overworld();
        if (clock == 5) {
            for (ServerPlayer p : List.of(shooter, mate)) {
                p.setGameMode(GameType.SURVIVAL);
            }
            TrainPhysics.place(shooter, 2, new Vec3(0, 1.3, 5), t.pose(2).yaw + 180, 0);
            TrainPhysics.place(mate, 2, new Vec3(0, 1.3, 1), t.pose(2).yaw + 180, 0);
            Interactions.register(Interactable.custom("test/button", 2, new AABB(-2, 1.2, -7, 2, 3, 7)).prompt("interact.lasttrain.turret")
                .enabledWhen(() -> buttonsOn).onUse(p -> buttons++));
        }
        if (clock == 90) {
            mate.hurt(level.damageSources().generic(), 500);
            check(Downed.isDown(mate) && mate.isAlive() && mate.getHealth() == 1, "500 damage puts the mate down, alive");
        }
        if (clock == 100) {
            crawlFrom = TrainPhysics.localPosition(mate);
        }
        if (clock == 140) {
            double v = TrainPhysics.localPosition(mate).distanceTo(crawlFrom) / 40;
            check(v > 0.02 && v < 0.09, "crawls at %.3f blocks per tick (walking is 0.216)", v);
            check(mate.getBbHeight() < 1, "lies down: %.2f high", mate.getBbHeight());
            buttonsOn = true;
        }
        if (clock == 175) {
            check(buttons == 1, "the shooter could press a button and the downed mate could not: %d presses", buttons);
            buttonsOn = false;
            Vec3 l = TrainPhysics.localPosition(mate);
            TrainPhysics.place(shooter, 2, new Vec3(l.x, 1.3, l.z + 1.6), t.pose(2).yaw + 180, 45);
            revivedAt = -1;
        }
        if (clock == 290) {
            check(revivedAt > 0 && !Downed.isDown(mate), "revived %d ticks after the rescuer arrived (hold is 60)", revivedAt - 175);
            check(Math.abs(mate.getHealth() - 8) < 1.5F, "gets up with %.1f health", mate.getHealth());
            check(Downed.isVulnerable(mate), "is vulnerable for a while");
            mate.invulnerableTime = 0;
            float before = mate.getHealth();
            mate.hurt(level.damageSources().generic(), 2);
            check(Math.abs(before - mate.getHealth() - 3) < 0.05F, "2 damage hurts for %.2f while vulnerable", before - mate.getHealth());
            shooter.getInventory().setItem(5, new ItemStack(CombatItems.MEDICAL_KIT.get()));
            mate.invulnerableTime = 0;
            mate.hurt(level.damageSources().generic(), 500);
            revivedAt = -1;
            kitRound = true;
            Vec3 l = TrainPhysics.localPosition(mate);
            TrainPhysics.place(shooter, 2, new Vec3(l.x, 1.3, l.z + 1.6), t.pose(2).yaw + 180, 45);
        }
        if (clock == 380) {
            check(revivedAt > 0 && !Downed.isDown(mate), "revived with a kit %d ticks after the rescuer arrived (hold is 30)", revivedAt - 290);
            check(shooter.getInventory().getItem(5).isEmpty(), "the kit is used up");
            mate.invulnerableTime = 0;
            mate.hurt(level.damageSources().generic(), 500);
            check(Downed.isDown(mate), "down again, and the client now drops its connection");
            TrainPhysics.place(shooter, 2, new Vec3(0, 1.3, 6.5), t.pose(2).yaw, 0); // too far to help
        }
        if (clock == 560) {
            check(mate != null && Downed.isDown(mate), "still down after reconnecting");
            if (mate != null) {
                check(mate.getForcedPose() != null && TrainPhysics.ride(mate).carriage == 2, "still lying, still in carriage %d", TrainPhysics.ride(mate).carriage);
            }
            wiped = -1;
            shooter.invulnerableTime = 0;
            shooter.hurt(level.damageSources().generic(), 500);
        }
        if (clock == 600) {
            check(wiped > 0, "TeamWiped came %d ticks after the last player went down", wiped - 560);
            if (PART.equals("all")) {
                next(level); // that the crew gets up by itself takes 12 s more; "downed" waits for it
            }
        }
        if (clock == 860) {
            check(!Downed.isDown(shooter) && !Downed.isDown(mate), "without a mission the crew gets up by itself");
            finish(server);
        }
    }

    // ------------------------------------------------------------------ the mounted gun

    private static void turretPart(ServerLevel level, Train t, ServerPlayer shooter, ServerPlayer mate) {
        if (clock == 5) {
            for (ServerPlayer p : List.of(shooter, mate)) {
                p.setGameMode(GameType.SURVIVAL);
            }
            t.setValue(MountedTurret.INSTALLED, 1);
            TrainPhysics.place(shooter, 3, new Vec3(0, 4.75, -3.9), t.pose(3).yaw, 10);
            TrainPhysics.place(mate, 3, new Vec3(1.7, 4.75, 1.6), t.pose(3).yaw + 150, 5);
            shooter.getInventory().add(new ItemStack(CombatItems.AMMO_TURRET.get(), 4));
            for (double s = 130; s < 300; s += 9) {
                husk(level, "beside", onGround(t, s, (s / 9 % 2 < 1 ? 1 : -1) * 13));
            }
        }
        if (clock == 60) {
            check(MountedTurret.isGunner(shooter), "the shooter mans the gun");
        }
        if (clock > 60) {
            hottest = Math.max(hottest, t.value(MountedTurret.HEAT));
            if (clock % 5 == 0) {
                TURRET_YAWS.add(t.value(MountedTurret.YAW));
            }
            Vec3 l = TrainPhysics.localPosition(shooter);
            if (t.s() < 330 && MountedTurret.isGunner(shooter) && (l == null || TrainPhysics.ride(shooter).carriage != 3 || Math.abs(l.y - 4.73) > 0.3)) {
                check(false, "the gunner left the seat: %s", l);
            }
        }
        if (MountedTurret.isGunner(shooter)) {
            stoodAt = -1;
        } else if (clock > 60 && stoodAt < 0) {
            stoodAt = clock;
            stoodS = t.s();
            stoodPlace = TrainPhysics.localPosition(shooter);
        }
        if (t.s() > 360) {
            Score s = SCORES.getOrDefault("turret", new Score());
            check(s.shots > 60 && s.hits >= s.shots * 0.75, "%d of %d turret shots hit", s.hits, s.shots);
            check(hottest >= 0.99F, "it overheats: hottest %.2f", hottest);
            float low = Float.MAX_VALUE;
            float high = -Float.MAX_VALUE;
            for (float y : TURRET_YAWS) {
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
            check(high - low > 40, "3/turret_yaw went from %.0f to %.0f", low, high);
            check(!MountedTurret.isGunner(shooter) && stoodS > 324 && stoodS < 335, "the sneak key, pressed at s 325, took the shooter off the gun at s %.0f", stoodS);
            Vec3 l = TrainPhysics.localPosition(shooter);
            check(l != null && stoodPlace != null && l.distanceTo(stoodPlace) > 0.5, "after that they walk again: %.2f blocks", l == null || stoodPlace == null ? -1 : l.distanceTo(stoodPlace));
            say("ammunition left %.0f, average tick %.2f ms", t.value(MountedTurret.AMMO), level.getServer().getAverageTickTimeNanos() / 1.0E6);
            next(level);
        }
    }
}
