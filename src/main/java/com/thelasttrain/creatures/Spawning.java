package com.thelasttrain.creatures;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CrewSize;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Brings creatures into the world. The mission action spawn_wave and the director both come through here. */
public final class Spawning {
    /**
     * @param mobs how many of each: "infected", "infected/hazmat", "runner", "crawler", "stalker"
     * @param cap creatures taking part at once while this one arrives, see {@link Population#engaged}
     * @param tag scoreboard tag "lt." + tag, by which the mission actions and conditions find the creatures
     * @param interval ticks between arrivals
     * @param spread radius around a point anchor
     * @param grade how hard they are, or null for the chapter being played
     */
    public record Wave(String anchor, Map<String, Integer> mobs, int cap, Order order, String tag, int interval, double spread, @Nullable Grade grade) {}

    private Spawning() {}

    /** Queues a wave, larger for a larger crew. Creatures appear one by one, never beyond the cap or the hard limit. This is the only place that scales a wave. */
    public static void wave(ServerLevel level, Wave wave) {
        Anchors.get(wave.anchor()); // fails loudly on a wrong name
        List<String> queue = new ArrayList<>();
        wave.mobs().forEach((mob, n) -> {
            type(mob);
            for (int i = CrewSize.scale(level, n); i > 0; i--) {
                queue.add(mob);
            }
        });
        if (wave.order().is(Order.Kind.LUNGE) && Population.get(level).provoke(wave.order())) {
            return; // one that is already there turns aggressive
        }
        Collections.shuffle(queue, new java.util.Random(level.random.nextLong()));
        Population.get(level).arrive(new Arrival(wave, queue, CrewSize.scale(level, wave.cap())));
    }

    /** Puts one creature at an exact place at once, or returns null when the level is full. */
    @Nullable
    public static Creature one(ServerLevel level, String mob, Vec3 at, float yaw, Order order, String tag) {
        return one(level, mob, at, yaw, order, tag, Population.get(level).grade());
    }

    @Nullable
    static Creature one(ServerLevel level, String mob, Vec3 at, float yaw, Order order, String tag, Grade grade) {
        Population pop = Population.get(level);
        if (pop.room() == 0) {
            return null;
        }
        Creature c = type(mob).create(level);
        c.enlist(mob.indexOf('/') > 0 ? mob.substring(mob.indexOf('/') + 1) : "", order, grade);
        c.moveTo(at.x, at.y, at.z, yaw, 0);
        c.setYBodyRot(yaw);
        c.setYHeadRot(yaw);
        if (!tag.isEmpty()) {
            c.addTag("lt." + tag);
        }
        if (!level.addFreshEntity(c)) {
            return null;
        }
        if (!tag.isEmpty()) {
            pop.track(c, tag);
        }
        return c;
    }

    /** Puts one creature on the train, in the carriage's own space: on a roof, a floor, or anywhere solid. Null when the level is full. */
    @Nullable
    public static Creature aboard(ServerLevel level, String mob, int carriage, Vec3 local, String tag) {
        Train t = TrainManager.get(level).train();
        Creature c = t == null ? null : one(level, mob, t.pose(carriage).toWorld(local), level.random.nextFloat() * 360, new Order(Order.Kind.TRAIN, ""), tag);
        if (c != null) {
            TrainPhysics.ride(c).carriage = carriage;
        }
        return c;
    }

    private static EntityType<? extends Creature> type(String mob) {
        Supplier<? extends EntityType<? extends Creature>> t = CreaturesModule.TYPES.get(base(mob));
        if (t == null) {
            throw new IllegalArgumentException("Unknown creature: " + mob);
        }
        return t.get();
    }

    // ------------------------------------------------------------------ mission actions

    static void spawnWave(MissionContext context, JsonObject p) {
        wave(context.level(), p, context.chapter());
    }

    /** Sends a wave as a chapter file describes it. */
    public static void wave(ServerLevel level, JsonObject p, int chapter) {
        Wave w = read(p);
        wave(level, new Wave(w.anchor(), w.mobs(), w.cap(), w.order(), w.tag(), w.interval(), w.spread(), Grade.of(chapter).with(p)));
    }

    /** The parameters of a spawn_wave action. Throws on names that do not exist, so that a chapter with a mistake fails when it loads. */
    static Wave read(JsonObject p) {
        Map<String, Integer> mobs = new LinkedHashMap<>();
        JsonElement mob = p.get("mob");
        if (mob.isJsonObject()) {
            mob.getAsJsonObject().entrySet().forEach(e -> mobs.put(e.getKey(), e.getValue().getAsInt()));
        } else {
            mobs.put(mob.getAsString(), GsonHelper.getAsInt(p, "count", 1));
        }
        String variant = GsonHelper.getAsString(p, "variant", "");
        if (!variant.isEmpty()) {
            Map<String, Integer> plain = new LinkedHashMap<>(mobs);
            mobs.clear();
            plain.forEach((m, n) -> mobs.put(m.equals("infected") ? m + "/" + variant : m, n));
        }
        List<String> retreat = new ArrayList<>();
        GsonHelper.getAsJsonArray(p, "retreat", new JsonArray()).forEach(e -> retreat.add(e.getAsString()));
        String first = base(mobs.keySet().iterator().next());
        return new Wave(GsonHelper.getAsString(p, "anchor"), mobs, GsonHelper.getAsInt(p, "cap", 10),
            Order.parse(GsonHelper.getAsString(p, "target", ""), GsonHelper.getAsString(p, "behaviour", ""), GsonHelper.getAsString(p, "zone", ""), retreat),
            GsonHelper.getAsString(p, "tag", first), Math.max(5, (int) (GsonHelper.getAsFloat(p, "interval_s", 0.6F) * 20)),
            GsonHelper.getAsFloat(p, "spread", 4), null);
    }

    private static String base(String mob) {
        return mob.indexOf('/') > 0 ? mob.substring(0, mob.indexOf('/')) : mob;
    }

    // ------------------------------------------------------------------ arrivals

    static final class Arrival {
        final Wave wave;
        private final List<String> queue;
        private final int cap;
        private int wait;
        private int failures;

        Arrival(Wave wave, List<String> queue, int cap) {
            this.wave = wave;
            this.queue = queue;
            this.cap = cap;
        }

        /** Runs every 5 ticks. Returns false when everybody has arrived. */
        boolean tick(ServerLevel level, Population pop) {
            wait -= 5;
            if (wait > 0 || pop.engaged(wave.tag()) >= cap || pop.room() == 0 && !pop.makeRoom()) {
                return !queue.isEmpty();
            }
            if (queue.isEmpty()) {
                return false;
            }
            Vec3 at = place(level, wave);
            if (at == null) {
                // Nowhere to stand right now, usually because the train or a player is in the way.
                wait = 10;
                if (++failures > 60) {
                    LastTrain.LOG.warn("Gave up on {} creatures at {}: no room there", queue.size(), wave.anchor());
                    return false;
                }
                return true;
            }
            if (one(level, queue.getLast(), at, facing(level, at), wave.order(), wave.tag(), wave.grade() == null ? pop.grade() : wave.grade()) != null) {
                queue.removeLast();
                wait = wave.interval();
            }
            return !queue.isEmpty();
        }
    }

    private static float facing(ServerLevel level, Vec3 at) {
        ServerPlayer p = level.getNearestPlayer(at.x, at.y, at.z, 128, e -> e instanceof ServerPlayer s && Senses.isPrey(s)) instanceof ServerPlayer s ? s : null;
        Vec3 d = p == null ? new Vec3(0, 0, 1) : p.position().subtract(at);
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    /** A free spot at the anchor, out of arm's reach of every player. Long zones are used near the train. */
    @Nullable
    private static Vec3 place(ServerLevel level, Wave wave) {
        Anchors.Anchor a = Anchors.get(wave.anchor());
        RandomSource r = level.random;
        double shy = Population.limits().get("spawn_distance");
        for (int i = 0; i < 12; i++) {
            Vec3 p;
            if (a.track() != null) {
                AABB t = a.track();
                double from = t.minX;
                double to = t.maxX;
                Train train = TrainManager.get(level).train();
                if (to - from > 60 && train != null) {
                    // Beside and ahead of a moving train: whoever starts behind it is left behind.
                    boolean moving = train.speed() > 0.1;
                    from = Mth.clamp(train.s() - (moving ? 20 : 80), t.minX, t.maxX - 10);
                    to = Mth.clamp(train.s() + (moving ? 60 : 24), from + 10, t.maxX);
                }
                p = RailRoute.get("main").pointAt(Mth.lerp(r.nextDouble(), from, to), Mth.lerp(r.nextDouble(), t.minY, t.maxY), t.minZ);
            } else {
                double angle = r.nextDouble() * Math.PI * 2;
                double d = Math.sqrt(r.nextDouble()) * wave.spread();
                p = a.pos().add(Math.cos(angle) * d, 0, Math.sin(angle) * d);
            }
            Vec3 ground = stand(level, p);
            if (ground != null && level.players().stream().noneMatch(s -> Senses.isPrey(s) && s.distanceToSqr(ground) < shy * shy)) {
                return ground;
            }
        }
        return null;
    }

    /** The nearest place to stand above or below a point, with two and a half blocks of air, or null. */
    @Nullable
    public static Vec3 stand(ServerLevel level, Vec3 p) {
        if (!level.isLoaded(BlockPos.containing(p))) {
            return null;
        }
        for (int step = 0; step <= 12; step++) {
            int dy = (step & 1) == 0 ? -step / 2 : (step + 1) / 2;
            BlockPos b = BlockPos.containing(p.x, p.y + dy, p.z);
            double top = level.getBlockState(b.below()).getCollisionShape(level, b.below()).max(net.minecraft.core.Direction.Axis.Y);
            if (top == Double.NEGATIVE_INFINITY || !level.getFluidState(b).isEmpty()) {
                continue;
            }
            Vec3 at = new Vec3(p.x, b.getY() - 1 + top, p.z);
            if (level.noCollision(new AABB(at.x - 0.4, at.y + 0.01, at.z - 0.4, at.x + 0.4, at.y + 2.4, at.z + 0.4))) {
                return at;
            }
        }
        return null;
    }
}
