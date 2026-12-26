package com.thelasttrain.creatures.boss;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.HitZones;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.creatures.Creature;
import com.thelasttrain.creatures.Population;
import com.thelasttrain.creatures.boss.brute.BruteAct;
import com.thelasttrain.creatures.boss.brute.BruteEntity;
import com.thelasttrain.creatures.boss.brute.Brutes;
import com.thelasttrain.creatures.boss.brute.Plate;
import com.thelasttrain.creatures.boss.colossus.Act;
import com.thelasttrain.creatures.boss.colossus.Colossus;
import com.thelasttrain.creatures.boss.colossus.ColossusEntity;
import com.thelasttrain.creatures.boss.colossus.ColossusState;
import com.thelasttrain.creatures.boss.colossus.ColossusTuning;
import com.thelasttrain.creatures.boss.colossus.Marks;
import com.thelasttrain.creatures.boss.colossus.WeakPoint;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.missions.Missions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Server half of the boss tests, enabled with -Dlasttrain.scenario=boss_colossus, boss_releases, boss_lane, boss_brute, boss_two or, with
 * the finished map as --world, boss_lab, boss_haven and boss_door. The first client is the camera (role bossgallery), a second one stands in for the crew (role bosstarget).
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class BossScenario {
    private static final String NAME = System.getProperty("lasttrain.scenario", "");
    private static final boolean ON = NAME.startsWith("boss_");
    private static final int PLAYERS = Integer.getInteger("lasttrain.players", 2);
    /** Where a run starts: chase, grapple, leap or tunnel. */
    private static final String FROM = System.getProperty("lasttrain.boss.from", NAME.equals("boss_two") ? "tunnel" : "chase");

    /** The end of chapter 7 as it is played: the chapter brings the Colossus and closes the blast door. */
    private static final boolean DOOR = NAME.equals("boss_door");

    private static int clock = -1;
    private static boolean over;
    private static int problems;
    private static ServerLevel level;
    private static ServerPlayer camera;
    private static ServerPlayer crew;
    private static final Map<String, Integer> SHOTS = new HashMap<>();
    private static double slowest;

    private BossScenario() {}

    // ------------------------------------------------------------------ helpers

    private static void check(boolean good, String what, Object... args) {
        String line = String.format(Locale.ROOT, what, args);
        if (good) {
            LastTrain.LOG.info("SCENARIO ok: {}", line);
        } else {
            LastTrain.LOG.error("SCENARIO problem: {}", line);
            problems++;
        }
    }

    private static void note(String what, Object... args) {
        LastTrain.LOG.info("SCENARIO {}", String.format(Locale.ROOT, what, args));
    }

    /** The server puts the camera there first, because it does not believe a client that jumps by itself. */
    private static void cam(String frame, double... v) {
        Vec3 at = new Vec3(v[0], v[1], v[2]);
        Train t = TrainManager.get(level).train();
        Entity boss = Colossus.get(level).entity() != null ? Colossus.get(level).entity() : Brutes.get(level).entity();
        if (frame.startsWith("t") && t != null) {
            at = t.pose(frame.charAt(1) - '0').toWorld(at);
        } else if (frame.equals("b") && boss != null) {
            at = at.yRot((float) -Math.toRadians(boss.getYRot())).add(boss.position());
        }
        camera.teleportTo(level, at.x, at.y - camera.getEyeHeight(), at.z, 0, 0);
        camera.sendSystemMessage(Component.literal(String.format(Locale.ROOT, "bossg cam %s %.2f %.2f %.2f %.2f %.2f %.2f", frame, v[0], v[1], v[2], v[3], v[4], v[5])));
    }

    private static void shot(String name) {
        int n = SHOTS.merge(name, 1, Integer::sum);
        if (n <= 3) {
            camera.sendSystemMessage(Component.literal("bossg shot " + name + "_" + n));
        }
    }

    private static void report(String name) {
        camera.sendSystemMessage(Component.literal("bossg report " + name));
    }

    /** A straight shot through the zones of an entity, as the combat module does it. Returns the name of the first zone hit. */
    private static HitZones.Zone ray(Entity e, Vec3 from, Vec3 to) {
        double a = Math.toRadians(e.getYRot());
        Vec3 f = new Vec3(-Math.sin(a), 0, Math.cos(a));
        Vec3 l = new Vec3(f.z, 0, -f.x);
        Vec3 o = from.subtract(e.position());
        Vec3 d = to.subtract(from).normalize();
        Vec3 lo = new Vec3(o.dot(l), o.y, o.dot(f));
        Vec3 ld = new Vec3(d.dot(l), d.y, d.dot(f));
        HitZones.Zone best = null;
        double near = Double.MAX_VALUE;
        for (HitZones.Zone z : ((HitZones) e).hitZones()) {
            double at = Rays.enter(z.box(), lo, ld, new double[3]);
            if (at >= 0 && at < near) {
                near = at;
                best = z;
            }
        }
        return best;
    }

    private static Vec3 centre(Entity e, HitZones.Zone z) {
        double a = Math.toRadians(e.getYRot());
        Vec3 c = z.box().getCenter();
        return e.position().add(new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(c.z)).add(new Vec3(Math.cos(a), 0, Math.sin(a)).scale(c.x)).add(0, c.y, 0);
    }

    private static HitZones.Zone zone(Entity e, String name) {
        return ((HitZones) e).hitZones().stream().filter(z -> z.name().equals(name)).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ running

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON || over) {
            return;
        }
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < PLAYERS || players.stream().anyMatch(p -> p.tickCount < 40)) {
                return;
            }
            level = event.getServer().overworld();
            camera = players.stream().filter(p -> p.getScoreboardName().endsWith("1")).findFirst().orElse(players.getFirst());
            crew = players.stream().filter(p -> p != camera).findFirst().orElse(null);
            camera.setGameMode(GameType.SPECTATOR);
            if (crew != null) {
                crew.setGameMode(GameType.SURVIVAL);
            }
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            level.setDayTime(Integer.getInteger("lasttrain.boss.time", 12700));
            clock = 0;
        }
        clock++;
        slowest = Math.max(slowest, clock > 100 ? event.getServer().getAverageTickTimeNanos() / 1.0E6 : 0);
        try {
            switch (NAME) {
                case "boss_colossus" -> colossus();
                case "boss_releases" -> releases();
                case "boss_brute" -> brute();
                case "boss_two" -> two();
                case "boss_lane" -> lane();
                case "boss_lab" -> lab();
                case "boss_haven" -> gate();
                case "boss_door" -> colossus();
                default -> throw new IllegalArgumentException("Unknown scenario " + NAME);
            }
        } catch (RuntimeException e) {
            LastTrain.LOG.error("SCENARIO failed", e);
            over = true;
        }
    }

    private static void end() {
        if (NAME.equals("boss_two") && !second) {
            report("severed");
            return;
        }
        note("average tick at its slowest %.1f ms", slowest);
        report("all");
        if (problems == 0) {
            LastTrain.LOG.info("SCENARIO finished");
        } else {
            LastTrain.LOG.error("SCENARIO failed with {} problems", problems);
        }
    }

    private static void command(String line) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), line);
    }

    private static Train start(double s) {
        TrainManager manager = TrainManager.get(level);
        Train t = manager.create("proto", s);
        TrainSystems.get(level).simulate(true);
        return t;
    }

    /** A new train is reset when its systems first see it, so this has to come a few ticks after {@link #start}. */
    private static void depart(Train t) {
        TrainSystems systems = TrainSystems.get(level);
        systems.newTrain();
        Upgrades.ALL.forEach(u -> systems.install(u, null));
        systems.sim().startAtOnce();
        t.setThrottle(1);
    }

    /** Keeps the stand-in on the roof of carriage 2, alive. Returns whether it has been hurt since the last call. */
    private static boolean keepCrew(Train t) {
        if (crew == null) {
            return false;
        }
        if (clock % 20 == 0 && TrainPhysics.ride(crew).carriage < 0) {
            TrainPhysics.place(crew, 2, new Vec3(0, 4.7, -2), t.pose(2).yaw + 90, 0);
        }
        boolean hurt = crew.getHealth() < 20;
        if (hurt && crew.getHealth() < 11) {
            crew.setHealth(20);
        }
        return hurt;
    }

    // ------------------------------------------------------------------ the whole fight

    private static ColossusState.Mode mode;
    private static int phase;
    private static Act act = Act.NONE;
    private static int since;
    private static double lowestHull = 1;
    private static boolean severed;
    private static int gripped;
    private static boolean hurtOnce;
    private static int doneAt = -1;
    private static final double[][] VIEWS = {{15, 5.5, 13, -9, 6.5, -2}, {1.0, 6.4, -6, -13, 8.0, 3}, {9, 2.6, 30, -8, 6.5, -4}, {-34, 3, 16, -10, 7, 0}};

    private static void colossus() {
        if (clock == 1 && DOOR) {
            command("lasttrain chapter 7");
        } else if (clock == 1) {
            start(FROM.equals("chase") ? 200 : 260);
        }
        Train t = TrainManager.get(level).train();
        Colossus c = Colossus.get(level);
        if (DOOR && clock <= 300) {
            if (clock == 20) {
                camera.setGameMode(GameType.SPECTATOR);
                crew.setGameMode(GameType.SURVIVAL);
                cam("t2", VIEWS[0]);
            } else if (clock == 280) {
                check(c.present(), "chapter 7 has brought the Colossus");
                command("lasttrain debug train 5740");
            } else if (clock == 300) {
                TrainManager.get(level).train().setThrottle(1);
            }
            return;
        }
        ColossusState s = c.state();
        if (!DOOR && clock == 5 && crew != null) {
            TrainPhysics.place(crew, 2, new Vec3(0, 4.7, -2), t.pose(2).yaw + 90, 0);
        }
        if (!DOOR && clock == 20) {
            depart(t);
            cam("t2", VIEWS[0]);
        }
        if (!DOOR && clock == 60) {
            c.fight(switch (FROM) {
                case "grapple" -> new Marks(330, 700, 1000, 1270, List.of(840.0));
                case "leap" -> new Marks(5000, 380, 680, 950, List.of(520.0));
                case "tunnel" -> new Marks(5000, 5000, 420, 690, List.of());
                default -> new Marks(560, 800, 1000, 1190, List.of(900.0)); // the test line ends at 1300
            }, -1, "colossus");
        }
        if (clock < 62) {
            return;
        }
        if (doneAt < 0) {
            keepCrew(t);
            hurtOnce |= crew != null && crew.hurtTime > 0;
        }
        for (int i = 0; i < 4; i++) {
            lowestHull = Math.min(lowestHull, t.value(i + "/hull", 1));
        }
        if (s.phase != phase || s.mode != mode) {
            note("s %.0f: phase %d, %s, train at %.1f m/s, rel %.1f, side %.1f", t.s(), s.phase, s.mode, t.speedMetresPerSecond(), s.rel, s.side);
            if (mode == ColossusState.Mode.GRAPPLE) {
                double held = (clock - since) / 20.0;
                double want = Act.GRAPPLE.contact + ColossusTuning.GET.grapple().seconds();
                check(c.lastRelease() == Colossus.Release.TIME && Math.abs(held - want) < 1.5, "it lets go by itself after %.1f s (%s)", held, c.lastRelease());
                TrainSystems.get(level).repairAll();
                t.setThrottle(1);
                report("grapple");
            }
            if (mode == ColossusState.Mode.CHASE && s.mode == ColossusState.Mode.TUNNEL) {
                report("chase");
            }
            phase = s.phase;
            mode = s.mode;
            since = clock;
        }
        int in = clock - since;
        ColossusEntity e = c.entity();
        if (e == null) {
            check(clock < 100 || s.mode == ColossusState.Mode.GONE, "the Colossus is in the world");
            if (DOOR && doneAt < 0) {
                check(gripped > 0 && severed, "the missions have taken it away after the door had cut its arm");
                doneAt = clock;
            }
            if (doneAt > 0 && clock > doneAt + 10) {
                end();
                over = true;
            }
            return;
        }
        if (s.act != act) {
            act = s.act;
            note("s %.0f: %s at carriage %d, rel %.1f, side %.1f", t.s(), act, s.carriage, s.rel, s.side);
            switch (act) {
                case SLAM -> cam("t" + s.carriage, 14, 7, 9 + s.grip.z, -5, 6, s.grip.z);
                case SWIPE -> cam(s.carriage < 0 ? "b" : "t" + s.carriage, s.carriage < 0 ? new double[] {-16, 6, 14, 0, 8, 0} : new double[] {-14, 7, 9 + s.grip.z, 5, 6, s.grip.z});
                case ROAR, FLINCH -> cam("b", 11, 5, 17, 0, 9, 0);
                case LEAP -> cam("t0", 6, 7, 26, 0, 9, -14);
                case GRIP -> cam("t3", 7, 5.5, -2, 0, 3, -13);
                case SEVER -> {
                    cam("t3", 3.5, 4.2, 1, 0.5, 2.6, -11);
                    report("tunnel");
                }
                default -> { }
            }
        }
        if (act != Act.NONE && act.contact > 0) {
            String n = act.name().toLowerCase(Locale.ROOT);
            if (s.actTicks == act.contactTick() * 6 / 10) {
                shot(n + "_a");
            } else if (s.actTicks == act.contactTick() + 2) {
                shot(n + "_b");
            } else if (s.actTicks == act.contactTick() + 14) {
                shot(n + "_c");
            }
        }
        switch (s.mode) {
            case CHASE -> {
                if (act == Act.NONE && in % 70 == 10) {
                    cam("t" + (in % 210 == 10 ? 2 : 1), VIEWS[in / 70 % VIEWS.length].clone());
                } else if (act == Act.NONE && in % 70 == 45) {
                    shot("chase_p" + s.phase);
                }
                if (s.phase == 1 && in > 340 && !s.burst(WeakPoint.SHOULDER_L) && in % 3 == 0 && crew != null) {
                    fire(e, WeakPoint.SHOULDER_L, t.pose(2).toWorld(0, 6.3, -2), 5);
                }
            }
            case GRAPPLE -> {
                if (in == 90) {
                    check(t.speedMetresPerSecond() < 3.3, "the train is held at %.1f m/s", t.speedMetresPerSecond());
                    check(t.value("0/engine_panel/fault") > 0.5F, "the engine panel is broken");
                    cam("t2", 11, 6, 11, -3, 6, 0);
                } else if (in == 110) {
                    shot("grapple_wide");
                    cam("t2", 0.4, 6.4, -6.5, -4.5, 8.2, 1.0);
                } else if (in == 130) {
                    shot("grapple_roof");
                    fire(e, WeakPoint.CHEST, t.pose(2).toWorld(1.2, 6.3, -3), 5);
                    check(s.health[WeakPoint.CHEST.ordinal()] < 1, "its chest can be hurt from the roof");
                    cam("b", 9, 3, 16, 0, 9, 0);
                } else if (in == 150) {
                    shot("grapple_front");
                } else if (in == 160) {
                    cam("t2", 2.2, 6.4, 7.5, 0, 5.2, 0);
                } else if (in == 190) {
                    shot("crawlers");
                    List<Creature> crawlers = Population.get(level).creatures().stream().filter(k -> k.getTags().contains("lt." + Colossus.CRAWLERS)).toList();
                    check(!crawlers.isEmpty(), "%d crawlers have dropped from its back", crawlers.size());
                    crawlers.forEach(k -> note("a crawler rides carriage %d at %s", TrainPhysics.ride(k).carriage, t.pose(s.carriage).toLocal(k.position())));
                    cam("t2", VIEWS[0]);
                }
            }
            case TUNNEL -> {
                if (in == 60) {
                    cam("b", 13, 4, 11, 0, 4, 2);
                } else if (in == 100) {
                    shot("crawl");
                    cam("t3", 0.3, 4.6, -3, 0, 3.5, -20);
                } else if (in == 118) {
                    shot("crawl_deck");
                }
                if (act == Act.GRIP && s.actTicks == 40) {
                    check(t.speedMetresPerSecond() < 6.6 || t.s() > (DOOR ? 6120 : 1200), "the arm slows the train to %.1f m/s", t.speedMetresPerSecond());
                    fire(e, WeakPoint.FOREARM, t.pose(3).toWorld(0, 2.9, -3), 5);
                    check(s.health[WeakPoint.FOREARM.ordinal()] < 1, "the arm can be hurt from the deck");
                }
                if (act == Act.GRIP && gripped++ == 0) {
                    note("grips the last carriage at s %.0f", t.s());
                }
            }
            case SEVERED -> {
                if (in == 1) {
                    check(lowestHull >= ColossusTuning.GET.hullFloor() - 0.02, "no hull fell below the floor: %.2f", lowestHull);
                    severed = true;
                    note("the arm is cut at s %.0f, the end of the train at %.0f", t.s(), t.s() - 67);
                    check(crew == null || hurtOnce || !FROM.equals("chase") || DOOR, "the stand-in on the roof was hit at least once");
                    check(gripped > 0, "the arm reached the train");
                    check(e.getTags().contains("lt.colossus"), "it carries the mission tag");
                } else if (in == 30 || in == 60 || in == 125) {
                    shot("claw");
                    if (DOOR && in == 60) {
                        Anchors.Anchor view = Anchors.get("tunnel.cam_blast_door");
                        cam("w", at(view.pos(), Anchors.get("tunnel.blast_door").pos().add(0, 3, 0)));
                    }
                } else if (DOOR && in == 95) {
                    shot("door");
                    Vec3 leaf = Anchors.get("tunnel.blast_door").pos().add(0, 2, 0);
                    check(!level.getBlockState(BlockPos.containing(leaf)).isAir(), "the blast door is closed: %s", level.getBlockState(BlockPos.containing(leaf)));
                } else if (in == 40) {
                    check(t.speedMetresPerSecond() > 8, "the train runs free again at %.1f m/s", t.speedMetresPerSecond());
                } else if (in == 150 && !DOOR) {
                    e.discard(); // what the mission action despawn does
                    doneAt = clock;
                }
            }
            default -> { }
        }
        if (doneAt > 0 && clock == doneAt + 2) {
            check(!c.present(), "despawning the entity ends the fight");
        }
    }

    private static void fire(ColossusEntity e, WeakPoint w, Vec3 from, float damage) {
        HitZones.Zone z = zone(e, w.id);
        if (z == null) {
            check(false, "%s has no hit zone", w.id);
            return;
        }
        HitZones.Zone hit = ray(e, from, centre(e, z));
        if (hit == null || !hit.name().equals(w.id)) {
            note("a shot at %s from %.0f blocks meets %s", w.id, from.distanceTo(centre(e, z)), hit == null ? "nothing" : hit.name());
            return;
        }
        boolean open = Colossus.get(level).state().open(w);
        if (SHOTS.merge("fire " + w.id, 1, Integer::sum) == 1) {
            check(hit.damage() == (open ? 1 : ColossusTuning.GET.closedShare()), "a shot reaches %s from %.0f blocks, open %s", w.id, from.distanceTo(centre(e, z)), open);
        }
        e.struck(level, hit.name(), damage * hit.damage());
    }

    // ------------------------------------------------------------------ other ways out, checkpoints

    private static int stage;
    private static CompoundTag kept;

    private static void next() {
        stage++;
        since = clock;
    }

    private static void releases() {
        Train t = TrainManager.get(level).train();
        Colossus c = Colossus.get(level);
        ColossusState s = c.state();
        int in = clock - since;
        if (clock == 1) {
            t = start(300);
            since = clock;
        } else if (clock == 10) {
            cam("t1", 6, 7, 0, 0, 7, -20);
        } else if (clock == 200) {
            depart(t);
        }
        keepCrew(t);
        switch (stage) {
            case 0 -> {
                if (in == 40) {
                    JsonObject p = new JsonObject();
                    p.addProperty("anchor", "canyon.colossus_spawn");
                    p.addProperty("boss_id", "colossus");
                    c.reveal(t.pose(2).toWorld(-24, 0, 0), t.pose(2).yaw + 90, "colossus");
                    check(s.phase == 0, "no phase during the reveal");
                    cam("w", at(t.pose(1).toWorld(6, 7, 0), t.pose(2).toWorld(-24, 8, 0)));
                } else if (in == 90 || in == 140 || in == 175 || in == 205 || in == 230) {
                    shot("emerge_" + in);
                    float before = t.value("2/hull", 1);
                    check(before == 1, "the reveal harms nothing");
                } else if (in == 245) {
                    c.fight(Marks.NONE, -1, "colossus");
                    c.phase(2);
                    next();
                }
            }
            case 1 -> { // burst chest
                if (s.mode == ColossusState.Mode.GRAPPLE && s.actTicks > 60 && !s.burst(WeakPoint.CHEST)) {
                    c.entity().struck(level, WeakPoint.CHEST.id, 40);
                }
                if (s.mode == ColossusState.Mode.CHASE && c.lastRelease() != null) {
                    check(c.lastRelease() == Colossus.Release.WEAK_POINT, "bursting the chest frees the train (%s)", c.lastRelease());
                    check(s.act == Act.FLINCH, "it flinches");
                    cam("b", 10, 5, 15, 0, 9, 0);
                    next();
                } else if (in > 20 * 40) {
                    check(false, "no release by the weak point");
                    next();
                }
            }
            case 2 -> {
                if (in == 8) {
                    shot("flinch");
                } else if (in == 60) {
                    TrainSystems.get(level).repairAll();
                    c.fight(Marks.NONE, -1, "colossus");
                    c.phase(2);
                    check(BossModule.phase(level, true) == 2, "phase 2 on request");
                    next();
                }
            }
            case 3 -> { // repair and boost
                if (s.mode == ColossusState.Mode.GRAPPLE && s.actTicks == 80) {
                    TrainSystems.get(level).sim().boost();
                    check(t.value("0/engine_panel/fault") > 0.5F, "broken panel");
                } else if (s.mode == ColossusState.Mode.GRAPPLE && s.actTicks == 100) {
                    check(s.mode == ColossusState.Mode.GRAPPLE, "boost alone does not free the train while the panel is broken");
                    TrainSystems.get(level).repair("0/engine_panel", true);
                    TrainSystems.get(level).sim().grantBoost(1);
                    TrainSystems.get(level).sim().boost();
                }
                if (s.mode == ColossusState.Mode.CHASE && c.lastRelease() != null) {
                    check(c.lastRelease() == Colossus.Release.POWER, "repairing and boosting frees the train (%s)", c.lastRelease());
                    next();
                } else if (in > 20 * 40) {
                    check(false, "no release by boosting");
                    next();
                }
            }
            case 4 -> {
                if (in == 40) {
                    c.entity().struck(level, WeakPoint.SHOULDER_R.id, 100);
                    c.phase(3);
                } else if (in == 200) {
                    check(s.side > 8, "it has leapt to the other side: %.1f", s.side);
                    kept = new Colossus.Checkpoint().save(level);
                    c.phase(2);
                } else if (in == 300) {
                    CompoundTag empty = new CompoundTag();
                    new Colossus.Checkpoint().load(level, empty, 1);
                    check(!c.present() && c.entity() == null, "a new adventure has no Colossus");
                } else if (in == 340) {
                    check(t.speedMetresPerSecond() > 5, "and no speed limit is left behind: %.1f m/s", t.speedMetresPerSecond());
                    new Colossus.Checkpoint().load(level, kept, 1);
                } else if (in == 345) {
                    check(s.phase == 3 && s.lane() == 1 && s.health[1] < 1 && c.entity() != null, "a retake finds it in phase 3, on the left, wounded: %d %d %.2f",
                        s.phase, s.lane(), s.health[1]);
                } else if (in == 400) {
                    cam("b", 11, 5, 17, 0, 9, 0);
                } else if (in == 430) {
                    shot("retake");
                    JsonObject p = new JsonObject();
                    p.addProperty("boss_id", "colossus");
                    p.addProperty("at_least", 3);
                    check(ConditionRegistry.test("boss_phase", new MissionContext(level, 7, "test"), p), "condition boss_phase");
                    c.leave();
                } else if (in == 440) {
                    end();
                    over = true;
                }
            }
            default -> { }
        }
    }

    private static double[] at(Vec3 a, Vec3 b) {
        return new double[] {a.x, a.y, a.z, b.x, b.y, b.z};
    }

    // ------------------------------------------------------------------ on the real line, through the real anchors

    private static int placed;

    /** A strip of ground beside the main line with watch towers standing in the way, inside the canyon's destruction zone. */
    private static void lane() {
        double first = 4880;
        double last = 5230;
        var route = com.thelasttrain.railway.RailRoute.get("main");
        if (clock <= 35) { // ten blocks of line at a time, so that no tick takes long
            for (double s = first + (clock - 1) * 10; s < first + clock * 10; s += 0.7) {
                double y = Math.floor(route.position(s).y) - 0.5;
                for (double side = -32; side <= 8; side += 0.7) {
                    Vec3 p = route.pointAt(s, side, 0);
                    level.setBlock(BlockPos.containing(p.x, y, p.z), (Math.abs(side) < 3 ? Blocks.GRAVEL : Blocks.COARSE_DIRT).defaultBlockState(), 2);
                }
            }
            return;
        }
        MissionContext mission = new MissionContext(level, 7, "test");
        if (clock == 36) {
            for (double s = 5060; s < 5140; s += 26) {
                for (int x = -2; x <= 2; x++) {
                    for (int z = -2; z <= 2; z++) {
                        for (int y = 0; y < 13; y++) {
                            boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2;
                            if (edge && (y % 4 == 0 || Math.abs(x) == 2 && Math.abs(z) == 2)) {
                                Vec3 p = route.pointAt(s, -21, 0);
                                level.setBlock(BlockPos.containing(p).offset(x, y, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                                placed++;
                            }
                        }
                    }
                }
            }
            TrainManager.get(level).create("main", 4960);
            return;
        }
        if (clock == 45) {
            depart(TrainManager.get(level).train());
            cam("t2", VIEWS[0]);
            JsonObject p = new JsonObject();
            p.addProperty("anchor", "canyon.colossus_spawn");
            p.addProperty("boss_id", "colossus");
            ActionRegistry.run("spawn_boss", mission, p);
        }
        Train t = TrainManager.get(level).train();
        Colossus c = Colossus.get(level);
        keepCrew(t);
        if (clock < 46) {
            return;
        }
        if (clock == 60) {
            check(c.present() && c.state().phase == 1 && c.state().lane() == -1, "spawn_boss brings it to the lane on the right");
            cam("b", -13, 6, 16, 0, 7, 0);
        }
        int gone = WorldJournal.get(level).size();
        if (clock > 60 && gone > 40 && stage == 0) {
            shot("crush");
            next();
        } else if (stage == 1 && clock - since == 12) {
            shot("crush");
        }
        if (c.state().phase != phase) {
            phase = c.state().phase;
            note("s %.0f: phase %d, %d blocks broken", t.s(), phase, gone);
        }
        if (c.state().phase == 2 && stage < 2) {
            check(Math.abs(t.s() - Anchors.get("canyon.phase2_trigger").s()) < 3, "phase 2 starts at its mark: %.0f", t.s());
            check(gone > 40, "it ran through the towers: %d of %d blocks", gone, placed);
            stage = 2;
            since = clock;
        }
        if (stage == 2 && clock - since == 60) {
            check(WorldJournal.restoreZone(level, "canyon.colossus_lane_right") == gone, "a retake puts every block back");
            c.leave();
            end();
            over = true;
        } else if (clock > 20 * 50) {
            check(false, "phase 2 never came");
            end();
            over = true;
        }
    }

    // ------------------------------------------------------------------ the Brute

    private static BruteAct did = BruteAct.NONE;
    private static final Map<BruteAct, Integer> COUNT = new HashMap<>();
    private static Vec3 centre;
    private static Vec3 east;
    private static Vec3 north;
    private static int crashes;
    private static int broken;
    private static boolean aliveOnce;

    private static Vec3 spot(double x, double y, double z) {
        return centre.add(east.scale(x)).add(north.scale(z)).add(0, y, 0);
    }

    /** A yard with pillars and a wall inside the real arena, because only there may anything break. */
    private static void yard(boolean open) {
        Anchors.Anchor a = Anchors.get("military.brute_arena");
        var route = com.thelasttrain.railway.RailRoute.get("main");
        double s = (a.track().minX + a.track().maxX) / 2;
        Vec3 rail = route.position(s);
        centre = route.pointAt(s, -26, 0);
        centre = new Vec3(centre.x, Math.floor(rail.y), centre.z);
        north = route.tangent(s).multiply(1, 0, 1).normalize();
        east = new Vec3(north.z, 0, -north.x);
        for (double x = -21; x <= 21; x += 0.5) {
            for (double z = open ? -58 : -36; z <= 36; z += 0.5) {
                level.setBlock(BlockPos.containing(spot(x, -0.5, z)), Blocks.GRAY_CONCRETE.defaultBlockState(), 2);
                if (!open && Math.abs(z) > 34.5) {
                    for (int y = 0; y < 6; y++) {
                        level.setBlock(BlockPos.containing(spot(x, y + 0.5, z)), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    }
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            BlockPos b = BlockPos.containing(spot(i % 2 == 0 ? -6 : 6, 0.5, -16 + 16 * (i / 2)));
            for (int y = 0; y < 7; y++) {
                for (int k = 0; k < 4; k++) {
                    level.setBlock(b.offset(k & 1, y, k >> 1), Blocks.POLISHED_ANDESITE.defaultBlockState(), 2);
                }
            }
        }
    }

    private static BlockPos pillar(int i) {
        return BlockPos.containing(spot(i % 2 == 0 ? -6 : 6, 2.5, -16 + 16 * (i / 2)));
    }

    private static void put(double x, double z) {
        Vec3 p = spot(x, 0.02, z);
        crew.teleportTo(level, p.x, p.y, p.z, 0, 0);
        crew.setHealth(20);
    }

    // ------------------------------------------------------------------ the arm and the door, then the last Brute on open ground

    private static boolean second;
    private static boolean entered;
    private static boolean strayed;
    private static int shots;
    private static final String TAG = "haven_brute";

    private static void two() {
        if (second) {
            haven();
            return;
        }
        colossus();
        if (over) {
            over = false;
            second = true;
            clock = stage = since = 0;
        }
    }

    /** No walls, no cell, no plates, and it starts outside its arena, as at Haven Point. */
    private static void haven() {
        Anchors.Anchor arena = Anchors.get("military.brute_arena");
        Brutes b = Brutes.get(level);
        if (clock == 1) {
            yard(true);
            put(0, 6);
            cam("w", at(spot(15, 7, 14), spot(0, 2, -20)));
        }
        if (clock == 100) {
            b.spawn(spot(0, 0.05, -54), (float) Math.toDegrees(Math.atan2(-north.x, north.z)), arena, TAG, false);
        }
        BruteEntity e = b.entity();
        if (clock <= 100) {
            return;
        }
        if (crew.getHealth() < 9) {
            crew.setHealth(20);
        }
        if (stage < 3 && clock % 20 == 0 && crew.position().distanceTo(spot(0, 0, 0)) > 17) {
            note("the stand-in was thrown to %.0f blocks and is put back", crew.position().distanceTo(spot(0, 0, 0)));
            put(0, 6);
        }
        if (e != null && e.isAlive()) {
            entered |= arena.contains(e.position());
            strayed |= entered && !arena.contains(e.position()) || e.getY() < centre.y - 1;
            if (e.act() != did) {
                did = e.act();
                COUNT.merge(did, 1, Integer::sum);
                note("%.1f s: %s in phase %d, health %.0f of %.0f, at %.1f from the player", (clock - 100) / 20.0, did, e.phase(), e.getHealth(), e.getMaxHealth(), e.distanceTo(crew));
                if (did == BruteAct.SWIPE || did == BruteAct.SLAM) {
                    cam("b", 4.5, 2.6, 7, 0, 2, 0);
                }
            }
            if (did == BruteAct.SWIPE && e.actTicks() == did.contactTick() + 2) {
                shot("haven_swipe");
            } else if (did == BruteAct.NONE && e.actTicks() == 15) {
                shot("haven_walk");
            }
        }
        switch (stage) {
            case 0 -> {
                if (e != null) {
                    check(!e.has(Plate.LEFT) && !e.has(Plate.RIGHT) && !e.has(Plate.CHEST) && e.phase() == 2 && e.act() == BruteAct.ROAR, "it comes without plates, in phase 2, with a roar");
                    check(!arena.contains(e.position()), "it starts outside its arena");
                    check(zone(e, "core") != null, "its core lies open");
                    next();
                } else if (clock > 700) {
                    check(false, "it never came");
                    over = true;
                    end();
                }
            }
            case 1 -> {
                if (COUNT.getOrDefault(BruteAct.SWIPE, 0) > 0 && clock - since > 20 * 18 || clock - since > 20 * 45) {
                    check(entered, "it has walked into the arena");
                    check(COUNT.getOrDefault(BruteAct.SWIPE, 0) > 0, "it swipes: %s", COUNT);
                    next();
                }
            }
            case 2 -> {
                if (e == null || !e.isAlive()) {
                    check(e != null && e.act() == BruteAct.DEATH, "it dies after %d hits in %.0f s", shots, (clock - since) / 20.0);
                    check(!strayed, "it never left the arena and never fell");
                    next();
                } else if (clock % 3 == 0) {
                    HitZones.Zone z = zone(e, "core");
                    HitZones.Zone hit = z == null ? null : ray(e, crew.getEyePosition(), centre(e, z));
                    if (hit != null && hit.damage() > 0) {
                        shots++;
                        e.struck(level.damageSources().playerAttack(crew), hit.name(), 9 * hit.damage());
                    }
                }
            }
            case 3 -> {
                if (clock - since == 30) {
                    JsonObject p = new JsonObject();
                    p.addProperty("tag", TAG);
                    check(ConditionRegistry.test("entity_dead", new MissionContext(level, 8, "test"), p), "the missions see that it is dead");
                    b.spawn(spot(0, 0.05, -30), 0, arena, TAG, false);
                    check(b.entity() != null, "another one comes");
                    ActionRegistry.run("despawn", new MissionContext(level, 8, "test"), p);
                } else if (clock - since > 30 && (b.entity() == null || clock - since > 20 * 32)) {
                    check(b.entity() == null && b.phase() == 0, "despawn takes it away after %.0f s", (clock - since - 30) / 20.0);
                    over = true;
                    end();
                }
            }
            default -> { }
        }
    }

    /** Whether a bullet from the stand-in's eyes reaches the Brute: no block in the way, and a zone that takes damage. */
    private static HitZones.Zone reachable(BruteEntity e) {
        Vec3 eye = crew.getEyePosition();
        for (String name : new String[] {"core", "armor_chest", "body", "head"}) {
            HitZones.Zone z = zone(e, name);
            if (z == null) {
                continue;
            }
            Vec3 to = centre(e, z);
            HitZones.Zone hit = ray(e, eye, to);
            if (hit != null && level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, crew)).getType() == HitResult.Type.MISS) {
                return hit;
            }
        }
        return null;
    }

    private static int seen;
    private static double nearest = 999;
    private static int corner;
    private static int blows;
    private static float health = 20;

    /** Blows throw the stand-in about; every two seconds it goes back to where the test wants it. */
    private static void hold(Vec3 at, double most) {
        if (clock % 40 == 0 && crew.position().distanceTo(at) > most) {
            crew.teleportTo(level, at.x, at.y, at.z, 0, 0);
        }
    }

    /** Keeps the stand-in alive and counts what it feels. */
    private static void nurse() {
        blows += crew.getHealth() < health - 2 ? 1 : 0;
        if (crew.getHealth() < 13) {
            crew.setHealth(20);
        }
        health = crew.getHealth();
    }

    /** Chapter 8 on the finished map: the winch brings the Brute without its plates, it fights in its arena, and it leaves when the gate is open. */
    private static void gate() {
        Brutes b = Brutes.get(level);
        BruteEntity e = b.entity();
        Anchors.Anchor arena = Anchors.get("haven.brute_arena");
        if (clock == 1) {
            command("lasttrain chapter 8");
        }
        if (clock == 120) {
            check(Missions.get(level).running() && Missions.get(level).chapter() == 8, "chapter 8 runs");
            camera.setGameMode(GameType.SPECTATOR);
            crew.setGameMode(GameType.SURVIVAL);
            crew.teleportTo(level, arena.pos().x, arena.pos().y + 0.2, arena.pos().z, 0, 0);
            cam("w", at(arena.pos().add(0, 9, 0).lerp(Anchors.get("haven.brute_spawn").pos(), -0.35), Anchors.get("haven.brute_spawn").pos().add(0, 1.5, 0)));
        }
        if (clock == 200) {
            var machine = Missions.get(level).machine();
            machine.touch("haven.harbour_generator");
            machine.chapter().usables().stream().filter(u -> u.anchor().equals("haven.gate_winch")).forEach(machine::use);
        }
        if (clock <= 200) {
            return;
        }
        nurse();
        if (stage < 2 && clock % 20 == 0 && !arena.contains(crew.position())) {
            note("the stand-in is out of the arena at %.1f %.1f %.1f and is put back", crew.getX(), crew.getY(), crew.getZ());
            crew.teleportTo(level, arena.pos().x, arena.pos().y + 0.2, arena.pos().z, 0, 0);
        }
        if (e != null && e.isAlive()) {
            nearest = Math.min(nearest, e.distanceTo(crew));
            seen += clock % 5 == 0 && reachable(e) != null ? 1 : 0;
            entered |= arena.contains(e.position());
            strayed |= entered && !arena.contains(e.position());
            if (e.act() != did || clock % 60 == 0) {
                if (e.act() != did) {
                    COUNT.merge(e.act(), 1, Integer::sum);
                }
                did = e.act();
                note("%.1f s: %s in phase %d at %.1f %.1f %.1f, %.1f from the player, in the arena: %s, can be shot: %s", (clock - 200) / 20.0, did, e.phase(),
                    e.getX(), e.getY(), e.getZ(), e.distanceTo(crew), arena.contains(e.position()), reachable(e) != null);
            }
            if (did == BruteAct.SWIPE && e.actTicks() == did.contactTick() + 2) {
                shot("gate_swipe");
            }
        }
        switch (stage) {
            case 0 -> {
                if (e != null) {
                    check(e.position().distanceTo(Anchors.get("haven.brute_spawn").pos()) < 1.5 && level.noCollision(e, e.getBoundingBox().deflate(0.3)), "it comes at its place with room for its body, %.1f s after the winch", (clock - 200) / 20.0);
                    check(!e.has(Plate.LEFT) && !e.has(Plate.RIGHT) && !e.has(Plate.CHEST) && e.phase() == 2, "it has no plates and is angry");
                    next();
                } else if (clock > 200 + 20 * 15) {
                    check(false, "it never came");
                    over = true;
                    end();
                }
            }
            case 1 -> {
                if (clock - since == 20) {
                    shot("gate_arrival");
                }
                if (clock - since == 100) {
                    cam("b", 4.5, 3, 8, 0, 2, 0);
                }
                if (clock - since > 20 * 45) {
                    check(entered && !strayed, "it has come into its arena and stayed there");
                    check(nearest < 4, "it has come to the player: nearest %.1f", nearest);
                    check(COUNT.getOrDefault(BruteAct.SWIPE, 0) > 0 && blows > 3, "what it did: %s, %d blows felt", COUNT, blows);
                    check(seen > 0, "it could be shot at %d of the moments looked at", seen);
                    Vec3 winch = Anchors.get("haven.gate_winch").pos();
                    crew.teleportTo(level, winch.x, winch.y + 0.2, winch.z, 0, 0);
                    nearest = 999;
                    next();
                }
            }
            case 2 -> {
                if (e == null || clock - since > 20 * 50) {
                    check(e == null, "it leaves when the gate opens, %.0f s after somebody went to the winch", (clock - since) / 20.0);
                    check(nearest > 40, "it did not come to the winch: nearest %.0f", nearest);
                    over = true;
                    end();
                }
            }
            default -> { }
        }
    }

    /** Chapter 4 on the finished map: the switch lets the Brute out, it comes for somebody in the generator room, then for somebody up in the yard. */
    private static void lab() {
        Brutes b = Brutes.get(level);
        BruteEntity e = b.entity();
        if (clock == 1) {
            command("lasttrain chapter 4");
        }
        if (clock == 40) { // or the missions bring everybody back aboard who is left behind by it
            command("lasttrain debug train 2400");
            TrainManager.get(level).train().setThrottle(0);
        }
        if (clock == 120) {
            check(Missions.get(level).running() && Missions.get(level).chapter() == 4, "chapter 4 runs");
            camera.setGameMode(GameType.SPECTATOR);
            crew.setGameMode(GameType.SURVIVAL);
            Vec3 at = Anchors.get("military.generator_switch").pos();
            crew.teleportTo(level, at.x, at.y, at.z, 0, 0);
            Vec3 eye = Anchors.get("military.cam_brute_breach").pos();
            cam("w", at(eye.add(4, 1.5, 0), Anchors.get("military.brute_containment").pos().add(0, 1.8, 0)));
        }
        if (clock == 200) {
            Missions.get(level).machine().touch("military.generator_switch");
        }
        if (clock <= 200) {
            return;
        }
        nurse();
        if (e != null && e.isAlive()) {
            nearest = Math.min(nearest, e.distanceTo(crew));
            HitZones.Zone hit = clock % 5 == 0 ? reachable(e) : null;
            seen += hit == null ? 0 : 1;
            if (e.act() != did || clock % 60 == 0) {
                if (e.act() != did) {
                    COUNT.merge(e.act(), 1, Integer::sum);
                }
                did = e.act();
                note("%.1f s: %s in phase %d at %.1f %.1f %.1f, %.1f from the player at %.1f %.1f %.1f, health %.0f, can be shot: %s", (clock - 200) / 20.0, did, e.phase(),
                    e.getX(), e.getY(), e.getZ(), e.distanceTo(crew), crew.getX(), crew.getY(), crew.getZ(), e.getHealth(), reachable(e) != null);
            }
        }
        switch (stage) {
            case 0 -> {
                if (e != null) {
                    Vec3 cell = Anchors.get("military.brute_containment").pos();
                    check(e.position().distanceTo(cell) < 1 && level.noCollision(e, e.getBoundingBox().deflate(0.3)), "it comes in its cell and is not inside a wall, %.1f s after the switch", (clock - 200) / 20.0);
                    check(level.getEntitiesOfClass(LivingEntity.class, crew.getBoundingBox().inflate(45), x -> x instanceof Enemy).contains(e), "the bots can find it");
                    next();
                } else if (clock > 200 + 20 * 15) {
                    check(false, "it never came");
                    over = true;
                    end();
                }
            }
            case 1 -> {
                if (clock - since == 25 || clock - since == 70) {
                    shot("lab_breach");
                }
                if (clock - since == 90) {
                    cam("b", 3.5, 2.8, 7, 0, 2, 0);
                }
                if (clock - since == 130) {
                    shot("lab_hall");
                }
                if (nearest < 5 && corner == 0) { // the narrow place between generator and consoles, where it once stood still
                    corner = clock;
                    COUNT.clear();
                    blows = 0;
                    note("the stand-in goes to the consoles beside the generator");
                }
                Vec3 desk = Anchors.get("military.generator_switch").pos();
                if (corner > 0) {
                    hold(desk.add(2.4, 0, 1.5), 1.5);
                } else {
                    hold(desk, 4);
                }
                if (corner > 0 && clock - corner > 20 * 40 || clock - since > 20 * 80) {
                    check(corner > 0, "it comes to somebody in the generator room: nearest %.1f blocks", nearest);
                    check(COUNT.getOrDefault(BruteAct.SWIPE, 0) >= 3 && blows >= 4, "it fights beside the generator: %s, %d blows felt in 40 s", COUNT, blows);
                    check(seen > 0, "it could be shot from there at %d of the moments looked at", seen);
                    Vec3 up = Anchors.get("military.lab_entrance").pos();
                    crew.teleportTo(level, up.x, up.y, up.z, 0, 0);
                    check(Anchors.get("military.brute_arena").contains(up), "the top of the stairs is in its arena");
                    nearest = 999;
                    seen = 0;
                    next();
                }
            }
            case 2 -> {
                hold(Anchors.get("military.lab_entrance").pos(), 6);
                if (clock - since > 20 && nearest < 5 && e != null && e.getY() > 68 || clock - since > 20 * 70) {
                    check(nearest < 5 && e != null && e.getY() > 68, "it comes up into the yard after %.0f s: nearest %.1f blocks", (clock - since) / 20.0, nearest);
                    cam("b", 4.5, 2.8, 7, 0, 2, 0);
                    next();
                }
            }
            case 3 -> {
                if (clock - since == 30) {
                    shot("lab_yard");
                }
                if (e != null && e.getY() < 68) { // it did not come up: the fight ends in the hall
                    hold(Anchors.get("military.cam_brute_breach").pos().add(0, -1.4, 0), 5);
                }
                if (e == null || !e.isAlive()) {
                    check(e != null && e.act() == BruteAct.DEATH, "it dies after %d hits in %.0f s", shots, (clock - since) / 20.0);
                    next();
                } else if (clock - since > 20 * 60) {
                    check(false, "it is still alive after %d hits", shots);
                    next();
                } else if (clock % 3 == 0) {
                    HitZones.Zone hit = reachable(e);
                    if (hit != null) {
                        shots++;
                        e.struck(level.damageSources().playerAttack(crew), hit.name(), 14 * hit.damage());
                    }
                }
            }
            case 4 -> {
                if (clock - since == 40) {
                    check(Missions.get(level).sequence() == null || !Missions.get(level).sequence().equals("brute"), "the missions have seen that it is dead");
                    over = true;
                    end();
                }
            }
            default -> { }
        }
    }

    private static void brute() {
        if (clock == 1) {
            yard(false);
            put(6, 16);
            camera.teleportTo(level, centre.x, centre.y + 5, centre.z, 0, 0);
            cam("w", at(spot(16, 6, -4), spot(4, 2, 0)));
        }
        Brutes b = Brutes.get(level);
        if (clock == 60) {
            b.spawn(spot(6, 0.05, -26), (float) Math.toDegrees(Math.atan2(-north.x, north.z)), Anchors.get("military.brute_arena"), "brute", true);
        }
        BruteEntity e = b.entity();
        if (clock < 62) {
            return;
        }
        if (!aliveOnce) {
            if (e != null) {
                aliveOnce = true;
                check(e.act() == BruteAct.ROAR, "the Brute arrives with a roar, %.1f s after it was sent", (clock - 60) / 20.0);
            } else if (clock > 60 + 20 * 30) {
                check(false, "the Brute never arrived");
                aliveOnce = true;
            }
            return;
        }
        if (e == null) {
            check(stage >= 9, "it stays in the world until it is dead");
            check(clock - since > 100, "its body stayed for %.1f s", (clock - since) / 20.0);
            end();
            over = true;
            return;
        }
        if (crew.getHealth() < 9) {
            crew.setHealth(20);
        }
        BruteAct now = e.act();
        if (now != did) {
            did = now;
            COUNT.merge(now, 1, Integer::sum);
            note("%.1f s: %s in phase %d, health %.0f of %.0f, at %.1f from the player", (clock - 60) / 20.0, now, e.phase(), e.getHealth(), e.getMaxHealth(), e.distanceTo(crew));
            if (now != BruteAct.NONE && now != BruteAct.CHARGE) {
                cam("b", now == BruteAct.IMPACT || now == BruteAct.STUNNED ? new double[] {5, 2.4, -5, 0, 2, 1.5} : new double[] {4.5, 2.6, 7, 0, 2, 0});
            } else if (now == BruteAct.CHARGE) {
                cam("b", 5, 3, 8, 0, 1.6, 0);
            }
            crashes += now == BruteAct.IMPACT ? 1 : 0;
        }
        String n = now.name().toLowerCase(Locale.ROOT);
        int half = switch (now) {
            case TELEGRAPH -> 22;
            case CHARGE -> 12;
            case IMPACT -> 6;
            case STUNNED -> 24;
            case SLAM, SWIPE, ROAR -> now.contactTick() + 2;
            case STAGGER -> 12;
            case DEATH -> 60;
            case NONE -> 15;
        };
        if (e.actTicks() == half) {
            shot("brute_" + n);
        }
        Vec3 eye = crew.getEyePosition();
        switch (stage) {
            case 0 -> { // runs through the pillars between it and the player, then into the wall
                if (level.getBlockState(pillar(1)).isAir()) {
                    check(true, "a pillar in its way is smashed");
                    check(WorldJournal.get(level).size() > 0, "and written down for retakes: %d blocks", WorldJournal.get(level).size());
                    cam("w", at(e.position().add(east.scale(9)).add(0, 4, 0), e.position().add(0, 2, 0)));
                    next();
                } else if (clock > 60 + 20 * 50) {
                    check(false, "no pillar was smashed");
                    next();
                }
            }
            case 1 -> {
                if (clock - since == 12) {
                    shot("brute_smash");
                }
                if (crashes > 0) {
                    check(now == BruteAct.IMPACT || now == BruteAct.STUNNED, "a wall stops it");
                    next();
                } else if (now != BruteAct.CHARGE && clock - since == 40) {
                    put(0, 30);
                } else if (clock - since > 20 * 25) {
                    check(false, "it never ran into a wall");
                    next();
                }
            }
            case 2, 4, 6 -> {
                Plate p = Plate.values()[broken];
                HitZones.Zone z = zone(e, p.id);
                if (z == null) {
                    check(!e.has(p), "%s breaks off, now %s, phase %d", p.id, e.act(), e.phase());
                    broken++;
                    next();
                } else if (clock % 3 == 0) {
                    Vec3 out = centre(e, z).subtract(e.position().add(0, z.box().getCenter().y, 0)).normalize().scale(8);
                    HitZones.Zone hit = ray(e, centre(e, z).add(out), centre(e, z));
                    if (hit != null && hit.name().equals(p.id)) {
                        e.struck(level.damageSources().playerAttack(crew), hit.name(), 12 * hit.damage());
                    } else if (clock % 30 == 0) {
                        note("a shot at %s meets %s", p.id, hit == null ? "nothing" : hit.name());
                    }
                }
            }
            case 3, 5, 7 -> {
                if (clock - since > 20 * 9) {
                    next();
                }
            }
            case 8 -> {
                check(zone(e, "core") != null, "its core lies open");
                CompoundTag saved = new Brutes.Checkpoint().save(level);
                new Brutes.Checkpoint().load(level, new CompoundTag(), 1);
                check(b.entity() == null, "an empty checkpoint has no Brute");
                new Brutes.Checkpoint().load(level, saved, 1);
                b.tick();
                e = b.entity();
                check(e != null && !e.has(Plate.CHEST) && e.phase() == 3 && e.getTags().contains("lt.brute"), "a retake finds it without plates, in phase 3");
                if (e != null) {
                    e.struck(level.damageSources().playerAttack(crew), "core", 5000);
                    check(!e.isAlive() && e.act() == BruteAct.DEATH, "it can be killed");
                }
                next();
            }
            case 9 -> {
                if (clock - since == 40) {
                    int back = WorldJournal.restoreZone(level, "military.brute_arena");
                    check(!level.getBlockState(pillar(1)).isAir(), "the pillars stand again after a retake: %d blocks", back);
                    note("acts seen: %s", COUNT);
                    check(COUNT.keySet().containsAll(List.of(BruteAct.ROAR, BruteAct.TELEGRAPH, BruteAct.CHARGE, BruteAct.SLAM, BruteAct.SWIPE)), "it used every attack");
                    check(ActionRegistry.ids().contains("spawn_boss"), "spawn_boss is registered");
                }
            }
            default -> { }
        }
    }
}
