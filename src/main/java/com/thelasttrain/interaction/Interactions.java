package com.thelasttrain.interaction;

import com.thelasttrain.LastTrain;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server side of everything usable. Clients only say which id they are using; reach, state and hold time are decided here. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Interactions {
    public static final double REACH = 3.6;
    /** Allowance for the client's view being slightly behind the server's. */
    private static final double SLACK = 1.0;

    private record Hold(String id, int ticks) {}

    private static final Map<String, Interactable> ALL = new LinkedHashMap<>();
    private static final Map<String, InteractableInfo> SENT = new HashMap<>();
    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    private static final List<Predicate<ServerPlayer>> MAY_INTERACT = new CopyOnWriteArrayList<>();

    private Interactions() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("1");
            r.playToClient(InteractableInfo.Sync.TYPE, InteractableInfo.Sync.CODEC, (p, ctx) -> ClientInteractions.accept(p));
            r.playToServer(InteractableInfo.Use.TYPE, InteractableInfo.Use.CODEC, (p, ctx) -> handle((ServerPlayer) ctx.player(), p));
        });
    }

    /** Adds or replaces an interactable. Register from ServerStartingEvent or later; the list is cleared when a server stops. */
    public static void register(Interactable i) {
        ALL.put(i.id, i);
    }

    public static void remove(String id) {
        ALL.remove(id);
    }

    public static boolean exists(String id) {
        return ALL.containsKey(id);
    }

    public static void move(String id, AABB box) {
        Interactable i = ALL.get(id);
        if (i != null) {
            i.box = box;
        }
    }

    /** Adds a rule that must hold for a player to use anything, for example "is not downed". */
    public static void addRule(Predicate<ServerPlayer> mayInteract) {
        MAY_INTERACT.add(mayInteract);
    }

    private static InteractableInfo info(Interactable i) {
        return new InteractableInfo(i.id, i.carriage, i.box, i.prompt.get(), i.holdTicks, i.enabled.getAsBoolean(), i.adjust != null, i.marker);
    }

    private static boolean inReach(ServerPlayer player, Interactable i) {
        Vec3 eye = player.getEyePosition();
        if (i.carriage >= 0) {
            TrainView t = TrainAccess.get(player.level());
            if (t == null) {
                return false;
            }
            eye = t.pose(i.carriage).toLocal(eye);
        }
        double r = REACH + SLACK;
        return i.box.distanceToSqr(eye) <= r * r;
    }

    private static boolean usable(ServerPlayer player, Interactable i) {
        return i != null && !player.isSpectator() && player.isAlive() && MAY_INTERACT.stream().allMatch(p -> p.test(player))
            && i.enabled.getAsBoolean() && inReach(player, i);
    }

    private static void handle(ServerPlayer player, InteractableInfo.Use u) {
        if (u.action() == 0) {
            HOLDS.remove(player.getUUID());
            return;
        }
        Interactable i = ALL.get(u.id());
        if (!usable(player, i)) {
            return;
        }
        if (u.action() >= 2) {
            if (i.adjust != null) {
                i.adjust.accept(player, u.action() == 2 ? 1 : -1);
            }
            return;
        }
        Component no = i.refuse.apply(player);
        if (no != null) {
            player.displayClientMessage(no, true);
        } else if (i.holdTicks <= 0) {
            i.use.accept(player);
        } else {
            HOLDS.put(player.getUUID(), new Hold(i.id, 0));
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        for (UUID id : List.copyOf(HOLDS.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            Hold h = HOLDS.get(id);
            Interactable i = ALL.get(h.id);
            if (player == null || !usable(player, i) || i.refuse.apply(player) != null) {
                HOLDS.remove(id);
                continue;
            }
            int t = h.ticks + 1;
            i.holding.accept(player, t);
            if (t >= i.holdTicks) {
                HOLDS.remove(id);
                i.use.accept(player);
            } else {
                HOLDS.put(id, new Hold(h.id, t));
            }
        }
        if (event.getServer().getTickCount() % 4 == 0) {
            List<InteractableInfo> changed = new ArrayList<>();
            for (Interactable i : List.copyOf(ALL.values())) {
                InteractableInfo now = info(i);
                if (!now.equals(SENT.put(i.id, now))) {
                    changed.add(now);
                }
            }
            List<String> removed = SENT.keySet().stream().filter(k -> !ALL.containsKey(k)).toList();
            removed.forEach(SENT::remove);
            if (!changed.isEmpty() || !removed.isEmpty()) {
                PacketDistributor.sendToAllPlayers(new InteractableInfo.Sync(false, changed, removed));
            }
        }
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            PacketDistributor.sendToPlayer(p, new InteractableInfo.Sync(true, List.copyOf(SENT.values()), List.of()));
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        HOLDS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        ALL.clear();
        SENT.clear();
        HOLDS.clear();
    }
}
