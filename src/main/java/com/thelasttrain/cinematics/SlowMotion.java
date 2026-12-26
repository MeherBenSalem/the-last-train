package com.thelasttrain.cinematics;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Slow motion for a controlled take: the whole server ticks more slowly, for everyone. It belongs to one camera and always ends, when that
 * camera asks, leaves or drops out, after {@link #LIMIT_SECONDS}, and when the server stops.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class SlowMotion {
    /** Real seconds after which normal speed returns on its own. */
    public static final int LIMIT_SECONDS = 90;
    public static final float SLOWEST = 0.05F;

    @Nullable
    private static UUID owner;
    private static float before;
    private static float set;
    private static long endsAt;

    private SlowMotion() {}

    public static boolean active() {
        return owner != null;
    }

    static void request(ServerPlayer p, float rate) {
        if (RecordingMode.isOperator(p) && RecordingMode.allowed(p) && Float.isFinite(rate)) {
            Component refused = set(p, rate);
            if (refused != null) {
                p.displayClientMessage(refused, false);
            }
        }
    }

    /** Runs the server at a share of its normal speed. 1 ends slow motion. Returns why it was refused, or null. */
    @Nullable
    public static Component set(ServerPlayer p, float rate) {
        MinecraftServer server = p.server;
        if (rate >= 0.999F) {
            if (owner != null) {
                restore(server);
            }
            return null;
        }
        if (!ServerSettings.slowMotionAllowed()) {
            return Component.translatable("studio.lasttrain.slow_motion_off");
        }
        if (owner != null && !owner.equals(p.getUUID())) {
            return Component.translatable("studio.lasttrain.slow_motion_taken");
        }
        ServerTickRateManager ticks = server.tickRateManager();
        if (owner == null) {
            before = ticks.tickrate();
            owner = p.getUUID();
        }
        set = Math.max(1, before * Mth.clamp(rate, SLOWEST, 1));
        ticks.setTickRate(set);
        endsAt = System.nanoTime() + LIMIT_SECONDS * 1_000_000_000L;
        LastTrain.LOG.info("Slow motion for {}: {} ticks a second", p.getScoreboardName(), set);
        return null;
    }

    /** Ends slow motion if it belongs to this player. */
    static void end(ServerPlayer p) {
        if (owner != null && owner.equals(p.getUUID())) {
            restore(p.server);
        }
    }

    private static void restore(MinecraftServer server) {
        owner = null;
        ServerTickRateManager ticks = server.tickRateManager();
        if (Math.abs(ticks.tickrate() - set) < 0.01F) { // unless an admin has set another rate since
            ticks.setTickRate(before);
        }
        LastTrain.LOG.info("Slow motion ended: {} ticks a second", ticks.tickrate());
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (owner != null && System.nanoTime() > endsAt) {
            restore(event.getServer());
        }
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        if (owner != null) {
            restore(event.getServer());
        }
    }
}
