package com.thelasttrain.testing.crew;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.train.Train;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** Counts what the creatures do in every chapter: a wave that never reaches anybody looks like a quiet, successful test otherwise. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class CreatureWatch {
    private static final boolean ON = CrewServer.ON;
    private static final double CLOSE = 12;
    /** From this health on a creature is followed one by one. */
    private static final double BOSS = 150;

    private static final Map<String, Integer> COUNT = new TreeMap<>();
    /** What became of every creature: how close it came to a player, whether it got onto the train, whether it hurt somebody. */
    private static final class Life {
        double nearest = Double.MAX_VALUE;
        boolean train;
        boolean hurt;

        String contact() {
            return hurt ? "after hurting a player" : train ? "after reaching the train" : nearest < CLOSE ? "after coming close" : "without any contact";
        }
    }

    private static final Map<Integer, Life> LIVES = new java.util.HashMap<>();
    /** Waves still arriving, with how many of each are waiting. */
    private static final Map<Object, Integer> WAVES = new java.util.IdentityHashMap<>();
    private static double nearest = Double.MAX_VALUE;
    private static double closeSeconds;
    private static int alive;

    private CreatureWatch() {}

    private static void add(String what) {
        COUNT.merge(what, 1, Integer::sum);
    }

    /** Monsters, and every living thing of this mod: bosses need not be marked as monsters. */
    private static boolean foe(@Nullable Entity e) {
        return e instanceof net.minecraft.world.entity.monster.Enemy || e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.player.Player)
            && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("lasttrain");
    }

    static String type(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
    }

    private static Life life(Entity e) {
        return LIVES.computeIfAbsent(e.getId(), i -> new Life());
    }

    /** Every tick: the waves that were ordered. A wave of one creature that arrives in the same tick is only seen as "came". */
    static void waves(ServerLevel level) {
        try {
            java.lang.reflect.Field f = com.thelasttrain.creatures.Population.class.getDeclaredField("arrivals");
            f.setAccessible(true);
            List<?> now = (List<?>) f.get(com.thelasttrain.creatures.Population.get(level));
            for (Object a : now) {
                java.lang.reflect.Field q = a.getClass().getDeclaredField("queue");
                q.setAccessible(true);
                int waiting = ((List<?>) q.get(a)).size();
                if (WAVES.put(a, waiting) == null) {
                    java.lang.reflect.Field w = a.getClass().getDeclaredField("wave");
                    w.setAccessible(true);
                    com.thelasttrain.creatures.Spawning.Wave wave = (com.thelasttrain.creatures.Spawning.Wave) w.get(a);
                    int n = wave.mobs().values().stream().mapToInt(Integer::intValue).sum();
                    int scaled = wave.mobs().values().stream().mapToInt(k -> com.thelasttrain.core.CrewSize.scale(level, k)).sum();
                    COUNT.merge("ordered", scaled, Integer::sum);
                    TestLog.event("wave", "anchor", wave.anchor(), "mobs", wave.mobs().toString(), "n", n, "for_this_crew", scaled, "waiting", waiting, "tag", wave.tag());
                }
            }
            WAVES.entrySet().removeIf(e -> {
                if (now.contains(e.getKey())) {
                    return false;
                }
                if (e.getValue() > 1) {
                    COUNT.merge("ordered but never came", e.getValue(), Integer::sum);
                }
                return true;
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Writes down the chapter that ends here and starts again from nothing. */
    static void close(int chapter) {
        if (chapter > 0) {
            JsonObject o = new JsonObject();
            COUNT.forEach(o::addProperty);
            o.addProperty("alive at the end", alive);
            TestLog.event("creatures_of_chapter", "chapter", chapter, "counts", o, "nearest", nearest == Double.MAX_VALUE ? null : (Object) round(nearest),
                "seconds_close", round(closeSeconds));
        }
        COUNT.clear();
        nearest = Double.MAX_VALUE;
        closeSeconds = 0;
    }

    /** Once a second. */
    static void look(ServerLevel level, List<ServerPlayer> players, @Nullable Train t, boolean write) {
        alive = 0;
        int close = 0;
        double now = Double.MAX_VALUE;
        LivingEntity closest = null;
        JsonArray big = new JsonArray();
        Map<String, Integer> types = new TreeMap<>();
        for (Entity e : level.getAllEntities()) {
            if (!(e instanceof LivingEntity l) || !foe(e) || !l.isAlive()) {
                continue;
            }
            alive++;
            Life f = life(e);
            f.train |= e instanceof com.thelasttrain.creatures.Creature c && c.trainSpace() != null;
            types.merge(type(e), 1, Integer::sum);
            double d = players.stream().mapToDouble(p -> p.distanceTo(e)).min().orElse(Double.MAX_VALUE);
            f.nearest = Math.min(f.nearest, d);
            if (d < now) {
                now = d;
                closest = l;
            }
            if (d < CLOSE) {
                close++;
            }
            if (l.getMaxHealth() >= BOSS) {
                JsonObject o = new JsonObject();
                o.addProperty("type", type(e));
                o.addProperty("hp", round(l.getHealth()));
                o.addProperty("of", round(l.getMaxHealth()));
                o.addProperty("at", String.format(Locale.ROOT, "%.1f %.1f %.1f", e.getX(), e.getY(), e.getZ()));
                o.addProperty("player", round(d));
                big.add(o);
            }
        }
        nearest = Math.min(nearest, now);
        if (close > 0) {
            closeSeconds++;
        }
        if (write && alive > 0) {
            JsonObject o = new JsonObject();
            types.forEach(o::addProperty);
            JsonObject c = new JsonObject(); // where it stands and whether it moves: a creature that cannot find its way is a fault of the map or of the creature
            c.addProperty("type", type(closest));
            c.addProperty("id", closest.getId());
            c.addProperty("at", String.format(Locale.ROOT, "%.1f %.1f %.1f", closest.getX(), closest.getY(), closest.getZ()));
            LivingEntity wants = closest instanceof net.minecraft.world.entity.Mob m ? m.getTarget() : null;
            c.addProperty("target", wants == null ? "" : wants.getScoreboardName());
            TestLog.event("creatures", "crew", com.thelasttrain.core.CrewSize.of(level), "s", t == null ? null : (Object) round(t.s()), "alive", o, "close", close, "nearest", now == Double.MAX_VALUE ? null : (Object) round(now), "closest", c, "big", big);
        }
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    @SubscribeEvent
    static void on(EntityJoinLevelEvent e) {
        if (ON && !e.getLevel().isClientSide && foe(e.getEntity())) {
            add("came " + type(e.getEntity()));
        }
    }

    @SubscribeEvent
    static void on(EntityLeaveLevelEvent e) {
        if (ON && !e.getLevel().isClientSide && foe(e.getEntity()) && e.getEntity() instanceof LivingEntity l && !l.isDeadOrDying()) {
            add("vanished " + LIVES.getOrDefault(l.getId(), new Life()).contact());
        }
    }

    @SubscribeEvent
    static void on(com.thelasttrain.core.event.LastTrainEvent.TrainDamaged e) {
        if (ON) {
            add("train hit by " + e.cause);
        }
    }

    @SubscribeEvent
    static void on(LivingDeathEvent e) {
        if (ON && !e.getEntity().level().isClientSide && foe(e.getEntity())) {
            add("killed " + type(e.getEntity()) + (e.getSource().getEntity() instanceof ServerPlayer ? " by a player" : ""));
            add("killed " + life(e.getEntity()).contact());
        }
    }

    @SubscribeEvent
    static void on(LivingDamageEvent.Post e) {
        if (!ON || e.getEntity().level().isClientSide) {
            return;
        }
        if (e.getEntity() instanceof ServerPlayer) {
            if (foe(e.getSource().getEntity())) {
                life(e.getSource().getEntity()).hurt = true;
            }
            add("player hurt by " + (e.getSource().getEntity() == null ? e.getSource().getMsgId() : type(e.getSource().getEntity())));
        } else if (foe(e.getEntity()) && e.getSource().getEntity() instanceof ServerPlayer) {
            add("player hits " + type(e.getEntity()));
        }
    }
}
