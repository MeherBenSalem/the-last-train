package com.thelasttrain.mechanical;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the trainsys scenarios share: lanes of steps that run side by side, and orders to the automated clients. Players go by name, as they may rejoin. */
final class ScenarioKit {
    static int failures;
    static ServerLevel level;
    static TrainSystems systems;
    static TrainSim sim;
    static Train train;

    private ScenarioKit() {}

    static void use(ServerLevel world, Train t) {
        level = world;
        train = t;
        systems = TrainSystems.get(world);
        sim = systems.sim();
    }

    /** Something to do, and how to tell that it worked. A step that is not done in time counts as failed. */
    record Step(String name, Runnable start, BooleanSupplier done, int timeout) {}

    static final class Lane {
        final String name;
        final ArrayDeque<Step> steps = new ArrayDeque<>();
        Step now;
        int since;

        Lane(String name) {
            this.name = name;
        }

        boolean tick() {
            if (now == null) {
                now = steps.poll();
                if (now == null) {
                    return false;
                }
                since = 0;
                now.start.run();
                return true;
            }
            since++;
            if (now.done.getAsBoolean()) {
                if (!now.name.isEmpty()) {
                    LastTrain.LOG.info("SCENARIO ok   {} after {} ticks", now.name, since);
                }
                now = null;
            } else if (since >= now.timeout) {
                check(false, now.name.isEmpty() ? name + ": unnamed step" : now.name, "not after " + since + " ticks, " + status());
                now = null;
            }
            return true;
        }

        Lane step(String what, Runnable start, BooleanSupplier done, int timeout) {
            steps.add(new Step(what, start, done, timeout));
            return this;
        }

        Lane run(Runnable r) {
            return step("", r, () -> true, 1);
        }

        Lane pause(int ticks) {
            return step("", () -> {}, () -> since >= ticks - 1, ticks + 1);
        }
    }

    static void check(boolean ok, String what, Object detail) {
        if (ok) {
            LastTrain.LOG.info("SCENARIO ok   {} ({})", what, detail);
        } else {
            failures++;
            LastTrain.LOG.error("SCENARIO FAIL {} ({})", what, detail);
        }
    }

    static String status() {
        return String.format(Locale.ROOT, "%.2f m/s, throttle %.2f, brake %.2f, fuel %.2f, heat %.2f, running %s, faults %s", train.speedMetresPerSecond(), sim.throttle(),
            sim.brake(), sim.fuel(), sim.temperature(), sim.running(), sim.faults());
    }

    // ------------------------------------------------------------------ the players

    /** The player of this name, or null while they are away. */
    static ServerPlayer player(String who) {
        return level.getServer().getPlayerList().getPlayerByName(who);
    }

    static void bot(String who, String order) {
        player(who).sendSystemMessage(Component.literal("@bot " + order));
    }

    static void hold(String who, ItemLike item) {
        ServerPlayer p = player(who);
        p.getInventory().setItem(p.getInventory().selected, item == null ? ItemStack.EMPTY : new ItemStack(item));
    }

    static void stand(String who, int carriage, double x, double y, double z) {
        TrainPhysics.place(player(who), carriage, new Vec3(x, y, z), train.pose(carriage).yaw, 0);
    }

    /** A spot from which a player would use the part: on the roof beside it, in the cab, or in the aisle. */
    static void standAt(String who, String part) {
        int c = PartSpots.carriage(part);
        AABB box = PartSpots.box(part);
        Vec3 at = box.getCenter();
        if (box.minY > 4.4) {
            stand(who, c, 0, 4.7, at.z + (at.z > 0 ? -2.2 : 2.2));
        } else if (c == 0 && at.z > 5.5) {
            stand(who, c, Math.max(-1.4, Math.min(1.4, at.x)), 1.3, 5.3);
        } else if (c == 0 && at.z < -7) {
            stand(who, c, 0.3, 1.3, -6.9);
        } else if (c == 0 && at.z < 2) {
            stand(who, c, 1.25, 1.3, at.z);
        } else if (Math.abs(at.x) < 0.9) {
            stand(who, c, 0, 1.3, at.z - Math.signum(at.z) * 1.6);
        } else {
            stand(who, c, Math.signum(at.x) * 0.4, 1.3, at.z);
        }
    }

    /** Walks up to a part and holds the use key on it until the condition is met. */
    static Lane use(Lane lane, String who, String what, String part, ItemLike with, BooleanSupplier done, int ticks) {
        return lane.run(() -> {
            hold(who, with);
            standAt(who, part);
        }).pause(8).step(what, () -> bot(who, "use " + part + " " + ticks), done, ticks + 20).run(() -> bot(who, "stop")).pause(3);
    }

    static void mission(String json) {
        var o = JsonParser.parseString(json).getAsJsonObject();
        ActionRegistry.run("train_event", new MissionContext(level, 1, "test"), o);
    }

    static boolean asks(String part, String state) {
        return ConditionRegistry.test("part_state", new MissionContext(level, 1, "test"),
            JsonParser.parseString("{\"part\":\"" + part + "\",\"state\":\"" + state + "\"}").getAsJsonObject());
    }

    static BooleanSupplier speed(double from, double to) {
        return () -> train.speedMetresPerSecond() >= from && train.speedMetresPerSecond() <= to;
    }

}
