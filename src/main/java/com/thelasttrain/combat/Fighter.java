package com.thelasttrain.combat;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.net.CombatNet;
import com.thelasttrain.combat.net.InputPayload;
import com.thelasttrain.combat.net.StancePayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** What the server knows about the hands of one player: aim, rate of fire, reload and swing. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class Fighter {
    /** Shots that arrive together after a delay on the line may be this many ticks early. The average rate still holds. */
    static final int EARLY = 6;

    private static final Map<UUID, Fighter> ALL = new HashMap<>();

    /** Server tick from which the weapon may fire or swing again. */
    float ready;
    boolean aiming;
    int aimSince;
    private float bloom;
    private int bloomAt;
    @Nullable
    ReloadClock reload;
    int swing = -1;
    int swingAt;
    private int slot = -1;
    private ItemStack held = ItemStack.EMPTY;

    static Fighter of(ServerPlayer p) {
        return ALL.computeIfAbsent(p.getUUID(), k -> new Fighter());
    }

    static int now(ServerPlayer p) {
        return p.server.getTickCount();
    }

    /** False while hands are not free for a weapon: down, watching or manning the turret. */
    static boolean able(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !Downed.isDown(p) && !MountedTurret.isGunner(p) && !p.isUsingItem();
    }

    /** Least spread a shot can have now. The client's own, larger number is used otherwise. */
    float spreadFloor(ServerPlayer p, Tuning.Gun g) {
        float aim = aiming ? Math.min(1, (now(p) - aimSince + 4F) / g.aimTicks()) : 0;
        return g.spread(aim, 0, bloom(p, g) * 0.6F) * 0.85F;
    }

    private float bloom(ServerPlayer p, Tuning.Gun g) {
        return Math.max(0, bloom - (now(p) - bloomAt) * g.bloomRecovery());
    }

    void addBloom(ServerPlayer p, Tuning.Gun g) {
        bloom = Math.min(g.bloomMax(), bloom(p, g) + g.bloom());
        bloomAt = now(p);
    }

    static void input(ServerPlayer p, InputPayload i) {
        Fighter f = of(p);
        switch (i.input()) {
            case AIM -> {
                boolean on = i.value() > 0 && able(p) && p.getMainHandItem().getItem() instanceof Firearm;
                f.aim(p, on);
            }
            case RELOAD -> {
                if (MountedTurret.isGunner(p)) {
                    MountedTurret.reload(p);
                } else {
                    f.startReload(p);
                }
            }
            case SWING -> Brawl.swing(p, i.value());
            case FLASHLIGHT -> {
                if (!Downed.isDown(p) && !p.isSpectator()) {
                    FlashlightItem.toggleHeld(p);
                }
            }
            case LEAVE_TURRET -> MountedTurret.leave(p);
        }
    }

    private void aim(ServerPlayer p, boolean on) {
        if (on != aiming) {
            aiming = on;
            aimSince = now(p);
            PacketDistributor.sendToPlayersTrackingEntity(p, new StancePayload(p.getId(), on));
        }
    }

    private void startReload(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (reload != null || !able(p) || !(stack.getItem() instanceof Firearm gun)) {
            return;
        }
        int missing = gun.stats().magazine() - gun.loaded(stack);
        int have = p.hasInfiniteMaterials() ? missing : gun.reserve(p);
        if (missing <= 0 || have <= 0) {
            return;
        }
        reload = new ReloadClock(gun.stats(), gun.loaded(stack) == 0, Math.min(missing, have));
        CombatNet.action(p, "reload", false);
    }

    void cancelReload(ServerPlayer p) {
        if (reload != null) {
            reload = null;
            CombatNet.action(p, "", false);
        }
    }

    private void tick(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (slot != p.getInventory().selected || stack.getItem() != held.getItem()) {
            slot = p.getInventory().selected;
            held = stack;
            swing = -1;
            cancelReload(p);
            aim(p, false);
        }
        if (reload != null && (!able(p) || !(stack.getItem() instanceof Firearm))) {
            cancelReload(p);
        }
        if (aiming && !able(p)) {
            aim(p, false);
        }
        if (reload == null) {
            return;
        }
        Firearm gun = (Firearm) stack.getItem();
        switch (reload.advance()) {
            case SHELL -> CombatNet.action(p, "shell", false);
            case INSERT -> insert(p, gun, stack, reload.oneByOne() ? 1 : Integer.MAX_VALUE);
            case CLOSE -> CombatNet.action(p, reload.empty ? "pump" : "close", false);
            case DONE -> reload = null;
            case NONE -> { }
        }
    }

    private static void insert(ServerPlayer p, Firearm gun, ItemStack stack, int most) {
        int loaded = gun.loaded(stack);
        int wanted = Math.min(most, gun.stats().magazine() - loaded);
        if (wanted > 0) {
            gun.setLoaded(stack, loaded + AmmoItem.take(p, gun.stats().ammo(), wanted));
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Pre event) {
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            of(p).tick(p);
        }
    }

    /** Someone who comes into view sees at once whether the other is aiming. */
    @SubscribeEvent
    static void seen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer p && of(p).aiming && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, new StancePayload(p.getId(), true));
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        ALL.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        ALL.clear();
    }
}
