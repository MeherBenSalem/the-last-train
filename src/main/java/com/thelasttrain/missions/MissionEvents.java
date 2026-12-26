package com.thelasttrain.missions;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.director.Director;
import com.thelasttrain.mechanical.PartSpots;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Everything the adventure hears from the game: ticks, players coming and going, deaths, and what the statistics count. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class MissionEvents {
    private static final String EPOCH = "lasttrain_epoch";
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static final Map<String, Boolean> BROKEN = new HashMap<>();
    private static double lastS = Double.NaN;

    private MissionEvents() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        Missions m = Missions.get(event.getServer().overworld());
        m.tick();
        if (m.playing() && event.getServer().getTickCount() % 10 == 0) {
            measure(m);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Missions.get(p.serverLevel()).joined(p);
            Director.get(p.serverLevel()).joined(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Missions.get(p.serverLevel()).left(p);
            LAST.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        LAST.clear();
        BROKEN.clear();
        lastS = Double.NaN;
        MissionWorld.clear();
    }

    /** Creatures and items are marked with the state they belong to. Ones that a chunk still held from before a restore do not come back. */
    @SubscribeEvent
    static void join(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !Census.isTemporary(e)) {
            return;
        }
        int epoch = Missions.get(level).epoch();
        if (!event.loadedFromDisk()) {
            e.getPersistentData().putInt(EPOCH, epoch);
        } else if (e.getPersistentData().contains(EPOCH) && e.getPersistentData().getInt(EPOCH) != epoch) {
            event.setCanceled(true);
            return;
        }
        if (e instanceof ItemEntity item && !SupplyStations.name(item.getItem()).contains(":")) {
            MissionItems.protect(item);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void death(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        Missions m = Missions.get(level);
        m.census().death(event.getEntity());
        if (m.running() && Census.isHostile(event.getEntity())) {
            Director.get(level).pacing().kill();
            if (event.getSource().getEntity() instanceof ServerPlayer p) {
                m.stats().of(p).kills++;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void hurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Director.get(p.serverLevel()).pacing().hurt(event.getNewDamage() / p.getMaxHealth());
        }
    }

    @SubscribeEvent
    static void downed(LastTrainEvent.PlayerDowned event) {
        Missions m = Missions.get(event.level());
        if (m.running()) {
            m.stats().of(event.player).downs++;
            Director.get(event.level()).pacing().down();
            m.radio().play("any_downed", true);
        }
    }

    @SubscribeEvent
    static void revived(LastTrainEvent.PlayerRevived event) {
        Missions m = Missions.get(event.level());
        if (m.running() && event.rescuer != null) {
            m.stats().of(event.rescuer).revives++;
        }
    }

    @SubscribeEvent
    static void wiped(LastTrainEvent.TeamWiped event) {
        Missions.get(event.level()).wipe();
    }

    @SubscribeEvent
    static void damaged(LastTrainEvent.TrainDamaged event) {
        Director.get(event.level()).pacing().trainHit(event.amount);
    }

    @SubscribeEvent
    static void upgraded(LastTrainEvent.UpgradeInstalled event) {
        if (event.player != null && Missions.get(event.level()).running()) {
            Missions.get(event.level()).stats().of(event.player).upgrades++;
        }
    }

    private static void measure(Missions m) {
        Stats stats = m.stats();
        Train t = m.train();
        if (t != null) {
            double moved = t.s() - lastS;
            if (moved > 0 && moved < 20) {
                stats.distance += moved;
            }
            lastS = t.s();
            stats.topSpeed = Math.max(stats.topSpeed, t.speedMetresPerSecond());
            for (String part : TrainSim.SYSTEMS) {
                boolean broken = t.value(part + "/fault") > 0;
                if (Boolean.TRUE.equals(BROKEN.put(part, broken)) && !broken) {
                    creditRepair(m, t, part);
                }
            }
        }
        for (ServerPlayer p : m.players()) {
            Vec3 now = p.position();
            Vec3 before = LAST.put(p.getUUID(), now);
            if (before != null && TrainPhysics.ride(p).carriage < 0) {
                double d = now.subtract(before).horizontalDistance();
                if (d < 6) {
                    stats.of(p).metresOnFoot += d;
                }
            }
        }
    }

    /** The mechanical module does not say who repaired something; it is whoever stands at it when the fault ends. */
    private static void creditRepair(Missions m, Train t, String part) {
        Vec3 at = t.pose(PartSpots.carriage(part)).toWorld(PartSpots.centre(part));
        m.players().stream().filter(p -> p.position().distanceTo(at) < 5).min(Comparator.comparingDouble(p -> p.position().distanceTo(at)))
            .ifPresent(p -> m.stats().of(p).repairs++);
    }
}
