package com.thelasttrain.train;

import com.thelasttrain.LastTrain;
import com.thelasttrain.networking.RideSyncPayload;
import com.thelasttrain.networking.TrainStatePayload;
import com.thelasttrain.networking.TrainValuesPayload;
import com.thelasttrain.physics.RideState;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.railway.RailRoute;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Owns the one train of a world: saving, ticking, its entities, chunk loading and client sync. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TrainManager extends SavedData {
    private static final String KEY = "lasttrain_train";
    private static final TicketType<ChunkPos> TICKET =
        TicketType.create("lasttrain_train", Comparator.comparingLong(ChunkPos::toLong), 60);
    private static final int LOOK_AHEAD = 112;

    private final ServerLevel level;
    @Nullable
    private Train train;
    private final CarriageEntity[] entities = new CarriageEntity[TrainView.CONSIST.length];
    private List<Integer> lastRiders = List.of();

    private TrainManager(ServerLevel level) {
        this.level = level;
    }

    public static TrainManager get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(
            new Factory<>(() -> new TrainManager(over), (tag, lookup) -> read(over, tag)), KEY);
    }

    private static TrainManager read(ServerLevel level, CompoundTag tag) {
        TrainManager m = new TrainManager(level);
        if (tag.contains("train")) {
            m.train = Train.load(tag.getCompound("train"));
        }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("version", 1);
        if (train != null) {
            tag.put("train", train.save());
        }
        return tag;
    }

    @Override
    public boolean isDirty() {
        return train != null || super.isDirty();
    }

    @Nullable
    public Train train() {
        return train;
    }

    public Train create(String route, double s) {
        remove();
        train = new Train(RailRoute.get(route), s);
        setDirty();
        return train;
    }

    /** Replaces the train with a saved one, for checkpoints. */
    public Train restore(CompoundTag saved) {
        remove();
        train = Train.load(saved);
        PacketDistributor.sendToAllPlayers(train.statePayload());
        PacketDistributor.sendToAllPlayers(train.allValues());
        return train;
    }

    public void remove() {
        train = null;
        for (int i = 0; i < entities.length; i++) {
            if (entities[i] != null) {
                entities[i].discard();
                entities[i] = null;
            }
        }
        setDirty();
        PacketDistributor.sendToAllPlayers(TrainStatePayload.NONE);
    }

    private void tick() {
        if (train == null) {
            return;
        }
        train.tick();
        for (int i = 0; i < entities.length; i++) {
            CarriagePose p = train.pose(i);
            CarriageEntity e = entities[i];
            if (e == null || e.isRemoved()) {
                e = new CarriageEntity(TrainModule.CARRIAGE.get(), level);
                e.setIndex(i);
                e.setPos(p.x, p.y, p.z);
                level.addFreshEntity(e);
                entities[i] = e;
            }
            e.setPos(p.x, p.y, p.z);
        }
        if (level.getGameTime() % 10 == 0) {
            for (double d = -72; d <= LOOK_AHEAD; d += 16) {
                Vec3 at = train.route().position(train.s() + d);
                ChunkPos c = new ChunkPos((int) Math.floor(at.x) >> 4, (int) Math.floor(at.z) >> 4);
                level.getChunkSource().addRegionTicket(TICKET, c, 3, c);
            }
        }
    }

    /** After entities have moved: tell every client where the riders stand inside the train. */
    private void sync() {
        if (train == null) {
            return;
        }
        if (train.takeStateDirty()) {
            PacketDistributor.sendToAllPlayers(train.statePayload());
        } else if (train.moveSyncDue()) {
            PacketDistributor.sendToAllPlayers(train.movePayload());
        }
        if (level.getGameTime() % 4 == 0) {
            TrainValuesPayload v = train.takeChangedValues();
            if (v != null) {
                PacketDistributor.sendToAllPlayers(v);
            }
        }
        if (level.getGameTime() % 2 == 0) {
            List<RideSyncPayload.Entry> out = new ArrayList<>();
            List<Integer> now = new ArrayList<>();
            for (Entity e : riders()) {
                out.add(entry(e));
                now.add(e.getId());
            }
            for (int id : lastRiders) {
                if (!now.contains(id)) {
                    out.add(new RideSyncPayload.Entry(id, -1, 0, 0, 0));
                }
            }
            lastRiders = now;
            if (!out.isEmpty()) {
                PacketDistributor.sendToPlayersInDimension(level, new RideSyncPayload(out));
            }
        }
    }

    private static RideSyncPayload.Entry entry(Entity rider) {
        Vec3 l = TrainPhysics.localPosition(rider);
        return new RideSyncPayload.Entry(rider.getId(), TrainPhysics.ride(rider).carriage, (float) l.x, (float) l.y, (float) l.z);
    }

    /** Every entity currently riding the train, players included. */
    public List<Entity> riders() {
        List<Entity> out = new ArrayList<>();
        if (train == null) {
            return out;
        }
        for (int i = 0; i < entities.length; i++) {
            Vec3 o = train.pose(i).origin();
            int carriage = i;
            out.addAll(level.getEntities((Entity) null, new AABB(o, o).inflate(11, 9, 11), e -> TrainPhysics.ride(e).carriage == carriage));
        }
        return out;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void beforeLevel(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            get(sl).tick();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void afterLevel(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            get(sl).sync();
            if (sl.getGameTime() % 100 == 0) {
                sl.players().forEach(TrainPhysics::rememberForLogin); // so that autosaves survive a crash
            }
        }
    }

    /** A stopping server saves players without logging them out first. */
    @SubscribeEvent
    static void onStopping(ServerStoppingEvent event) {
        event.getServer().overworld().players().forEach(TrainPhysics::rememberForLogin);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TrainManager manager = get(player.serverLevel());
            Train t = manager.train;
            PacketDistributor.sendToPlayer(player, t == null ? TrainStatePayload.NONE : t.statePayload());
            if (t != null) {
                PacketDistributor.sendToPlayer(player, t.allValues());
                PacketDistributor.sendToPlayer(player, new RideSyncPayload(manager.riders().stream().map(TrainManager::entry).toList()));
            }
            TrainPhysics.restoreAfterLogin(player);
        }
    }

    /** Whoever comes into view aboard the train is shown at the right spot from the first frame. */
    @SubscribeEvent
    static void onTracking(PlayerEvent.StartTracking event) {
        Entity e = event.getTarget();
        if (!(e instanceof CarriageEntity) && TrainPhysics.localPosition(e) != null && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, new RideSyncPayload(List.of(entry(e))));
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TrainPhysics.rememberForLogin(player);
        }
    }
}
